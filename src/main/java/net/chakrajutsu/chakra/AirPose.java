package net.chakrajutsu.chakra;

/**
 * Поза полёта (прыжок, рывок, отскок, сальто) держится, пока не коснётся земли, — сколько бы ни летел (хозяин 24.12, 0.9.0.10).
 * Раньше через 70 тиков (3,5 с) она сменялась обычной ходьбой прямо в воздухе: долгий взлёт «ракетой» махал руками и ногами.
 * Зацеп, стена, вода и новое движение снимают её сами (client.MoveAnim). Раньше AIR_MIN тиков земля позу не снимает.
 */
public final class AirPose {
    public static final int AIR_MIN = 3;

    private AirPose() {}

    public static boolean ends(boolean onGround, int age, boolean dashingToTarget) {
        return onGround && age > AIR_MIN && !dashingToTarget;
    }
}