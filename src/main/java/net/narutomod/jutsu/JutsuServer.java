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
import net.narutomod.chakra.JutsuSkill;
import net.narutomod.network.ChakraSyncPayload;
import net.narutomod.network.SkillSyncPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Серверная логика: проверка печатей, вливание чакры, применение техники, восстановление энергий. */
@EventBusSubscriber(modid = NarutoMod.MODID)
public final class JutsuServer {
    /** Синяя чакра в тик при вливании (20 тиков = 1 сек). */
    public static final float INFUSE_RATE = 1.0f;
    /** Восстановление синей чакры в тик: обычное, в медитации (присел и не двигаешься), во сне. */
    public static final float SPIRIT_REGEN = 0.025f, SPIRIT_REGEN_MEDITATION = 0.15f, SPIRIT_REGEN_SLEEP = 0.35f;
    /** Сколько тиков неподвижности в приседе нужно, чтобы началась медитация. */
    public static final int MEDITATION_DELAY = 30;
    /** Восстановление красной чакры в тик: сытый / не голодный. */
    public static final float BODY_REGEN_FULL = 0.05f, BODY_REGEN_FED = 0.015f;
    /** Сколько тиков сложенные печати «держатся» без вливания чакры. */
    public static final int PREPARED_TIMEOUT = 200;
    /** На сколько растёт объём синей чакры за удачное применение тренируемой техники. */
    public static final float TRAINING_GROWTH = 0.5f;

    public static void onScrollUse(ServerPlayer player, Jutsu jutsu) {
        JutsuSkill skill = player.getData(ModAttachments.SKILL);
        skill.unlock(jutsu);
        if (skill.training() == jutsu) {
            skill.setTraining(null);
            player.displayClientMessage(Component.translatable("msg.narutomod.training_stop"), true);
        } else {
            skill.setTraining(jutsu);
            player.displayClientMessage(Component.translatable("msg.narutomod.training_start", jutsu.displayName()), true);
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.0f);
        player.getData(ModAttachments.CAST).skillDirty = true;
    }

