package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.argb;
import static net.chakrajutsu.client.ChakraPixels.hash;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Три куба для тренировки контроля чакры (хозяин 01.01: форма — куб, резиновый белый, с водой и с воздухом разного цвета). Внутри из вокселей видно,
 * что делает чакра, а стенки из пикселей ходят ступеньками, у каждого по-своему: вода бегает буграми за вращениями, резина тянется в одну точку,
 * воздух раздувается со всех сторон и, когда чакра ровная, держит форму вокруг шара. Камера в начале координат. Классов игры здесь нет.
 */
final class ChakraCubeShapes {
    /** Полуширина куба в клетках и клетка в пикселях скина; пиксель стенки — две клетки. */
    static final int HALF = 8;
    static final double CELL = .42;
    private static final int[] FLOW = {0x2E78F0, 0x4FB0FF, 0xA4E4FF, 0xFFFFFF};

    enum Kind {
        /** Красный, как у Наруто: вода внутри, несколько вращений разом. */
        WATER(0xD8382C, 0xB02018, .26, .5),
        /** Белая резина: вся чакра в одну точку. */
        RUBBER(0xF2F2EE, 0xD4D6DA, .34, .6),
        /** Жёлтый, тонкий: держать ровно. */
        AIR(0xFFE27A, 0xF2C040, .16, .26);

        final int wall, rim;
        final double front, back;

        Kind(int wall, int rim, double front, double back) {
            this.wall = wall;
            this.rim = rim;
            this.front = front;
            this.back = back;
        }
    }

    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final double[] SHADE = {.82, .82, 1.06, .62, .92, .92};

    private ChakraCubeShapes() {}

    private static double sum(float[] power) {
        return (power[0] + power[1] + power[2]) / 3;
    }

