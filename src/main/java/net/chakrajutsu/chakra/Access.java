package net.chakrajutsu.chakra;

/**
 * С чего начинаются умения и как они крепнут — в одном месте, общее для клиента и сервера. Сперва получается слабо, с практикой
 * лучше; рангом ничего не включается, кроме воды и стен без печати концентрации (с Генина). Шкала — как в Rank: 1 — метка Генина, 2 — Чунина, 3 — Джонина, 4 — Санина,
 * между метками плавно.
 */
public final class Access {
    private Access() {}

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    // ---- Шуншин двойным нажатием: от владения техникой.

    /** Первый перенос без печатей — с середины пути от Чунина к Джонину, на FLICKER_NEAR блоков; к FLICKER_FULL — полная дальность. */
    private static final float FLICKER_FROM = 2.5f, FLICKER_FULL = 3.25f, FLICKER_NEAR = 2f, FLICKER_FAR = 10f;
    /** Быстрый заряд ног двойным нажатием растёт с владением, а когда мерцание входит в тело, сходит на нет к этой метке. */
    private static final float QUICK_GONE = 3f, QUICK_BASE = 12f, QUICK_GROWTH = 6f;

    /** На сколько блоков переносит двойное нажатие; 0 — ещё никак. */
    public static float flickerReach(float mastery) {
        if (mastery < FLICKER_FROM) return 0f;
        return FLICKER_NEAR + (FLICKER_FAR - FLICKER_NEAR) * clamp((mastery - FLICKER_FROM) / (FLICKER_FULL - FLICKER_FROM));
    }

    /** Чакры в ногах мало для переноса: до скольких её быстро наполнит двойное нажатие. */
    public static float quickLegs(float mastery, float control) {
        float most = (QUICK_BASE + QUICK_GROWTH * Math.min(mastery, FLICKER_FROM)) * Limbs.capacity(control) / Limbs.BASE_CAP;
        return most * (1f - clamp((mastery - FLICKER_FROM) / (QUICK_GONE - FLICKER_FROM)));
    }

    // ---- Клон на месте хозяина: от владения техникой клонов.

    /** С какой метки хозяин сам отходит в сторону, а на его месте встаёт клон; к SWAP_FULL отходит дальше всего (блоки). */
    private static final float SWAP_FROM = 2.5f, SWAP_FULL = 3.5f, SWAP_NEAR = 1f, SWAP_FAR = 2f;

    /** На сколько блоков в сторону уходит хозяин; 0 — ещё никак. */
    public static float cloneSwap(float mastery) {
        if (mastery < SWAP_FROM) return 0f;
        return SWAP_NEAR + (SWAP_FAR - SWAP_NEAR) * clamp((mastery - SWAP_FROM) / (SWAP_FULL - SWAP_FROM));
    }

    // ---- Покров на руке (перчатка чакры): от заряда точки руки, ранга и мастерства контроля (хозяин 24.12, 0.9.0.13).

    /**
     * Покров появляется, когда точка руки выросла на всю рамку (на схеме тела не видно чёрного края, ChakraHud.drawPoints): с этой доли
     * заряда; гаснет чуть ниже (HAND_SHROUD_OFF), чтобы не мигал на границе.
     */
    public static final float HAND_SHROUD_ON = 0.8f, HAND_SHROUD_OFF = 0.74f;
    /** С какой метки контроля покров без условий (Чунин) и с какой — хоть как-то (Генин: с Драконом в стойке или с одним Тигром). */
    private static final float SHROUD_FREE = 2f, SHROUD_FROM = 1f;
    /** Мастерство покрова 0…1: от метки Генина к Богу шиноби. */
    private static final float SHROUD_MASTER_FROM = 1f, SHROUD_MASTER_FULL = 5f;

    /**
     * Можно ли сейчас покрыть руку. До Генина — нет; Генин — только с Драконом в стойке или когда Тигр — единственная печать, кроме Обезьяны
     * (без Обезьяны в ладонь чакра не льётся вовсе); с Чунина — всегда. Исключение из «ранги — только метки» (хозяин 24.12).
     */
    public static boolean handShroudOpen(float control, java.util.List<net.chakrajutsu.jutsu.HandSeal> stance) {
        float s = Rank.controlScale(control);
        if (s >= SHROUD_FREE) return true;
        if (s < SHROUD_FROM) return false;
        if (stance.contains(net.chakrajutsu.jutsu.HandSeal.DRAGON)) return true;
        for (net.chakrajutsu.jutsu.HandSeal h : stance)
            if (h != net.chakrajutsu.jutsu.HandSeal.TIGER && h != net.chakrajutsu.jutsu.HandSeal.MONKEY) return false;
        return stance.contains(net.chakrajutsu.jutsu.HandSeal.TIGER);
    }

