package net.chakrajutsu.chakra;

import net.minecraft.util.Mth;
/** Общие для клиента и сервера числа чакры в конечностях и контроля. */
public final class Limbs {
    /** Сколько чакры помещается в руку и туловище при начальном контроле; столько же берёт из ног одно сильное движение. */
    public static final float BASE_CAP = 30f;
    /** Встать на воду можно, если в ногах не меньше этого; меньше — проваливаешься. */
    public static final float WATER_MIN = 6f;
    /** Перебор на воде (доля вместимости ног): отпустил R — отскок вверх. */
    public static final float WATER_OVERFILL = 0.85f;
    /** Ходьба по стене: столько чакры в ногах нужно, чтобы держаться. */
    public static final float WALL_MIN = 6f;
    /** Меньше этого в ногах — усиленного прыжка/рывка не будет. */
    public static final float BOOST_MIN = 4f;
    /** Печать экономной концентрации повышает контроль на столько. */
    public static final float CONCENTRATION_BONUS = 0.25f;

    /** Прибавка высоты усиленного прыжка (блоков): при минимальном наполнении и при полном (начальный контроль). */
    public static final double JUMP_EXTRA_MIN = 1.5, JUMP_EXTRA_FULL = 3.0;
    /** Обычный прыжок Minecraft: начальная скорость 0.42, гравитация 0.08, сопротивление 0.98. */
    public static final double VANILLA_JUMP = 0.42, GRAVITY = 0.08, DRAG = 0.98;

    /** Контроль определяет, сколько чакры вообще можно влить в конечность: ×1 … ×2. */
    public static float capacity(float control) {
        return BASE_CAP * (1f + Math.max(0f, Math.min(1f, control)));
    }

    /** На сколько сильных движений (рывок, прыжок, шуншин) хватает полных ног. */
    public static final float LEG_MOVES = 10f;
    /** Во сколько раз дольше, чем рука или туловище, наполняются ноги от нуля до предела. */
    private static final float LEG_FILL_TIME = 2.2f;

    /** В воздухе чакра идёт в ноги втрое медленнее, чем на опоре: запас набирают до боя, а не посреди прыжков. */
    public static final float LEG_AIR_FILL = 1f / 3f;

    /** Вместимость ног: запас на LEG_MOVES движений. */
    public static float legCapacity(float control) {
        return capacity(control) * LEG_MOVES;
    }

    /** Мерцание двойным нажатием: в ногах должно быть не меньше этой доли их вместимости. */
    public static final float FLICKER_SHARE = 0.5f;

    /** Хватает ли чакры в ногах, чтобы мерцание двойным нажатием сработало. */
    public static boolean flickerReady(float legs, float control) {
        return legs >= legCapacity(control) * FLICKER_SHARE;
    }

    /** Скорость, с которой чакра течёт в ноги (в тик). */
    public static float legFillRate(float control) {
        return fillRate(control) * LEG_MOVES / LEG_FILL_TIME;
    }

    /**
     * Порция одного движения: сколько бы ни было в ногах, берёт не больше неё. Растёт с контролем — с ней дальше рывок и выше
     * прыжок. В ногах меньше порции — уходит остаток, движение слабее. share — во сколько раз игрок её изменил (Access.portion).
     */
    public static float legPart(float legs, float control, float share) {
        return Math.min(legs, Math.max(PORTION_MIN, capacity(control) * share));
    }

    /**
     * Движение дешёвое: единица чакры в ногах стоит шестую часть единицы запаса. Новичок, зарядив полные ноги, отдаёт
     * половину запаса — на техники остаётся.
     */
    public static final float LEG_COST = 1f / 6f;

    /** Телесной энергии меньше половины — контроль падает: ×1 при половине … ×0,6 при пустой. */
    public static float conditioned(float control, float bodyShare) {
        return control * (bodyShare >= 0.5f ? 1f : 0.6f + 0.8f * Math.max(0f, bodyShare));
    }

    /** Скорость впуска чакры (в тик) в конечность или технику: контроль ускоряет наполнение, ×1 при 0 … ×3 при 1. */
    public static final float FILL_RATE = 1.0f;

    public static float fillRate(float control) {
        return FILL_RATE * (1f + 2f * Math.max(0f, Math.min(1f, control)));
    }

    /** Доля запаса техники над минимумом, которую можно влить: у новичка и на каждой метке владения, между ними плавно. */
    public static final float[] MASTERY_SHARE = {0.4f, 0.55f, 0.7f, 0.85f, 1f};

    /**
     * Сколько чакры можно влить в технику: минимум + доля запаса над ним по владению этой техникой.
     * Упёрся — дальше чакра не идёт («максимум»).
     */
    public static float jutsuMax(float min, float max, float mastery) {
        return min + (max - min) * Rank.along(mastery, MASTERY_SHARE);
    }

