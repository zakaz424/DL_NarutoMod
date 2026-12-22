package net.chakrajutsu.chakra;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;

/**
 * Геном — врождённые склонности персонажа («Концепт Декларации», раздел «Геном»; «Решения по 100 вопросам», В45–В54).
 * Восемь геномов, все «зеркальные»: у каждого своя сильная и слабая сторона. Все, кроме кеккей генкая и стихии, — про скорость
 * обучения (В50); предел у всех одинаковый, разная только скорость. Приоритет генома — множитель скорости роста (В47: ×2 и ×0,5).
 *
 * Пока это только данные и команда для проверки: приоритеты ничего не ускоряют и не замедляют, экрана выбора при первом входе нет,
 * а кеккей генкай — поле-заглушка без способностей. Как именно раздаются приоритеты и к каким навыкам они применяются — вопросы к хозяину.
 */
public record Genome(List<Integer> priority, String kekkeiGenkai) {
    /** Восемь геномов из концепта, по порядку списка: сильная сторона, слабая сторона. */
    public enum Kind {
        VOLUME,        // 1. объём чакры + / контроль −
        KEKKEI_GENKAI, // 2. кеккей генкай (секретная техника) + / половина здоровья −
        NATURE,        // 3. дополнительная стихия (+ стихия кеккей генкая) + / владение природной энергией −
        ARMS,          // 4. оружие, свитки, предметы, чакра в оружии + / сила техник −
        INTELLECT,     // 5. интеллект (+ ко всему обучению) + / ловкость чакры −
        MEDICINE,      // 6. медицина + / гендзюцу −
        FORBIDDEN,     // 7. запретные техники + / минус к обучению всему остальному
        SEALS;         // 8. печати, призыв, метки, барьеры + / телесная сила −

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public Component displayName() {
            return Component.translatable("genome.chakrajutsu." + id());
        }

        public static Kind byId(String id) {
            for (Kind k : values()) if (k.id().equals(id)) return k;
            return null;
        }
    }

    /** Приоритет в процентах скорости роста: обычный, двойной, половинный (В47). Других пока нет. */
    public static final int NORMAL = 100, DOUBLE = 200, HALF = 50;
    public static final String NO_KEKKEI = "";

    public static final Genome EMPTY = new Genome(fresh(), NO_KEKKEI);

    public static final Codec<Genome> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.listOf().fieldOf("priority").forGetter(Genome::priority),
            Codec.STRING.optionalFieldOf("kekkei_genkai", NO_KEKKEI).forGetter(Genome::kekkeiGenkai)
    ).apply(i, Genome::new));

    private static List<Integer> fresh() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < Kind.values().length; i++) out.add(NORMAL);
        return List.copyOf(out);
    }

    /** Множитель скорости роста генома kind (1 — обычный). Пока его никто не спрашивает. */
    public float growth(Kind kind) {
        int i = kind.ordinal();
        return (i < priority.size() ? priority.get(i) : NORMAL) / 100f;
    }

    public Genome withPriority(Kind kind, int percent) {
        List<Integer> p = new ArrayList<>(priority);
        while (p.size() < Kind.values().length) p.add(NORMAL);
        p.set(kind.ordinal(), percent);
        return new Genome(List.copyOf(p), kekkeiGenkai);
    }

    public Genome withKekkeiGenkai(String id) {
        return new Genome(priority, id == null ? NO_KEKKEI : id);
    }

    public boolean isEmpty() {
        return equals(EMPTY);
    }
}
