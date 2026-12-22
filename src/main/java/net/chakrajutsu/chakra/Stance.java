package net.chakrajutsu.chakra;

import java.util.ArrayList;
import java.util.List;

import net.chakrajutsu.jutsu.HandSeal;

/**
 * Боевая стойка («Печати - черновик системы», раздел «Боевая стойка»; План 0.9.0, этап 1). Собирается в колесе печатей: ЛКМ — печать
 * Конфронтации, колесо переходит в режим стойки, дальше печати стойки, отпустил клавишу колеса — стойка собрана.
 *
 * Места даёт контроль (places), повтор печати занимает ещё место и заряжает её точку сильнее (weight), а сколько чакры зальётся —
 * решает запас (ответы хозяина 2а и 3а). Пока это данные: список печатей (ModAttachments.STANCE, переживает смерть и выход) и заряды
 * двенадцати точек тела (CastState.points, номер точки = номер печати). Наполнение и что даёт каждая печать будут потом.
 */
public final class Stance {
    /** Больше двенадцати мест не бывает: у Бога шиноби заряжены все двенадцать точек. */
    public static final int MAX = 12;
    /** Стойка по умолчанию — один Тигр: новый игрок и старые привычки работают как раньше. */
    public static final List<HandSeal> DEFAULT = List.of(HandSeal.TIGER);

    /** Часть тела, в которой лежит точка печати. */
    public enum Zone { HEAD, TORSO, ARMS, LEGS }

    /**
     * Точка каждой печати по порядку HandSeal: Крыса — лоб, Бык — позвоночник (открыт только со спины), Тигр — бёдра, Заяц — уши,
     * Дракон — горло, Змея — стопы, Лошадь — сердце и лёгкие, Баран — солнечное сплетение, Обезьяна — ладони, Птица — глаза,
     * Собака — живот, Кабан — плечи.
     */
    public static final Zone[] ZONE = {Zone.HEAD, Zone.TORSO, Zone.LEGS, Zone.HEAD, Zone.HEAD, Zone.LEGS, Zone.TORSO, Zone.TORSO,
            Zone.ARMS, Zone.HEAD, Zone.TORSO, Zone.ARMS};

    public static Zone zone(HandSeal seal) {
        return ZONE[seal.ordinal()];
    }

    /** Мест в стойке по рангу контроля (решено): Академия 2, Генин 3, Чунин 4, Джонин 6, Санин 8, Бог шиноби 12. */
    private static final int[] PLACES = {2, 3, 4, 6, 8, 12};

    /** Сколько мест даёт контроль. Повтор печати занимает ещё одно место, и её точка заряжается сильнее (решено, ответ 2а). */
    public static int places(float control) {
        return PLACES[Rank.forControl(control).ordinal()];
    }

    /** Что прислал клиент: печати по номерам. Пустая сборка или неверный номер — null (старая стойка остаётся). Лишнее сверх мест — отбрасывается. */
    public static List<HandSeal> accept(List<Integer> ids, int places) {
        if (ids == null || ids.isEmpty()) return null;
        List<HandSeal> out = new ArrayList<>();
        for (int id : ids) {
            HandSeal s = HandSeal.byId(id);
            if (s == null) return null;
            if (out.size() < Math.min(places, MAX)) out.add(s);
        }
        return List.copyOf(out);
    }

    /** Во сколько раз сильнее заряжается точка печати: по разу за каждое её место в стойке (Собака + Собака — вдвое). */
    public static int weight(List<HandSeal> stance, HandSeal seal) {
        int n = 0;
        for (HandSeal s : stance) if (s == seal) n++;
        return n;
    }

    /** Доля чакры, что идёт в печать: повтор даёт большую долю (Тигр, Тигр, Собака — две трети в Тигра). */
    public static float share(List<HandSeal> stance, HandSeal seal) {
        if (stance.isEmpty()) return 0f;
        int n = 0;
        for (HandSeal s : stance) if (s == seal) n++;
        return n / (float) stance.size();
    }

    public static List<Integer> ids(List<HandSeal> stance) {
        List<Integer> out = new ArrayList<>(stance.size());
        for (HandSeal s : stance) out.add(s.ordinal());
        return out;
    }

