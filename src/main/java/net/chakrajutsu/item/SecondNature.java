package net.chakrajutsu.item;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.chakra.Genome;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.ServerConfig;

/**
 * Счёт тренировки стихий (0.9.1.10, автор 01.01: «учить можно любую стихию в любое время, предела числу нет; чакролист только показывает,
 * какая учится быстрее»). Учат листом обычной бумаги (jutsu.PaperTraining): удачный лист — +1 к счёту этой стихии, набрал нужное — стихия открыта.
 * Нужно: родная (предрасположенность) — paperNativeSheets; любая чужая — paperForeignSheets (одно число, путь не растёт); геном «Интеллект» делит на paperIntellect.
 * Геном «Третья стихия» даёт вторую предрасположенность. Счёт (NATURE_TRAIN) переживает смерть; прежние попытки листиком чакры засчитаны как листы,
 * открытое раньше не закрывается. Порогов контроля больше нет.
 * NATURE_TRAIN: [0] — прежний выбор листиком (не используется), [1..5] — листы по Nature.ordinal(), [6] — вторая предрасположенность (0 — ещё нет).
 */
public final class SecondNature {
    static final int SECOND = 6;

    private SecondNature() {}

    public static int openCount(int packed) {
        return Integer.bitCount(Nature.open(packed) & ~1); // бит 0 — обычная чакра (NONE), не стихия
    }

    static List<Integer> data(ServerPlayer p) {
        List<Integer> d = new ArrayList<>(p.getData(ModAttachments.NATURE_TRAIN));
        while (d.size() <= SECOND) d.add(0);
        return d;
    }

    /** Первая предрасположенность; назначается случайно при первой надобности (как раньше при первом листике), без открытия. */
    public static Nature affinity(ServerPlayer p) {
        int was = p.getData(ModAttachments.NATURE);
        int packed = Nature.ensureAffinity(was, p.getRandom().nextInt(1000));
        if (packed != was) p.setData(ModAttachments.NATURE, packed);
        return Nature.affinity(packed);
    }

    /** Вторая предрасположенность — только с геномом «Третья стихия»; назначается один раз, не совпадает с первой. */
    public static Nature secondAffinity(ServerPlayer p) {
        if (!p.getData(ModAttachments.GENOME).active(Genome.Kind.NATURE)) return Nature.NONE;
        List<Integer> d = data(p);
        Nature n = Nature.byId(d.get(SECOND));
        Nature first = affinity(p);
        if (n != Nature.NONE && n != first) return n;
        int pick = 1 + p.getRandom().nextInt(Nature.values().length - 2);
        if (pick >= first.ordinal()) pick++;
        n = Nature.byId(pick);
        d.set(SECOND, n.ordinal());
        p.setData(ModAttachments.NATURE_TRAIN, List.copyOf(d));
        return n;
    }

    public static boolean isNative(ServerPlayer p, Nature n) {
        return n != Nature.NONE && (n == affinity(p) || n == secondAffinity(p));
    }

    /** Сколько удачных листов нужно, чтобы открыть n (с учётом генома «Интеллект»). */
    public static int need(ServerPlayer p, Nature n) {
        int base = isNative(p, n) ? ServerConfig.paperNativeSheets() : ServerConfig.paperForeignSheets();
        if (p.getData(ModAttachments.GENOME).active(Genome.Kind.INTELLECT)) base = (int) Math.ceil(base / ServerConfig.paperIntellect());
        return Math.max(1, base);
    }

    public static int done(ServerPlayer p, Nature n) {
        return n == Nature.NONE ? 0 : data(p).get(n.ordinal());
    }

    /** Насколько близко к открытию, 0…1: чем ближе, тем труднее лист. */
    public static float closeness(ServerPlayer p, Nature n) {
        return Math.min(1f, done(p, n) / (float) need(p, n));
    }

    /** Удачный лист: +1; набрал нужное — стихия открыта (true). */
    public static boolean sheetDone(ServerPlayer p, Nature n) {
        List<Integer> d = data(p);
        int now = d.get(n.ordinal()) + 1;
        d.set(n.ordinal(), now);
        p.setData(ModAttachments.NATURE_TRAIN, List.copyOf(d));
        if (now < need(p, n)) return false;
        p.setData(ModAttachments.NATURE, Nature.setOpen(p.getData(ModAttachments.NATURE), n, true));
        return true;
    }
}