    /** Яркость чакры в клетке: 0 — пусто, 1…4. Оси вихрей: y, x, z; turn — накопленные обороты, знак — сторона. */
    static int flow(Kind kind, int i, int j, int k, float[] power, float[] turn) {
        double x = i + .5, y = j + .5, z = k + .5, all = sum(power);
        int best = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) < 2 ? hash(i, j, k) > .6 ? 3 : 2 : 0; // ядро видно и в покое
        if (kind == Kind.RUBBER) { // один вихрь вокруг вертикали сужается к точке наверху
            if (all < .03) return best;
            double wide = 7.2 * (1 - .84 * all * (y + 7) / 14), r = Math.max(Math.abs(x), Math.abs(z));
            if (r > wide || r < wide - 2.2 && y < 6 * all) return r > wide ? 0 : best;
            return Math.max(best, lit(z, x, (int) r, (int) Math.floor(y / 2), 0, Math.min(1, all * 3), turn[0] * 1.5));
        }
        double ball = kind == Kind.AIR ? Math.sqrt(x * x + y * y + z * z) : 0, hold = Math.max(0, all * 3 - 2);
        if (kind == Kind.AIR && hold > 0) { // вихри сходятся в ровный шар
            double size = 7 - 2.2 * hold;
            if (ball > size + 1.5 * (1 - hold)) return 0;
            if (ball < size - 1.6) return hold > .6 ? 4 : best;
        }
        for (int s = 0; s < 3; s++) {
            if (power[s] < .04) continue;
            double h = s == 0 ? y : s == 1 ? x : z, a = s == 0 ? z : s == 1 ? y : x, b = s == 0 ? x : s == 1 ? z : y;
            double others = Math.min(1, power[0] + power[1] + power[2] - power[s]);
            if (Math.abs(h) > 7 - 4.4 * others * (1 - hold)) continue;
            double r = kind == Kind.AIR ? Math.hypot(a, b) : Math.max(Math.abs(a), Math.abs(b));
            if (r < 1 || r > 7.1) continue;
            int ring = (int) r, row = (int) Math.floor(h / 2);
            if ((ring + row & 1) != 0) continue;
            best = Math.max(best, lit(a, b, ring, row, s, power[s], turn[s]));
        }
        return best;
    }

    /** Голова и хвост, бегущие по кольцу. */
    private static int lit(double a, double b, int ring, int row, int s, double power, double turn) {
        double q = Math.atan2(a, b) / TAU - .13 * ring * Math.signum(turn) + hash(row, s) - turn * (1.25 - .08 * ring);
        q -= Math.floor(q);
        if (turn < 0) q = 1 - q;
        double tail = (q - .5 + .2 * power) / (.5 + .2 * power);
        return tail <= 0 ? 0 : tail > .9 ? 4 : tail > .68 ? 3 : tail > .36 ? 2 : 1;
    }

    /** На сколько клеток вышел пиксель стенки; x, y, z — его место на кубе, −1…1. */
    static double push(Kind kind, int side, double x, double y, double z, float[] power, float[] turn) {
        double all = sum(power), u = side < 2 ? y : x, v = side < 4 && side > 1 ? z : side < 2 ? z : y, flat = (1 - u * u * u * u) * (1 - v * v * v * v);
        if (kind == Kind.WATER) { // бугры бегут за каждым вращением
            double h = 0;
            for (int s = 0; s < 3; s++) {
                if (power[s] < .04) continue;
                double axis = s == 0 ? y : s == 1 ? x : z, a = s == 0 ? z : s == 1 ? y : x, b = s == 0 ? x : s == 1 ? z : y;
                if (Math.abs(axis) > .99) continue;
                double wave = Math.max(0, Math.cos(2 * Math.atan2(a, b) - 2 * TAU * turn[s] * .55));
                h += power[s] * wave * wave * (1 - axis * axis) * (3.6 + 1.2 * all);
            }
            return h * flat;
        }
        if (kind == Kind.RUBBER) { // вверх тянется шип, бока втягиваются
            double r = Math.max(Math.abs(u), Math.abs(v)), tight = Math.pow(all, 1.4);
            if (side == 2) return tight * (r < .2 ? 11 : r < .45 ? 7 : r < .7 ? 3.4 : r < .9 ? 1 : 0);
            return side == 3 ? 0 : -1.8 * tight * flat * (.4 + .6 * (y + 1) / 2);
        }
        double hold = Math.max(0, all * 3 - 2), seat = Math.floor(turn[0] * 9), jump = hash(floor3(u), floor3(v), (int) seat + side * 31); // дрожит, пока чакра неровная
        return flat * (Math.min(1, all * 1.5) * 3.2 + (1 - hold) * Math.min(1, all * 4) * (jump - .4) * 3.6);
    }

    private static int floor3(double v) {
        return (int) Math.floor((v + 1) * 2);
    }

    /**
     * solid — непрозрачное (пишет глубину), clear — прозрачное поверх, в порядке вызова. at — середина куба, y вверх, мерка — пиксель скина; чакра светится сама.
     * power — силы трёх вращений 0…1 (у резины и воздуха важна их сумма), turn — накопленные обороты; burst — 0 цел, дальше 0…1 куб разлетается (воздушный при удаче цел).
     */
    static void cube(VertexConsumer solid, VertexConsumer clear, Matrix4f at, Kind kind, float[] power, float[] turn, double burst) {
        if (burst > 0) {
            splash(solid, at, kind, burst);
            return;
        }
        double w = HALF * CELL;
        int[][][] h = new int[6][HALF][HALF];
        for (int s = 0; s < 6; s++) for (int i = 0; i < HALF; i++) for (int j = 0; j < HALF; j++) {
            double u = (i * 2 + 1.0) / HALF - 1, v = (j * 2 + 1.0) / HALF - 1, d = s % 2 == 0 ? 1 : -1;
            h[s][i][j] = (int) Math.round(push(kind, s, s < 2 ? d : u, s < 2 ? u : s < 4 ? d : v, s < 4 ? v : d, power, turn));
        }
        for (int s = 0; s < 6; s++) wall(clear, at, kind, s, h[s], w, false);
        if (kind == Kind.WATER) water(clear, at, power, turn, w);
        int n = HALF - 1, span = 2 * n + 2;
        int[] c = new int[span * span * span];
        for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) for (int k = -n; k < n; k++) c[id(i, j, k, n, span)] = flow(kind, i, j, k, power, turn);
        for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) for (int k = -n; k < n; k++) {
            int q = c[id(i, j, k, n, span)];
            if (q == 0) continue;
            for (int s = 0; s < 6; s++) {
                int[] d = SIDES[s];
                if (c[id(i + d[0], j + d[1], k + d[2], n, span)] != 0) continue;
                box(solid, at, i * CELL, j * CELL, k * CELL, (i + 1) * CELL, (j + 1) * CELL, (k + 1) * CELL, s, argb(1, dim(FLOW[q - 1], SHADE[s])));
            }
        }
        if (kind == Kind.RUBBER) { // чакра упёрлась в стенку: столбик внутри шипа
            double tight = Math.pow(sum(power), 1.4), top = w + Math.round(tight * 11) * CELL - CELL;
            if (top > w) for (int s = 0; s < 6; s++) box(solid, at, -CELL, w - 2 * CELL, -CELL, CELL, top, CELL, s, argb(1, dim(0xFFFFFF, SHADE[s])));
        }
        for (int s = 0; s < 6; s++) wall(clear, at, kind, s, h[s], w, true);
    }

    /** Вода внутри: в покое налита на три четверти, от вращений её край ходит. */
    private static void water(VertexConsumer vc, Matrix4f at, float[] power, float[] turn, double w) {
        double e = w - .12, all = sum(power);
        for (int i = 0; i < HALF; i++) for (int j = 0; j < HALF; j++) {
            double x = i * 2 * CELL - w, z = j * 2 * CELL - w, u = (i * 2 + 1.0) / HALF - 1, v = (j * 2 + 1.0) / HALF - 1;
            double lift = Math.round(2.6 * all * (Math.cos(Math.atan2(v, u) - TAU * turn[0]) + 1.2 * (u * u + v * v - .6)));
            double y = Math.min(e, (3 + lift) * CELL);
            box(vc, at, Math.max(-e, x), y, Math.max(-e, z), Math.min(e, x + 2 * CELL), y, Math.min(e, z + 2 * CELL), 2, argb(.5, lift > 1 ? 0xBFEAFF : 0x66B8F0));
        }
        for (int s = 0; s < 6; s++) if (s != 2 && faces(at, s, w)) box(vc, at, -e, -e, -e, e, 2 * CELL, e, s, argb(.3, dim(0x3C90E0, SHADE[s])));
    }

    /** Стенка из пикселей на разной высоте; front — рисовать повёрнутые к камере, иначе отвёрнутые. */
    private static void wall(VertexConsumer vc, Matrix4f at, Kind kind, int s, int[][] h, double w, boolean front) {
        int axis = s / 2, a = axis == 0 ? 1 : 0, b = axis == 2 ? 1 : 2, sign = s % 2 == 0 ? 1 : -1;
        double alpha = front ? kind.front : kind.back;
        for (int i = 0; i < HALF; i++) for (int j = 0; j < HALF; j++) {
            boolean edge = i == 0 || j == 0 || i == HALF - 1 || j == HALF - 1, gloss = axis != 1 && b == (axis == 2 ? 1 : 2) && (axis == 2 ? j : i) == HALF - 2 && (axis == 2 ? i : j) > 0 && (axis == 2 ? i : j) < 3;
            double[] lo = new double[3], hi = new double[3];
            double out = w + h[i][j] * CELL;
            lo[a] = i * 2 * CELL - w;
            hi[a] = lo[a] + 2 * CELL;
            lo[b] = j * 2 * CELL - w;
            hi[b] = lo[b] + 2 * CELL;
            lo[axis] = hi[axis] = sign * out;
            double thin = Math.min(1, Math.max(0, h[i][j]) / 9.0), al = gloss && front ? .85 : edge ? .92 : alpha * (1 - .35 * thin);
            int rgb = gloss && front ? 0xFFFFFF : edge ? kind.rim : ChakraPixels.mix(kind.wall, 0xFFFFFF, Math.min(.45, Math.max(0, h[i][j]) * .09));
            if (faces(at, lo, hi, s) == front) box(vc, at, lo, hi, s, argb(al, dim(rgb, SHADE[s])));
            for (int q = 0; q < 4; q++) { // бока ступеньки
                int di = q == 0 ? 1 : q == 1 ? -1 : 0, dj = q == 2 ? 1 : q == 3 ? -1 : 0, ni = i + di, nj = j + dj;
                int next = ni < 0 || nj < 0 || ni >= HALF || nj >= HALF ? 0 : h[ni][nj];
                if (next >= h[i][j]) continue;
                double[] l = lo.clone(), r = hi.clone();
                double in = w + next * CELL;
                l[axis] = sign > 0 ? in : -out;
                r[axis] = sign > 0 ? out : -in;
                int o = di != 0 ? a : b, side = o * 2 + (di + dj > 0 ? 0 : 1);
                if (faces(at, l, r, side) == front) box(vc, at, l, r, side, argb(Math.min(1, al + .22), dim(rgb, SHADE[side] * .92)));
            }
        }
    }

    private static void splash(VertexConsumer vc, Matrix4f at, Kind kind, double f) {
        int n = 5;
        for (int i = 0; i < n * n * n; i++) { // куб рассыпается на кубики
            double x = i % n - 2, y = i / n % n - 2, z = i / (n * n) - 2, go = (1 - (1 - f) * (1 - f)) * (2 + 3.5 * hash(i, 3)), size = (1.35 * (1 - .8 * f)) / 2;
            boolean jet = kind == Kind.RUBBER && i % 3 != 0; // резину прорвало вверх: чакра бьёт столбом
            double side = jet ? .25 : 1, up = jet ? 9 * go * hash(i, 5) : 5 * f - 26 * f * f;
            double cx = x * 1.4 * side * (1 + go * .7) + (hash(i, 1) - .5) * 5 * go * side, cy = y * 1.4 * (1 + go * .5) + up, cz = z * 1.4 * side * (1 + go * .7) + (hash(i, 2) - .5) * 5 * go * side;
            for (int s = 0; s < 6; s++) box(vc, at, cx - size, cy - size, cz - size, cx + size, cy + size, cz + size, s, argb(1, dim(i % 3 == 0 ? kind.wall : FLOW[i % 7 % 4], SHADE[s])));
        }
    }

    private static int id(int i, int j, int k, int n, int span) {
        return ((i + n + 1) * span + j + n + 1) * span + k + n + 1;
    }

    private static boolean faces(Matrix4f at, double[] lo, double[] hi, int s) {
        int[] d = SIDES[s];
        Vector3f p = at.transformPosition(new Vector3f((float) (d[0] > 0 ? hi[0] : lo[0]), (float) (d[1] > 0 ? hi[1] : lo[1]), (float) (d[2] > 0 ? hi[2] : lo[2])));
        return at.transformDirection(new Vector3f(d[0], d[1], d[2])).dot(p) < 0;
    }

    private static void box(VertexConsumer vc, Matrix4f at, double[] lo, double[] hi, int s, int c) {
        box(vc, at, lo[0], lo[1], lo[2], hi[0], hi[1], hi[2], s, c);
    }

    /** Стенка повёрнута к камере. */
    private static boolean faces(Matrix4f at, int s, double w) {
        int[] d = SIDES[s];
        Vector3f p = at.transformPosition(new Vector3f((float) (d[0] * w), (float) (d[1] * w), (float) (d[2] * w)));
        return at.transformDirection(new Vector3f(d[0], d[1], d[2])).dot(p) < 0;
    }

    private static int dim(int c, double k) {
        int r = 0;
        for (int s = 0; s < 24; s += 8) r |= (int) Math.min(255, (c >> s & 255) * k) << s;
        return r;
    }

    private static final int[][][] CORNERS = {{{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}}, {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}}, {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
            {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}}, {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}}, {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}}};

    private static void box(VertexConsumer vc, Matrix4f at, double x0, double y0, double z0, double x1, double y1, double z1, int s, int c) {
        if (c >>> 24 == 0) return;
        for (int[] q : CORNERS[s]) {
            Vector3f p = at.transformPosition(new Vector3f((float) (q[0] == 0 ? x0 : x1), (float) (q[1] == 0 ? y0 : y1), (float) (q[2] == 0 ? z0 : z1)));
            vc.addVertex(p.x, p.y, p.z).setColor(c);
        }
    }
}
