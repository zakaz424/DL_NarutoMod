package net.chakrajutsu.course;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Где на блоке тренировочной мишени лежит диск (0.9.1.7): по креплению и повороту — центр лица, нормаль, форма для снарядов.
 * Числа — из моделей «текстурщика» (pending\training_target): диск 14 пикселей, толщина 2, лицо на север; наклон пола и потолка 22,5°
 * (пол — лицом чуть вверх, потолок — вниз); угол — повёрнут на 45°, прижат к юго-западному углу, центр задней стороны (4.95, 8, 11.05).
 */
public final class TargetDisc {
    public enum Mount implements StringRepresentable {
        WALL, FLOOR, CEILING, CORNER;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final double PX = 1 / 16.0, RADIUS = 7 * PX, THICK = 2 * PX, TILT = Math.toRadians(22.5);
    /** Границы колец от центра, пиксели: точка до 1, светлая середина до 3,3, тёмное кольцо до 4, поле до 7; дальше — край диска. */
    public static final double[] RINGS = {1, 3.3, 4, 7};

    /** Центр лица (в блоке, 0…1) и нормаль, для поворота «север». */
    private static Vec3[] north(Mount m) {
        double s = Math.sin(TILT), c = Math.cos(TILT), r = Math.sqrt(0.5);
        return switch (m) {
            case WALL -> new Vec3[]{new Vec3(0.5, 0.5, 14 * PX), new Vec3(0, 0, -1)};
            case FLOOR -> { Vec3 n = new Vec3(0, s, -c); yield new Vec3[]{new Vec3(0.5, 0.5, 0.5).add(n.scale(PX)), n}; }
            case CEILING -> { Vec3 n = new Vec3(0, -s, -c); yield new Vec3[]{new Vec3(0.5, 0.5, 0.5).add(n.scale(PX)), n}; }
            case CORNER -> { Vec3 n = new Vec3(r, 0, -r); yield new Vec3[]{new Vec3(4.95 * PX, 0.5, 11.05 * PX).add(n.scale(THICK)), n}; }
        };
    }

    /** Поворот «север» → f, и ещё на 45° по часовой, если diag (мишень на ножках смотрит в 8 сторон). */
    private static Vec3 turn(Vec3 v, Direction f, boolean diag, boolean point) {
        double x = point ? v.x - 0.5 : v.x, z = point ? v.z - 0.5 : v.z, nx, nz;
        if (diag) { double r = Math.sqrt(0.5), tx = x * r - z * r; z = x * r + z * r; x = tx; }
        switch (f) {
            case EAST -> { nx = -z; nz = x; }
            case SOUTH -> { nx = -x; nz = -z; }
            case WEST -> { nx = z; nz = -x; }
            default -> { nx = x; nz = z; }
        }
        return point ? new Vec3(nx + 0.5, v.y, nz + 0.5) : new Vec3(nx, v.y, nz);
    }

    /** Центр лица диска в блоке (0…1). */
    public static Vec3 center(Mount m, Direction f, boolean diag) {
        return turn(north(m)[0], f, diag && m == Mount.FLOOR, true);
    }

    /** Куда смотрит лицо диска. */
    public static Vec3 normal(Mount m, Direction f, boolean diag) {
        return turn(north(m)[1], f, diag && m == Mount.FLOOR, false);
    }

    /** Точку мира повернуть вокруг вертикали через центр диска на 45° по часовой (воткнутые кунаи едут вместе с диском). */
    public static Vec3 turn45(Vec3 at, BlockPos pos, Mount m, Direction f, boolean diag) {
        Vec3 c = Vec3.atLowerCornerOf(pos).add(center(m, f, diag));
        double r = Math.sqrt(0.5), x = at.x - c.x, z = at.z - c.z;
        return new Vec3(c.x + x * r - z * r, at.y, c.z + x * r + z * r);
    }

    /** Кольцо попадания по точке мира: 0 — точка … 3 — поле, 4 — мимо колец. */
    public static int ring(Vec3 hit, BlockPos pos, Mount m, Direction f, boolean diag) {
        Vec3 n = normal(m, f, diag), d = hit.subtract(Vec3.atLowerCornerOf(pos).add(center(m, f, diag)));
        double px = d.subtract(n.scale(d.dot(n))).length() * 16;
        for (int i = 0; i < RINGS.length; i++) if (px <= RINGS[i]) return i;
        return RINGS.length;
    }

    private static final Map<String, VoxelShape> SHAPES = new HashMap<>();

    /** Тонкий диск для снарядов и прицела: ячейки по 2 пикселя по x и y, по z — от и до диска в этой ячейке. */
    public static VoxelShape shape(Mount m, Direction f, boolean diag) {
        boolean d = diag && m == Mount.FLOOR;
        return SHAPES.computeIfAbsent(m + "/" + f + "/" + d, k -> build(m, f, d));
    }

    private static VoxelShape build(Mount m, Direction f, boolean diag) {
        Vec3 c = center(m, f, diag), n = normal(m, f, diag);
        Vec3 u = n.cross(new Vec3(0, 1, 0)).normalize(), v = u.cross(n).normalize();
        Map<Long, double[]> cells = new HashMap<>();
        double step = 0.5 * PX;
        for (double a = -RADIUS; a <= RADIUS + 1e-9; a += step)
            for (double b = -RADIUS; b <= RADIUS + 1e-9; b += step) {
                if (a * a + b * b > RADIUS * RADIUS + 1e-9) continue;
                for (double t = 0; t <= THICK + 1e-9; t += step) {
                    Vec3 q = c.add(u.scale(a)).add(v.scale(b)).subtract(n.scale(t));
                    int cx = (int) Math.floor(Math.max(0, Math.min(0.999, q.x)) * 8), cy = (int) Math.floor(Math.max(0, Math.min(0.999, q.y)) * 8);
                    double[] r = cells.computeIfAbsent(((long) cx << 8) | cy, key -> new double[]{1, 0});
                    r[0] = Math.min(r[0], q.z);
                    r[1] = Math.max(r[1], q.z);
                }
            }
        VoxelShape out = Shapes.empty();
        for (var e : cells.entrySet()) {
            int cx = (int) (e.getKey() >> 8), cy = (int) (e.getKey() & 255);
            double z0 = Math.max(0, e.getValue()[0]), z1 = Math.min(1, Math.max(e.getValue()[1], z0 + PX));
            out = Shapes.or(out, Shapes.box(cx / 8.0, cy / 8.0, z0, (cx + 1) / 8.0, (cy + 1) / 8.0, z1));
        }
        return out.optimize();
    }

    private TargetDisc() {}
}
