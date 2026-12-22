package net.chakrajutsu.chakra;

import net.minecraft.util.Mth;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.Taijutsu;

/**
 * Раны 12 точек (План 0.9.0, этап 5). Точка каждой печати — место на силуэте спереди: u — вбок от середины (блоки, парные точки по |u|),
 * v — высота от ступней. Бык — позвоночник: он открыт только со спины, и удар по телу сзади ранит его вместо точек спереди.
 * Попал в точку (не дальше POINT) — полная рана, мимо, но в той же зоне — ближайшая точка зоны получает NEAR.
 */
public final class StancePoints {
    /** Радиус точки, блоков; мимо точки, но в её зоне — доля раны ближайшей точке. */
    public static final float POINT = 0.12f, NEAR = 0.4f;
    /** Разброс удара (блоков) у новичка и у Санина тайдзюцу; за пределы своей зоны не выходит. */
    public static final float SCATTER_NOVICE = 0.18f, SCATTER_SANNIN = 0.02f;

    /** {|u|, v} по порядку HandSeal: Крыса, Бык, Тигр, Заяц, Дракон, Змея, Лошадь, Баран, Обезьяна, Птица, Собака, Кабан. */
    public static final float[][] AT = {
            {0f, 1.88f},    // Крыса — лоб
            {0f, 1.15f},    // Бык — позвоночник (сзади)
            {0.12f, 0.5f},  // Тигр — бёдра
            {0.25f, 1.72f}, // Заяц — уши
            {0f, 1.53f},    // Дракон — горло
            {0.12f, 0.06f}, // Змея — стопы
            {0f, 1.33f},    // Лошадь — сердце и лёгкие
            {0f, 1.15f},    // Баран — солнечное сплетение
            {0.37f, 0.8f},  // Обезьяна — ладони
            {0.08f, 1.77f}, // Птица — глаза
            {0f, 0.95f},    // Собака — живот
            {0.37f, 1.38f}, // Кабан — плечи
    };

    /** Зона Stance по части тела тайдзюцу. */
    static Stance.Zone zoneOf(int part) {
        return switch (part) {
            case Taijutsu.HEAD -> Stance.Zone.HEAD;
            case Taijutsu.TORSO -> Stance.Zone.TORSO;
            case Taijutsu.LEFT_ARM, Taijutsu.RIGHT_ARM -> Stance.Zone.ARMS;
            default -> Stance.Zone.LEGS;
        };
    }

    /**
     * Какая точка получает рану от удара в (u, v) и какую долю: [номер печати, доля]. Со спины удар по телу — в Быка;
     * спереди Бык закрыт.
     */
    public static float[] struck(float u, float v, boolean behind) {
        Stance.Zone z = zoneOf(Taijutsu.zone(u, v));
        if (behind && z == Stance.Zone.TORSO) return new float[]{HandSeal.OX.ordinal(), 1f};
        int best = -1;
        float most = Float.MAX_VALUE;
        for (HandSeal s : HandSeal.values()) {
            if (Stance.zone(s) != z || s == HandSeal.OX) continue;
            float du = Math.abs(u) - AT[s.ordinal()][0], dv = v - AT[s.ordinal()][1], d = Mth.sqrt(du * du + dv * dv);
            if (d < most) {
                most = d;
                best = s.ordinal();
            }
        }
        return new float[]{best, most <= POINT ? 1f : NEAR};
    }

    /** Раны точек от удара: точка — одно место, линия — по всей длине (каждой точке — наибольшая доля). */
    public static void wound(CastState st, float[] at, boolean line, boolean behind, float wound) {
        float[] got = new float[12];
        int steps = line ? 12 : 0;
        for (int i = 0; i <= steps; i++) {
            float t = steps == 0 ? 0f : i / (float) steps;
            float[] p = struck(Mth.lerp(t, at[0], at[2]), Mth.lerp(t, at[1], at[3]), behind);
            int k = (int) p[0];
            if (k >= 0) got[k] = Math.max(got[k], p[1]);
        }
        for (int k = 0; k < 12; k++) if (got[k] > 0f) st.pointWounds[k] = Math.min(1f, st.pointWounds[k] + wound * got[k]);
    }

    /** Насколько ранена точка печати. */
    public static float of(CastState st, HandSeal s) {
        return Math.max(0f, Math.min(1f, st.pointWounds[s.ordinal()]));
    }

    /** Разброс удара при таком тайдзюцу: плавно от новичка до Санина. */
    public static float scatter(float taijutsu) {
        float k = Math.min(Rank.controlScale(taijutsu), Rank.SANNIN.ordinal()) / Rank.SANNIN.ordinal();
        return Mth.lerp(k, SCATTER_NOVICE, SCATTER_SANNIN);
    }

    /**
     * Куда удар придёт на самом деле: сдвиг на angle и долю far от наибольшего; у линии оба конца сдвигаются одинаково. Сдвиг, выводящий
     * за пределы зоны (у линии — меняющий задетые зоны), уменьшается вдвое, пока не впишется.
     */
    public static float[] scattered(float[] at, boolean line, float most, double angle, double far) {
        int was = line ? Taijutsu.zones(at[0], at[1], at[2], at[3]) : 1 << Taijutsu.zone(at[0], at[1]);
        for (double part = 1; part > 0.05; part /= 2) {
            float du = (float) (Math.cos(angle) * most * far * part), dv = (float) (Math.sin(angle) * most * far * part);
            float[] to = {at[0] + du, at[1] + dv, at[2] + du, at[3] + dv};
            int now = line ? Taijutsu.zones(to[0], to[1], to[2], to[3]) : 1 << Taijutsu.zone(to[0], to[1]);
            if (now == was && Taijutsu.onSilhouette(to[0], to[1]) && (!line || Taijutsu.onSilhouette(to[2], to[3]))) return to;
        }
        return at;
    }

    private StancePoints() {}
}
