package net.chakrajutsu.item;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.Genome;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.chakra.YinYang;

/**
 * Тренировка новой стихии листиком чакры (0.9.1.8, хозяин 27.12: «две стихии должны быть по дефолту, + стихия в геноме дает третью»).
 * Своя открыта, открытых меньше, чем доступно (allowed), и контроль не ниже порога — Shift + ПКМ листиком выбирает закрытую стихию, ПКМ (2 с)
 * — попытка: 15% полного запаса чакры; нужное число удачных попыток открывает её. У каждой стихии свой счёт, всё переживает смерть.
 * Открытое командой не закрывается и не мешает.
 */
public final class SecondNature {
    /** Доля полного запаса (инь + ян) на одну попытку. */
    public static final float COST = 0.15f;

    private SecondNature() {}

    /** Сколько стихий персонаж может открыть сам: две всем, «Третья стихия» — ещё одну. Особенная (в будущем) — отсюда же. */
    public static int allowed(Genome g) {
        return 2 + (g.active(Genome.Kind.NATURE) ? 1 : 0);
    }

    /**
     * Покажет ли лист свою (первую) стихию: с контролем от chakraPaperRank, а с геномом «Третья стихия» — сразу (0.9.1.9, автор 27.12:
     * «когда у тебя выпала + стихия, то сразу можно листик попробовать»). Пороги второй и третьей стихий от генома не зависят.
     */
    public static boolean revealsNow(float control, Genome g) {
        return g.active(Genome.Kind.NATURE) || Rank.forControl(control).ordinal() >= ServerConfig.chakraPaperRank().ordinal();
    }

    public static int openCount(int packed) {
        return Integer.bitCount(Nature.open(packed) & ~1); // бит 0 — обычная чакра (NONE), не стихия
    }

    /** Порог контроля для следующей стихии: вторая — secondNatureRank, третья — thirdNatureRank. */
    public static Rank rankFor(int open) {
        return open >= 2 ? ServerConfig.thirdNatureRank() : ServerConfig.secondNatureRank();
    }

    public static int triesFor(int open) {
        return open >= 2 ? ServerConfig.thirdNatureTries() : ServerConfig.secondNatureTries();
    }

    /** Может ли тренировать новую стихию сейчас: своя открыта, открытых меньше доступного, контроль не ниже порога. */
    public static boolean can(int packed, float control, Genome g) {
        Nature own = Nature.affinity(packed);
        int open = openCount(packed);
        return own != Nature.NONE && Nature.isOpen(Nature.open(packed), own) && open >= 1 && open < allowed(g)
                && Rank.forControl(control).ordinal() >= rankFor(open).ordinal();
    }

    public static boolean can(ServerPlayer p) {
        return can(p.getData(ModAttachments.NATURE), p.getData(ModAttachments.CHAKRA).control(), p.getData(ModAttachments.GENOME));
    }

    /** Своя открыта, но открыто уже столько, сколько тело примет. */
    public static boolean full(int packed, Genome g) {
        Nature own = Nature.affinity(packed);
        return own != Nature.NONE && Nature.isOpen(Nature.open(packed), own) && openCount(packed) >= allowed(g);
    }

    static List<Integer> data(ServerPlayer p) {
        List<Integer> d = new ArrayList<>(p.getData(ModAttachments.NATURE_TRAIN));
        while (d.size() < 6) d.add(0);
        return d;
    }

    /** Выбранная для тренировки стихия; закрытая и не своя — иначе NONE. */
    public static Nature target(ServerPlayer p) {
        Nature n = Nature.byId(data(p).get(0));
        int packed = p.getData(ModAttachments.NATURE);
        return n == Nature.NONE || Nature.isOpen(Nature.open(packed), n) ? Nature.NONE : n;
    }

    public static int done(ServerPlayer p, Nature n) {
        return n == Nature.NONE ? 0 : data(p).get(n.ordinal());
    }

    /** Shift + ПКМ: следующая закрытая стихия по кругу. */
    public static Nature cycle(ServerPlayer p) {
        int open = Nature.open(p.getData(ModAttachments.NATURE));
        List<Integer> d = data(p);
        int from = d.get(0), n = Nature.values().length;
        for (int k = 1; k < n; k++) {
            Nature c = Nature.byId(1 + Math.floorMod(from - 1 + k, n - 1));
            if (c != Nature.NONE && !Nature.isOpen(open, c)) {
                d.set(0, c.ordinal());
                p.setData(ModAttachments.NATURE_TRAIN, List.copyOf(d));
                return c;
            }
        }
        return Nature.NONE;
    }

    public enum Result { NO_CHAKRA, PROGRESS, OPENED }

    /** Попытка: хватает чакры — списывает 15% полного запаса, +1 к счёту; набрал нужное — стихия открыта. */
    public static Result attempt(ServerPlayer p, Nature n) {
        ChakraData c = p.getData(ModAttachments.CHAKRA);
        float cost = COST * (c.spiritMax() + c.bodyMax());
        if (!p.getAbilities().instabuild) {
            if (!c.canGather(cost, YinYang.HAND)) return Result.NO_CHAKRA;
            c.drainChakra(cost, YinYang.HAND);
        }
        int packed = p.getData(ModAttachments.NATURE), open = openCount(packed);
        List<Integer> d = data(p);
        int now = d.get(n.ordinal()) + 1;
        d.set(n.ordinal(), now);
        p.setData(ModAttachments.NATURE_TRAIN, List.copyOf(d));
        if (now < triesFor(open)) return Result.PROGRESS;
        p.setData(ModAttachments.NATURE, Nature.setOpen(packed, n, true));
        return Result.OPENED;
    }

    /** Ход тренировки словами, без чисел: четыре ступени. */
    public static Component progress(Nature n, int done, int need) {
        int step = Math.min(3, done * 4 / Math.max(1, need));
        return Component.translatable("item.chakrajutsu.chakra_paper.train" + step, n.displayName());
    }
}