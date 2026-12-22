package net.chakrajutsu.chakra;

import java.util.Locale;
import java.util.function.IntUnaryOperator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;

/**
 * Геном — врождённые склонности персонажа («Концепт Декларации», раздел «Геном»; «Решения по 100 вопросам», В45–В54; ответы хозяина 22.12).
 * Восемь геномов, у каждого сильная и слабая сторона. Геном меняет только скорость роста навыков, старт и предел у всех одинаковые (В50, «Пределы»):
 * сильная сторона растёт вдвое быстрее, слабая — вдвое медленнее.
 *
 * При первом входе игрок отмечает несколько предпочтительных геномов (не больше PREFERRED_MAX). Потом из восьми выпадает ServerConfig.genomeCount
 * активных: у отмеченных шанс выше в PREFERRED_WEIGHT раз, но без гарантии. Остальные выключены. Переиграть — только через Бога Смерти
 * или Путь Ада (В46), пока — командой оператора.
 *
 * Кеккей генкай и вторая стихия — пока заглушки: их сильная сторона ничего не даёт, кеккей генкай не выдаётся, штрафа к здоровью нет.
 */
public record Genome(int active, int preferred, boolean drawn, String kekkeiGenkai) {
    /** Восемь геномов из концепта, по порядку списка. */
    public enum Kind {
        VOLUME,        // 1. объём чакры + / контроль −
        KEKKEI_GENKAI, // 2. кеккей генкай + (заглушка) / здоровье − (пока выключено)
        NATURE,        // 3. вторая стихия + (заглушка) / природная энергия −
        ARMS,          // 4. оружие, свитки, предметы, чакра в оружии + / сила техник (ниндзюцу) −
        INTELLECT,     // 5. всё обучение + / ловкость чакры −
        MEDICINE,      // 6. медицина + / гендзюцу −
        FORBIDDEN,     // 7. запретное (дзюиндзюцу) + / всё остальное обучение −
        SEALS;         // 8. печати, призыв, метки, барьеры + / телесная сила −

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public Component displayName() {
            return Component.translatable("genome.chakrajutsu." + id());
        }

        public int bit() {
            return 1 << ordinal();
        }

        public static Kind byId(String id) {
            for (Kind k : values()) if (k.id().equals(id)) return k;
            return null;
        }
    }

    public static final int ALL = (1 << Kind.values().length) - 1;
    /** Заглушки: пока не работают, поэтому не выпадают и не предлагаются (ServerConfig.genomeStubs возвращает их). */
    public static final int STUBS = Kind.KEKKEI_GENKAI.bit() | Kind.NATURE.bit();
    /** Сколько геномов можно отметить предпочтительными и во сколько раз у них выше шанс выпасть. Числа не из концепта — легко поменять. */
    public static final int PREFERRED_MAX = 3, PREFERRED_WEIGHT = 3;
    /** Сильная сторона растёт вдвое быстрее, слабая — вдвое медленнее (В47, ответ хозяина 1). */
    public static final float STRONG = 2f, WEAK = 0.5f;
    /** «Интеллект» ускоряет всё обучение, «Запретные» замедляют всё, кроме запретного. Насколько — в концепте нет; легко поменять. */
    public static final float INTELLECT_ALL = 1.5f, FORBIDDEN_OTHERS = 0.75f;
    public static final String NO_KEKKEI = "";

    /** Каналы роста, кроме искусств (у искусств канал — номер Art). */
    public static final int VOLUME_CH = -1, CONTROL_CH = -2, STRENGTH_CH = -3, SPEED_CH = -4, AGILITY_CH = -5;

    public static final Genome EMPTY = new Genome(0, 0, false, NO_KEKKEI);

