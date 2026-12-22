package net.chakrajutsu.jutsu;

import java.util.Arrays;
import java.util.Collection;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Genome;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.network.GenomePayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Геном на сервере (chakra.Genome): игрок присылает отмеченные геномы — сервер один раз бросает выпадение; множители роста кладутся в ChakraData.
 * Команды оператора: /chakrajutsu genome <игроки> — показать; ... <геном> on|off — включить или выключить; ... reset — снова экран выбора;
 * ... kekkei <имя|none> — поле-заглушка кеккей генкая.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class GenomeServer {
    /** Вход, возрождение, смена мира: множители — в ChakraData, состояние — клиенту (не выпал — клиент откроет экран выбора). */
    static void sync(ServerPlayer p) {
        Genome g = p.getData(ModAttachments.GENOME);
        p.getData(ModAttachments.CHAKRA).genome(g);
        // Запрещённые к выпадению — клиенту в старших битах preferred, чтобы экран выбора их не предлагал.
        PacketDistributor.sendToPlayer(p, new GenomePayload(g.active(), g.preferred() | ServerConfig.genomeBanned() << 16, g.drawn()));
    }

    /** Игрок отметил предпочтительные и нажал «Готово». Выпадает только один раз. */
    public static void onChoose(ServerPlayer p, int preferred, int main) {
        Genome g = p.getData(ModAttachments.GENOME);
        if (g.drawn()) {
            sync(p);
            return;
        }
        set(p, g.withDraw(preferred, main, ServerConfig.genomeCount(), ServerConfig.genomeBanned(), bound -> p.getRandom().nextInt(bound)));
    }

    static void set(ServerPlayer p, Genome g) {
        p.setData(ModAttachments.GENOME, g);
        sync(p);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        var genome = Commands.literal("genome").then(Commands.argument("targets", EntityArgument.players())
                .executes(ctx -> show(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets")))
                .then(Commands.literal("reset").executes(ctx -> each(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), Genome::reset)))
                .then(Commands.literal("kekkei").then(Commands.argument("name", StringArgumentType.word())
                        .executes(ctx -> {
                            String name = StringArgumentType.getString(ctx, "name");
                            return each(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), g -> g.withKekkeiGenkai(name.equals("none") ? Genome.NO_KEKKEI : name));
                        })))
                .then(Commands.argument("genome", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Genome.Kind.values()).map(Genome.Kind::id), b))
                        .then(Commands.literal("on").executes(ctx -> toggle(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), StringArgumentType.getString(ctx, "genome"), true)))
                        .then(Commands.literal("off").executes(ctx -> toggle(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), StringArgumentType.getString(ctx, "genome"), false)))));
        event.getDispatcher().register(Commands.literal("chakrajutsu").requires(s -> s.hasPermission(2)).then(genome));
    }

    private static int show(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) src.sendSuccess(() -> describe(p), false);
        return players.size();
    }

    static MutableComponent describe(ServerPlayer p) {
        Genome g = p.getData(ModAttachments.GENOME);
        MutableComponent line = Component.translatable(g.drawn() ? "command.chakrajutsu.genome.of" : "command.chakrajutsu.genome.not_drawn", p.getDisplayName());
        for (Genome.Kind k : Genome.Kind.values()) {
            line.append("\n  ").append(Component.literal(g.active(k) ? "● " : "○ ")).append(k.displayName());
            if (g.preferred(k)) line.append(" ").append(Component.translatable("genome.chakrajutsu.preferred"));
        }
        line.append("\n  ").append(Component.translatable("command.chakrajutsu.genome.kekkei",
                g.kekkeiGenkai().isEmpty() ? Component.translatable("genome.chakrajutsu.none") : Component.literal(g.kekkeiGenkai())));
        return line;
    }

    private static int toggle(CommandSourceStack src, Collection<ServerPlayer> players, String id, boolean on) {
        Genome.Kind kind = Genome.Kind.byId(id);
        if (kind == null) {
            src.sendFailure(Component.translatable("command.chakrajutsu.genome.unknown", id));
            return 0;
        }
        return each(src, players, g -> g.withActive(kind, on));
    }

    private static int each(CommandSourceStack src, Collection<ServerPlayer> players, java.util.function.UnaryOperator<Genome> change) {
        for (ServerPlayer p : players) {
            set(p, change.apply(p.getData(ModAttachments.GENOME)));
            src.sendSuccess(() -> describe(p), true);
        }
        return players.size();
    }

    private GenomeServer() {}
}
