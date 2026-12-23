package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.chakrajutsu.client.ChakraPixels.Cache;
import net.chakrajutsu.client.ChakraPixels.Grid;
import org.joml.Vector3f;

import static net.chakrajutsu.client.ChakraPixels.*;

/**
 * Покров чакры на всём теле (утверждён хозяином 23.12, образец preview-chakra-fx/index.html): синий, из сплошных пикселей размером с пиксель скина,
 * со светлой кромкой и ореолом; позади второй, тусклый слой; стихия — по форме, цветной только акцент. Чакру сносит настоящим движением игрока:
 * шаг — вбок, со следом и кусками; бег, рывок, прыжок и падение вытягивают её в пламя свечи. Камера — в начале координат.
 */
final class BodyAura {
    private static final int GW = 88, GH = 70, GX = 44, GY = 4;
    private static final double[][] ROCK = rock(340, 51, 395, 76, 445, 95, 473, 137, 456, 185, 456, 212, 430, 223, 385, 233, 318, 222, 283, 195, 281, 95);
    private static final int[] FACET_CODE = {FACE_DARK, FACE_LIGHT, STEP, FACE_DARK};
    private static final double[][][] FACET = {rock(340, 51, 395, 76, 445, 95, 473, 137, 457, 184, 432, 148, 404, 126, 376, 92),
            rock(340, 51, 376, 92, 371, 122, 338, 150, 312, 168, 283, 186, 282, 150, 312, 118, 334, 84),
            rock(371, 122, 404, 126, 432, 148, 438, 160, 418, 178, 388, 198, 352, 198, 318, 192, 312, 168, 338, 150),
            rock(418, 178, 438, 160, 457, 184, 456, 212, 430, 223, 388, 198)};
    private static final double[][][] SHARD = {{{-1.15, -.1}, {-.25, -.95}, {.95, -.7}, {.7, .25}, {-.1, 1.15}}, {{-1.2, .55}, {-.75, -.6}, {.2, -1}, {1.2, -.35}, {.45, .6}}};
    /** Откуда лопается камень. */
    private static final double[][] SEEDS = {{-7, 33}, {4, 35}, {9, 25}, {-9, 20}, {1, 21}, {8, 12}, {-6, 8}, {2, 3}};

    private BodyAura() {}

    private static double[][] rock(int... p) {
        double[][] out = new double[p.length / 2][];
        for (int i = 0; i < out.length; i++) out[i] = new double[]{(p[i * 2] - 374) * .25, (234 - p[i * 2 + 1]) * .25};
        return out;
    }

    // ------------------------------------------------------------------ силуэт

    private record Key(int nature, int strength, int beat, int run, int side, boolean back) {}

    /** Сетка покрова и след за ним (null — стоит). */
    private record Shape(Grid body, Grid trail) {}

    private static final Cache<Key, Shape> SHAPES = new Cache<>(64);

    private static Shape build(Key k) {
        double s = k.strength / 16.0, t = k.beat / BEAT + (k.back ? 3.3 : 0), run = k.run / 8.0;
        Grid g = raster(k.nature, s, t, run);
        return k.side == 0 ? new Shape(g, null) : drift(g, k.nature, k.side / 8.0, t);
    }

    /** Язык пламени: круглый низ, вогнутый изогнутый кончик. */
    private static void lick(Grid g, int v, double cx, double y0, double w, double H, double lean, double t, int seed, double k) {
        for (int y = 0; y < H; y++) {
            double u = y / H, m = (u - .34) / .66, r = u < .34 ? Math.sqrt(1 - Math.pow((.34 - u) / .34, 2)) : Math.pow(1 - m, .92) * (1 + .18 * Math.sin(m * Math.PI));
            double c = cx + lean * Math.pow(u, 1.8) + Math.sin(t * 5.2 + seed * 2.3 - u * 4.5) * 2.6 * u * u;
            int Y = round((y0 + y) * k);
            for (int x = round((c - w * r) * k); x <= round((c + w * r) * k); x++) if (ok(x, Y) && g.get(x, Y) < v) g.set(x, Y, v);
        }
    }

    private static boolean ok(int x, int y) {
        return Math.abs(x) < GX - 4 && y >= 0 && y < GH - GY - 4;
    }

    private static void set(Grid g, double x, int y, int v) {
        int X = round(x);
        if (ok(X, y)) g.set(X, y, v);
    }

