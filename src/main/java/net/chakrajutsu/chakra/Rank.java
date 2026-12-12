package net.chakrajutsu.chakra;

import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Ранг умения словом: у каждой способности (каждой печати, каждой техники, контроля, объёма) — свой.
 * Игроку показываются только слова, числа остаются скрытыми.
 */
public enum Rank {
    ACADEMY(ChatFormatting.GRAY),
    GENIN(ChatFormatting.GREEN),
    CHUNIN(ChatFormatting.AQUA),
    JONIN(ChatFormatting.BLUE),
    SANNIN(ChatFormatting.GOLD);

    public final ChatFormatting color;

    Rank(ChatFormatting color) {
        this.color = color;
    }

    public String key() {
        return "rank.chakrajutsu." + name().toLowerCase(Locale.ROOT);
    }

    public MutableComponent text() {
        return Component.translatable(key());
    }

    /** Техника: S успешных применений из N нужных. */
    public static Rank forJutsu(int count, int required) {
        float n = Math.max(1, required);
        if (count < 0.25f * n) return ACADEMY;
        if (count < 0.6f * n) return GENIN;
        if (count < n) return CHUNIN;
        if (count < 3f * n) return JONIN;
        return SANNIN;
    }

    /**
     * Печать: доля пути от новичка (0,6 с удержания) к мастеру (0,15 с).
     * holdMs = 150 + 450·e^(−u/40), значит доля = 1 − e^(−u/40); мастер — когда удержание почти дошло до 0,15 с.
     */
    public static Rank forSeal(int uses) {
        double p = 1.0 - Math.exp(-uses / 40.0);
        if (p < 0.15) return ACADEMY;
        if (p < 0.4) return GENIN;
        if (p < 0.7) return CHUNIN;
        if (p < 0.99) return JONIN;
        return SANNIN;
    }

    /** Контроль чакры 0…1. */
    public static Rank forControl(float control) {
        if (control < 0.1f) return ACADEMY;
        if (control < 0.3f) return GENIN;
        if (control < 0.55f) return CHUNIN;
        if (control < 0.85f) return JONIN;
        return SANNIN;
    }

    /** Объём духовной чакры (стартовый 100). */
    /** Печать концентрации: по чакре, восстановленной под концентрацией. */
    public static Rank forMeditation(float restored) {
        if (restored < 500f) return ACADEMY;
        if (restored < 2000f) return GENIN;
        if (restored < 6000f) return CHUNIN;
        if (restored < 15000f) return JONIN;
        return SANNIN;
    }

    /** Печать концентрации чакры в руке: по чакре, собранной в руке (те же пороги, что у печати концентрации). */
    public static Rank forHandFocus(float gathered) {
        return forMeditation(gathered);
    }

    /** Ловкость 0…1 (пороги как у контроля). */
    public static Rank forAgility(float agility) {
        return forControl(agility);
    }

    public static Rank forVolume(float spiritMax) {
        if (spiritMax < 150f) return ACADEMY;
        if (spiritMax < 250f) return GENIN;
        if (spiritMax < 400f) return CHUNIN;
        if (spiritMax < 600f) return JONIN;
        return SANNIN;
    }
}
