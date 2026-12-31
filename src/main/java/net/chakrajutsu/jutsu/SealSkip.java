package net.chakrajutsu.jutsu;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

import net.chakrajutsu.chakra.Rank;

/**
 * Пропуск печатей (План 0.9.0, этап 3). Печать техники можно не складывать, если она уже «проведена» в стойке (заряд не меньше CONDUCTED
 * вместимости). Три последние печати складываются всегда (0.9.1.8, хозяин 27.12: техник потом будет намного больше), техники из трёх печатей и меньше не сокращаются. Сколько печатей можно пропустить —
 * по рангу контроля. Пропуск — право: полная цепочка подходит всегда. Общее для сервера (JutsuServer.onSeals) и колеса печатей (SealWheel).
 */
public final class SealSkip {
    /** Печать проведена, если её точка заряжена хотя бы на эту долю. */
    public static final float CONDUCTED = 0.2f;
    /** Сколько печатей можно пропустить на ранге контроля: Академия … Бог шиноби (все). */
    private static final int[] SKIPS = {0, 1, 2, 3, 4, 99};
    /** Сколько последних печатей складываются всегда. */
    public static final int ALWAYS = 3;

    public static int skips(float control) {
        return SKIPS[Rank.forControl(control).ordinal()];
    }

    /** Подходит ли ввод технике: печати по порядку, пропущенные — только проведённые, не из трёх последних, не больше skips. */
    public static boolean matches(Jutsu j, List<HandSeal> in, Set<HandSeal> conducted, int skips) {
        List<Set<HandSeal>> seq = j.sequence();
        if (seq.size() <= ALWAYS) return j.matches(in);
        return walk(seq, in, 0, 0, skips, conducted);
    }

    private static boolean walk(List<Set<HandSeal>> seq, List<HandSeal> in, int i, int k, int left, Set<HandSeal> conducted) {
        if (i == seq.size()) return k == in.size();
        if (k < in.size() && seq.get(i).contains(in.get(k)) && walk(seq, in, i + 1, k + 1, left, conducted)) return true;
        return skippable(seq, i, conducted) && left > 0 && walk(seq, in, i + 1, k, left - 1, conducted);
    }

    /** Какие шаги техники (с нуля) сейчас можно пропустить: проведённые в стойке, не из трёх последних; пусто — пропускать нельзя. */
    public static List<Integer> skippableNow(Jutsu j, Set<HandSeal> conducted, int skips) {
        List<Integer> out = new java.util.ArrayList<>();
        List<Set<HandSeal>> seq = j.sequence();
        if (skips <= 0 || seq.size() <= ALWAYS) return out;
        for (int i = 0; i < seq.size(); i++) if (skippable(seq, i, conducted)) out.add(i);
        return out;
    }

    private static boolean skippable(List<Set<HandSeal>> seq, int i, Set<HandSeal> conducted) {
        if (i >= seq.size() - ALWAYS) return false;
        for (HandSeal s : seq.get(i)) if (conducted.contains(s)) return true;
        return false;
    }

    /**
     * Какую технику складывает ввод: из известных подходящих — ту, что применяли удачно чаще (при равенстве — первую по списку).
     * Неизвестные в споре не участвуют. null — ни одна известная не подходит.
     */
    public static Jutsu choose(List<HandSeal> in, Set<HandSeal> conducted, int skips, Predicate<Jutsu> known, ToIntFunction<Jutsu> count) {
        Jutsu best = null;
        for (Jutsu j : Jutsu.values()) {
            if (!known.test(j) || !matches(j, in, conducted, skips)) continue;
            if (best == null || count.applyAsInt(j) > count.applyAsInt(best)) best = j;
        }
        return best;
    }

    /** Какие печати могут идти следующими в технике j после уже сложенных prefix (подсказка колеса в режиме обучения). */
    public static Set<HandSeal> next(Jutsu j, List<HandSeal> prefix, Set<HandSeal> conducted, int skips) {
        Set<HandSeal> out = EnumSet.noneOf(HandSeal.class);
        List<Set<HandSeal>> seq = j.sequence();
        if (seq.size() <= ALWAYS) skips = 0;
        collect(seq, prefix, 0, 0, skips, conducted, out);
        return out;
    }

    private static void collect(List<Set<HandSeal>> seq, List<HandSeal> prefix, int i, int k, int left, Set<HandSeal> conducted, Set<HandSeal> out) {
        if (i == seq.size()) return;
        if (k == prefix.size()) out.addAll(seq.get(i));
        else if (seq.get(i).contains(prefix.get(k))) collect(seq, prefix, i + 1, k + 1, left, conducted, out);
        if (left > 0 && skippable(seq, i, conducted)) collect(seq, prefix, i + 1, k, left - 1, conducted, out);
    }

    /**
     * Проверка при запуске (в среде разработки): все допустимые вводы всех техник, когда проведены все печати и пропуск не ограничен.
     * Возвращает ввод и две техники для каждого совпадения; пусто — ни один ввод не подходит двум.
     */
    public static List<String> collisions() {
        Set<HandSeal> all = EnumSet.allOf(HandSeal.class);
        java.util.Map<List<HandSeal>, Jutsu> seen = new java.util.HashMap<>();
        List<String> out = new java.util.ArrayList<>();
        for (Jutsu j : Jutsu.values()) {
            if (j == Jutsu.SHADOW_CLONE || j.sequence().isEmpty()) continue; // печати клонирования + крест: различает крест, а не печати (JutsuServer.onSeals)
            for (List<HandSeal> in : inputs(j)) {
                Jutsu was = seen.putIfAbsent(in, j);
                if (was != null && was != j) out.add(in + ": " + was + " / " + j);
            }
        }
        return out;
    }

    /** Все допустимые вводы техники: каждая её печать — сложенная (любая из допустимых) или пропущенная, кроме трёх последних. */
    static List<List<HandSeal>> inputs(Jutsu j) {
        List<List<HandSeal>> out = new java.util.ArrayList<>();
        expand(j.sequence(), 0, new java.util.ArrayList<>(), out);
        return out;
    }

    private static void expand(List<Set<HandSeal>> seq, int i, List<HandSeal> cur, List<List<HandSeal>> out) {
        if (i == seq.size()) {
            out.add(List.copyOf(cur));
            return;
        }
        for (HandSeal s : seq.get(i)) {
            cur.add(s);
            expand(seq, i + 1, cur, out);
            cur.remove(cur.size() - 1);
        }
        if (seq.size() > ALWAYS && i < seq.size() - ALWAYS) expand(seq, i + 1, cur, out);
    }

    private SealSkip() {}
}