    public static void onSeals(ServerPlayer player, List<HandSeal> seals) {
        CastState st = player.getData(ModAttachments.CAST);
        st.reset();
        if (seals.isEmpty()) return;

        // Складывание печатей чакру не тратит: печати только формируют технику.
        Jutsu jutsu = Jutsu.match(seals);
        ServerLevel level = player.serverLevel();
        if (jutsu == null) {
            player.displayClientMessage(Component.translatable("msg.narutomod.seals_wrong"), true);
            level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getEyeY() - 0.4, player.getZ(), 6, 0.2, 0.1, 0.2, 0.01);
            return;
        }
        if (!player.getData(ModAttachments.SKILL).isUnlocked(jutsu)) {
            // Без свитка невыученная техника не складывается.
            player.displayClientMessage(Component.translatable("msg.narutomod.seals_unknown"), true);
            level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getEyeY() - 0.4, player.getZ(), 8, 0.25, 0.1, 0.25, 0.01);
            return;
        }
        st.prepared = jutsu;
        st.preparedSeals = List.copyOf(seals);
        st.preparedAt = level.getGameTime();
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
        List<HandSeal> seals = st.preparedSeals;
        float infused = st.infused;
        st.reset();
        if (jutsu == null) return;
        if (infused >= jutsu.minChakra) {
            JutsuSkill skill = player.getData(ModAttachments.SKILL);
            ChakraData chakra = player.getData(ModAttachments.CHAKRA);
            if (player.getRandom().nextFloat() < skill.misfireChance(jutsu)) {
                // Осечка: половина влитой чакры рассеивается, остальное возвращается.
                chakra.regenSpirit(infused * jutsu.costFactor(player) * 0.5f);
                player.displayClientMessage(Component.translatable("msg.narutomod.misfire"), true);
                player.serverLevel().sendParticles(ParticleTypes.SMOKE, player.getX(), player.getEyeY() - 0.4, player.getZ(), 14, 0.3, 0.2, 0.3, 0.03);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 0.9f);
                return;
            }
            jutsu.cast(player, infused);
            // Пока техника тренируется, внутренний объём чакры растёт быстрее.
            if (skill.training() == jutsu && skill.count(jutsu) < jutsu.requiredUses()) chakra.growSpiritMax(TRAINING_GROWTH);
            skill.recordSuccess(jutsu, seals);
            st.skillDirty = true;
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

        tickBody(player, chakra);

        if (st.infusing && st.prepared != null) {
            float room = st.prepared.maxChakra - st.infused;
            // costFactor < 1 — техника дешевле (молния в грозу): из запаса уходит меньше, в технику идёт столько же.
            float k = st.prepared.costFactor(player);
            st.infused += chakra.drainSpirit(Math.min(INFUSE_RATE, room) * k) / k;
            // Вместо шкалы — ощущение: чем больше влито, тем плотнее свечение у рук.
            if (level.getGameTime() % 3 == 0) {
                int count = 1 + (int) (st.infused / 10f);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getEyeY() - 0.6, player.getZ(),
                        count, 0.25, 0.2, 0.25, 0.005);
            }
        } else {
            if (st.prepared != null && level.getGameTime() - st.preparedAt > PREPARED_TIMEOUT) {
                st.reset();
                player.displayClientMessage(Component.translatable("msg.narutomod.seals_faded"), true);
            }
            chakra.regenSpirit(spiritRegen(player, st));
        }
        sync(player, chakra, st, level.getGameTime() % 40 == 0);
    }

    private static float spiritRegen(ServerPlayer player, CastState st) {
        if (player.isSleeping()) return SPIRIT_REGEN_SLEEP;
        double dx = Double.isNaN(st.lastX) ? 0 : player.getX() - st.lastX;
        double dz = Double.isNaN(st.lastZ) ? 0 : player.getZ() - st.lastZ;
        st.lastX = player.getX();
        st.lastZ = player.getZ();
        boolean still = player.isShiftKeyDown() && player.onGround() && dx * dx + dz * dz < 1.0e-4;
        st.stillTicks = still ? st.stillTicks + 1 : 0;
        return st.stillTicks >= MEDITATION_DELAY ? SPIRIT_REGEN_MEDITATION : SPIRIT_REGEN;
    }

    /** Красная (телесная) энергия копится от сытости. Пока ничем не тратится. */
    private static void tickBody(ServerPlayer player, ChakraData chakra) {
        int food = player.getFoodData().getFoodLevel();
        if (food >= 18) chakra.regenBody(BODY_REGEN_FULL);
        else if (food >= 7) chakra.regenBody(BODY_REGEN_FED);
    }

    /** Отправляет клиенту запас энергий, если он заметно изменился (или force). */
    public static void sync(ServerPlayer player, ChakraData c, CastState st, boolean force) {
        int prepared = st.prepared == null ? -1 : st.prepared.ordinal();
        boolean changed = force || Float.isNaN(st.sentSpirit)
                || Math.abs(c.spirit() - st.sentSpirit) >= 0.5f || Math.abs(c.body() - st.sentBody) >= 0.5f
                || c.spiritMax() != st.sentSpiritMax || c.bodyMax() != st.sentBodyMax
                || prepared != st.sentPrepared || st.infusing != st.sentInfusing;
        if (st.skillDirty) {
            st.skillDirty = false;
            PacketDistributor.sendToPlayer(player, SkillSyncPayload.of(player.getData(ModAttachments.SKILL)));
        }
        if (!changed) return;
        st.sentSpirit = c.spirit();
        st.sentSpiritMax = c.spiritMax();
        st.sentBody = c.body();
        st.sentBodyMax = c.bodyMax();
        st.sentPrepared = prepared;
        st.sentInfusing = st.infusing;
        PacketDistributor.sendToPlayer(player,
                new ChakraSyncPayload(c.spirit(), c.spiritMax(), c.body(), c.bodyMax(), prepared, st.infusing));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) resync(p);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) resync(p);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) resync(p);
    }

    public static void resync(ServerPlayer p) {
        CastState st = p.getData(ModAttachments.CAST);
        st.skillDirty = true;
        sync(p, p.getData(ModAttachments.CHAKRA), st, true);
    }

    /** Отладочная команда: /chakra и /chakra set <n>. В игре чакра цифрами не показывается. */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("chakra")
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    ChakraData c = p.getData(ModAttachments.CHAKRA);
                    ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                            "精 духовная: %.1f / %.1f   身 телесная: %.1f / %.1f",
                            c.spirit(), c.spiritMax(), c.body(), c.bodyMax())), false);
                    return 1;
                })
                .then(Commands.literal("set").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("amount", FloatArgumentType.floatArg(0))
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    p.getData(ModAttachments.CHAKRA).setSpirit(FloatArgumentType.getFloat(ctx, "amount"));
                                    return 1;
                                }))));
    }

    private JutsuServer() {}
}