    /** Горит ли покров при заполнении точки руки fill (0…1); was — горел ли тик назад (запас на выключение). */
    public static boolean handShroud(float fill, boolean was, boolean open) {
        return open && fill >= (was ? HAND_SHROUD_OFF : HAND_SHROUD_ON);
    }

    /** Мастерство покрова 0…1 (контроль): ярче покров и сильнее удар им. */
    public static float shroudMastery(float control) {
        return clamp((Rank.controlScale(control) - SHROUD_MASTER_FROM) / (SHROUD_MASTER_FULL - SHROUD_MASTER_FROM));
    }

    /** Во сколько раз сильнее прибавка к удару от чакры в руке, пока горит покров: most — предел у Бога (конфиг). */
    public static float shroudHit(float control, float most) {
        return 1f + most * shroudMastery(control);
    }

    // ---- Порция чакры на одно движение: от контроля.

    /**
     * Уменьшить порцию (замедлиться) можно с самого начала и на любом уровне до одного и того же минимума — Limbs.PORTION_MIN чакры
     * (прыжок чуть выше обычного, короткий рывок между ветками). Шкала вниз — по степени: у низа шаги мельче. Увеличить — с метки Чунина
     * (PORTION_FROM), размах полный к PORTION_FULL.
     */
    private static final float PORTION_FROM = 2f, PORTION_FULL = 4f, MORE_FROM = 1.25f, MORE_FULL = 2f;

    /** Колесо меняет порцию: уменьшать можно всегда. */
    public static boolean portions(float control) {
        return true;
    }

    /**
     * Самая большая порция (во сколько раз больше обычной). Ранги — только метки (хозяин): растёт плавно с контролем, от ×1 у новичка через
     * Чунина ×1,25, Джонина ×1,6 к Санину ×2. Тигр в стойке открывает хотя бы TIGER_MORE (0.9.0.3) — и новичку.
     */
    public static final float TIGER_MORE = 1.25f;

    /** Предел самой большой порции: ×2 у Санина и выше. */
    public static float mostEver() {
        return MORE_FULL;
    }
    private static final float MORE_JONIN = 1.6f;

    public static float most(float control, boolean tiger) {
        float s = Rank.controlScale(control), edge;
        if (s <= PORTION_FROM) edge = 1f + (MORE_FROM - 1f) * clamp(s / PORTION_FROM);
        else if (s <= PORTION_FROM + 1f) edge = MORE_FROM + (MORE_JONIN - MORE_FROM) * (s - PORTION_FROM);
        else edge = MORE_JONIN + (MORE_FULL - MORE_JONIN) * clamp(s - PORTION_FROM - 1f);
        return tiger ? Math.max(edge, TIGER_MORE) : edge;
    }

    /** Можно ли порцию увеличить. */
    public static boolean bigger(float control) {
        return bigger(control, false);
    }

    public static boolean bigger(float control, boolean tiger) {
        return most(control, tiger) > 1.001f;
    }

    /**
     * От Санина к Богу верх ползунка плавно растёт от ×2 обычной порции до всего заряда точки (хозяин 23.12, 0.9.0.3): 0 у Санина, 1 у Бога.
     * Верхний щелчок выплёскивает часть остатка заряда сверх ×2 — эту долю.
     */
    public static float allShare(float control) {
        return clamp(Rank.controlScale(control) - PORTION_FULL);
    }

    /** Ползунок до упора вверх, и предел уже дорос до всего заряда (Бог): движение тратит всю чакру точки разом, ползунок красный. */
    public static boolean allAtOnce(int clicks, float control) {
        return clicks >= PORTION_UP && allShare(control) >= 0.999f;
    }

