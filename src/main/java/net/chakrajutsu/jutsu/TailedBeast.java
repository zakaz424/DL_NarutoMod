package net.chakrajutsu.jutsu;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.network.BijuPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Покров хвостатого — пока только вид, на пробу: /chakrajutsu cloak kurama <хвостов> on|off [игроки] (уровень оператора 2). Сил и запаса чакры
 * не даёт. Виден всем рядом, держится до смерти, выхода или off. Нарисован только Курама; другие звери добавятся в BEASTS.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class TailedBeast {
    static final int[] STAGES = {1, 2, 3, 4, 6, 9};
    private static final String[] BEASTS = {"kurama", "курама"};
    private static final Map<UUID, Integer> CLOAKS = new HashMap<>();

    private TailedBeast() {}

    public static int stage(ServerPlayer p) {
        return CLOAKS.getOrDefault(p.getUUID(), 0);
    }

    /** stage — сколько хвостов (STAGES), 0 — снять. */
    public static void set(ServerPlayer p, int stage) {
        if (stage == 0) CLOAKS.remove(p.getUUID());
        else CLOAKS.put(p.getUUID(), stage);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new BijuPayload(p.getId(), stage));
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer t && event.getEntity() instanceof ServerPlayer viewer) {
            PacketDistributor.sendToPlayer(viewer, new BijuPayload(t.getId(), stage(t)));
        }
    }

    /** После смерти покрова нет; из Края возвращаются с ним, но тело уже новое. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) set(p, event.isEndConquered() ? stage(p) : 0);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        CLOAKS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        CLOAKS.clear();
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> cloak = Commands.literal("cloak");
        cloak.then(end(Commands.literal("off"), 0));
        for (String name : BEASTS) {
            LiteralArgumentBuilder<CommandSourceStack> beast = Commands.literal(name);
            for (int stage : STAGES) {
                beast.then(Commands.literal(Integer.toString(stage)).then(end(Commands.literal("on"), stage)).then(end(Commands.literal("off"), 0)));
            }
            cloak.then(beast);
        }
        event.getDispatcher().register(Commands.literal("chakrajutsu").requires(s -> s.hasPermission(2)).then(cloak));
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T end(T at, int stage) {
        return at.executes(ctx -> change(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException()), stage))
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> change(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), stage)));
    }

    private static int change(CommandSourceStack src, Collection<ServerPlayer> players, int stage) {
        for (ServerPlayer p : players) {
            set(p, stage);
            src.sendSuccess(() -> stage == 0 ? Component.translatable("command.chakrajutsu.cloak.off", p.getDisplayName())
                    : Component.translatable("command.chakrajutsu.cloak.on", p.getDisplayName(), stage), true);
        }
        return players.size();
    }
}
