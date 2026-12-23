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

    /**
     * Места делятся между печатями без остатка, по весу (хозяин 23.12): один Тигр при трёх местах занимает все три, Тигр и Лошадь — по
     * полтора, Тигр, Тигр, Лошадь — два и одно. Каждое место сверх первого даёт точке +SLOT_CAP вместимости и +SLOT_POWER силы.
     */
    public static final float SLOT_CAP = 0.25f, SLOT_POWER = 0.1f;
    /**
     * Порция (R + колесо мыши, хозяин 23.12) — какую долю того, что сейчас лежит в точках стойки, влить прямо сейчас. Обычная — POUR_NORMAL;
     * самая малая — POUR_LEAST (очень экономно и слабо); самая большая — до POUR_MOST: у новичка меньше, к Санину по контролю и телесной
     * энергии — всё разом (была половина в точке — ушла половина, дальше снова наполнять на R). Сила — от влитого: обычная порция полной
     * точки даёт силу 1, больше — сильнее, до POUR_POWER_MOST.
     */
    public static final float POUR_NORMAL = 0.25f, POUR_LEAST = 0.05f, POUR_NOVICE = 0.4f, POUR_POWER_MOST = 2.5f;
    /** Постоянные печати (Крыса, Заяц, Баран, Дракон, Бык, Лошадь, Собака, Птица…) вливают выбранную долю заряда за столько тиков. */
    public static final float POUR_TICKS = 100f;
    /** Пружина: пока вливаешь чакру в технику, стойка действует на 40%. */
    public static final float SPRING = 0.4f;
    /** За столько тиков пружина после техники возвращается к полной силе (1 секунда). */
    public static final int SPRING_BACK = 20;

    /** Сколько мест стойки приходится на печать: все места делятся между её печатями по весу (дробно). */
    public static float slots(List<HandSeal> stance, HandSeal s, float control) {
        if (stance.isEmpty()) return 0f;
        return places(control) * weight(stance, s) / (float) stance.size();
    }

    /** Во сколько раз больше вместимость и сила от доли мест (одно место — ×1). */
    public static float slotCap(List<HandSeal> stance, HandSeal s, float control) {
        return 1f + SLOT_CAP * Math.max(0f, slots(stance, s, control) - 1f);
    }

    public static float slotPower(List<HandSeal> stance, HandSeal s, float control) {
        return 1f + SLOT_POWER * Math.max(0f, slots(stance, s, control) - 1f);
    }

    /** Какая доля заряда точек вливается сейчас: от ползунка (CastState.portion, −1 … 1), предел — от контроля и телесной энергии. */
    public static float pour(CastState st, ChakraData c) {
        float along = st.portion;
        if (along <= 0f) return POUR_NORMAL * (float) Math.pow(POUR_LEAST / POUR_NORMAL, -along);
        return POUR_NORMAL + (pourMost(c) - POUR_NORMAL) * Math.min(1f, along);
    }

    /** Самая большая порция: новичок — POUR_NOVICE, у Санина с полной телесной энергией — всё разом. */
    public static float pourMost(ChakraData c) {
        // Контроль задаёт размах, телесная энергия (ян, красная) — сколько тело выдержит сейчас: уставший вливает меньше.
        float fit = Math.max(0f, Math.min(1f, Rank.controlScale(c.control()) / Rank.SANNIN.ordinal())) * (0.5f + 0.5f * c.bodyShare());
        return POUR_NOVICE + (1f - POUR_NOVICE) * fit;
    }

    /** Во сколько раз сильнее действует печать от порции (обычная — ×1). */
    public static float pourPower(CastState st, ChakraData c) {
        return Math.min(POUR_POWER_MOST, pour(st, c) / POUR_NORMAL);
    }

    /** Утечка точки в покое за тик: слабая, падает с контролем, у Бога шиноби (контроль 1) — нет (хозяин 23.12). */
    public static float idleLeak(float cap, float control) {
        return cap * ServerConfig.idleLeak() / 20f * Math.max(0f, 1f - Math.min(1f, control));
    }

    /** Разовое действие печати (удар Кабана, шипы Собаки, бросок с Обезьяной): уходит доля заряда по порции. */
    public static void spend(CastState st, ChakraData c, HandSeal s) {
        add(st, s, -charge(st, s) * pour(st, c));
    }

    /** Пружина за тик (StanceEffects.tick): во время вливания — SPRING, потом плавно к 1 за SPRING_BACK тиков. */
    public static void springTick(CastState st) {
        st.spring = st.infusing ? SPRING : Math.min(1f, st.spring + (1f - SPRING) / SPRING_BACK);
    }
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
        // Лошадь, как и Тигр, льёт в ноги: на этой чакре держится всё движение (хозяин 22.12: Тигр и Лошадь оба дают прыжки на чакре).
        // Лошадь с 0.9.0 — своя точка (у сердца): рывки тратят только Тигра, разгон — только Лошадь (хозяин 23.12).
        return s == HandSeal.TIGER || s == HandSeal.DOG || s == HandSeal.MONKEY || s == HandSeal.BIRD;
    }

    /** Движение от стойки (хозяин 22.12). Темп (разгон, окна отскока, инерция) — Лошадь. */
    public static boolean tempo(List<HandSeal> stance) {
        return stance.contains(HandSeal.HORSE);
    }

    /** Рывки к врагу, за спину, на блок, к кунаю и рывки R в воздухе — Тигр. */
    public static boolean dashes(List<HandSeal> stance) {
        return stance.contains(HandSeal.TIGER);
    }

    /** Прыжки на чакре — Тигр или Лошадь (без них ногам чакры не налить). */
    public static boolean chakraJumps(List<HandSeal> stance) {
        return stance.contains(HandSeal.TIGER) || stance.contains(HandSeal.HORSE);
    }

    /** Тигр без Лошади: сразу наибольшая скорость, дороже. */
    public static boolean tigerAlone(List<HandSeal> stance) {
        return stance.contains(HandSeal.TIGER) && !stance.contains(HandSeal.HORSE);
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
            case TIGER, HORSE -> Limbs.legCapacity(c.control());
            case SNAKE -> Limbs.legCapacity(c.control()) / 2f;
            default -> Limbs.hold(c.control());
        };
        return stance.contains(s) ? base * slotCap(stance, s, c.control()) : base;
    }

    /** Рана точки печати: 0 — цела, 1 — печать выключена, пока не заживёт (раны 12 точек, StancePoints). */
    public static float wound(CastState st, HandSeal s) {
        return StancePoints.of(st, s);
    }

    /** Сила печати от 0 до 1: заряд / вместимость × (1 − рана) × пружина. Всё, что даёт точка, умножается на неё. */
    public static float power(CastState st, ChakraData c, List<HandSeal> stance, HandSeal s) {
        float cap = capacity(c, stance, s);
        if (cap <= 0f) return 0f;
        float p = Math.min(1f, charge(st, s) / cap) * (1f - wound(st, s)) * slotPower(stance, s, c.control()) * pourPower(st, c);
        return Math.max(0f, p * (st.infusing ? SPRING : st.spring));
    }

    private Stance() {}
}