    private static Grid raster(int e, double s, double t, double run) {
        Grid g = new Grid(GW, GH, GX, GY);
        boolean runs = run > .5;
        double z = .88 + .12 * s, base = lerp(run, 39, 43 + 2.5 * Math.sin(t * 9)) * z;
        if (e == FIRE) {
            double[][] stand = {{0, -.5, 12.8, 44, 1.6 * Math.sin(t * 1.3)}, {-7, 1.5, 6.6, 32, -2}, {7, 1.5, 6.6, 35, 2}},
                    fly = {{0, 0, 12.8, 45, 0}, {-6, 2, 6.6, 31, -2}, {6, 2, 6.6, 34, 2}};
            for (int v = 1; v <= 2; v++) for (int i = 0; i < 3; i++) {
                double[] a = new double[5];
                for (int j = 0; j < 5; j++) a[j] = lerp(run, stand[i][j], fly[i][j]);
                int n = i + 1;
                lick(g, v, a[0], a[1], a[2] * z, a[3] * z * (1 + .05 * Math.sin(t * (4 + n) + n * 2)), a[4], t + v * .3, n, v == 1 ? 1 : .62);
            }
        } else if (e == EARTH) {
            for (int y = 0; y < 50; y++) for (int x = -20; x < 20; x++) {
                double Y = (y + .5) / (.86 * (1 + .1 * run) * z), u = Math.min(1, Y / 46), X = (x + .5) / (.52 * z * (1 - run * .62 * Math.max(0, u - .35) / .65));
                if (!inside(ROCK, X, Y)) continue;
                int v = FILL;
                for (int i = 0; i < FACET.length; i++) if (inside(FACET[i], X, Y)) {
                    v = FACET_CODE[i];
                    break;
                }
                g.set(x, y, v);
            }
            g.edges();
        } else {
            double H = e == WIND ? base * 1.2 : base;
            int beat = floor(t * 8);
            for (int y = 0; y < H; y++) {
                double u = (y + .5) / H, hump = Math.sin(Math.PI * u);
                double egg = 14.6 * Math.pow(Math.max(0, Math.sin(Math.PI * Math.min(1, u * .93 + .07))), .62) * (.7 + .3 * u) * (1 + .03 * Math.sin(t * 2));
                double flame = 14 * (u < .3 ? .55 + .45 * Math.sin(u / .3 * Math.PI / 2) : Math.pow(Math.max(0, 1 - (u - .3) / .7), .8) * (1 + .12 * Math.sin(t * 11 - u * 7) * u));
                double c = run * Math.sin(t * 10 - u * 5) * 2.2 * u * u, w = lerp(run, egg, flame) * z;
                if (e == WIND) {
                    w = (u < .34 ? 6.5 + 8 * Math.sin(u / .34 * Math.PI / 2) : 14.5 * Math.pow(1 - (u - .34) / .66, 1.02)) * z;
                    c *= .6;
                }
                for (int side = -1; side <= 1; side += 2) {
                    double W = w;
                    if (e == WATER) W += lerp(run, 1.7, 2.3) * Math.sin(y * .42 - t * (runs ? 8 : 3) + side) * Math.sqrt(Math.max(0, hump));
                    if (e == BOLT && u < .93) {
                        double f = (y + 2) % 6 / 6.0;
                        W += (f < .75 ? f / .75 : (1 - f) / .25) * (3.2 + 2.6 * hash(side, beat, (y + 2) / 6)) * (.5 + .5 * hump) - 1.3;
                    }
                    if (e == WIND) {
                        double b = (y - t * (runs ? 20 : 12)) / 6;
                        W += 1.9 * (b - Math.floor(b)) * (1 - u);
                    }
                    for (int q = 0; q < round(W); q++) {
                        int v = FILL;
                        if (e == WIND) {
                            double b = (y + .02 * q * q - t * (runs ? 20 : 12)) / 6, r = b - Math.floor(b);
                            v = r < .18 ? EDGE : r < .5 ? STEP : FILL;
                        }
                        set(g, side > 0 ? q + c : c - q - 1, y, v);
                    }
                }
            }
            if (e == BOLT && !runs) for (int i = -1; i <= 1; i++) for (int j = 0; j < 5 + 3 * hash(i, beat); j++) for (int q = 0; q < 5 - j * .7; q++) {
                set(g, i * 5.5 - 2.5 + q + j * .35, round(H) - 3 - Math.abs(i) * 2 + j, FILL);
            }
        }
        if (runs && e != EARTH) { // на бегу от верха отрывается кусочек: капля, язычок, искра
            double c = t * 1.7, f = c - Math.floor(c), w = 2.4 * (1 - f), X = Math.sin(Math.floor(c)) * 2;
            int y = round((e == WIND ? 52 : e == FIRE ? 47 : 43) * z + 2 + f * 8);
            if (w > .7) {
                if (e == BOLT) for (int j = 0; j < 5; j++) set(g, X + (j < 2 ? j : j == 2 ? 0 : j - 3), y + j, FILL);
                else for (int j = -2; j <= 2; j++) {
                    double k = w * (1 - Math.abs(j) / 3.0);
                    for (double x = -k; x < k; x++) set(g, X + x, y + j, FILL);
                }
            }
        }
        g.rim();
        g.halo(3, 0);
        return g;
    }

    /** Рисунок заднего края у каждой стихии, 0…1. */
    private static double wave(int e, double y, double t) {
        switch (e) {
            case BOLT -> {
                int n = floor(y / 6);
                double f = y / 6 - n;
                return (f < .7 ? f / .7 : (1 - f) / .3) * (.45 + .55 * hash(n, floor(t * 8)));
            }
            case EARTH -> { return hash(floor(y / 6), floor(t * 2.5)); }
            case WIND -> {
                double b = y / 7 - t * 2.2;
                return .25 + .75 * (b - Math.floor(b));
            }
            case WATER -> { return .5 + .5 * Math.sin(y * .36 - t * 5); }
            default -> {
                double b = y / (e == FIRE ? 11 : 14) - t * (e == FIRE ? 1.5 : 1.1), r = b - Math.floor(b);
                return r < .72 ? Math.pow(r / .72, 1.4) : 1 - (r - .72) / .28;
            }
        }
    }

    /** Покров снесло вбок: v — ход −1…1 вправо по экрану. Задний край вытянут, от него отрываются куски, дальше гаснет след. */
    private static Shape drift(Grid from, int e, double v, double t) {
        Grid g = new Grid(GW, GH, GX, GY), trail = new Grid(GW, GH, GX, GY);
        double a = Math.abs(v);
        int dir = v > 0 ? -1 : 1, H = 0;
        for (int y = 0; y < GH - GY; y++) for (int x = -39; x < 40; x++) if (Grid.solid(from.get(x, y))) H = y + 1;
        if (H == 0) return new Shape(from, null);
        double[] ext = new double[H];
        for (int y = 0; y < H; y++) {
            double u = (e == EARTH ? y / 6 * 6 : y) / (double) H, shift = dir * a * 5.5 * Math.pow(u, 1.8);
            int E = 0;
            for (int x = 0; x < 39; x++) if (Grid.solid(from.get(dir > 0 ? x : -x - 1, y))) E = x + 1;
            double add = a * (2.5 * Math.pow(Math.max(0, Math.sin(Math.PI * u)), .6)
                    + 5 * wave(e, e == EARTH ? y / 6 * 6 : y, t) * Math.sqrt(Math.max(0, Math.sin(Math.PI * Math.min(1, u * .9 + .06)))));
            double k = E > 0 ? (E + add) / E : 1;
            ext[y] = E + add + Math.abs(shift);
            for (int x = -39; x < 40; x++) {
                double q = x + .5 - shift;
                int X = floor(q / (q * dir > 0 ? k : 1 - .06 * a));
                if (Math.abs(X) >= 40) continue;
                int c = from.get(X, y);
                if (Grid.solid(c) && ok(x, y)) g.set(x, y, c == RIM ? FILL : c);
            }
        }
        for (int i = 0; i < (e == EARTH ? 1 : 3); i++) piece(g, e, i, a, dir, H, ext, t);
        g.rim();
        for (int y = 1; y < H - 1; y++) {
            if (e == WIND && Math.floorMod(y + floor(t * 9), 4) == 0) continue;
            int Y = e == EARTH ? y / 4 * 4 : y;
            double n = e == EARTH ? hash(y / 4, floor(t * 2.5), 3) : e == BOLT ? wave(e, y + 3, t + .4) : .5 + .28 * Math.sin(y * .45 - t * 6) + .22 * Math.sin(y * .17 + t * 3.1);
            double L = a * (4 + 15 * n) * Math.sqrt(Math.max(0, Math.sin(Math.PI * Math.min(1, Y / (double) H * .92 + .06))));
            for (int q = 0; q < L; q++) {
                int x = dir > 0 ? floor(ext[y]) + q : -floor(ext[y]) - q - 1;
                double r = q / Math.max(L, 6);
                if (ok(x, y) && g.get(x, y) == 0) trail.set(x, y, r < .34 ? 1 : r < .68 ? 2 : 3);
            }
        }
        g.halo(3, 0);
        return new Shape(g, trail);
    }

