package net.chakrajutsu.chakra;

/**
 * Разгон прыжков на чакре (общий для клиента и тестов). Тигр без Лошади — сразу наибольшая скорость; Тигр с Лошадью — прежняя лестница STACK.
 * Одна Лошадь (хозяин 23.12, 0.9.0.2): первый прыжок — ровно обычный; каждый следующий подряд прибавляет step, а step зависит от порции
 * на ползунке: самая малая — horseStepLeast, обычная — horseStep, самая большая — horseStepMost. С horseTempoFrom начинается темп,
 * растёт до предела Тигра (max), но не быстрее, чем за horseMinJumps прибавок даже на полном ползунке. Платит чакра Лошади (сердце),
 * больше прибавка — дороже (cost).
 */
public final class HorsePace {
    /** С какой скоростью начинается каждый следующий прыжок или рывок подряд, пока в стойке и Тигр, и Лошадь; дальше последнего не растёт. */
    public static final double[] STACK = {1.0, 1.1, 1.2, 1.3, 1.35, 1.38, 1.4};

    /** Предел разгона — он же сразу у Тигра без Лошади. */
    public static double max() {
        return STACK[STACK.length - 1];
    }

    /** Скорость n-го прыжка подряд (n ≥ 1) у Тигра (tigerOnly) или у Тигра с Лошадью. Одну Лошадь считает next. */
    public static double stage(int n, boolean tigerOnly) {
        if (n <= 0) return 1.0;
        if (tigerOnly) return max();
        return STACK[Math.min(n, STACK.length) - 1];
    }

    /**
     * Прибавка одной Лошади за прыжок: along — положение ползунка (−1 самая малая порция, 0 обычная), portion — во сколько раз порция больше
     * обычной (Access.portion). Вверх считается от размера порции, а не от щелчков (0.9.0.3): Бог с ×2 разгоняется быстрее Чунина с ×1,25.
     */
    public static double step(float along, float portion) {
        double least = ServerConfig.horseStepLeast(), normal = ServerConfig.horseStep(), most = ServerConfig.horseStepMost();
        double up = Math.max(0, Math.min(1, (portion - 1.0) / (Access.mostEver() - 1.0)));
        double s = along < 0 ? normal + (normal - least) * Math.max(-1f, along) : normal + (most - normal) * up;
        return Math.min(s, (max() - 1.0) / Math.max(1, ServerConfig.horseMinJumps()));
    }

    /** Следующий прыжок одной Лошади: pace — скорость прошлого (0 — первый прыжок, он обычный). */
    public static double next(double pace, float along, float portion) {
        return pace <= 0 ? 1.0 : Math.min(max(), pace + step(along, portion));
    }

    /** Чакра Лошади на прыжок: horseHopCost при обычной прибавке, пропорционально больше или меньше. Первый (обычный) — самая малая цена. */
    public static float cost(boolean first, float along, float portion) {
        double k = first ? ServerConfig.horseStepLeast() : step(along, portion);
        return (float) (ServerConfig.horseHopCost() * k / ServerConfig.horseStep());
    }

    /** Насколько прыжок с этой скоростью уже близок к прыжку Тигра: 0 — обычный, 1 — предел. */
    public static double share(double pace) {
        return Math.max(0, Math.min(1, (pace - 1.0) / (max() - 1.0)));
    }

    /**
     * Одна Лошадь, R зажата (хозяин 23.12, 0.9.0.7): прыжок с Ctrl или Shift на бегу — это следующий прыжок разгона на чакре сердца, а не
     * бесплатный отскок темпа. Так разгон идёт дальше 120% до предела Тигра, как в 0.9.0.2; без R — отскок темпа держит скорость.
     */
    public static boolean rushes(boolean jump, boolean ctrlOrShift, boolean chakraKey, boolean moving, boolean horseCharged) {
        return jump && ctrlOrShift && chakraKey && moving && horseCharged;
    }

    /**
     * Скорость прыжка одной Лошади (хозяин 23.12, 0.9.0.8): разгон только вперёд — к скорости прыжка Тигра top на долю k, а вверх как у обычного
     * прыжка v. На блок по пути поднимет облёт препятствий (ClientMovement.riseOver), темп не сбивается.
     */
    public static net.minecraft.world.phys.Vec3 jump(net.minecraft.world.phys.Vec3 v, net.minecraft.world.phys.Vec3 top, double k) {
        return new net.minecraft.world.phys.Vec3(v.x + (top.x - v.x) * k, v.y, v.z + (top.z - v.z) * k);
    }

    /** Одна Лошадь: на такой скорости разгона включается темп. */
    public static boolean tempo(double pace) {
        return pace >= ServerConfig.horseTempoFrom() - 1.0E-6;
    }

    private HorsePace() {}
}