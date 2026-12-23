package net.chakrajutsu.chakra;

/**
 * Вис на одной руке по одобренной схеме (хозяин 23.12, 0.9.0.7). Вид сверху: стена вдоль оси a (плюс — вправо, если смотреть в стену),
 * G — точка хвата на a, t — поворот корпуса от взгляда в стену (плюс — вправо). Повернулся вправо — держит левая (side = 1), влево — правая (−1).
 * <ul>
 * <li>Плечо держащей руки по a ровно под G: центр тела = G + side · s · cos t; до стены центр всегда на GAP.</li>
 * <li>90° — тело прямо под G, боком к стене; 180° — спиной к стене, центр в s от G.</li>
 * <li>На 180° хват берёт другая рука над своим плечом: G′ = G − side · 2s — центр тела не прыгает.</li>
 * <li>Рука прямая от плеча до G и кончается ровно в G; тело висит на её длине (чуть поднимается или опускается). Тыльная сторона кисти — к стене.</li>
 * </ul>
 * Всё в блоках; размеры модели игрока (масштаб 0,9375). Здесь только расчёт — его проверяют автотесты; рисует HandAnimation.
 */
public final class HangPose {
    /** Точка модели игрока в блоках. */
    public static final float PX = 0.9375f / 16f;
    /** Полширины плеч: от середины тела до оси руки. */
    public static final float SHOULDER = 5 * PX;
    /** Высота плеча над ступнями. */
    public static final float SHOULDER_Y = 0.9375f * (1.501f - 2f / 16f);
    /** От плеча до середины кулака. */
    public static final float REACH = 9 * PX;
    /** Середина кулака перед гранью стены. */
    public static final float GRIP = 0.1f;
    /** Центр тела до грани, пока висит на одной руке: рука помещается между телом и стеной. */
    public static final float GAP = 0.47f;

    private HangPose() {}

    /** Где хват (по a, от хитбокса), когда рука side только что взялась одна: плечо там, где было лицом к стене. */
    public static float start(float side) {
        return -side * SHOULDER;
    }

    /** Хват другой руки при смене на 180°: над её плечом. */
    public static float swap(float g, float fromSide) {
        return g - fromSide * 2f * SHOULDER;
    }

    /** Центр тела по a при хвате g, держащей руке side и повороте turn (градусы). */
    public static float centre(float g, float side, float turn) {
        return g + side * SHOULDER * (float) Math.cos(Math.toRadians(turn));
    }

    /** От плеча держащей руки до хвата поперёк стены (к стене — плюс). */
    public static float toGrip(float gap, float side, float turn) {
        return gap - SHOULDER * side * (float) Math.sin(Math.toRadians(turn)) - GRIP;
    }

    /** Высота хвата над ступнями по умолчанию: на 90° рука прямо вверх и тело на своей высоте. */
    public static float gripHeight() {
        float dn = GAP - SHOULDER - GRIP;
        return SHOULDER_Y + (float) Math.sqrt(REACH * REACH - dn * dn);
    }

    /** На сколько поднять тело (вниз — минус), чтобы прямая рука кончалась ровно в хвате на высоте gy над ступнями. */
    public static float lift(float gap, float side, float turn, float gy) {
        float dn = toGrip(gap, side, turn);
        return gy - SHOULDER_Y - (float) Math.sqrt(Math.max(0f, REACH * REACH - dn * dn));
    }

    /**
     * Повороты держащей руки на модели (x, y, z — как у ModelPart, порядок Z·Y·X): от плеча прямо к хвату, тыльная сторона кисти к стене.
     * Модель: +x — влево, +y — вниз, −z — вперёд.
     */
    public static float[] arm(float gap, float side, float turn) {
        double t = Math.toRadians(turn), st = Math.sin(t), ct = Math.cos(t);
        double dn = Math.max(-REACH * 0.95, Math.min(REACH * 0.95, toGrip(gap, side, turn)));
        double dy = Math.sqrt(REACH * REACH - dn * dn);
        // Ось руки (от плеча к кисти) и направление к стене в осях модели.
        double[] y = norm(dn * st, -dy, -dn * ct);
        double[] wall = {st, 0, -ct};
        double k = wall[0] * y[0] + wall[1] * y[1] + wall[2] * y[2];
        double[] z = norm(wall[0] - k * y[0], wall[1] - k * y[1], wall[2] - k * y[2]);
        double[] x = {y[1] * z[2] - y[2] * z[1], y[2] * z[0] - y[0] * z[2], y[0] * z[1] - y[1] * z[0]};
        return euler(x, y, z);
    }

    /** Углы Z·Y·X по столбцам матрицы поворота; у полюса (y = ±90°) z = 0. */
    public static float[] euler(double[] x, double[] y, double[] z) {
        double sy = Math.max(-1, Math.min(1, -x[2]));
        if (Math.abs(sy) > 0.9999) return new float[]{(float) Math.atan2(-z[1], y[1]), (float) Math.asin(sy), 0f};
        return new float[]{(float) Math.atan2(y[2], z[2]), (float) Math.asin(sy), (float) Math.atan2(x[1], x[0])};
    }

    /** Куда смотрит ось руки (от плеча к кисти) при поворотах ModelPart x, y, z. Для проверки. */
    public static double[] axis(float rx, float ry, float rz) {
        // R = Rz · Ry · Rx, применённое к (0, 1, 0).
        double cx = Math.cos(rx), sx = Math.sin(rx), cy = Math.cos(ry), sy = Math.sin(ry), cz = Math.cos(rz), sz = Math.sin(rz);
        double ax = 0, ay = cx, az = sx;            // Rx
        double bx = ax * cy + az * sy, by = ay, bz = -ax * sy + az * cy; // Ry
        return new double[]{bx * cz - by * sz, bx * sz + by * cz, bz}; // Rz
    }

    /** Куда смотрит тыльная сторона кисти (локальная +z) при поворотах ModelPart. Для проверки. */
    public static double[] back(float rx, float ry, float rz) {
        double cx = Math.cos(rx), sx = Math.sin(rx), cy = Math.cos(ry), sy = Math.sin(ry), cz = Math.cos(rz), sz = Math.sin(rz);
        double ax = 0, ay = -sx, az = cx;
        double bx = ax * cy + az * sy, by = ay, bz = -ax * sy + az * cy;
        return new double[]{bx * cz - by * sz, bx * sz + by * cz, bz};
    }

    private static double[] norm(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return l < 1e-9 ? new double[]{0, 1, 0} : new double[]{x / l, y / l, z / l};
    }
}
