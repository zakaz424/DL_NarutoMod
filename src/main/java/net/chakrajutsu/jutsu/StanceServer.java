package net.chakrajutsu.jutsu;

import java.util.Collection;
import java.util.List;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.Stance;
import net.chakrajutsu.network.NaturePayload;
import net.chakrajutsu.network.StancePayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Сервер для стойки и стихии: принимает собранную стойку и выбор стихии, выдаёт первую стихию, шлёт игроку его стойку и стихии.
 * Команда оператора: /chakrajutsu element <игроки> <стихия> on|off — открыть или закрыть стихию (для проверки).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class StanceServer {

    // ------------------------------------------------------------------ стойка

    public static List<HandSeal> stance(ServerPlayer p) {
        return Stance.seals(p.getData(ModAttachments.STANCE));
    }

    /** Собрал стойку в колесе: пустая сборка или неверные печати старую стойку не меняют. */
    public static void onStance(ServerPlayer p, List<Integer> ids) {
        List<HandSeal> seals = Stance.accept(ids, Stance.places(p.getData(ModAttachments.CHAKRA).control())); // сверх мест по контролю не встаёт
        if (seals != null) p.setData(ModAttachments.STANCE, Stance.ids(seals));
        syncStance(p);
    }

    static void syncStance(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new StancePayload(p.getData(ModAttachments.STANCE)));
    }

    // ------------------------------------------------------------------ стихия

    public static Nature nature(ServerPlayer p) {
        return Nature.selected(p.getData(ModAttachments.NATURE));
    }

    /** Выбрал в колесе: закрытую выбрать нельзя. */
    public static void onNature(ServerPlayer p, int id) {
        p.setData(ModAttachments.NATURE, Nature.choose(p.getData(ModAttachments.NATURE), Nature.byId(id)));
        syncNature(p);
    }

    static void syncNature(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new NaturePayload(p.getData(ModAttachments.NATURE)));
    }

    /** Вошёл впервые — первая стихия, случайная (решено в «100 вопросах»). */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        int was = p.getData(ModAttachments.NATURE);
        int now = Nature.giveFirst(was, p.getRandom().nextInt(1000));
        if (now != was) p.setData(ModAttachments.NATURE, now);
    }

    /** Вошёл, возродился, сменил измерение (JutsuServer.resync). */
    static void sync(ServerPlayer p) {
        syncStance(p);
        syncNature(p);
    }

    // ------------------------------------------------------------------ команда

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> element = Commands.literal("element");
        element.then(Commands.argument("targets", EntityArgument.players())
                .then(Commands.argument("nature", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(names(), b))
                        .then(Commands.literal("on").executes(ctx -> change(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), StringArgumentType.getString(ctx, "nature"), true)))
                        .then(Commands.literal("off").executes(ctx -> change(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), StringArgumentType.getString(ctx, "nature"), false)))));
        event.getDispatcher().register(Commands.literal("chakrajutsu").requires(s -> s.hasPermission(2)).then(element));
    }

    static List<String> names() {
        return java.util.Arrays.stream(Nature.values()).filter(n -> n != Nature.NONE).map(Nature::id).toList();
    }

    private static int change(CommandSourceStack src, Collection<ServerPlayer> players, String name, boolean on) {
        Nature n = java.util.Arrays.stream(Nature.values()).filter(v -> v != Nature.NONE && v.id().equals(name)).findFirst().orElse(null);
        if (n == null) {
            src.sendFailure(Component.translatable("command.chakrajutsu.element.unknown", name, String.join(", ", names())));
            return 0;
        }
        for (ServerPlayer p : players) {
            p.setData(ModAttachments.NATURE, Nature.setOpen(p.getData(ModAttachments.NATURE), n, on));
            syncNature(p);
            src.sendSuccess(() -> Component.translatable(on ? "command.chakrajutsu.element.on" : "command.chakrajutsu.element.off", p.getDisplayName(), n.displayName()), true);
        }
        return players.size();
    }

    private StanceServer() {}
}
