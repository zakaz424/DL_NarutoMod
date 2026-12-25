package net.chakrajutsu.chakra;

import net.chakrajutsu.jutsu.Jutsu;

/**
 * Чакра — смесь инь (синяя, духовная) и ян (красная, телесная) (хозяин 23.12). Здесь, в одном месте, доля инь в каждой трате: остальное — ян.
 * Пока везде пополам; хозяин потом выведет пропорции (движению больше ян, огненному шару и теневому подражанию — больше инь).
 * Если одной половины нет, новую чакру не собрать: тратится столько, на сколько хватает меньшей (ChakraData.drainChakra).
 */
public final class YinYang {
    /** Движение: ноги (прыжки, рывки, бег, гашение падения, быстрый заряд ног). */
    public static final float MOVEMENT = 0.5f;
    /** Наполнение стойки на R (все двенадцать точек). */
    public static final float STANCE = 0.5f;
    /** Чакра в ладонь и оружие, в глаза. */
    public static final float HAND = 0.5f, EYES = 0.5f;

    /** Ниже этой доли телесной энергии ян в чакру не идёт (как усталость Exhaustion.TIRED): тело не доводится до обморока чакрой. */
    public static final float YANG_RESERVE = 0.15f;

    /** Доля инь при впуске чакры в технику. */
    public static float jutsu(Jutsu j) {
        return switch (j) {
            case SHADOW_CLONE -> 1f; // теневой клон: платишь инь, клону она делится на ян (здоровье) и инь (хозяин 25.12)
            default -> 0.5f;
        };
    }

    private YinYang() {}
}