    /** Множитель урона/силы атакующих техник от контроля: ×0,75 при 0 … ×1,25 при 1. */
    public static float controlPower(float control) {
        return 0.75f + 0.5f * Math.max(0f, Math.min(1f, control));
    }

    public static float effectiveControl(float control, boolean concentration) {
        return Math.min(1f, control + (concentration ? CONCENTRATION_BONUS : 0f));
    }

    /**
     * Сколько блоков прибавляет усиленный прыжок при чакре legs в ногах: линейно от +1,5 (минимум) до +3 (полные ноги
     * при начальном контроле). Больше контроля — больше чакры помещается — выше прыжок по той же прямой.
     */
    public static double jumpExtra(float legs) {
        if (legs < LOW_KNEE) return Mth.lerp(low(legs), JUMP_EXTRA_LOW, jumpExtra(LOW_KNEE));
        double f = (legs - BOOST_MIN) / (BASE_CAP - BOOST_MIN);
        return JUMP_EXTRA_MIN + (JUMP_EXTRA_FULL - JUMP_EXTRA_MIN) * Math.max(0, f);
    }

    /**
     * Самая малая порция на движение (колесом при зажатой R) — одна на всех, хоть у Бога шиноби. Ниже LOW_KNEE чакры движение слабеет
     * быстрее: на самой малой порции прыжок выше обычного на JUMP_EXTRA_LOW, рывок — DASH_LOW блоков (× «Скорость»).
     */
    public static final float PORTION_MIN = BOOST_MIN, LOW_KNEE = 8f;
    public static final double JUMP_EXTRA_LOW = 0.3, DASH_LOW = 1.5;

    private static float low(float legs) {
        return Math.max(0f, (legs - PORTION_MIN) / (LOW_KNEE - PORTION_MIN));
    }

    /** Высота подъёма при вертикальной скорости v0 по физике Minecraft: сдвиг, затем (v − g) × 0.98 каждый тик. */
    public static double apex(double v0) {
        double y = 0, v = v0, max = 0;
        for (int i = 0; i < 200 && v > 0; i++) {
            y += v;
            max = Math.max(max, y);
            v = (v - GRAVITY) * DRAG;
        }
        return max;
    }

    /** Начальная скорость, нужная, чтобы подняться на height блоков. */
    public static double velocityFor(double height) {
        double lo = 0, hi = 3;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2;
            if (apex(mid) < height) lo = mid; else hi = mid;
        }
        return (lo + hi) / 2;
    }

    /** Начальная скорость усиленного прыжка: высота обычного прыжка + прибавка (× swift). */
    public static double boostedJumpVelocity(float legs, float swift) {
        return velocityFor(apex(VANILLA_JUMP) + jumpExtra(legs) * swift);
    }

    // ---- Рывок: сродни телепорту — сразу полная скорость, она не падает до конца, и резкая остановка.

    /** Сколько длится рывок (тиков): слабый … с полными ногами и контролем. */
    public static int dashTicks(float legs) {
        return 3 + (int) Math.min(3, Math.round(2 * dashFill(legs)));
    }

    /** Длительность отскока по его длине — та же скорость, что у рывка такой длины. */
    public static int dashTicksFor(double distance) {
        return 3 + (int) Math.max(0, Math.min(3, Math.round(2 * (distance - 4) / 5)));
    }

    /** Доля скорости и дальности движений на чакре по скрытой «Скорости»: у новичка и на каждой метке ранга, между ними плавно. */
    private static final float[] SWIFT = {1f / 6, 0.42f, 0.72f, 1f, 1.1f};

    public static float swift(float speed) {
        return Rank.along(Rank.controlScale(speed), SWIFT);
    }

    /** Длина рывка в блоках (× swift): от 4; ~9 при полных ногах новичка; до ~15 у мастера. */
    public static double dashDistance(float legs) {
        if (legs < LOW_KNEE) return Mth.lerp(low(legs), DASH_LOW, dashDistance(LOW_KNEE));
        return 4 + 5 * dashFill(legs);
    }

    private static double dashFill(float legs) {
        return Math.max(0, (legs - BOOST_MIN) / (BASE_CAP - BOOST_MIN));
    }

    /** Обычная броня тяжёлая: на рывок уходит больше чакры, и из той же чакры он короче (алмазная — в 2,2 раза). */
    public static float dashLegs(float legs, int armor) {
        return Math.max(BOOST_MIN, legs / (1f + 0.06f * Math.max(0, armor)));
    }

    /**
     * Сколько рывков отпусканием клавиши чакры есть в воздухе до приземления: растёт с ловкостью, без привязки к рангам.
     * Новичок — ни одного, первый — при ловкости 0,10, дальше 0,27, 0,48, 0,73 и пятый — на пределе.
     */
    public static int airDashes(float agility) {
        return (int) (5.0 * Math.pow(Math.max(0f, Math.min(1f, agility)), 0.7) + 0.01);
    }

    private Limbs() {}
}
