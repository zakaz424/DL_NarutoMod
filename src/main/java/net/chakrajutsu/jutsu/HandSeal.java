package net.chakrajutsu.jutsu;

import net.minecraft.network.chat.Component;

/** Двенадцать базовых ручных печатей (по знакам зодиака). Порядок = порядок в радиальном меню. */
public enum HandSeal {
    RAT, OX, TIGER, HARE, DRAGON, SNAKE, HORSE, RAM, MONKEY, BIRD, DOG, BOAR;

    private static final HandSeal[] VALUES = values();

    /** Удержание печати у новичка и у мастера, мс. */
    public static final long HOLD_NOVICE_MS = 600, HOLD_MASTER_MS = 150;
    /** Чем больше, тем медленнее рука привыкает к печати. */
    private static final double HOLD_LEARN_USES = 40.0;

    public Component displayName() {
        return Component.translatable("seal.chakrajutsu." + name().toLowerCase(java.util.Locale.ROOT));
    }

    public static HandSeal byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : null;
    }

    /** На стене, потолке и в зацепе печать складывает одна рука — во столько раз дольше. */
    public static final float ONE_HAND = 2f;

    public static long holdMs(int uses, boolean oneHand) {
        // Печать уровня Бога шиноби одной рукой складывается без замедления.
        boolean god = net.chakrajutsu.chakra.Rank.forSeal(uses) == net.chakrajutsu.chakra.Rank.GOD;
        return Math.round(holdMs(uses) * (oneHand && !god ? ONE_HAND : 1f));
    }

    /** Время удержания печати после uses успешных техник, где она встречалась. */
    public static long holdMs(int uses) {
        return HOLD_MASTER_MS + Math.round((HOLD_NOVICE_MS - HOLD_MASTER_MS) * Math.exp(-uses / HOLD_LEARN_USES));
    }
}
