package net.chakrajutsu.chakra;

import net.minecraft.world.phys.Vec3;

/**
 * Камера из-за плеча (хозяин 24.12, 0.9.0.11): ещё один вид в переключении F5 — после обычного вида сзади и перед видом спереди.
 * Чистая математика: место камеры и порядок видов (проверяются тестами без клиента).
 */
public final class ShoulderView {
    /** Виды как у Minecraft: 0 — от первого лица, 1 — сзади, 2 — спереди. */
    public static final int FIRST = 0, BACK = 1, FRONT = 2;
    /** Насколько камера сзади, вбок и выше глаз (блоки). */
    public static final double BACK_DIST = 2.4, ASIDE = 0.75, RISE = 0.15;

    private ShoulderView() {}

    /** Вид и включено ли плечо. */
    public record State(int type, boolean shoulder) {}

    /**
     * F5 переключил вид Minecraft с was на next: если позволено (on), между «сзади» и «спереди» встаёт «из-за плеча».
     * Сзади → из-за плеча (Minecraft остаётся на «сзади») → спереди → от первого лица.
     */
    public static State cycle(State was, int next, boolean on) {
        if (on && was.type() == BACK && !was.shoulder() && next == FRONT) return new State(BACK, true);
        return new State(next, false);
    }

    /**
     * Точки камеры: {плечо, камера}. eye — глаза, look — взгляд (единичный), up — «верх» тела (на стене — от стены),
     * side — 1 правое плечо, −1 левое.
     */
    public static Vec3[] place(Vec3 eye, Vec3 look, Vec3 up, int side) {
        return place(eye, look, up, side, 1.0);
    }

    /** То же, но плечо отнесено вбок лишь на долю share (стена рядом: 0,5 — полплеча, 0 — прямо сзади). */
    public static Vec3[] place(Vec3 eye, Vec3 look, Vec3 up, int side, double share) {
        Vec3 right = look.cross(up);
        if (right.lengthSqr() < 1.0E-4) right = look.cross(new Vec3(0, 0, 1)); // взгляд вдоль «верха»
        if (right.lengthSqr() < 1.0E-4) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 lift = right.cross(look).normalize();
        Vec3 shoulder = eye.add(right.scale(side * ASIDE * share)).add(lift.scale(RISE));
        return new Vec3[]{shoulder, shoulder.subtract(look.scale(BACK_DIST))};
    }
}