    /** Кусок, оторвавшийся от заднего края: капля, язычок, серп, искра; у камня — крупный падающий осколок. */
    private static void piece(Grid g, int e, int i, double a, int dir, int H, double[] ext, double t) {
        boolean rock = e == EARTH;
        double c = t * (rock ? .75 : 1.15) + i / 3.0, f = c - Math.floor(c);
        int q = floor(c) * 3 + i, y0 = Math.min(H - 1, round(H * (.2 + .62 * hash(q, 5))));
        double w = (rock ? 11.5 * (1 - f * .5) : 3.9 * Math.pow(1 - f * .85, .8)) * Math.min(1, a * 1.4);
        if (w < .8 || a < .2) return;
        int X = round(dir * (ext[y0] + (f < .12 ? -1 : 3) + f * 15)), Y = y0 + round(rock ? 3 * f - 7 * f * f : f * 5);
        if (e == BOLT) {
            for (int j = 0; j < round(w * 1.8); j++) {
                int z = j % 4, h = z < 2 ? z : 4 - z;
                set(g, X + dir * j, Y + h, FILL);
                set(g, X + dir * j, Y + h + 1, FILL);
            }
        } else if (rock) {
            shard(g, q % 3 != 0 ? SHARD[0] : SHARD[1], w / 2, (q & 1) != 0 ? -1 : 1, X + dir * 3, Y);
        } else if (e == WIND) {
            for (int j = 0; j < w * 2.6; j++) {
                int h = round(j / 3.2 * (j / 3.2) * .4);
                set(g, X + dir * j, Y + h, FILL);
                if (j > 1 && j < w * 1.7) set(g, X + dir * j, Y + h + 1, FILL);
            }
        } else {
            for (int j = -2; j <= 2; j++) {
                double m = w * (1 - Math.abs(j) / 2.4) * (e == WATER ? .85 : 1.15);
                for (double x = -m * .7; x < m * 1.2; x++) set(g, X + dir * round(x), Y + j + (e == FIRE ? round(x * .35) : 0), FILL);
            }
        }
    }

    private static void shard(Grid g, double[][] form, double size, int mirror, int X, int Y) {
        for (int y = -8; y <= 8; y++) for (int x = -8; x <= 8; x++) {
            if (!inside(form, (x + .01) / size, (y + .01) / size)) continue;
            double k = x * .9 + y * .45;
            set(g, X + x * mirror, Y + y, k > 1 ? FACE_DARK : k > 0 ? EDGE : FACE_LIGHT);
        }
    }

    // ------------------------------------------------------------------ в мире

    /** Плоскость покрова: ступни, вверх вдоль тела, вбок по экрану, к камере; снос верха назад и вбок. */
    private static final class Plane {
        final Vector3f feet, up, right, fwd, back;
        final float px;
        private final float[] bend = new float[80];
        private float lean;

        Plane(Vector3f feet, Vector3f head, Vector3f cameraUp, Vector3f back, int e, double t) {
            this.feet = feet;
            up = new Vector3f(head).sub(feet);
            float tall = up.length();
            px = tall / 32f;
            up.normalize();
            Vector3f z = new Vector3f(feet).lerp(head, .5f).negate().normalize();
            up.fma(Math.abs(up.dot(z)) * 1.1f, cameraUp).normalize(); // сверху плоскость наклоняется к камере и не сжимается в линию
            right = new Vector3f(up).cross(z);
            if (right.lengthSquared() < 1.0E-6f) right.set(1f, 0f, 0f);
            right.normalize();
            fwd = new Vector3f(right).cross(up);
            this.back = back;
            for (int y = 0; y < bend.length; y++) bend[y] = (float) bend(e, y - 4, t);
        }

        private static double curve(double y, double t) {
            double u = Math.max(0, y / 40);
            return 15 * Math.pow(u, 1.7) * (1 + .1 * Math.sin(t * 8)) + 2.4 * Math.sin(t * 10 - y * .2) * u;
        }

        /** Камень гнётся уступами, молния — зигзагом, остальное плавно. */
        private static double bend(int e, double y, double t) {
            if (e == EARTH) {
                double q = y / 8, k = Math.floor(q), r = q - k, a = curve(k * 8, t);
                return a + (curve(k * 8 + 8, t) - a) * (r < .6 ? 0 : (r - .6) / .4);
            }
            return curve(y, t) + (e == BOLT ? (Math.abs(y / 5 % 2 - 1) - .5) * 3.4 * Math.max(0, y / 40) : 0);
        }

        Vector3f at(double x, double y, double d, Vector3f into) {
            if (lean != 0f && y > 0) x += lean * Math.pow(y / 40, 1.5);
            double i = Math.max(0, Math.min(bend.length - 1.001, y + 4));
            int n = (int) i;
            float b = (float) lerp(i - n, bend[n], bend[n + 1]);
            return into.set(feet).fma((float) x * px, right).fma((float) y * px, up).fma((float) d * px, fwd).fma(b * px, back);
        }

        void plate(VertexConsumer vc, double x, double y, double w, double h, double d, int color) {
            Vector3f p = new Vector3f();
            vertex(vc, at(x, y + h, d, p), color);
            vertex(vc, at(x + w, y + h, d, p), color);
            vertex(vc, at(x + w, y, d, p), color);
            vertex(vc, at(x, y, d, p), color);
        }

        void sheet(VertexConsumer vc, Grid g, double d, double k, int[] colors) {
            int[] r = g.runs();
            for (int i = 0; i < r.length; i += 4) {
                int c = colors[r[i + 3]];
                if (c != 0) plate(vc, r[i] * k, r[i + 1] * k, r[i + 2] * k, k, d, c);
            }
        }
    }

    /**
     * Покров стихии e. feet и head — ступни и макушка в пространстве камеры, cameraUp — верх экрана; move — ход игрока (блоков за тик, сглажен);
     * s — сила 0…1; far — игрок далеко: без второго слоя, внешнего ореола и искр; since — сколько секунд держит предельную скорость (меньше нуля — нет).
     */
    static void draw(VertexConsumer vc, Vector3f feet, Vector3f head, Vector3f cameraUp, Vector3f move, int e, double s, boolean far, double t, double since) {
        draw(vc, feet, head, cameraUp, move, e, s, far, t, since, false);
    }

