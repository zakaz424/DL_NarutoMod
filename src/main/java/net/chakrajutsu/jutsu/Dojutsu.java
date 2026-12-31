package net.chakrajutsu.jutsu;

import java.util.Collection;
import java.util.List;

import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.network.EyesPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Глаза додзюцу — пока только вид, на пробу: /chakrajutsu eyes <вид> on|off [игроки] (уровень оператора 2), виды — NAMES. Видны всем (client.EyeGlow),
 * остаются после смерти и выхода. В бою ничего не дают.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class Dojutsu {
    /** Номера видов. SHARINGAN — три томоэ, номер 1 с 0.8.7.2: так он сохранён у игроков. */
    public static final int SHARINGAN = 1, SHARINGAN_1 = 2, SHARINGAN_2 = 3, MANGEKYO = 4, BYAKUGAN = 5, RINNEGAN = 6, RINNE_SHARINGAN = 7,
            TENSEIGAN = 8, SAGE = 9, BIJUU = 10,
            /** Риннеган с томоэ (Саске), 0.9.1.10, хозяин 31.12: только вид, способностей нет. Новые виды — только в конец: номера сохранены у игроков. */
            RINNEGAN_TOMOE = 11;
    /** Имена в команде по номеру вида; первое — ещё и ключ подписи dojutsu.chakrajutsu.<имя>. */
    static final String[][] NAMES = {{}, {"sharingan", "sharingan3", "шаринган", "шаринган3"}, {"sharingan1", "шаринган1"},
            {"sharingan2", "шаринган2"}, {"mangekyo", "мангекьё", "мангекё"}, {"byakugan", "бьякуган"}, {"rinnegan", "риннеган"},
            {"rinnesharingan", "риннешаринган"}, {"tenseigan", "тенсейган"}, {"sage", "мудрец"}, {"bijuu", "хвостатый"}, {"rinnegantomoe", "риннегантомоэ"}};

    public static int of(ServerPlayer p) {
        return p.getData(ModAttachments.EYES);
    }

    public static void set(ServerPlayer p, int eyes) {
        p.setData(ModAttachments.EYES, eyes);
        send(p, eyes == 0 ? EyesPayload.NOTHING : EyesPayload.ON);
    }

    /** Применил технику — глаза вспыхивают. */
    static void flash(ServerPlayer p) {
        if (of(p) != 0) send(p, EyesPayload.USE);
    }

    private static void send(ServerPlayer p, int moment) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new EyesPayload(p.getId(), of(p), moment));
    }

    /** Самому игроку: вошёл, возродился, сменил измерение. */
    static void sync(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new EyesPayload(p.getId(), of(p), EyesPayload.NOTHING));
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer t && event.getEntity() instanceof ServerPlayer viewer) {
            PacketDistributor.sendToPlayer(viewer, new EyesPayload(t.getId(), of(t), EyesPayload.NOTHING));
        }
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> eyes = Commands.literal("eyes");
        for (int k = 1; k < NAMES.length; k++) for (String name : NAMES[k]) eyes.then(toggle(toggle(Commands.literal(name), "on", k), "off", 0));
        event.getDispatcher().register(Commands.literal("chakrajutsu").requires(s -> s.hasPermission(2)).then(eyes));
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T toggle(T at, String word, int eyes) {
        return at.then(Commands.literal(word)
                .executes(ctx -> change(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException()), eyes))
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> change(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), eyes))));
    }

    private static int change(CommandSourceStack src, Collection<ServerPlayer> players, int eyes) {
        for (ServerPlayer p : players) {
            set(p, eyes);
            src.sendSuccess(() -> eyes == 0 ? Component.translatable("command.chakrajutsu.eyes.off", p.getDisplayName())
                    : Component.translatable("command.chakrajutsu.eyes.on", p.getDisplayName(), Component.translatable("dojutsu.chakrajutsu." + NAMES[eyes][0])), true);
        }
        return players.size();
    }

    private Dojutsu() {}
}
