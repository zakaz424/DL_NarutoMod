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
    SANNIN(ChatFormatting.GOLD),
    /** Выше Санина: те, кто в одиночку вскрывает Санинов (рабочее название «Бог шиноби»). */
    GOD(ChatFormatting.LIGHT_PURPLE);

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

    // ---- Шкала: 0 — новичок, 1 — метка Генина, 2 — Чунина, 3 — Джонина, 4 — Санина, 5 — Бога шиноби; между метками растёт плавно.
    // Ранг — только слово у метки: сила, скорость и пределы считаются от места на шкале (along), а не от ранга.
    // Бог шиноби — сам предел умения: выше него ничего нет.

    private static final float[] JUTSU = {0.25f, 0.6f, 1f, 3f, 8f}, SEAL = {0.15f, 0.4f, 0.7f, 0.99f, 0.999f},
            CONTROL = {0.1f, 0.3f, 0.55f, 0.85f, 1f}, MEDITATION = {500f, 2000f, 6000f, 15000f, 40000f}, VOLUME = {150f, 250f, 400f, 600f, ChakraData.SPIRIT_CAP};

    private static float scale(float v, float[] marks) {
        float from = 0f;
        for (int i = 0; i < marks.length; i++) {
            if (v < marks[i]) return i + Math.max(0f, v - from) / (marks[i] - from);
            from = marks[i];
        }
        return marks.length;
    }

    private static Rank at(float v, float[] marks) {
        int i = 0;
        while (i < marks.length && v >= marks[i]) i++;
        return values()[i];
    }

    /** Значение в точке шкалы: values — сколько у новичка и на каждой метке, между ними — по прямой. */
    public static float along(float scale, float... values) {
        int i = Math.max(0, Math.min(values.length - 2, (int) scale));
        return values[i] + (values[i + 1] - values[i]) * Math.max(0f, Math.min(1f, scale - i));
    }

    /** Место на шкале владения техникой, печати концентрации и печати чакры в руке. */
    public static float jutsuScale(int count, int required) {
        return scale(count / (float) Math.max(1, required), JUTSU);
    }

    public static float meditationScale(float restored) {
        return scale(restored, MEDITATION);
    }

    /** Место на шкале контроля и ловкости. */
    public static float controlScale(float value) {
        return scale(value, CONTROL);
    }

    /** Контроль у метки ранга. */
    public static float controlMark(Rank rank) {
        return rank == ACADEMY ? 0f : CONTROL[rank.ordinal() - 1];
    }

    /** Техника: S успешных применений из N нужных. */
    public static Rank forJutsu(int count, int required) {
        return at(count / (float) Math.max(1, required), JUTSU);
    }

    /**
     * Печать: доля пути от новичка (0,6 с удержания) к мастеру (0,15 с).
     * holdMs = 150 + 450·e^(−u/40), значит доля = 1 − e^(−u/40); мастер — когда удержание почти дошло до 0,15 с.
     */
    public static Rank forSeal(int uses) {
        return at((float) (1.0 - Math.exp(-uses / 40.0)), SEAL);
    }

    /** Место печати на шкале: то же, что у forSeal, но плавно. */
    public static float sealScale(int uses) {
        return scale((float) (1.0 - Math.exp(-uses / 40.0)), SEAL);
    }

    /** Контроль чакры 0…1. */
    public static Rank forControl(float control) {
        return at(control, CONTROL);
    }

    /** Объём духовной чакры (стартовый 100). */
    /** Печать концентрации: по чакре, восстановленной под концентрацией. */
    public static Rank forMeditation(float restored) {
        return at(restored, MEDITATION);
    }

    /** Печать концентрации чакры в руке: по чакре, собранной в руке (те же пороги, что у печати концентрации). */
    public static Rank forHandFocus(float gathered) {
        return forMeditation(gathered);
    }

    /** Ловкость 0…1 (пороги как у контроля). */
    public static Rank forAgility(float agility) {
        return forControl(agility);
    }

    /** Скорость 0…1 (пороги как у контроля). */
    public static Rank forSpeed(float speed) {
        return forControl(speed);
    }

    /** Телесная сила 0…1 (пороги как у контроля). */
    public static Rank forStrength(float strength) {
        return forControl(strength);
    }

    /** Сюрикендзюцу 0…1 (пороги как у контроля). */
    public static Rank forShuriken(float shuriken) {
        return forControl(shuriken);
    }

    // ---- Обратно: сколько нужно для места на шкале 0…5 (4 — метка Санина, 5 — Бога шиноби, он же предел). Для команды уровней.

    private static float value(float scale, float start, float[] marks) {
        return along(scale, start, marks[0], marks[1], marks[2], marks[3], marks[4]);
    }

    /** Контроль, ловкость, скорость, телесная сила, сюрикендзюцу. */
    public static float controlAt(float scale) {
        return value(scale, 0f, CONTROL);
    }

    public static float volumeAt(float scale) {
        return value(scale, ChakraData.DEFAULT_MAX, volumeMarks());
    }

    /**
     * Множитель роста чакры (ServerConfig.chakraCurve) на шкале ранга (0 — новичок, 1 — Генин … 5 — Бог): ×1 у новичка, между метками —
     * геометрически, без скачков (ранги — только метки).
     */
    public static float boostAt(float scale) {
        float[] c = ServerConfig.chakraCurve();
        float s = Math.max(0f, Math.min(c.length, scale));
        int i = (int) Math.floor(s);
        if (i >= c.length) return c[c.length - 1];
        float from = i == 0 ? 1f : c[i - 1], to = c[i];
        return (float) (from * Math.pow(to / from, s - i));
    }

    /** Метки объёма с ростом: прежние (VOLUME) × множитель на этой метке. Бог шиноби — прежние 800 × 10. */
    public static float[] volumeMarks() {
        float[] c = ServerConfig.chakraCurve(), m = new float[VOLUME.length];
        for (int i = 0; i < m.length; i++) m[i] = VOLUME[i] * c[i];
        return m;
    }

    /** Во сколько раз запас (инь, а с ним ян и восстановление) больше прежнего на той же ступени: по объёму spiritMax. */
    public static float volumeBoost(float spiritMax) {
        float scale = scaleOf(spiritMax, ChakraData.DEFAULT_MAX, volumeMarks());
        return boostAt(scale);
    }

    /** Обратное к value: на какой ступени шкалы стоит v (0 … 5). */
    private static float scaleOf(float v, float zero, float[] marks) {
        if (v <= zero) return 0f;
        float lo = zero;
        for (int i = 0; i < marks.length; i++) {
            if (v <= marks[i]) return i + (v - lo) / Math.max(1e-6f, marks[i] - lo);
            lo = marks[i];
        }
        return marks.length;
    }

    public static float meditationAt(float scale) {
        return value(scale, 0f, MEDITATION);
    }

    public static int jutsuAt(float scale, int required) {
        return (int) Math.ceil(value(scale, 0f, JUTSU) * required - 1.0E-3f);
    }

    /** Столько раз сложенная печать уже точно у предела скорости. */
    private static final int SEAL_MOST = 400;

    public static int sealAt(float scale) {
        int uses = 0;
        while (uses < SEAL_MOST && sealScale(uses) < scale - 1.0E-5f) uses++;
        return uses;
    }

    /**
     * Точно (double), для мелких шагов роста: место на шкале (0 … 5) по меткам marks от start и обратно. Объём — по нынешним меткам
     * (volumeMarks, с ростом chakraCurve), контроль — по CONTROL. Нужны practiceVolume / growBodyMax (0.9.1.8).
     */
    public static double placeOf(double v, double start, float[] marks) {
        if (v <= start) return 0.0;
        double lo = start;
        for (int i = 0; i < marks.length; i++) {
            if (v <= marks[i]) return i + (v - lo) / Math.max(1e-9, marks[i] - lo);
            lo = marks[i];
        }
        return marks.length;
    }

    public static double atPlace(double s, double start, float[] marks) {
        if (s <= 0.0) return start;
        int i = (int) Math.min(marks.length - 1, Math.floor(s));
        double lo = i == 0 ? start : marks[i - 1];
        return lo + (marks[i] - lo) * Math.min(1.0, s - i);
    }

    public static double controlPlace(double c) { return placeOf(c, 0.0, CONTROL); }
    public static double controlAtPlace(double s) { return atPlace(s, 0.0, CONTROL); }

    public static float volumeScale(float spiritMax) {
        return scale(spiritMax, VOLUME);
    }

    /** Ян: те же метки, что у инь, в масштабе 100 к 800. */
    public static Rank forYang(float bodyMax) {
        return forVolume(bodyMax * ChakraData.SPIRIT_CAP / ChakraData.DEFAULT_MAX);
    }

    public static float yangAt(float scale) {
        return volumeAt(scale) * ChakraData.DEFAULT_MAX / ChakraData.SPIRIT_CAP;
    }

    public static Rank forVolume(float spiritMax) {
        return at(spiritMax, volumeMarks());
    }
}