    /** Сколько чакры возьмёт движение из точки, где лежит have: обычная порция × ползунок, а сверх ×2 — доля остатка до всего заряда. */
    public static float take(float have, float control, int clicks, float share) {
        float base = Limbs.legPart(have, control, share);
        if (clicks <= 0) return base;
        return base + (have - base) * allShare(control) * clamp(portionAlong(clicks));
    }

    /** Во сколько раз порция больше обычной при настройке set (−1 — самая малая, 0 — обычная, 1 — самая большая). Больше обычной — плавно с контролем (most). */
    public static float portion(float set, float control) {
        return portion(set, control, false);
    }

    /** Скорость вливания в точки по ползунку: множитель той же порции, в пределах из конфига (fillPaceLeast … fillPaceMost). */
    public static float fillPace(float set, float control, boolean tiger) {
        if (!ServerConfig.fillByPortion()) return 1f;
        return Math.max((float) ServerConfig.fillPaceLeast(), Math.min((float) ServerConfig.fillPaceMost(), portion(set, control, tiger)));
    }

    public static float portion(float set, float control, boolean tiger) {
        if (set > 0 && !bigger(control, tiger)) return 1f;
        if (set < 0) { // до минимума, общего для всех: каждый шаг уменьшает порцию в одно и то же число раз
            float least = Math.min(1f, Limbs.PORTION_MIN / Limbs.capacity(control));
            return (float) Math.pow(least, clamp(-set));
        }
        return 1f + (most(control, tiger) - 1f) * clamp(Math.abs(set));
    }

    /** Щелчков колеса от обычной порции до самой большой и до самой малой (вниз больше, чтобы малую было удобно поставить точно). */
    public static final int PORTION_UP = 4, PORTION_DOWN = 8;

    /** Щелчки колеса → −1 … 1. */
    public static float portionAlong(int set) {
        return set < 0 ? Math.max(-1f, (float) set / PORTION_DOWN) : Math.min(1f, (float) set / PORTION_UP);
    }

    /** Бег на чакре при самой малой порции — чуть быстрее обычного спринта; при самой большой — во столько раз сильнее обычной. */
    private static final float RUN_LEAST = 0.1f, RUN_MOST = 1.3f;

    /** Во сколько раз порция меняет прибавку к скорости бега (и её цену): плавно от RUN_LEAST через 1 до RUN_MOST. */
    public static float runShare(float set, float control) {
        return runShare(set, control, false);
    }

    public static float runShare(float set, float control, boolean tiger) {
        if (set <= 0) return RUN_LEAST + (1f - RUN_LEAST) * (1f - clamp(-set));
        return 1f + (RUN_MOST - 1f) * (portion(set, control, tiger) - 1f) / (MORE_FULL - 1f);
    }

    /** Где ползунок порции: 0 — обычная порция и меньше, 1 — выкручен до конца (как runShare доходит до RUN_MOST). */
    public static float runSlider(float set, float control, boolean tiger) {
        return clamp((runShare(set, control, tiger) - 1f) / (RUN_MOST - 1f));
    }

    // ---- Прыжок на цель: от худшего из ловкости и контроля.

    /** Цель видна с AIM_FROM, промах до AIM_MISS блоков сходит на нет к AIM_TRUE. */
    private static final float AIM_FROM = 0.5f, AIM_TRUE = 2f, AIM_MISS = 1.5f;

    private static float aim(float agility, float control) {
        return Math.min(Rank.controlScale(agility), Rank.controlScale(control));
    }

    public static boolean aims(float agility, float control) {
        return aim(agility, control) >= AIM_FROM;
    }

    /** Точность 0…1: 1 — приземляется ровно на цель. */
    public static float precision(float agility, float control) {
        return clamp((aim(agility, control) - AIM_FROM) / (AIM_TRUE - AIM_FROM));
    }

    /** На сколько блоков самое большее промахнётся. */
    public static float miss(float agility, float control) {
        return AIM_MISS * (1f - precision(agility, control));
    }

    // ---- Рывок к воткнутому кунаю на лету: от ловкости.

    /** Со скоростью падения SLOW (блоков в тик) падение ещё не мешает, с FAST — мешает полностью; с какой ловкостью (шкала) уже не мешает вовсе. */
    private static final double FALL_SLOW = 0.5, FALL_FAST = 1.5;
    private static final float FALL_FREE = 3f;

