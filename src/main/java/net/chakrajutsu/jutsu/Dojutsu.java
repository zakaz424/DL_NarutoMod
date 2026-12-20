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
 * Глаза додзюцу — пока только вид, на пробу: /chakrajutsu eyes sharingan on|off [игроки] (уровень оператора 2). Видны всем (client.EyeGlow),
 * остаются после смерти и выхода. В бою ничего не дают.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class Dojutsu {
    public static final int SHARINGAN = 1;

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
        for (String name : new String[]{"sharingan", "шаринган"}) eyes.then(toggle(toggle(Commands.literal(name), "on", SHARINGAN), "off", 0));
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
            src.sendSuccess(() -> Component.translatable(eyes == 0 ? "command.chakrajutsu.eyes.off" : "command.chakrajutsu.eyes.sharingan", p.getDisplayName()), true);
        }
        return players.size();
    }

    private Dojutsu() {}
}