    /** bare — покрова на теле нет (заряжен не Бык): видна только комета разгона. */
    static void draw(VertexConsumer vc, Vector3f feet, Vector3f head, Vector3f cameraUp, Vector3f move, int e, double s, boolean far, double t, double since, boolean bare) {
        if (feet.distance(head) < .1f) return;
        double speed = Math.sqrt(move.x * move.x + move.z * move.z + move.y * move.y * .5), run = clamp((speed - .21) / .07), walk = clamp(speed / .2);
        Vector3f back = new Vector3f(move).negate();
        if (speed > 1.0E-4) back.normalize((float) Math.max(run, walk * .3));
        else back.set(0f);
        Plane plane = new Plane(feet, head, cameraUp, back, e, t);
        // Шаг поперёк взгляда сносит рисунок в своей плоскости, бег гнёт весь покров назад.
        double side = speed < .02 ? 0 : Math.max(-1, Math.min(1, move.dot(plane.right) / .2)) * (1 - run);
        double gone = clamp((speed - .35) / .45), b = (.5 + .5 * s) * (1 - gone); // на скорости покров перетекает в комету
        double fast = clamp((speed - .4) / 2);
        if (bare) {
            if (gone > 0) comet(vc, plane, feet, head, new Vector3f(move).negate().normalize(), e, s, gone, fast, clamp((speed - .9) / 2.6), t, since);
            if (fast > 0) rush(vc, plane, move, e, s, fast, t);
            return;
        }
        int beat = floor(t * BEAT), str = round(s * 16), r = round(run * 8), v = round(side * 8);
        Shape shape = SHAPES.get(new Key(e, str, beat, r, v, false), BodyAura::build);
        int[] c = new int[CODES];
        if (shape.trail != null && gone < 1) {
            c[1] = argb(.55 * b, MID);
            c[2] = argb(.36 * b, MID);
            c[3] = argb(.2 * b, MID);
            plane.sheet(vc, shape.trail, -7, 1, c);
        }
        if (e != EARTH && !far && gone < 1) {
            c[FILL] = argb(.18 * b, DEEP);
            c[STEP] = c[EDGE] = argb(.2 * b, DEEP);
            c[RIM] = argb(.32 * b, MID);
            c[HALO] = argb(.15 * b, DEEP);
            c[HALO + 1] = argb(.08 * b, DEEP);
            c[HALO + 2] = argb(.05 * b, DEEP);
            plane.sheet(vc, SHAPES.get(new Key(e, round(s * .9 * 16), beat, r, v, true), BodyAura::build).body, -11, 1.1, c);
        }
        int fill = mix(MID, DEEP, .45);
        c[FILL] = argb(.36 * b, fill);
        c[STEP] = argb(.44 * b, mix(fill, MID, .6));
        c[RIM] = argb(b, mix(MID, HOT, .6));
        c[EDGE] = argb(.5 * b, mix(MID, HOT, .3));
        c[FACE_LIGHT] = argb(.44 * b, mix(MID, HOT, .2));
        c[FACE_DARK] = argb(.44 * b, DEEP);
        c[HALO] = argb(.42 * b, MID);
        c[HALO + 1] = far ? 0 : argb(.3 * b, DEEP);
        c[HALO + 2] = far ? 0 : argb(.15 * b, DEEP);
        if (gone >= 1 || e == EARTH && gone > .5) {
            // весь покров уже в комете
        } else if (e == EARTH) {
            crack(vc, plane, shape.body, s, t, c);
            if (r > 4) fallen(vc, plane, s, floor(t * BEAT) / BEAT, c);
        } else plane.sheet(vc, shape.body, -5, 1, c);
        plane.lean = (float) (-side * 6);
        if (!far || e == BOLT) accent(vc, plane, e, s, t, r > 4);
        if (gone > 0) comet(vc, plane, feet, head, new Vector3f(move).negate().normalize(), e, s, gone, fast, clamp((speed - .9) / 2.6), t, since);
        if (fast > 0) rush(vc, plane, move, e, s, fast, t);
    }

    // ------------------------------------------------------------------ скорость (хозяин 23.12: капля, на пределе пуля; Дизайн.md, «Чакра на скорости»)

    /** Пиксельные полосы летят мимо тела назад: чем быстрее, тем их больше и они длиннее; каждая третья — цвета стихии. */
    private static void rush(VertexConsumer vc, Plane p, Vector3f move, int e, double s, double fast, double t) {
        Vector3f d = new Vector3f(move).negate().normalize(), mid = new Vector3f(p.feet).fma(17 * p.px, p.up), z = new Vector3f(mid).negate().normalize();
        Vector3f side = new Vector3f(d).cross(z);
        if (side.lengthSquared() < 1.0E-4f) side.set(p.up);
        side.normalize();
        Vector3f w = new Vector3f(d).cross(p.up);
        if (w.lengthSquared() < .01f) w.set(p.right);
        w.normalize();
        Vector3f h = new Vector3f(w).cross(d).normalize();
        int n = round(8 + 14 * fast);
        for (int i = 0; i < n; i++) {
            double c = t * (2.2 + 1.2 * hash(i, 1)) + hash(i, 2), f = c - Math.floor(c);
            int q = floor(c);
            double a = hash(i, q) * TAU, r = 9 + 8 * hash(i, q, 3), len = (8 + 34 * fast) * (.5 + .5 * hash(i, q, 4)) * Math.sin(Math.PI * Math.min(1, f + .15)), from = -10 + f * (30 + 40 * fast);
            Vector3f o = new Vector3f(mid).fma((float) (Math.cos(a) * r) * p.px, w).fma((float) (Math.sin(a) * r * 1.35) * p.px, h), sd = new Vector3f(d).cross(new Vector3f(o).negate().normalize());
            if (sd.lengthSquared() < 1.0E-4f) continue;
            sd.normalize();
            int rgb = i % 3 == 0 && e != CHAKRA ? HUE[e][1] : i % 2 == 0 ? HOT : MID;
            double k = (.5 + .5 * s) * (1 - f * .6);
            for (int x = 0; x < len; x++) {
                double u = x / len;
                int jag = e == BOLT ? Math.floorMod(x, 6) < 3 ? 0 : 1 : e == WATER ? round(Math.sin(x * .5 + q)) : e == EARTH ? x / 5 % 2 : 0;
                if (from + x < 15 && Math.abs(new Vector3f(o).sub(mid).dot(side)) < 11 * p.px) continue; // не поверх лица и груди
                strip(vc, p, o, d, sd, from + x, jag, 1, u < .3 && i % 2 == 0 ? 2 : 1, argb(k * (u < .4 ? .95 : u < .7 ? .6 : .3), rgb));
            }
        }
    }