    /** Доля дальности рывка к кунаю, когда падает со скоростью fall блоков в тик: чем быстрее падает и чем слабее ловкость, тем ближе должен быть кунай. 0 — рывков в воздухе ещё нет. */
    public static float fallReach(float agility, double fall) {
        if (Limbs.airDashes(agility) <= 0) return 0f;
        float fast = clamp((float) ((fall - FALL_SLOW) / (FALL_FAST - FALL_SLOW)));
        return 1f - fast * (1f - clamp(Rank.controlScale(agility) / FALL_FREE));
    }

    // ---- Тяжёлое приземление: пыль, звук и дрожь камеры.

    /** С такой скорости падения (блоков в тик) приземление тяжёлое — примерно восемь блоков падения или рывок вниз; с LAND_MOST — самое тяжёлое. */
    private static final double LAND_FROM = 1.0, LAND_MOST = 3.0;

    /** Тяжесть приземления 0…1; −1 — обычное, без пыли. */
    public static float landing(double fall) {
        return fall >= LAND_FROM ? clamp((float) ((fall - LAND_FROM) / (LAND_MOST - LAND_FROM))) : -1f;
    }

    // ---- Край блока в темпе: от ловкости.

    /** Тиков на каждую метку ловкости: сколько держится на краю; сколько после схода ещё ловится отскок (не больше COYOTE_MAX). */
    private static final float EDGE_TICKS = 5.5f, COYOTE_TICKS = 1.5f;
    private static final int COYOTE_MAX = 3;
    /** С какой ловкостью (шкала) подтягивается на край в полную высоту. */
    private static final float PULL_FULL = 2f;

    public static int edgeTicks(float agility) {
        return (int) (EDGE_TICKS * Math.min(Rank.SANNIN.ordinal(), Rank.controlScale(agility)));
    }

    public static int coyoteTicks(float agility) {
        return Math.min(COYOTE_MAX, (int) (COYOTE_TICKS * Rank.controlScale(agility)));
    }

    /** Доля высоты, с которой подтянется, чуть не долетев до края. */
    public static float edgePull(float agility) {
        return clamp(Rank.controlScale(agility) / PULL_FULL);
    }

    // ---- Зацеп за стену или под блоком: от ловкости и телесной силы.

    /** Сколько тиков держится новичок и во сколько раз дольше тот, у кого и ловкость, и телесная сила у метки Санина. */
    private static final float HANG_TICKS = 50f, HANG_MOST = 3f;

    /** Сколько тиков провисит: ловкость и сила прибавляют поровну, каждая растёт плавно. */
    public static int hangTicks(float agility, float strength) {
        float fit = clamp((Rank.controlScale(agility) + Rank.controlScale(strength)) / 2f / Rank.SANNIN.ordinal());
        return Math.round(HANG_TICKS * (1f + (HANG_MOST - 1f) * fit));
    }

    /** Окно отбивания кунаем после нажатия ПКМ (тики) у новичка и на метках Генина, Чунина, Джонина; дальше растёт всё круче. */
    private static final float[] PARRY = {5f, 10f, 18f, 30f};

    /** Сколько тиков стойка с кунаем отбивает: новичку надо поймать миг, с метки Санина — всё время, пока в ней стоит. */
    public static long parryTicks(float shuriken) {
        float s = Rank.controlScale(shuriken), left = Rank.SANNIN.ordinal() - s;
        if (left <= 1.0E-3f) return Integer.MAX_VALUE;
        return Math.round(left >= 1f ? Rank.along(s, PARRY) : PARRY[PARRY.length - 1] / left);
    }

    /** Бросок куная: доля полной скорости и во сколько раз шире разброс; с метки Джонина — полная скорость и точно в прицел. */
    public static float throwSpeed(float shuriken) {
        return Rank.along(Rank.controlScale(shuriken), 0.85f, 0.9f, 0.95f, 1f);
    }

    public static float throwSpread(float shuriken) {
        return Rank.along(Rank.controlScale(shuriken), 8f, 4f, 2f, 1f);
    }

    /** Доля предела, которую уже даёт телесная сила: 1 — у метки Санина. От неё урон вблизи, сердца и стойкость (BodyStrength). */
    public static float bodyFit(float strength) {
        return clamp(Rank.controlScale(strength) / Rank.SANNIN.ordinal());
    }

    // ---- Чакра в груди под водой: от контроля.

