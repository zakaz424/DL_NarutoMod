package net.narutomod.jutsu;

import java.util.List;

import com.mojang.brigadier.arguments.FloatArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.narutomod.NarutoMod;
import net.narutomod.chakra.CastState;
import net.narutomod.chakra.ChakraData;
import net.narutomod.chakra.ModAttachments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Серверная логика: проверка печатей, вливание чакры, применение техники. */
@EventBusSubscriber(modid = NarutoMod.MODID)
public final class JutsuServer {
    /** Чакра в тик при вливании (20 тиков = 1 сек). */
    public static final float INFUSE_RATE = 1.0f;
    /** Восстановление чакры в тик, когда игрок ничего не вливает. */
    public static final float REGEN_RATE = 0.05f;
    /** Сколько тиков сложенные печати «держатся» без вливания чакры. */
    public static final int PREPARED_TIMEOUT = 200;

    public static void onSeals(ServerPlayer player, List<HandSeal> seals) {
        CastState st = player.getData(ModAttachments.CAST);
        st.reset();
        if (seals.isEmpty()) return;

        Jutsu jutsu = Jutsu.match(seals);
        ServerLevel level = player.serverLevel();
        if (jutsu == null) {
            player.displayClientMessage(Component.translatable("msg.narutomod.seals_wrong"), true);
            level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getEyeY() - 0.4, player.getZ(), 6, 0.2, 0.1, 0.2, 0.01);
            return;
        }
        st.prepared = jutsu;
        st.preparedAt = level.getGameTime();
        player.displayClientMessage(Component.translatable("msg.narutomod.seals_ready", jutsu.displayName()), true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.6f, 1.4f);
    }

    public static void onInfuse(ServerPlayer player, boolean pressed) {
        CastState st = player.getData(ModAttachments.CAST);
        if (pressed) {
            if (st.prepared != null) st.infusing = true;
        } else if (st.infusing) {
            release(player, st);
        }
    }

    private static void release(ServerPlayer player, CastState st) {
        Jutsu jutsu = st.prepared;
        float infused = st.infused;
        st.reset();
        if (jutsu == null) return;
        if (infused >= jutsu.minChakra) {
            jutsu.cast(player, infused);
        } else {
            // Чакры не хватило: она рассеивается, техника не выходит.
            player.displayClientMessage(Component.translatable("msg.narutomod.not_enough_chakra"), true);
            player.serverLevel().sendParticles(ParticleTypes.SMOKE, player.getX(), player.getEyeY() - 0.4, player.getZ(), 10, 0.3, 0.2, 0.3, 0.02);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.2f);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ChakraData chakra = player.getData(ModAttachments.CHAKRA);
        CastState st = player.getData(ModAttachments.CAST);
        ServerLevel level = player.serverLevel();

        if (st.infusing && st.prepared != null) {
            float room = st.prepared.maxChakra - st.infused;
            st.infused += chakra.drain(Math.min(INFUSE_RATE, room));
            // Вместо шкалы — ощущение: чем больше влито, тем плотнее свечение у рук.
            if (level.getGameTime() % 3 == 0) {
                int count = 1 + (int) (st.infused / 10f);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getEyeY() - 0.6, player.getZ(),
                        count, 0.25, 0.2, 0.25, 0.005);
            }
            return;
        }

        if (st.prepared != null && level.getGameTime() - st.preparedAt > PREPARED_TIMEOUT) {
            st.reset();
            player.displayClientMessage(Component.translatable("msg.narutomod.seals_faded"), true);
        }
        chakra.regen(REGEN_RATE);
    }

    /** Отладочная команда: /chakra и /chakra set <n>. В игре чакра цифрами не показывается. */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("chakra")
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    ChakraData c = p.getData(ModAttachments.CHAKRA);
                    ctx.getSource().sendSuccess(() -> Component.literal(String.format("Чакра: %.1f / %.1f", c.get(), c.max())), false);
                    return 1;
                })
                .then(Commands.literal("set").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("amount", FloatArgumentType.floatArg(0))
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    p.getData(ModAttachments.CHAKRA).set(FloatArgumentType.getFloat(ctx, "amount"));
                                    return 1;
                                }))));
    }

    private JutsuServer() {}
}