    private record Speed(int e, int beat, int fast, int bullet) {}

    private static final Cache<Speed, int[]> COMETS = new Cache<>(64);
    /** Ступеней разгона: форма кометы считается заново только на новой ступени и на новом кадре анимации. */
    private static final double STEPS = 32;

    /** Длина кометы, с какого места она сужается в хвост. */
    private static int length(double fast, double bullet) { return round(40 + 64 * fast + 22 * bullet); }
    private static double taper(double bullet) { return 26 + 26 * bullet; }

    /** Плоский рисунок кометы носом к y = 0: полосы одного цвета {x, y, длина, что}. */
    private static int[] cometShape(Speed key) {
        int e = key.e, n = length(key.fast / STEPS, key.bullet / STEPS);
        double bullet = key.bullet / STEPS, tq = key.beat / (double) BEAT, from = taper(bullet), r = 17 + 23 * bullet;
        Grid g = new Grid(72, 200, 36, 8);
        for (int y = 0; y < n; y++) {
            // Нос: круглый, а с разгоном — длинный и острый, как у пули.
            double q = clamp((y - from) / (n - from)), sway = Math.sin(tq * 13 - y * .13) * 3 * q * (1 - .6 * bullet);
            double nose = y < r ? Math.pow(1 - Math.pow(Math.max(0, (r - y - .5) / r), 2 - .3 * bullet), .5 + .32 * bullet) : 1;
            double W = (17 - 2.5 * bullet) * nose * Math.pow(1 - q, .72 - .2 * bullet);
            for (int m = -1; m <= 1; m += 2) {
                double yy = e == EARTH ? y / 6 * 6 : y, wild = (wave(e, yy * .8 + (m > 0 ? 5 : 0) - tq * 30, 0) - .35) * (.15 * (1 - bullet) + .85 * Math.min(1, q * 3)) * (1 - .35 * bullet);
                double full = e == EARTH && y > 6 ? W * (1 + .35 * wild) : W * (1 + .55 * wild) + (e == BOLT ? 2.2 * wild : 0);
                boolean split = e == FIRE && q > .45;
                double cutAt = 15 * Math.pow(.55, .72), part = (q - .45) / .55;
                if (split) full = cutAt * 1.2;
                for (int x = 0; x < full; x++) {
                    if (split) { // хвост огня расходится на три языка
                        double at1 = (m > 0 ? x : -x - 1) / cutAt, lick = Math.sin(tq * 9 - y * .2) * .12 * part;
                        boolean in = false;
                        for (int j = -1; j <= 1; j++) {
                            double left = 1 - part / (j == 0 ? 1 : j < 0 ? .72 : .84);
                            in |= left > 0 && Math.abs(at1 - j * (.6 + .15 * part) - lick) < .42 * Math.pow(left, .7);
                        }
                        if (!in) continue;
                    }
                    g.set(round(sway) + (m > 0 ? x : -x - 1), y, q > .5 ? STEP : FILL);
                }
            }
        }
        g.rim();
        g.halo(3, -7);
        return g.runs();
    }

    /**
     * Чакра на скорости: весь игрок внутри одной кометы носом вперёд — на прыжке круглая капля, на пределе острая пуля.
     * d — назад по ходу, k — насколько покров уже перетёк в неё, fast — разгон (длина хвоста), bullet — насколько она уже пуля.
     */
    private static void comet(VertexConsumer vc, Plane p, Vector3f feet, Vector3f head, Vector3f d, int e, double s, double k, double fast, double bullet, double t, double since) {
        float px = p.px;
        Speed key = new Speed(e, floor(t * BEAT), round(fast * STEPS), round(bullet * STEPS));
        fast = key.fast / STEPS;
        bullet = key.bullet / STEPS;
        Vector3f at = new Vector3f(head).lerp(feet, .45f), z = new Vector3f(at).negate().normalize(), side = new Vector3f(d).cross(z);
        if (side.lengthSquared() < .01f) side.set(p.right);
        side.normalize();
        at.fma((float) -(21 + 17 * bullet) * px, d).fma(-5 * px, z);
        int n = length(fast, bullet);
        double from = taper(bullet), turned = Math.abs(d.dot(z)), seen = 1 - .85 * turned * turned; // хвост в сторону глаза не закрывает игрока
        double b = (.5 + .5 * s) * k;
        int fill = mix(MID, DEEP, .45);
        int[] rgb = new int[CODES];
        double[] al = new double[CODES];
        rgb[FILL] = fill; al[FILL] = .4;
        rgb[STEP] = mix(fill, MID, .6); al[STEP] = .44;
        rgb[RIM] = mix(MID, HOT, .6); al[RIM] = 1;
        rgb[HALO] = MID; al[HALO] = .42;
        rgb[HALO + 1] = DEEP; al[HALO + 1] = .3;
        rgb[HALO + 2] = DEEP; al[HALO + 2] = .15;
        if (turned > .5) ring(vc, p, new Vector3f(head).lerp(feet, .45f), z, e, b * clamp((turned - .5) / .35), 17 - 2.5 * bullet, floor(t * BEAT) / (double) BEAT);
        if (since >= 0 && since < .22) { // вспышка: пуля на миг белеет
            double flash = 1 - since / .22;
            rgb[RIM] = mix(rgb[RIM], 0xFFFFFF, flash);
            rgb[FILL] = mix(rgb[FILL], HOT, .75 * flash);
            rgb[STEP] = mix(rgb[STEP], HOT, .75 * flash);
            al[FILL] = al[STEP] = .44 + .25 * flash;
            al[HALO] = .42 + .4 * flash;
        }
        if (since >= 0) shock(vc, p, at, side, d, z, b, since);
        int[] r = COMETS.get(key, BodyAura::cometShape);
        for (int i = 0; i < r.length; i += 4) {
            int y = r[i + 1], v = r[i + 3];
            double far = clamp((y - from) / (n - from));
            int color = argb(al[v] * b * seen * (1 - .6 * Math.floor(far * 5) / 5), rgb[v]);
            if (color >>> 24 >= 4) strip(vc, p, at, side, d, r[i], y, r[i + 2], 1, color);
        }
    }
    /** Хлопок длится столько секунд, слабые дуги потом идут раз в EVERY секунд и живут LIFE. */
    private static final double POP = .75, EVERY = 24 / 14.0, LIFE = .95;

