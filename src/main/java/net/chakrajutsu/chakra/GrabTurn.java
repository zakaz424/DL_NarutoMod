package net.chakrajutsu.chakra;

/**
 * Вис на зацепе за стену, «пират на мачте» (хозяин 23.12, 0.9.0.4). Углы — от взгляда в стену, в градусах (плюс — вправо).
 * До 90° держатся обе руки, корпус к стене. На 90° (взгляд вдоль стены) одна рука отпускает, корпус смотрит туда же; от 90° до 180°
 * всё тело поворачивается вместе с головой вокруг держащей руки; чуть за 180° держащая рука меняется. Вернул взгляд ближе 70° — обе руки.
 */
public final class GrabTurn {
    public static final float AWAY = 90f, BACK = 70f, SWAP = 180f, SWAP_PAST = 6f;

    private GrabTurn() {}

    /** Сколько по ходу поворота от стены (0…360). */
    public static float along(float side, float off) {
        float a = off * side;
        return a < 0f ? a + 360f : a;
    }

    /** Куда повёрнут теперь: 1 — вправо, −1 — влево, 0 — лицом к стене (обе руки). off — взгляд от стены, −180…180. */
    public static float side(float side, float off) {
        if (side == 0f) return Math.abs(off) > AWAY ? Math.signum(off) : 0f;
        float a = along(side, off);
        if (a < BACK || a > 360f - BACK) return 0f;
        if (a > SWAP + SWAP_PAST) return -side;
        return side;
    }

    /** Куда должен смотреть корпус (градусы от стены). */
    public static float body(float side, float off) {
        if (side == 0f) return 0f;
        return side * Math.max(AWAY, Math.min(SWAP, along(side, off)));
    }

    /** Держит левая рука (повернулся вправо — стена слева). */
    public static boolean leftHolds(float side) {
        return side > 0f;
    }
}