package net.chakrajutsu.chakra;

import java.util.Locale;

import net.minecraft.network.chat.Component;

/**
 * Природа чакры, которую игрок выбирает в колесе стихий (левый Alt) до того, как вливать чакру. NONE — обычная чакра, в центре колеса.
 * Порядок по кругу колеса — тот же круг, где каждая сильнее следующей: огонь, ветер, молния, земля, вода (План 0.9.0, этап 7).
 * Сильная стихия атаки пробивает часть защиты слабой (jutsu.ElementPierce, 0.9.0.17). Реакции jutsu.Elements стихия игрока не трогает.
 *
 * Хранится одним числом (ModAttachments.NATURE): выбранная в младших четырёх битах, открытые — по биту на стихию начиная с OPEN_SHIFT,
 * и метка GIVEN — первая стихия уже выдана. С 0.9.1.7 ещё стихия персонажа (AFF_SHIFT, три бита, 0 — не выпала): она выпадает при первом входе
 * и хранится скрыто, пока её не покажет листик чакры (item.ChakraPaperItem) или не откроет команда. Клиенту она уходит только открытой (forClient).
 */
public enum Nature {
    NONE, FIRE, WIND, LIGHTNING, EARTH, WATER;

    private static final Nature[] VALUES = values();
    private static final int OPEN_SHIFT = 4, GIVEN = 1 << 12, AFF_SHIFT = 13, AFF_MASK = 7 << AFF_SHIFT;

    /** Круг (0.9.0.17): огонь > ветер > молния > земля > вода > огонь. Обычная чакра вне круга. */
    public boolean beats(Nature other) {
        if (this == NONE || other == NONE) return false;
        return other == (this == WATER ? FIRE : VALUES[ordinal() + 1]);
    }

    public static Nature byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : NONE;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Русские имена для команды (/chakrajutsu element ... огонь on): буквы Brigadier разбирает как отдельные слова-литералы. */
    private static final String[] RU = {"", "огонь", "ветер", "молния", "земля", "вода"};

    /** Слово команды: id (fire), русское имя (огонь) или all — все пять. Пустой список — не узнал. */
    public static java.util.List<Nature> parse(String word) {
        String w = word.toLowerCase(Locale.ROOT);
        if (w.equals("all") || w.equals("все")) return java.util.List.of(FIRE, WIND, LIGHTNING, EARTH, WATER);
        for (Nature n : VALUES) if (n != NONE && (n.id().equals(w) || RU[n.ordinal()].equals(w))) return java.util.List.of(n);
        return java.util.List.of();
    }

    /** Все слова, которые понимает команда. */
    public static java.util.List<String> words() {
        java.util.List<String> out = new java.util.ArrayList<>(java.util.List.of("all", "все"));
        for (Nature n : VALUES) if (n != NONE) {
            out.add(n.id());
            out.add(RU[n.ordinal()]);
        }
        return out;
    }

    public Component displayName() {
        return Component.translatable("nature.chakrajutsu." + id());
    }

    // ---- упаковка

    public static Nature selected(int packed) {
        return byId(packed & 15);
    }

    /** Маска открытых: бит n — стихия с номером n. Обычная чакра открыта всегда. */
    public static int open(int packed) {
        return (packed >> OPEN_SHIFT & 0xFF) | 1;
    }

    public static boolean given(int packed) {
        return (packed & GIVEN) != 0;
    }

    public static int pack(Nature selected, int open, boolean given) {
        return selected.ordinal() | (open & 0xFF) << OPEN_SHIFT | (given ? GIVEN : 0);
    }

    public static boolean isOpen(int open, Nature n) {
        return n == NONE || (open & 1 << n.ordinal()) != 0;
    }

    /** Стихия персонажа (0.9.1.7); NONE — ещё не выпала (персонажи до 0.9.1.7 или ещё не входил). */
    public static Nature affinity(int packed) {
        return byId(packed >> AFF_SHIFT & 7);
    }

    public static int withAffinity(int packed, Nature n) {
        return packed & ~AFF_MASK | (n.ordinal() & 7) << AFF_SHIFT;
    }

    /** Что можно знать клиенту: скрытая стихия персонажа не уходит, пока закрыта. */
    public static int forClient(int packed) {
        return isOpen(open(packed), affinity(packed)) ? packed : packed & ~AFF_MASK;
    }

    /** Выбрать можно только открытую. */
    public static int choose(int packed, Nature n) {
        return isOpen(open(packed), n) ? pack(n, open(packed), given(packed)) | packed & AFF_MASK : packed;
    }

    /** Открыть или закрыть стихию; закрытая выбранная сменяется обычной чакрой. */
    public static int setOpen(int packed, Nature n, boolean on) {
        if (n == NONE) return packed;
        int open = on ? open(packed) | 1 << n.ordinal() : open(packed) & ~(1 << n.ordinal());
        Nature sel = selected(packed);
        return pack(isOpen(open, sel) ? sel : NONE, open, given(packed)) | packed & AFF_MASK;
    }

    /** Случайная стихия из пяти. */
    public static Nature roll(int roll) {
        return VALUES[1 + Math.floorMod(roll, VALUES.length - 1)];
    }

    /**
     * Первая стихия (0.9.1.7, автор 26.12): выпадает случайно и только запоминается — открывает её листик чакры с контролем Чунина или команда.
     * Уже выдана — без изменений (у персонажей до 0.9.1.7 она так и остаётся открытой).
     */
    public static int giveFirst(int packed, int roll) {
        if (given(packed)) return packed;
        return withAffinity(pack(selected(packed), open(packed), true), roll(roll));
    }

    /** Стихия, которую покажет листик: своя; у старых персонажей без неё — первая открытая, а нет открытых — случайная. Возвращает новое число. */
    public static int ensureAffinity(int packed, int roll) {
        if (affinity(packed) != NONE) return packed;
        for (Nature n : VALUES) if (n != NONE && isOpen(open(packed), n)) return withAffinity(packed, n);
        return withAffinity(packed, roll(roll));
    }
}