    /** Ударная волна: один сильный хлопок в миг выхода на предел, дальше редкие слабые дуги. Все расходятся от пули наружу. */
    private static void shock(VertexConsumer vc, Plane p, Vector3f nose, Vector3f side, Vector3f d, Vector3f z, double b, double since) {
        for (int i = 0; i < 2; i++) { // хлопок двойной: следом за толстой дугой тонкая
            double f = (since - i * .1) / (POP - i * .1);
            if (f >= 0 && f < 1) burst(vc, p, nose, side, d, z, f, i == 0 ? 36 : 22, i == 0 ? 6 : 2, b * (i == 0 ? 1 : .7));
        }
        if (since < POP) { // осколки света разлетаются от носа
            double f = since / POP, out = 1 - Math.pow(1 - f, 2.5);
            for (int i = 0; i < 22; i++) {
                double turn = hash(i, 11) * TAU, r = 8 + (22 + 26 * hash(i, 12)) * out;
                Vector3f v1 = new Vector3f(side).mul((float) Math.cos(turn)).fma((float) Math.sin(turn), new Vector3f(side).cross(d));
                Vector3f o = new Vector3f(nose).fma((float) (6 + 30 * hash(i, 13) + 34 * f) * p.px, d);
                for (int k = 0; k < (f < .5 ? 3 : 2); k++) {
                    quadAt(vc, new Vector3f(o).fma((float) (r - k) * p.px, v1).fma(k * .8f * p.px, d), d, side, p.px * .55f, argb(b * (1 - f) * (1 - k * .25), i % 3 == 0 ? MID : HOT));
                }
            }
        }
        double calm = since - POP;
        if (calm < 0) return;
        double f = calm % EVERY / LIFE;
        if (f < 1) burst(vc, p, nose, side, d, z, f, 15, 1, b * .42);
    }

    /** Одна волна: сбоку — дуги вдоль боков, вдоль взгляда — круг. f — возраст 0…1, reach — как далеко уйдёт, most — толщина в начале. */
    private static void burst(VertexConsumer vc, Plane p, Vector3f nose, Vector3f side, Vector3f d, Vector3f z, double f, double reach, int most, double b) {
        float px = p.px;
        double turned = Math.abs(d.dot(z)), out = 1 - Math.pow(1 - f, 2.2), a = b * Math.min(1, .5 + f * 8) * Math.pow(1 - f, 1.2);
        int rgb = f < .35 ? HOT : f < .7 ? mix(MID, HOT, .5) : MID, thick = Math.max(1, round(most * (1 - f)));
        if (turned < .85) {
            double off = 4 + reach * out, start = 2 + 16 * f, end = 18 + 12 * Math.min(1, most / 3.0) + (12 + reach) * out, was = -1;
            for (int y = round(start); y < end; y++) {
                double near = clamp((y - start * .6) / 40), x = 14.5 * Math.pow(1 - Math.pow(1 - near, 1.7), .82) + off * (.55 + .45 * clamp((y - start) / 14));
                double tip = Math.min(1, Math.min(y - start + 1, end - y) / 7), fade = a * (tip < .34 ? .35 : tip < .7 ? .7 : 1) * (1 - turned);
                int wide = Math.max(1, round(thick * Math.min(1, tip + .3))), x0 = round(was < 0 ? x : Math.min(was + 1, x)), x1 = round(x) + wide;
                was = round(x);
                for (int m = -1; m <= 1; m += 2) for (int k = x0; k < x1; k++) {
                    quadAt(vc, new Vector3f(nose).fma(y * px, d).fma(m * (k + .5f) * px, side), d, side, px / 2, argb(fade, rgb));
                }
            }
        }
        double force = a * clamp((turned - .5) / .35);
        if (force <= 0) return;
        Vector3f o = new Vector3f(nose).fma((float) (16 + 20 * f) * px, d).fma(5 * px, z), tall = side, wide = new Vector3f(tall).cross(z).normalize();
        Set<Long> cells = new HashSet<>();
        for (int layer = 0; layer < thick * 2; layer++) {
            double R = 16 + reach * .85 * out + layer * .5;
            int m = round(TAU * R / .5);
            for (int j = 0; j < m; j++) {
                double turn = j / (double) m * TAU;
                int x = floor(Math.cos(turn) * R), y = floor(Math.sin(turn) * R);
                if (cells.add((long) x << 32 ^ y & 0xFFFFFFFFL)) quadAt(vc, new Vector3f(o).fma((x + .5f) * px, wide).fma((y + .5f) * px, tall), wide, tall, px * .5f, argb(force * .9, rgb));
            }
        }
    }

    private static void quadAt(VertexConsumer vc, Vector3f o, Vector3f right, Vector3f up, float half, int color) {
        Vector3f q = new Vector3f();
        vertex(vc, q.set(o).fma(-half, right).fma(half, up), color);
        vertex(vc, q.set(o).fma(half, right).fma(half, up), color);
        vertex(vc, q.set(o).fma(half, right).fma(-half, up), color);
        vertex(vc, q.set(o).fma(-half, right).fma(-half, up), color);
    }

    /** Комета, летящая от глаза или в глаз: её сечение — круг с краем стихии вокруг игрока. */
    private static void ring(VertexConsumer vc, Plane p, Vector3f o, Vector3f z, int e, double b, double radius, double t) {
        Vector3f right = new Vector3f(p.up).cross(z).normalize(), up = new Vector3f(z).cross(right);
        o.fma(-6 * p.px, z);
        for (int y = -26; y < 26; y++) for (int x = -26; x < 26; x++) {
            double far = Math.hypot(x + .5, y + .5), a = Math.atan2(y + .5, x + .5) / TAU + .5, R = radius;
            switch (e) {
                case BOLT -> { double f = a * 14 - Math.floor(a * 14); R += (f < .7 ? f / .7 : (1 - f) / .3) * (2 + 3 * hash(floor(a * 14), floor(t * 8))) - 1.5; }
                case WATER -> R += 1.3 * Math.sin(a * TAU * 6 - t * 7);
                case EARTH -> { double f = (a * 7 - Math.floor(a * 7) - .5) * TAU / 7; R = (radius + 1) * Math.cos(Math.PI / 7) / Math.cos(f); }
                case FIRE -> { double f = a * 9 + t * 1.6; R += 2.6 * Math.pow(f - Math.floor(f), 1.5) - .6; }
                case WIND -> { double f = a * 3 - t * 2.4; R += 2.4 * (f - Math.floor(f)) - .8; }
                default -> R += .5 * Math.sin(a * TAU * 3 + t * 4);
            }
            double in = R - far;
            int c = in < -3 ? 0 : in < -2 ? argb(.15 * b, DEEP) : in < -1 ? argb(.3 * b, DEEP) : in < 0 ? argb(.42 * b, MID) : in < 1.05 ? argb(b, mix(MID, HOT, .6)) : argb(.26 * b, mix(MID, DEEP, .45));
            if (c != 0) strip(vc, p, o, right, up, x, y, 1, 1, c);
        }
    }