    /** Во сколько раз дольше хватает воздуха: у новичка и у метки Санина. */
    private static final float BREATH_FROM = 2f, BREATH_MOST = 4f;

    public static float breath(float control) {
        return BREATH_FROM + (BREATH_MOST - BREATH_FROM) * clamp(Rank.controlScale(control) / Rank.SANNIN.ordinal());
    }

    // ---- Утяжелители для ног: от самого умения.

    /** Во сколько раз быстрее с ними растут ловкость и скорость: до метки Генина — полностью, к метке Чунина прибавка сходит на нет. */
    private static final float[] WEIGHT_GAIN = {1.5f, 1.5f, 1f, 1f, 1f};

    public static float weightGain(float skill) {
        return Rank.along(Rank.controlScale(skill), WEIGHT_GAIN);
    }

    // ---- Скорость в прыжках на чакре подряд: от скрытой «Скорости».

    /** Какую долю скорости новичок теряет за тик полёта; на взлёте перестаёт терять к метке Генина, в падении — к метке Чунина. */
    private static final float AIR_LOSS = 0.05f;

    /** Какая доля скорости остаётся за тик: rising — ещё летит вверх. */
    public static float airKeep(float speed, boolean rising) {
        return 1f - AIR_LOSS * clamp((rising ? 1f : 2f) - Rank.controlScale(speed));
    }

    /** Насколько полёт сам набирает скорость: до метки Генина — никак, с метки Чунина — в полную силу. */
    public static float airGrow(float speed) {
        return clamp(Rank.controlScale(speed) - 1f);
    }

    // ---- Сложные техники: от контроля.

    /** Шанс срыва, когда контроля нет совсем; у метки, с которой техника даётся, — ноль. */
    private static final float SLIP_MAX = 0.95f;

    /** Шанс, что чакра не удержит форму: need — метка контроля, с которой техника уже не срывается. */
    public static float slip(float control, Rank need) {
        float mark = Rank.controlMark(need);
        return mark <= 0f ? 0f : SLIP_MAX * (1f - clamp(control / mark));
    }

    // ---- Вода и стены: от контроля.

    /** До метки Генина без печати концентрации не пройти; у неё чакра уходит в SURFACE_DRAIN раз быстрее, чем с печатью, к Джонину — так же. */
    private static final float SURFACE_FROM = 1f, SURFACE_FREE = 3f, SURFACE_DRAIN = 3f;

    /**
     * Стены и потолок (автор 27.12): просто порог контроля — сам контроль (без усталости) с прибавкой печати концентрации не ниже метки Генина.
     * У Академии без печати не хватает, с печатью хватает (она прибавляет больше, чем нужно до Генина). Чакру даёт Змея, это проверяют отдельно.
     */
    public static boolean walksWalls(float control, boolean concentration) {
        return Limbs.effectiveControl(control, concentration) >= Rank.controlMark(Rank.GENIN);
    }

    /** Держат ли ступни на воде (и снеге): с печатью — всегда, без неё — от метки Генина (сам контроль, усталость не в счёт). */
    public static boolean walksSurfaces(float control, boolean concentration) {
        return concentration || Rank.controlScale(control) >= SURFACE_FROM;
    }

    /** На Академии ступни держатся на стене недолго: HOLD_TICKS у самого новичка, к метке Генина ещё HOLD_GROW, с печатью концентрации вдвое дольше. */
    private static final float HOLD_TICKS = 20f, HOLD_GROW = 60f;

    /** С метки Генина ступни на стене уже не соскальзывают. */
    public static boolean wallSteady(float control) {
        return Rank.controlScale(control) >= SURFACE_FROM;
    }

    /** Сколько тиков держится на стене, пока не соскользнёт. */
    public static int wallHold(float control, boolean concentration) {
        return Math.round((HOLD_TICKS + HOLD_GROW * clamp(Rank.controlScale(control))) * (concentration ? 2f : 1f));
    }

    /** Во сколько раз быстрее, чем с печатью концентрации, уходит чакра из ног на воде и стене. */
    public static float surfaceDrain(float control, boolean concentration) {
        return concentration ? 1f : 1f + (SURFACE_DRAIN - 1f) * clamp((SURFACE_FREE - Rank.controlScale(control)) / (SURFACE_FREE - SURFACE_FROM));
    }
}