    public static List<HandSeal> seals(List<Integer> ids) {
        List<HandSeal> out = new ArrayList<>(ids.size());
        for (int id : ids) {
            HandSeal s = HandSeal.byId(id);
            if (s != null) out.add(s);
        }
        return out;
    }

    // ---- Заряд точек (План 0.9.0, этап 1). Четыре печати хранят чакру в старых запасах, остальные восемь — в CastState.points.

    /** Повтор печати добавляет её новой точке +50% вместимости за каждый (у четырёх старых вместимость прежняя). */
    public static final float REPEAT_CAP = 0.5f;
    /** Пружина: пока вливаешь чакру в технику, стойка действует на 40%. */
    public static final float SPRING = 0.4f;
    /** В воздухе наполняются только эти: так темп не страдает. */
    public static boolean air(HandSeal s) {
        return s == HandSeal.TIGER || s == HandSeal.HORSE || s == HandSeal.SNAKE;
    }

    /** Ноги, Лошадь и Змея стоят дешевле — как ноги сейчас. */
    public static float cost(HandSeal s) {
        return air(s) ? Limbs.LEG_COST : 1f;
    }

    /** Старая ли это точка (её чакра лежит в legs, torso, hand или eyes, и всё прежнее работает от неё). */
    public static boolean legacy(HandSeal s) {
        return s == HandSeal.TIGER || s == HandSeal.DOG || s == HandSeal.MONKEY || s == HandSeal.BIRD;
    }

    public static float charge(CastState st, HandSeal s) {
        return switch (s) {
            case TIGER -> st.legs;
            case DOG -> st.torso;
            case MONKEY -> st.hand;
            case BIRD -> st.eyes;
            default -> st.points[s.ordinal()];
        };
    }

    public static void add(CastState st, HandSeal s, float v) {
        switch (s) {
            case TIGER -> st.legs += v;
            case DOG -> st.torso += v;
            case MONKEY -> st.hand += v;
            case BIRD -> st.eyes += v;
            default -> st.points[s.ordinal()] = Math.max(0f, st.points[s.ordinal()] + v);
        }
    }

    public static float capacity(ChakraData c, List<HandSeal> stance, HandSeal s) {
        float base = switch (s) {
            case BIRD -> Limbs.eyeCapacity(c.control(), c.art(Art.SENSING));
            case TIGER -> Limbs.legCapacity(c.control());
            case HORSE, SNAKE -> Limbs.legCapacity(c.control()) / 2f;
            default -> Limbs.capacity(c.control());
        };
        return legacy(s) ? base : base * (1f + REPEAT_CAP * Math.max(0, weight(stance, s) - 1));
    }

    /** Рана зоны точки: 0 — цела, 1 — выключена. Пока по ранам шести зон тела (раны 12 точек — этап 5). */
    public static float wound(CastState st, HandSeal s) {
        int[] i = switch (zone(s)) {
            case HEAD -> new int[]{net.chakrajutsu.jutsu.Taijutsu.HEAD};
            case TORSO -> new int[]{net.chakrajutsu.jutsu.Taijutsu.TORSO};
            case ARMS -> new int[]{net.chakrajutsu.jutsu.Taijutsu.LEFT_ARM, net.chakrajutsu.jutsu.Taijutsu.RIGHT_ARM};
            case LEGS -> new int[]{net.chakrajutsu.jutsu.Taijutsu.LEFT_LEG, net.chakrajutsu.jutsu.Taijutsu.RIGHT_LEG};
        };
        float w = 0f;
        for (int k : i) w = Math.max(w, st.wounds[k]);
        return Math.max(0f, Math.min(1f, w));
    }

    /** Сила печати от 0 до 1: заряд / вместимость × (1 − рана) × пружина. Всё, что даёт точка, умножается на неё. */
    public static float power(CastState st, ChakraData c, List<HandSeal> stance, HandSeal s) {
        float cap = capacity(c, stance, s);
        if (cap <= 0f) return 0f;
        float p = Math.min(1f, charge(st, s) / cap) * (1f - wound(st, s));
        return Math.max(0f, p * (st.infusing ? SPRING : 1f));
    }

    private Stance() {}
}