    private static void strip(VertexConsumer vc, Plane p, Vector3f o, Vector3f d, Vector3f s, double x, double y, double w, double h, int color) {
        Vector3f q = new Vector3f();
        float x0 = (float) x * p.px, x1 = (float) (x + w) * p.px, y0 = (float) y * p.px, y1 = (float) (y + h) * p.px;
        vertex(vc, q.set(o).fma(x0, d).fma(y1, s), color);
        vertex(vc, q.set(o).fma(x1, d).fma(y1, s), color);
        vertex(vc, q.set(o).fma(x1, d).fma(y0, s), color);
        vertex(vc, q.set(o).fma(x0, d).fma(y0, s), color);
    }

    // ------------------------------------------------------------------ камень

    private static final Cache<Integer, byte[]> SPLITS = new Cache<>(16);

    private static double[] seed(int q, int i) {
        return new double[]{SEEDS[i][0] + (hash(q, i) - .5) * 4, SEEDS[i][1] + (hash(q, i, 2) - .5) * 4};
    }

    /** Какому куску принадлежит каждая клетка: к чьей середине она ближе. */
    private static byte[] split(int q) {
        byte[] id = new byte[GW * GH];
        double[][] s = new double[SEEDS.length][];
        for (int i = 0; i < s.length; i++) s[i] = seed(q, i);
        for (int y = 0; y < GH; y++) for (int x = 0; x < GW; x++) {
            double best = 1.0E9;
            for (int i = 0; i < s.length; i++) {
                double far = Math.pow(x - GX - s[i][0], 2) + Math.pow(y - GY - s[i][1], 2);
                if (far < best) {
                    best = far;
                    id[y * GW + x] = (byte) i;
                }
            }
        }
        return id;
    }

    /** Оболочка лопается на куски, в щелях янтарный свет, потом куски смыкаются. */
    private static void crack(VertexConsumer vc, Plane plane, Grid g, double s, double t, int[] colors) {
        double c = t * .34, f = c - Math.floor(c), shut = f < .62 ? 1 : Math.max(0, 1 - (f - .62) / .3);
        double open = (f < .05 ? .4 : f < .1 ? .8 : 1.05 * shut) * (.6 + .4 * s);
        int q = floor(c), hot = HUE[EARTH][0], mid = HUE[EARTH][1];
        byte[] id = SPLITS.get(q, BodyAura::split);
        if (shut > 0) for (int y = 1; y < GH - 1; y++) for (int x = 1; x < GW - 1; x++) {
            int i = y * GW + x;
            if (!Grid.solid(g.g[i]) || g.g[i] == RIM) continue;
            boolean right = id[i + 1] != id[i], top = id[i + GW] != id[i];
            if (!right && !top) continue;
            int X = x - GX, Y = y - GY;
            plane.plate(vc, X + (right ? .55 : 0), Y + (top ? .55 : 0), right ? .9 : 1, top ? .9 : 1, -4.8,
                    argb(.9 * shut, f < .1 ? hot : mix(mid, hot, .35 + .25 * Math.sin(t * 4 + X * .3 + Y * .2))));
        }
        double[][] move = new double[SEEDS.length][];
        for (int i = 0; i < move.length; i++) {
            double[] a = seed(q, i);
            double l = Math.max(.01, Math.hypot(a[0], a[1] - 19));
            move[i] = new double[]{a[0] / l * open, (a[1] - 19) / l * open * .8};
        }
        for (int y = 0; y < GH; y++) for (int x = 0; x < GW; ) {
            int i = y * GW + x, v = g.g[i], from = x++;
            if (v == 0 || colors[v] == 0) continue;
            while (x < GW && g.g[y * GW + x] == v && id[y * GW + x] == id[i]) x++;
            double[] m = move[id[i]];
            plane.plate(vc, from - GX + m[0], y - GY + m[1], x - from, 1, -5, colors[v]);
        }
    }

    /** На бегу от верхушки откалывается крупный осколок, отстаёт и падает. */
    private static void fallen(VertexConsumer vc, Plane plane, double s, double t, int[] colors) {
        double c = t * .75, f = c - Math.floor(c), size = 5.75 * (1 - f * .5) * Math.min(1, .45 + f * 4), alpha = f > .8 ? (1 - f) / .2 : 1;
        int q = floor(c), cy = 20;
        Grid g = new Grid(GW, GH, GX, GY);
        shard(g, q % 3 != 0 ? SHARD[0] : SHARD[1], size, (q & 1) != 0 ? -1 : 1, 0, cy);
        g.rim();
        g.halo(3, 0);
        Vector3f o = plane.at(0, 41 * (.88 + .12 * s), -5, new Vector3f()).fma((float) (26 * f) * plane.px, plane.back)
                .add(0f, (float) (9 * f - 24 * f * f) * plane.px, 0f), p = new Vector3f();
        int[] r = g.runs();
        for (int i = 0; i < r.length; i += 4) {
            int rgb = colors[r[i + 3]];
            if (rgb == 0) continue;
            rgb = argb((rgb >>> 24) / 255.0 * alpha, rgb & 0xFFFFFF);
            float x0 = r[i] * plane.px, x1 = (r[i] + r[i + 2]) * plane.px, y0 = (r[i + 1] - cy) * plane.px, y1 = y0 + plane.px;
            vertex(vc, p.set(o).fma(x0, plane.right).fma(y1, plane.up), rgb);
            vertex(vc, p.set(o).fma(x1, plane.right).fma(y1, plane.up), rgb);
            vertex(vc, p.set(o).fma(x1, plane.right).fma(y0, plane.up), rgb);
            vertex(vc, p.set(o).fma(x0, plane.right).fma(y0, plane.up), rgb);
        }
    }

    // ------------------------------------------------------------------ акцент

    private record Dot(int x, int y, boolean front, int color, int rank) {}