    public static final Codec<Genome> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("active", 0).forGetter(Genome::active),
            Codec.INT.optionalFieldOf("preferred", 0).forGetter(Genome::preferred),
            Codec.BOOL.optionalFieldOf("drawn", false).forGetter(Genome::drawn),
            Codec.STRING.optionalFieldOf("kekkei_genkai", NO_KEKKEI).forGetter(Genome::kekkeiGenkai)
    ).apply(i, Genome::new));

    public boolean active(Kind k) {
        return (active & k.bit()) != 0;
    }

    public boolean preferred(Kind k) {
        return (preferred & k.bit()) != 0;
    }

    /** Отметки игрока: лишние сверх PREFERRED_MAX отбрасываются (младшие номера остаются). */
    public static int trimPreferred(int mask) {
        int out = 0, n = 0;
        for (Kind k : Kind.values()) if ((mask & k.bit()) != 0 && n < PREFERRED_MAX) {
            out |= k.bit();
            n++;
        }
        return out;
    }

    /** Выпадение: count геномов из восьми без повторов, у отмеченных вес PREFERRED_WEIGHT, у прочих 1. rnd(bound) — случайное от 0 до bound−1. */
    public static int draw(int preferred, int count, IntUnaryOperator rnd) {
        return draw(preferred, count, 0, rnd);
    }

    /** То же, но геномы из маски banned не выпадают (заглушки). Выпадает не больше, чем осталось. */
    public static int draw(int preferred, int count, int banned, IntUnaryOperator rnd) {
        count = Math.max(0, Math.min(Kind.values().length - Integer.bitCount(banned & ALL), count));
        int out = 0;
        for (int picked = 0; picked < count; picked++) {
            int total = 0;
            for (Kind k : Kind.values()) if (((out | banned) & k.bit()) == 0) total += weight(preferred, k);
            int roll = rnd.applyAsInt(total);
            for (Kind k : Kind.values()) {
                if (((out | banned) & k.bit()) != 0) continue;
                roll -= weight(preferred, k);
                if (roll < 0) {
                    out |= k.bit();
                    break;
                }
            }
        }
        return out;
    }

    private static int weight(int preferred, Kind k) {
        return (preferred & k.bit()) != 0 ? PREFERRED_WEIGHT : 1;
    }

    /** Отметил предпочтения — геном выпал. */
    public Genome withDraw(int preferredMask, int count, int banned, IntUnaryOperator rnd) {
        int pref = trimPreferred(preferredMask & ~banned);
        return new Genome(draw(pref, count, banned, rnd), pref, true, kekkeiGenkai);
    }

    public Genome withActive(Kind k, boolean on) {
        return new Genome(on ? active | k.bit() : active & ~k.bit(), preferred, true, kekkeiGenkai);
    }

    public Genome withKekkeiGenkai(String id) {
        return new Genome(active, preferred, drawn, id == null ? NO_KEKKEI : id);
    }

    /** Заново: снова экран выбора при входе. */
    public Genome reset() {
        return new Genome(0, 0, false, kekkeiGenkai);
    }

    public boolean isEmpty() {
        return equals(EMPTY);
    }

    /** Во сколько раз быстрее растёт навык канала ch (1 — как без генома). Произведение множителей всех активных геномов. */
    public float rate(int ch) {
        float r = 1f;
        if (active(Kind.VOLUME)) r *= ch == VOLUME_CH ? STRONG : ch == CONTROL_CH ? WEAK : 1f;
        if (active(Kind.NATURE)) r *= ch == Art.SENJUTSU.ordinal() ? WEAK : 1f;
        if (active(Kind.ARMS)) r *= ch == Art.KENJUTSU.ordinal() || ch == Art.SHURIKENJUTSU.ordinal() || ch == Art.BUKIJUTSU.ordinal()
                || ch == Art.KUGUTSU.ordinal() ? STRONG : ch == Art.NINJUTSU.ordinal() ? WEAK : 1f;
        if (active(Kind.INTELLECT)) r *= ch == AGILITY_CH ? WEAK : INTELLECT_ALL;
        if (active(Kind.MEDICINE)) r *= ch == Art.IRYO.ordinal() ? STRONG : ch == Art.GENJUTSU.ordinal() ? WEAK : 1f;
        if (active(Kind.FORBIDDEN)) r *= ch == Art.JUINJUTSU.ordinal() ? STRONG : FORBIDDEN_OTHERS;
        if (active(Kind.SEALS)) r *= ch == Art.FUINJUTSU.ordinal() || ch == Art.KUCHIYOSE.ordinal() ? STRONG : ch == STRENGTH_CH ? WEAK : 1f;
        return r;
    }

    public float rate(Art a) {
        return rate(a.ordinal());
    }
}
