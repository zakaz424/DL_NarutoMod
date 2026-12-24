package net.chakrajutsu.chakra;

/** Когда рывок в воздухе может забрать управление у прыжка по рассчитанному пути (AimJump). */
public final class AirDashRule {
    /** Путь есть и это прыжок Shift к призрачному прицелу — рывок его прерывает; рывки к цели, к кунаю и отскоки — нет. */
    public static boolean yields(boolean onPath, boolean aimedJump) {
        return onPath && aimedJump;
    }

    private AirDashRule() {}
}