    /** Пиксели акцента: перед телом или за ним, на одной клетке — тот, что важнее. */
    private static final class Dots {
        private final Map<Integer, Dot> map = new HashMap<>();

        void put(double x, double y, double d, int rgb, double alpha, int rank) {
            int X = floor(x), Y = floor(y), key = Y * 1000 + X + 500;
            if (Y < 0) return;
            Dot was = map.get(key);
            if (was == null || rank > was.rank || rank == was.rank && d > 0 && !was.front) map.put(key, new Dot(X, Y, d > 0, argb(alpha, rgb), rank));
        }

        void draw(VertexConsumer vc, Plane plane, double k) {
            List<Dot> all = new ArrayList<>(map.values());
            all.sort(Comparator.comparingInt(Dot::rank));
            for (Dot o : all) plane.plate(vc, o.x * k, o.y * k, k, k, (o.front ? 8 : -8) + o.rank * .15, o.color);
        }
    }

    private static void sparks(Dots D, double t, int n, double speed, double w, double low, double h, int seed, double alpha, int hot, int mid) {
        for (int i = 0; i < n; i++) {
            double c = t * speed + hash(i, seed), f = c - Math.floor(c);
            int q = floor(c);
            double a = hash(i, q, seed) * TAU;
            D.put(Math.cos(a) * w * (.5 + .5 * hash(i, q)), low + h * hash(i, q, 4) * .6 + f * h * .5, Math.sin(a), f < .5 ? hot : mid, (1 - f * .7) * alpha, 1);
        }
    }

    private static void accent(VertexConsumer vc, Plane plane, int e, double s, double t, boolean run) {
        Dots D = new Dots();
        int hot = HUE[e][0], mid = HUE[e][1], deep = HUE[e][2];
        switch (e) {
            case EARTH -> { return; }
            case BOLT -> { // одна-две тонкие дуги обвивают тело, форма меняется 6 раз в секунду
                for (int k = 0; k < (s > .6 ? 2 : 1); k++) {
                    int q = floor(t * 6 + k * .5);
                    double t0 = k * Math.PI + hash(k * 7, q, k) * 2.4 - 1.2, turn = (.4 + .3 * hash(k * 7 + 1, q, k)) * (hash(k * 7 + 2, q, k) < .5 ? -1 : 1);
                    double y0 = 8 + 10 * hash(k * 7 + 3, q, k), up = (13 + 10 * hash(k * 7 + 4, q, k)) * (.7 + .3 * s), r0 = 9 + 2 * hash(k * 7 + 5, q, k);
                    for (int i = 0; i <= 120; i++) {
                        double f = i / 120.0, a = t0 + turn * Math.PI * f, sg = f * 7, th = Math.sin(Math.PI * f), r = r0 + (1 - th) * 5;
                        int j = floor(sg);
                        double jx = lerp(sg - j, hash(j, q, 1 + k), hash(j + 1, q, 1 + k)) - .5, jy = lerp(sg - j, hash(j, q, 2 + k), hash(j + 1, q, 2 + k)) - .5;
                        double x = (Math.cos(a) * r + jx * 6) / .55, y = (y0 + up * f + jy * 6) / .55, d = Math.sin(a);
                        for (int v = -1; v <= 1; v++) for (int u = -1; u <= 1; u++) if (Math.abs(u) + Math.abs(v) <= 1) D.put(x + u, y + v, d, deep, .88, 1);
                        if (th > .2) D.put(x, y, d, hot, 1, 2);
                    }
                }
                D.draw(vc, plane, .55);
                return;
            }
            case WATER -> { // один полупрозрачный завиток
                for (int i = 0; i <= 90; i++) {
                    double f = i / 90.0, a = t * 1.1 + f * TAU * .9, r = (run ? 12.5 : 13.5) - f * (run ? 7 : 4), x = Math.cos(a) * r, y = 5 + f * 27, th = Math.min(1, Math.sin(Math.PI * f) * 1.4);
                    if (th < .15) continue;
                    D.put(x, y, Math.sin(a), mix(mid, hot, .68), .78 * th, 2);
                    D.put(x, y - 1, Math.sin(a), mix(mid, deep, .25), .62 * th, 1);
                }
                sparks(D, t, 4, .45, 14, 5, 34, 3, .8, hot, mid);
            }
            case FIRE -> { // оранжевые язычки и угольки
                for (int i = 0; i < 1 + round(1.6 * s); i++) {
                    double c = t * .95 + hash(i, 8), f = c - Math.floor(c);
                    int q = floor(c);
                    double a = hash(i, q) * TAU, x0 = Math.cos(a) * 9.5, y0 = 6 + 12 * hash(i, q, 2) + f * 7, H = (5 + 5 * hash(i, q, 3)) * Math.sin(Math.PI * f);
                    for (int y = 0; y < H; y++) {
                        double u = y / H, w = 2 * (u < .3 ? .6 + u * 1.3 : 1 - (u - .3) / .7), cx = x0 + Math.sin(y * .6 - t * 8 + i) * 1.4 * u;
                        for (double x = -w; x <= w; x++) D.put(cx + x, y0 + y, Math.sin(a), u > .72 ? deep : Math.abs(x) < w * .45 && u < .5 ? hot : mid, .9, 1);
                    }
                }
                sparks(D, t, 8, .9, 12, 5, 46, 5, 1, hot, mid);
            }
            case WIND -> { // кольца торнадо ползут вверх
                int n = 2 + round(s);
                for (int k = 0; k < n; k++) {
                    double c = t * .6 + k / (double) n, f = c - Math.floor(c), y0 = 4 + f * 32, u = y0 / 47;
                    double r = (u < .34 ? 6.5 + 8 * Math.sin(u / .34 * Math.PI / 2) : 14.5 * (1 - (u - .34) / .66)) + 2, a0 = t * 8 + k * 2.4;
                    for (int i = 0; i <= 56; i++) {
                        double v = i / 56.0, a = a0 - v * 3.2, th = Math.sin(Math.PI * v) * Math.min(1, Math.sin(Math.PI * f) * 1.8), d = Math.sin(a);
                        if (th >= .1) D.put(Math.cos(a) * r, y0 + v * 2.5 - d * r * .17, d, th > .8 ? hot : mid, (.3 + .6 * th) * (d > 0 ? .6 : 1), 2);
                    }
                }
                sparks(D, t, 5, 1.5, 13, 5, 32, 4, .8, hot, mid);
            }
            default -> sparks(D, t, 6, .4, 12, 6, 36, 1, 1, hot, mid); // белые искорки
        }
        D.draw(vc, plane, 1);
    }
}
