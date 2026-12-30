package net.chakrajutsu.chakra;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.network.FusionPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 0.9.1.9: четвёртая стихия — только основа на сервере (автор 27.12). Это слияние двух из трёх открытых стихий и только с геномом
 * «Третья стихия»; подходит несколько — игрок выбирает одну сам, один раз. Эффектов, вида, экрана выбора и способа открытия нет:
 * автор их не решил, поэтому выбор пока только командой оператора (/chakrajutsu fusion), игрокам нигде не показывается.
 * Выбор хранится (ModAttachments.FUSION, переживает смерть) и уходит клиенту (ClientState.fusion), но клиент его не рисует.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class NatureFusion {
    private NatureFusion() {
    }

    /**
     * Слияния: из каких стихий (textures/gui/nature/<id>.png). Новое — просто ещё одна строка. future — пока только картинка на будущее
     * (пыль из трёх стихий): в доступные игроку не входит. Все слияния заперты, выбрать можно только командой оператора.
     */
    public enum Fusion {
        LAVA(false, Nature.FIRE, Nature.EARTH),
        ICE(false, Nature.WATER, Nature.WIND),
        WOOD(false, Nature.WATER, Nature.EARTH),
        STORM(false, Nature.LIGHTNING, Nature.WATER),
        BOIL(false, Nature.FIRE, Nature.WATER),
        SCORCH(false, Nature.FIRE, Nature.WIND),
        EXPLOSION(false, Nature.EARTH, Nature.LIGHTNING),
        MAGNET(false, Nature.WIND, Nature.EARTH),
        SWIFT(false, Nature.WIND, Nature.LIGHTNING), // скорость (автор 30.12)
        DUST(true, Nature.EARTH, Nature.WIND, Nature.FIRE);

        /** Из каких стихий (две или три); a и b — первые две. */
        public final Nature[] from;
        public final Nature a, b;
        public final boolean future;

        Fusion(boolean future, Nature... from) {
            this.future = future;
            this.from = from;
            this.a = from[0];
            this.b = from[1];
        }

        /** Все стихии слияния среди открытых. */
        public boolean fits(int open) {
            for (Nature n : from) if (!Nature.isOpen(open, n)) return false;
            return true;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Fusion byId(String id) {
            for (Fusion f : values()) if (f.id().equals(id)) return f;
            return null;
        }
    }

    /** Сколько открытых стихий нужно, чтобы сливать две из них. */
    public static final int NEEDS_OPEN = 3;

    /** Какие слияния доступны: геном «Третья стихия», открыты три стихии, обе стихии слияния среди них. */
    public static List<Fusion> available(Genome g, int packed) {
        List<Fusion> out = new ArrayList<>();
        int open = Nature.open(packed);
        if (!g.active(Genome.Kind.NATURE) || Integer.bitCount(open & ~1) < NEEDS_OPEN) return out;
        for (Fusion f : Fusion.values()) if (!f.future && f.fits(open)) out.add(f);
        return out;
    }

    public static List<Fusion> available(ServerPlayer p) {
        return available(p.getData(ModAttachments.GENOME), p.getData(ModAttachments.NATURE));
    }

    /** Выбранное слияние; null — ещё не выбрано (или в сохранении слияние, которого эта версия не знает: оно хранится как было). */
    public static Fusion chosen(ServerPlayer p) {
        return Fusion.byId(p.getData(ModAttachments.FUSION));
    }

    public enum Result { CHOSEN, ALREADY, NOT_AVAILABLE }

    /** Выбрать: только из доступных и один раз. */
    public static Result choose(ServerPlayer p, Fusion f) {
        if (!p.getData(ModAttachments.FUSION).isEmpty()) return Result.ALREADY;
        if (f == null || !available(p).contains(f)) return Result.NOT_AVAILABLE;
        p.setData(ModAttachments.FUSION, f.id());
        sync(p);
        return Result.CHOSEN;
    }

    /** Вошёл, возродился, сменил измерение, выбрал (StanceServer.sync). */
    public static void sync(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new FusionPayload(p.getData(ModAttachments.FUSION)));
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        var fusion = Commands.literal("fusion").then(Commands.argument("targets", EntityArgument.players())
                .executes(ctx -> show(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets")))
                .then(Commands.literal("choose").then(Commands.argument("fusion", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(Fusion.values()).filter(f -> !f.future).map(Fusion::id), b))
                        .executes(ctx -> choose(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), StringArgumentType.getString(ctx, "fusion"))))));
        event.getDispatcher().register(Commands.literal("chakrajutsu").requires(s -> s.hasPermission(2)).then(fusion));
    }

    private static int show(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            String now = p.getData(ModAttachments.FUSION);
            List<String> can = available(p).stream().map(Fusion::id).toList();
            src.sendSuccess(() -> Component.literal(p.getScoreboardName() + ": fusion " + (now.isEmpty() ? "-" : now) + ", available " + can), false);
        }
        return players.size();
    }

    private static int choose(CommandSourceStack src, Collection<ServerPlayer> players, String id) {
        int ok = 0;
        for (ServerPlayer p : players) {
            Result r = choose(p, Fusion.byId(id));
            if (r == Result.CHOSEN) ok++;
            src.sendSuccess(() -> Component.literal(p.getScoreboardName() + ": " + id + " " + r.name().toLowerCase(Locale.ROOT)), false);
        }
        return ok;
    }
}