package net.chakrajutsu.jutsu;

import java.util.Arrays;
import java.util.Collection;

import com.mojang.brigadier.arguments.IntegerArgumentType;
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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Команда оператора для проверки генома (chakra.Genome), пока нет экрана выбора при первом входе:
 * /chakrajutsu genome <игроки> — показать; ... priority <геном> <проценты> — приоритет роста (50, 100 или 200);
 * ... kekkei <имя|none> — поле-заглушка кеккей генкая. Ни на что ещё не влияет.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class GenomeServer {
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        var genome = Commands.literal("genome").then(Commands.argument("targets", EntityArgument.players())
                .executes(ctx -> show(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets")))
                .then(Commands.literal("priority").then(Commands.argument("genome", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Genome.Kind.values()).map(Genome.Kind::id), b))
                        .then(Commands.argument("percent", IntegerArgumentType.integer(Genome.HALF, Genome.DOUBLE))
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(new String[]{"50", "100", "200"}, b))
                                .executes(ctx -> priority(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                        StringArgumentType.getString(ctx, "genome"), IntegerArgumentType.getInteger(ctx, "percent"))))))
                .then(Commands.literal("kekkei").then(Commands.argument("name", StringArgumentType.word())
                        .executes(ctx -> kekkei(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), StringArgumentType.getString(ctx, "name"))))));
        event.getDispatcher().register(Commands.literal("chakrajutsu").requires(s -> s.hasPermission(2)).then(genome));
    }

    private static int show(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) src.sendSuccess(() -> describe(p), false);
        return players.size();
    }

    static MutableComponent describe(ServerPlayer p) {
        Genome g = p.getData(ModAttachments.GENOME);
        MutableComponent line = Component.translatable("command.chakrajutsu.genome.of", p.getDisplayName());
        for (Genome.Kind k : Genome.Kind.values()) {
            float f = g.growth(k);
            line.append("\n  ").append(k.displayName()).append(": ").append(Component.translatable(f > 1.01f ? "genome.chakrajutsu.double"
                    : f < 0.99f ? "genome.chakrajutsu.half" : "genome.chakrajutsu.normal"));
        }
        line.append("\n  ").append(Component.translatable("command.chakrajutsu.genome.kekkei",
                g.kekkeiGenkai().isEmpty() ? Component.translatable("genome.chakrajutsu.none") : Component.literal(g.kekkeiGenkai())));
        return line;
    }

    private static int priority(CommandSourceStack src, Collection<ServerPlayer> players, String id, int percent) {
        Genome.Kind kind = Genome.Kind.byId(id);
        if (kind == null) {
            src.sendFailure(Component.translatable("command.chakrajutsu.genome.unknown", id));
            return 0;
        }
        for (ServerPlayer p : players) {
            p.setData(ModAttachments.GENOME, p.getData(ModAttachments.GENOME).withPriority(kind, percent));
            src.sendSuccess(() -> describe(p), true);
        }
        return players.size();
    }

    private static int kekkei(CommandSourceStack src, Collection<ServerPlayer> players, String name) {
        String id = name.equals("none") ? Genome.NO_KEKKEI : name;
        for (ServerPlayer p : players) {
            p.setData(ModAttachments.GENOME, p.getData(ModAttachments.GENOME).withKekkeiGenkai(id));
            src.sendSuccess(() -> describe(p), true);
        }
        return players.size();
    }

    private GenomeServer() {}
}
