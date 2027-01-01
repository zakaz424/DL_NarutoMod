package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.argb;
import static net.chakrajutsu.client.ChakraPixels.floor;
import static net.chakrajutsu.client.ChakraPixels.hash;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Водяной шарик для тренировки к Расенгану: резина с водой из вокселей. До трёх вращений сразу; у каждого свой пояс штрихов
 * (светлая голова бежит туда, куда крутится вода, за ней тает хвост) и свой бугор на боку. Классов игры здесь нет.
 */
final class WaterBallShapes {
    /** Радиус в пикселях скина и сторона вокселя. */
    static final double R = 3.3, CELL = .5;
    private static final int N = 9;
    /** Оси трёх вращений и места их бугров: вправо, влево, вверх и вперёд. */
    private static final double[][] AXIS = {{0, 1, 0}, unit(.95, .1, .3), unit(-.45, .5, .75)}, BUMP = {unit(1, .1, .25), unit(-1, .25, .1), unit(-.1, 1, -.35)};
    private static final int[] WATER = {0x1C5FB4, 0x2F86DC, 0x58B4F4, 0xA6E2FF, 0xF2FDFF};
    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final double[] SHADE = {.8, .8, 1.08, .58, .9, .9};

    private WaterBallShapes() {}

    private static double[] unit(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / l, y / l, z / l};
    }

    /** Насколько раздут бок в направлении n: 0…1. */
    static double bump(double x, double y, double z, float[] power) {
        double b = 0;
        for (int i = 0; i < 3; i++) {
            double d = x * BUMP[i][0] + y * BUMP[i][1] + z * BUMP[i][2];
            d = Math.max(0, Math.min(1, (d - .52) * 2.4));
            b = Math.max(b, power[i] * d * d * (3 - 2 * d));
        }
        return b;
    }

    /** Цвет воды в направлении n. power — силы вращений 0…1, turn — сколько оборотов сделало каждое (знак — сторона). */
    static int water(double x, double y, double z, float[] power, float[] turn) {
        double v = .9 + .9 * y;
        for (int i = 0; i < 3; i++) {
            if (power[i] < .03) continue;
            double[] a = AXIS[i], e = i == 0 ? unit(1, 0, 0) : unit(0, a[2], -a[1]);
            double h = x * a[0] + y * a[1] + z * a[2];
            if (Math.abs(h) > (i == 0 ? .69 : .41)) continue;
            double fx = a[1] * e[2] - a[2] * e[1], fy = a[2] * e[0] - a[0] * e[2], fz = a[0] * e[1] - a[1] * e[0];
            int row = floor(h * 3.6 + .5);
            double q = Math.atan2(x * fx + y * fy + z * fz, x * e[0] + y * e[1] + z * e[2]) / TAU * 2 + hash(row, i) - turn[i] * 2;
            q -= Math.floor(q);
            if (turn[i] < 0) q = 1 - q;
            double tail = (q - .5) / .5; // голова впереди, хвост сзади
            if (tail > 0) v = Math.max(v, 1 + 3.4 * tail * (.45 + .55 * power[i]));
        }
        v += .8 * bump(x, y, z, power);
        return WATER[Math.max(0, Math.min(4, (int) Math.round(v)))];
    }

    /** at — середина шарика, оси по руке, мерка — пиксель скина; burst — 0 цел, дальше 0…1 разлетаются брызги. */
    static void ball(VertexConsumer vc, Matrix4f at, float[] power, float[] turn, double burst, double light) {
        if (burst > 0) {
            splash(vc, at, burst, light);
            return;
        }
        boolean[] full = new boolean[(2 * N + 2) * (2 * N + 2) * (2 * N + 2)];
        for (int i = -N; i < N; i++) for (int j = -N; j < N; j++) for (int k = -N; k < N; k++) {
            double x = (i + .5) * CELL, y = (j + .5) * CELL, z = (k + .5) * CELL, r = Math.sqrt(x * x + y * y + z * z);
            double cube = Math.pow(Math.pow(Math.abs(x), 2.6) + Math.pow(Math.abs(y), 2.6) + Math.pow(Math.abs(z), 2.6), 1 / 2.6);
            full[id(i, j, k)] = cube < R + 1.9 * bump(x / r, y / r, z / r, power);
        }
        for (int i = -N; i < N; i++) for (int j = -N; j < N; j++) for (int k = -N; k < N; k++) {
            if (!full[id(i, j, k)]) continue;
            int c = 0;
            for (int s = 0; s < 6; s++) {
                int[] d = SIDES[s];
                if (full[id(i + d[0], j + d[1], k + d[2])]) continue;
                if (c == 0) {
                    double x = i + .5, y = j + .5, z = k + .5, r = Math.sqrt(x * x + y * y + z * z);
                    c = water(x / r, y / r, z / r, power, turn);
                }
                side(vc, at, i * CELL, j * CELL, k * CELL, CELL, s, argb(1, dim(c, SHADE[s] * light)));
            }
        }
        for (int s = 0; s < 6; s++) side(vc, at, -.5, -R - .9, -.5, 1, s, argb(1, dim(0x1C5FB4, SHADE[s] * light))); // узелок
    }

    private static void splash(VertexConsumer vc, Matrix4f at, double f, double light) {
        for (int i = 0; i < 90; i++) {
            double a = hash(i, 1) * TAU, h = hash(i, 2) * 2 - 1, w = Math.sqrt(1 - h * h), d = R * .8 + (5 + 13 * hash(i, 3)) * (1 - (1 - f) * (1 - f)), g = 26 * f * f;
            boolean rubber = i % 11 == 0;
            double size = (rubber ? 1.2 : .5 + .9 * hash(i, 4)) * (1 - .75 * f);
            int c = rubber ? 0x1C5FB4 : WATER[1 + i % 4];
            for (int s = 0; s < 6; s++) side(vc, at, Math.cos(a) * w * d, h * d + 4 * f - g, Math.sin(a) * w * d, size, s, argb(1, dim(c, SHADE[s] * light)));
        }
    }

    private static int id(int i, int j, int k) {
        int w = 2 * N + 2;
        return ((i + N + 1) * w + j + N + 1) * w + k + N + 1;
    }

    private static int dim(int c, double k) {
        int r = 0;
        for (int s = 0; s < 24; s += 8) r |= (int) Math.min(255, (c >> s & 255) * k) << s;
        return r;
    }

    private static final int[][][] CORNERS = {{{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}}, {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}}, {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
            {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}}, {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}}, {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}}};

    private static void side(VertexConsumer vc, Matrix4f at, double x, double y, double z, double w, int s, int c) {
        for (int[] q : CORNERS[s]) {
            Vector3f p = at.transformPosition(new Vector3f((float) (x + q[0] * w), (float) (y + q[1] * w), (float) (z + q[2] * w)));
            vc.addVertex(p.x, p.y, p.z).setColor(c);
        }
    }
}
