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
 * активных: у главного отмеченного шанс выше вдвое, у двух других — в полтора раза (концепт, «Стартовый набор»), но без гарантии. Остальные выключены. Переиграть — только через Бога Смерти
 * или Путь Ада (В46), пока — командой оператора.
 *
 * Кеккей генкай — пока заглушка: его сильная сторона ничего не даёт, не выдаётся, штрафа к здоровью нет. «Третья стихия» (0.9.1.8, id NATURE не менялся): позволяет
 * натренировать листиком третью стихию с Санина (SecondNature); его зеркало (природная энергия) — пока заглушка.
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
        SEALS,         // 8. печати, призыв, метки, барьеры + / телесная сила −
        // Зеркала (концепт: «Все зеркальные»; хозяин 22.12): та же пара, сильная и слабая стороны наоборот. Номер = номер оригинала + 8.
        CONTROL,       // 1'. контроль + / объём чакры −
        VITALITY,      // 2'. здоровье + (заглушка) / кеккей генкай −
        SAGE,          // 3'. природная энергия + / вторая стихия − (заглушка: пара стихий)
        NINJUTSU,      // 4'. сила техник (ниндзюцу) + / оружие, свитки, чакра в оружии −
        AGILITY,       // 5'. ловкость чакры + / всё обучение −
        GENJUTSU,      // 6'. гендзюцу + / медицина −
        BROAD,         // 7'. всё остальное обучение + / запретное −
        BODY;          // 8'. телесная сила + / печати, призыв, барьеры −

        /** Зеркальный геном той же пары. */
        public Kind mirror() {
            return values()[ordinal() ^ PAIRS];
        }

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

    /** Пар геномов: оригинал и зеркало. */
    public static final int PAIRS = 8;
    public static final int ALL = (1 << Kind.values().length) - 1;
    /** Заглушки: пока не работают, поэтому не выпадают и не предлагаются (ServerConfig.genomeStubs возвращает их). Вместе с зеркалами. */
    public static final int STUBS = Kind.KEKKEI_GENKAI.bit() | Kind.VITALITY.bit() | Kind.SAGE.bit(); // «Вторая стихия» работает с 0.9.1.8 (SecondNature)

    /** Маска с зеркалами всех геномов маски. */
    public static int mirrors(int mask) {
        return (mask >>> PAIRS | mask << PAIRS) & ALL;
    }
    /** Сколько геномов можно отметить предпочтительными и во сколько раз у них выше шанс выпасть. Числа не из концепта — легко поменять. */
    public static final int PREFERRED_MAX = 3;
    /** Веса выпадения: главный отмеченный ×2, другие отмеченные ×1,5, остальные ×1 (в целых: 4, 3, 2). */
    public static final int MAIN_WEIGHT = 4, EXTRA_WEIGHT = 3, BASE_WEIGHT = 2;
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

    /** Отметки игрока: лишние сверх PREFERRED_MAX отбрасываются (младшие номера остаются), из пары — только одна сторона. */
    public static int trimPreferred(int mask) {
        int out = 0, n = 0;
        for (Kind k : Kind.values()) if ((mask & k.bit()) != 0 && (out & k.mirror().bit()) == 0 && n < PREFERRED_MAX) {
            out |= k.bit();
            n++;
        }
        return out;
    }

    /** Выпадение: count геномов без повторов, главный — первый отмеченный. rnd(bound) — случайное от 0 до bound−1. */
    public static int draw(int preferred, int count, IntUnaryOperator rnd) {
        return draw(preferred, count, 0, rnd);
    }

    /** Главный по умолчанию: первый отмеченный по порядку (-1 — нет отмеченных). */
    public static int firstMarked(int preferred) {
        return preferred == 0 ? -1 : Integer.numberOfTrailingZeros(preferred);
    }

    public static int draw(int preferred, int count, int banned, IntUnaryOperator rnd) {
        return draw(preferred, firstMarked(preferred), count, banned, rnd);
    }

    /** То же, но геномы из маски banned не выпадают (заглушки). Из пары выпадает только одна сторона, иначе они обнулятся. Не больше, чем осталось пар. */
    public static int draw(int preferred, int main, int count, int banned, IntUnaryOperator rnd) {
        int pairs = 0;
        for (int i = 0; i < PAIRS; i++) if ((banned & (1 << i)) == 0 || (banned & (1 << (i + PAIRS))) == 0) pairs++;
        count = Math.max(0, Math.min(pairs, count));
        int out = 0;
        for (int picked = 0; picked < count; picked++) {
            int closed = out | mirrors(out) | banned;
            int total = 0;
            for (Kind k : Kind.values()) if ((closed & k.bit()) == 0) total += weight(preferred, main, k);
            if (total <= 0) break;
            int roll = rnd.applyAsInt(total);
            for (Kind k : Kind.values()) {
                if ((closed & k.bit()) != 0) continue;
                roll -= weight(preferred, main, k);
                if (roll < 0) {
                    out |= k.bit();
                    break;
                }
            }
        }
        return out;
    }

    private static int weight(int preferred, int main, Kind k) {
        return (preferred & k.bit()) == 0 ? BASE_WEIGHT : k.ordinal() == main ? MAIN_WEIGHT : EXTRA_WEIGHT;
    }

    /** Отметил предпочтения — геном выпал. */
    public Genome withDraw(int preferredMask, int count, int banned, IntUnaryOperator rnd) {
        return withDraw(preferredMask, -1, count, banned, rnd);
    }

    /** main — номер главного отмеченного; не из отмеченных — главным становится первый отмеченный. */
    public Genome withDraw(int preferredMask, int main, int count, int banned, IntUnaryOperator rnd) {
        int pref = trimPreferred(preferredMask & ~banned);
        if (main < 0 || main >= Kind.values().length || (pref & (1 << main)) == 0) main = firstMarked(pref);
        return new Genome(draw(pref, main, count, banned, rnd), pref, true, kekkeiGenkai);
    }

    /** Команда оператора: включённый геном выключает своё зеркало. */
    public Genome withActive(Kind k, boolean on) {
        return new Genome(on ? active & ~k.mirror().bit() | k.bit() : active & ~k.bit(), preferred, true, kekkeiGenkai);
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
        // Зеркала: сильная и слабая стороны наоборот; «всё обучение» — обратный множитель.
        if (active(Kind.CONTROL)) r *= ch == CONTROL_CH ? STRONG : ch == VOLUME_CH ? WEAK : 1f;
        if (active(Kind.SAGE)) r *= ch == Art.SENJUTSU.ordinal() ? STRONG : 1f;
        if (active(Kind.NINJUTSU)) r *= ch == Art.NINJUTSU.ordinal() ? STRONG : ch == Art.KENJUTSU.ordinal() || ch == Art.SHURIKENJUTSU.ordinal()
                || ch == Art.BUKIJUTSU.ordinal() || ch == Art.KUGUTSU.ordinal() ? WEAK : 1f;
        if (active(Kind.AGILITY)) r *= ch == AGILITY_CH ? STRONG : 1f / INTELLECT_ALL;
        if (active(Kind.GENJUTSU)) r *= ch == Art.GENJUTSU.ordinal() ? STRONG : ch == Art.IRYO.ordinal() ? WEAK : 1f;
        if (active(Kind.BROAD)) r *= ch == Art.JUINJUTSU.ordinal() ? WEAK : 1f / FORBIDDEN_OTHERS;
        if (active(Kind.BODY)) r *= ch == STRENGTH_CH ? STRONG : ch == Art.FUINJUTSU.ordinal() || ch == Art.KUCHIYOSE.ordinal() ? WEAK : 1f;
        return r;
    }

    public float rate(Art a) {
        return rate(a.ordinal());
    }
}
