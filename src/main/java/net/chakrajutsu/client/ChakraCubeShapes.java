package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.argb;
import static net.chakrajutsu.client.ChakraPixels.hash;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Куб чакры для тренировки к Расенгану (хозяин 01.01: прямо кубик, движение внутри вокселями, не вода). Оболочку меняет Shell. Стенки ровные и прозрачные, внутри до трёх вихрей из вокселей
 * по сетке: светлая голова бежит туда, куда крутится чакра, за ней тает хвост. Сильный вихрь выдавливает свою стенку ступенькой.
 * Камера в начале координат. Классов игры здесь нет.
 */
final class ChakraCubeShapes {
    /** Полуширина куба в клетках и клетка в пикселях скина. */
    static final int HALF = 8;
    static final double CELL = .42;
    private static final int[] FLOW = {0x2E78F0, 0x4FB0FF, 0xA4E4FF, 0xFFFFFF};

    /** Оболочка: цвета задних стенок, передних и рёбер, прозрачность задних и передних, толщина ребра в клетках, насколько поддаётся стенка. */
    record Shell(int back, int wall, int rim, double backAlpha, double wallAlpha, double edge, double give) {}

    /** Тугая резина: толстые рёбра, стенка еле поддаётся. Воздушный шарик: тонкий, раздувается сильно. */
    static final Shell RUBBER = new Shell(0x5A1712, 0xE0573A, 0xC8402C, .72, .1, 1.7, .5), AIR = new Shell(0xE8C860, 0xFFF2B8, 0xFFE58A, .3, .1, .6, 1.25);
    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final double[] SHADE = {.82, .82, 1.06, .62, .92, .92};
    /** Какую стенку выдавливает каждое вращение: вправо, влево, вверх (номера из SIDES). */
    private static final int[] PUSH = {0, 1, 2};

    private ChakraCubeShapes() {}

