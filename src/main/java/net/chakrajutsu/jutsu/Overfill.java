package net.chakrajutsu.jutsu;

import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.chakra.ServerConfig;
import net.minecraft.server.level.ServerPlayer;

/**
 * Перелив техники (0.9.0.17, хозяин 25.12: «технику должно быть можно наполнить чакрой в соответствии со своим умением… не очень эффективно»).
 * Предел влива — обычный предел по владению × рост по контролю (кривая chakraCurve: ×1 новичок … ×2 Санин, ×10 Бог). До max техники всё как раньше;
 * сверх max урон × (влито/max)^overfillDamageExp, размер × (влито/max)^overfillSizeExp — убывающая отдача: техника рангом выше на ту же чакру выгоднее.
 * Только у техник с уроном или размером; мерцание, подмена и клоны не растут.
 */
public final class Overfill {
    /** Размер и дальность не больше ×SIZE_MOST: без зависаний сервера и разрушения мира; урон — не больше ×DAMAGE_MOST. */
    public static final float SIZE_MOST = 2.5f, DAMAGE_MOST = 4f;
    /** Во сколько раз влитое больше max техники, пока она срабатывает (Jutsu.cast); вне выпуска — 1. */
    private static float ratio = 1f;

    private Overfill() {}

    public static boolean grows(Jutsu j) {
        return j == Jutsu.FIRE_FIREBALL || j == Jutsu.GREAT_BREAKTHROUGH || j == Jutsu.EARTH_WALL || j == Jutsu.LIGHTNING_STRIKE || j == Jutsu.HIDING_MIST
                || j == Jutsu.FIRE_ANNIHILATION || j == Jutsu.RASENGAN || j == Jutsu.CHIDORI || j == Jutsu.WATER_DRAGON;
    }

    /** Рост предела по контролю: та же кривая, что у запаса и вместимости точек. */
    public static float growth(float control) {
        return Rank.boostAt(Rank.controlScale(control));
    }

    /** Предел влива игрока в эту технику сейчас. */
    public static float limit(Jutsu j, ServerPlayer p) {
        float base = j.maxFor(p.getData(ModAttachments.SKILL));
        if (j == Jutsu.SHADOW_CLONE) return Math.min(base, ShadowClones.limit(p)); // клонов не больше предела — и чакры не больше
        return grows(j) ? base * growth(p.getData(ModAttachments.CHAKRA).control()) : base;
    }

    public static float ratioOf(Jutsu j, float infused) {
        return grows(j) ? Math.max(1f, infused / j.maxChakra) : 1f;
    }

    public static float damage(float ratio) {
        return Math.min(DAMAGE_MOST, (float) Math.pow(ratio, ServerConfig.overfillDamageExp()));
    }

    public static float size(float ratio) {
        return Math.min(SIZE_MOST, (float) Math.pow(ratio, ServerConfig.overfillSizeExp()));
    }

    /** Множители выпускаемой сейчас техники (читают эффекты). */
    public static float damage() { return damage(ratio); }
    public static float size() { return size(ratio); }

    static void during(float r, Runnable cast) {
        float was = ratio;
        ratio = r;
        try { cast.run(); } finally { ratio = was; }
    }
}