    /** Яркость вихря в клетке: 0 — пусто, 1…4. Оси вихрей: y, x, z; turn — накопленные обороты, знак — сторона. */
    static int flow(int i, int j, int k, float[] power, float[] turn) {
        double x = i + .5, y = j + .5, z = k + .5;
        int best = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) < 2 ? hash(i, j, k) > .6 ? 3 : 2 : 0; // ядро видно и в покое
        for (int s = 0; s < 3; s++) {
            if (power[s] < .04) continue;
            double h = s == 0 ? y : s == 1 ? x : z, a = s == 0 ? z : s == 1 ? y : x, b = s == 0 ? x : s == 1 ? z : y;
            double others = Math.min(1, power[0] + power[1] + power[2] - power[s]);
            if (Math.abs(h) > 7 - 4.4 * others) continue;
            double r = Math.max(Math.abs(a), Math.abs(b)); // кольца квадратные, по кубу
            if (r < 1 || r > 7.1) continue;
            int ring = (int) r, row = (int) Math.floor(h / 2);
            if ((ring + row & 1) != 0) continue;
            double q = Math.atan2(a, b) / TAU + .13 * ring * Math.signum(turn[s]) * -1 + hash(row, s) - turn[s] * (1.25 - .08 * ring);
            q -= Math.floor(q);
            if (turn[s] < 0) q = 1 - q;
            double tail = (q - .5 + .2 * power[s]) / (.5 + .2 * power[s]);
            if (tail > 0) best = Math.max(best, tail > .9 ? 4 : tail > .68 ? 3 : tail > .36 ? 2 : 1);
        }
        return best;
    }

    /**
     * solid — непрозрачное (пишет глубину), clear — стенки поверх. at — середина куба, y вверх, мерка — пиксель скина; чакра светится сама, освещение мира не нужно; shell — оболочка; power — силы вращений 0…1;
     * burst — 0 цел, дальше 0…1 куб разлетается.
     */
    static void cube(VertexConsumer solid, VertexConsumer clear, Matrix4f at, Shell shell, float[] power, float[] turn, double burst) {
        if (burst > 0) {
            splash(solid, at, shell, burst);
            return;
        }
        double w = HALF * CELL, t = .04, e0 = shell.edge * CELL;
        for (int s = 0; s < 6; s++) if (!faces(at, s, w)) box(clear, at, -w, -w, -w, w, w, w, s, argb(shell.backAlpha, dim(shell.back, SHADE[s])));
        int n = HALF - 1, span = 2 * n + 2;
        int[] v = new int[span * span * span];
        for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) for (int k = -n; k < n; k++) v[id(i, j, k, n, span)] = flow(i, j, k, power, turn);
        for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) for (int k = -n; k < n; k++) {
            int c = v[id(i, j, k, n, span)];
            if (c == 0) continue;
            for (int s = 0; s < 6; s++) {
                int[] d = SIDES[s];
                if (v[id(i + d[0], j + d[1], k + d[2], n, span)] != 0) continue;
                box(solid, at, i * CELL, j * CELL, k * CELL, (i + 1) * CELL, (j + 1) * CELL, (k + 1) * CELL, s, argb(1, dim(FLOW[c - 1], SHADE[s])));
            }
        }
        for (int e = 0; e < 12; e++) { // рёбра
            int axis = e / 4, p = (e & 1) * 2 - 1, q = (e >> 1 & 1) * 2 - 1;
            double[] a = new double[3], b = new double[3];
            a[axis] = -w - t;
            b[axis] = w + t;
            int o = (axis + 1) % 3, u = (axis + 2) % 3;
            a[o] = p < 0 ? -w - t : w - e0;
            b[o] = p < 0 ? -w + e0 : w + t;
            a[u] = q < 0 ? -w - t : w - e0;
            b[u] = q < 0 ? -w + e0 : w + t;
            for (int s = 0; s < 6; s++) if (s / 2 != axis && faces(at, s, w)) box(clear, at, a[0], a[1], a[2], b[0], b[1], b[2], s, argb(SIDES[s][o] == p || SIDES[s][u] == q ? .95 : 0, dim(shell.rim, SHADE[s])));
        }
        for (int s = 0; s < 6; s++) if (faces(at, s, w)) box(clear, at, -w, -w, -w, w, w, w, s, argb(shell.wallAlpha, dim(shell.wall, SHADE[s])));
        for (int i = 0; i < 3; i++) { // выдавленная стенка: две ступеньки
            double out = Math.round(power[i] * 4 * shell.give) * CELL;
            int[] d = SIDES[PUSH[i]];
            for (int step = 0; step < 2; step++) {
                double h = step == 0 ? Math.ceil(out) / 2 : out, side = step == 0 ? 2.5 : 1.5, from = step == 0 ? .06 : Math.ceil(out) / 2;
                if (h <= from) continue;
                double[] a = new double[3], b = new double[3];
                for (int q = 0; q < 3; q++) {
                    a[q] = d[q] == 0 ? -side : d[q] > 0 ? w + from : -w - h;
                    b[q] = d[q] == 0 ? side : d[q] > 0 ? w + h : -w - from;
                }
                for (int s = 0; s < 6; s++) box(solid, at, a[0], a[1], a[2], b[0], b[1], b[2], s, argb(1, dim(shell.rim, (step == 0 ? 1 : 1.18) * SHADE[s])));
            }
        }
    }

    private static void splash(VertexConsumer vc, Matrix4f at, Shell shell, double f) {
        int n = 5;
        for (int i = 0; i < n * n * n; i++) { // куб рассыпается на кубики
            double x = i % n - 2, y = i / n % n - 2, z = i / (n * n) - 2, go = (1 - (1 - f) * (1 - f)) * (2 + 3.5 * hash(i, 3)), size = (1.35 * (1 - .8 * f)) / 2;
            double cx = x * 1.4 * (1 + go * .7) + (hash(i, 1) - .5) * 5 * go, cy = y * 1.4 * (1 + go * .5) + 5 * f - 26 * f * f, cz = z * 1.4 * (1 + go * .7) + (hash(i, 2) - .5) * 5 * go;
            for (int s = 0; s < 6; s++) box(vc, at, cx - size, cy - size, cz - size, cx + size, cy + size, cz + size, s, argb(1, dim(i % 3 == 0 ? shell.rim : FLOW[i % 7 % 4], SHADE[s])));
        }
    }

    private static int id(int i, int j, int k, int n, int span) {
        return ((i + n + 1) * span + j + n + 1) * span + k + n + 1;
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
