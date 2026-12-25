package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.chakrajutsu.client.ChakraPixels.Cache;
import net.chakrajutsu.client.ChakraPixels.Grid;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static net.chakrajutsu.client.ChakraPixels.*;

/**
 * Малый покров вдоль оси — чакра на кунае и на руке (утверждён хозяином 23.12, образец preview-chakra-fx/weapon.html). Тот же рисунок, что у покрова
 * тела: синяя чакра из сплошных пикселей, светлая кромка, форма — от стихии, цветной только акцент (виден и от первого лица, и поверх кулака).
 * Кунай: тонкая кромка по лезвию, с 80% заряда она раздувается в чехол. Рука: перчатка вокруг кисти. Камера — в начале координат.
 */
final class LimbAura {
    /** Пиксель чакры в пикселях скина (или рисунка куная). */
    private static final double CS = 0.58;
    private static final float PX = 1f / 16f;
    private static final double[][] STONE = {{0, -.45}, {.1, -.95}, {.42, -1.05}, {.72, -.72}, {1, -.12}, {.96, .2}, {.66, .62}, {.4, 1.08}, {.14, .9}, {0, .4}};
    /** Камешки: светлый верх, середина, тёмный низ. */
    private static final String[][] PEBBLES = {{".hhh..", "hhmmm.", "hmmmmd", "mmmddd", ".dddd."}, {".hh..", "hhmm.", "hmmmd", ".mddd"},
            {".hh.", "hmmd", "mmdd", ".dd."}, {"hhm", "mmd", ".dd"}};
    private static final int STONE_LIGHT = 0xDECAA8, STONE_MID = 0x9E7E58, STONE_DARK = 0x5C422A;

    private LimbAura() {}

    /** Размеры покрова в пикселях: начало вдоль оси, длина, полуширина, прибавка ветра, отступ слоя от оси к глазу (в пикселях блока), дальнего — от глаза. */
    private record Size(double from, double length, double wide, double wind, double depth, double far, double thin, boolean glove, double moving) {}

    private record Key(int nature, int beat, int length, int wide, int from, boolean glove, int moving, boolean back) {}

    private static final Cache<Key, Grid> GRIDS = new Cache<>(96);

    // ------------------------------------------------------------------ кунай

    /**
     * Чакра на кунае. m — пространство модели предмета (0…1) в пространстве камеры; blade — длина клинка ветра в блоках; flying — летит, за ним след.
     * steel — где на рисунке 16×16 есть металл (y сверху вниз).
     */
    static void kunai(VertexConsumer vc, Matrix4f m, int nature, double s, double blade, boolean flying, boolean[] steel, double t) {
        Vector3f o = m.transformPosition(5f / 16f, 5f / 16f, 0.5f, new Vector3f());
        Vector3f d = m.transformDirection(1f / 16f, 1f / 16f, 0f, new Vector3f()), n = m.transformDirection(0f, 0f, 1f, new Vector3f());
        double k = d.length() / Math.sqrt(2);
        if (k < 1.0E-5 || o.lengthSquared() < 1.0E-6f) return;
        d.normalize();
        n.normalize();
        tint(vc, m, steel, s);
        Frame f = new Frame(o, d, k, 7.07, new Vector3f(n).cross(d));
        double q = clamp((s - 0.8) / 0.2), full = q * q * (3 - 2 * q);
        double wind = nature == WIND ? Math.max(lerp(full, 4, 8) * s, blade / k) : 0;
        aura(vc, f, nature, s, t, new Size(lerp(full, 8.6, 7.8), lerp(full, 14.4, 16.4), lerp(full, 2.2, 3.2), wind, 0.55, 2.15, 1 - full, false, flying ? 1 : 0),
                flying ? new Vector3f(d).negate() : null);
        if (!flying) return;
        for (int i = 0; i < 30; i++) { // светлый след
            double far = i / 30.0;
            Vector3f p = new Vector3f(d).mul((float) (-5 - i * 1.15) * PX).add(o);
            p.fma(round((hash(i, floor(t * 12)) - .5) * far * 4) * 0.6f * PX, f.s);
            square(vc, f, p, ((1 - far) * 2 + .5) * PX, argb((1 - far) * .55, far < .12 ? HOT : far < .5 ? MID : DEEP));
        }
    }

    /** Синий отсвет на самом лезвии: к острию сильнее. */
    private static void tint(VertexConsumer vc, Matrix4f m, boolean[] steel, double s) {
        if (steel == null) return;
        Vector3f p = new Vector3f();
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double l = (x - y + 15) / 30.0;
            if (!steel[y * 16 + x] || l < .4) continue;
            int color = argb((.02 + .2 * l) * (.5 + .5 * s), MID);
            for (int face = -1; face <= 1; face += 2) {
                float z = 0.5f + face * 0.53f / 16f, x0 = x / 16f, x1 = (x + 1) / 16f, y1 = 1f - y / 16f, y0 = 1f - (y + 1) / 16f;
                vertex(vc, m.transformPosition(x0, y0, z, p), color);
                vertex(vc, m.transformPosition(x1, y0, z, p), color);
                vertex(vc, m.transformPosition(x1, y1, z, p), color);
                vertex(vc, m.transformPosition(x0, y1, z, p), color);
            }
        }
    }

    // ------------------------------------------------------------------ рука

    /**
     * Перчатка чакры. m — пространство части руки (блоки, y к пальцам), x — середина руки поперёк, tip — y кончиков пальцев (пиксели), half — полуширина
     * руки, lit — на сколько пикселей от пальцев светится сама рука, hit — удар 0…1, near — от первого лица (рука закрывает покров, а не он её).
     */
    static void hand(VertexConsumer vc, Matrix4f m, double x, double tip, double half, int lit, int nature, double s, double hit, boolean near, double t) {
        Vector3f end = m.transformPosition((float) x * PX, (float) (tip + 2) * PX, 0f, new Vector3f()), d = m.transformDirection(0f, -PX, 0f, new Vector3f());
        double k = d.length();
        if (k < 1.0E-5 || end.lengthSquared() < 1.0E-6f) return;
        d.normalize();
        light(vc, m, x, tip, half + .3, lit, .55 * (.5 + .5 * s), MID);
        Frame f = new Frame(end, d, k, 0, near ? new Vector3f(end).cross(0f, 1f, 0f) : null);
        aura(vc, f, nature, s, t, new Size(-1.7, 9.6 + hit * 4, 4.1, nature == WIND ? s : 0, near ? 2.2 : -2.7, 3.6, 0, true, hit), hit > .3 ? d : null);
        if (hit <= .3) return;
        // Кольцо удара: сплошные пиксели.
        double z = .8, r = 5 + 6 * (1 - hit);
        Vector3f c = new Vector3f(d).mul((float) (-2 * k)).add(end), up = new Vector3f(f.z).cross(f.s).normalize(), side = new Vector3f(f.s);
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int i = 0; i < 160; i++) {
            double a = i / 160.0 * TAU;
            int gx = round(Math.cos(a) * r / z), gy = round(Math.sin(a) * r * .75 / z);
            if (!seen.add((long) gx << 32 ^ gy & 0xFFFFFFFFL)) continue;
            Vector3f p = new Vector3f(c).fma((float) (gx * z * k), side).fma((float) (gy * z * k), up);
            quad(vc, p, side, up, z * k / 2, argb(.8 * (hit - .3), MID));
        }
    }

    private static final int[][] SIDES = {{0, 1, 0, -1}, {1, 0, 0, 1}, {0, -1, 0, 1}, {-1, 0, 0, -1}};

    /** Свет чакры на коже: от пальцев к локтю слабеет. */
    static void light(VertexConsumer vc, Matrix4f m, double x, double tip, double half, int lit, double alpha, int rgb) {
        double deep = 2.3;
        double[][] c = {{x - half, -deep}, {x + half, -deep}, {x + half, deep}, {x - half, deep}};
        Vector3f[] p = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
        for (int side = 0; side < 4; side++) {
            double[] a = c[side], b = c[(side + 1) % 4];
            for (int y = 0; y < lit; y++) {
                float y0 = (float) (tip + (y == 0 ? .3 : 0) - y) * PX, y1 = (float) (tip - y - 1) * PX;
                m.transformPosition((float) a[0] * PX, y0, (float) a[1] * PX, p[0]);
                m.transformPosition((float) b[0] * PX, y0, (float) b[1] * PX, p[1]);
                m.transformPosition((float) b[0] * PX, y1, (float) b[1] * PX, p[2]);
                m.transformPosition((float) a[0] * PX, y1, (float) a[1] * PX, p[3]);
                front(vc, p, m, (a[0] + b[0]) / 2 - x, 0, (a[1] + b[1]) / 2, argb(alpha * (1 - y / (double) lit), rgb));
            }
        }
        for (int i = 0; i < 4; i++) m.transformPosition((float) c[i][0] * PX, (float) (tip + .3) * PX, (float) c[i][1] * PX, p[i]);
        front(vc, p, m, 0, 1, 0, argb(alpha, rgb));
    }

    /** Грань с нормалью (nx, ny, nz) рисуется, только если смотрит на камеру. */
    static void front(VertexConsumer vc, Vector3f[] p, Matrix4f m, double nx, double ny, double nz, int color) {
        Vector3f n = m.transformDirection((float) nx, (float) ny, (float) nz, new Vector3f());
        if (n.dot(p[0]) >= 0f) return;
        for (Vector3f v : p) vertex(vc, v, color);
    }

    // ------------------------------------------------------------------ сетка вдоль оси

    /** Система осей: d — вдоль, s — поперёк взгляда, z — к глазу. */
    private static final class Frame {
        final Vector3f o, d, s, n, z;
        final double k, off, end;

        Frame(Vector3f o, Vector3f d, double k, double off, Vector3f like) {
            this.o = o;
            this.d = d;
            this.k = k;
            this.off = off;
            z = new Vector3f(o).negate().normalize();
            s = new Vector3f(d).cross(z);
            if (s.length() < 0.05f) {
                s.set(z).cross(0f, 1f, 0f);
                if (s.lengthSquared() < 1.0E-6f) s.set(1f, 0f, 0f);
                s.fma(-s.dot(d), d);
            }
            s.normalize();
            if (like != null && s.dot(like) < 0f) s.negate();
            n = new Vector3f(d).cross(s);
            end = Math.abs(d.dot(z));
        }

        Vector3f at(double u, double w, double q, Vector3f into) {
            return into.set(o).fma((float) ((u - off) * k), d).fma((float) (w * k), s).fma((float) q, z);
        }

        /** Узел сетки, сдвинутый к глазу по лучу взгляда: на экране он стоит на месте, и щелей от разной глубины нет. */
        Vector3f ray(double i, double j, double q, Vector3f into) {
            at(j * CS, i * CS, 0, into);
            float far = into.length();
            return into.mul((far - (float) q) / far);
        }
    }

    private static double drop(double v) {
        return v < 0 || v > 1 ? 0 : v < .3 ? Math.sqrt(1 - (.3 - v) / .3 * ((.3 - v) / .3)) : Math.pow(1 - (v - .3) / .7, .8);
    }

    private static double egg(double v) {
        return v < 0 || v > 1 ? 0 : Math.pow(1 - (2 * v - 1) * (2 * v - 1), .42);
    }

    private static boolean tongue(double u, double w, double cx, double u0, double l, double ww, double ln, int i, double W, double t) {
        double q = (u - u0) / (l * (1 + .07 * Math.sin(t * (4 + i) + i * 2)));
        return q >= 0 && q <= 1 && Math.abs(w - cx - ln * Math.pow(q, 1.8) - Math.sin(t * 6 + i * 2.3 - q * 4) * W * .2 * q * q) < ww * drop(q);
    }

    /** Код пикселя формы стихии: u от корня вдоль оси, w поперёк. */
    private static int shape(int e, double u, double w, double L, double W, double t, boolean glove, double moving) {
        double v = u / L;
        if (v < -.05 || v > 1.4) return 0;
        double v1 = clamp(v), body = glove ? egg(v) : drop(v), aw = Math.abs(w);
        switch (e) {
            case FIRE -> {
                boolean in = tongue(u, w, 0, 0, L, W * .7, W * .15 * Math.sin(t * 1.7), 1, W, t) || tongue(u, w, -W * .5, L * .06, L * .68, W * .56, -W * .42, 2, W, t)
                        || tongue(u, w, W * .5, L * .12, L * .74, W * .56, W * .42, 3, W, t);
                return !in ? 0 : tongue(u, w, 0, L * .05, L * .6, W * .45, 0, 4, W, t) ? STEP : FILL;
            }
            case WATER -> {
                return aw < W * Math.pow(body, .85) + W * .24 * Math.sin(u * .95 - t * 7 + (w > 0 ? 1.2 : 0)) * Math.sin(Math.PI * v1) ? FILL : 0;
            }
            case WIND -> {
                double h = v < .2 ? Math.sqrt(Math.max(0, 1 - (.2 - v) / .2 * ((.2 - v) / .2))) : 1 - (v - .2) / .8;
                double b = (u + .05 * w * w - t * (14 + moving * 10)) / 5, f = b - Math.floor(b);
                return v <= 1 && aw < W * .86 * h + W * .3 * f * (1 - v1) * (v > 0 ? 1 : 0) ? f < .2 ? EDGE : f < .55 ? STEP : FILL : 0;
            }
            case BOLT -> {
                double b = (u + 1) / 3.2;
                int n = floor(b);
                double f = b - n;
                return v <= 1 && aw < W * body * .86 + (f < .72 ? f / .72 : (1 - f) / .28) * W * (.28 + .3 * hash(w > 0 ? 1 : 2, floor(t * 8), n))
                        * Math.sqrt(Math.max(0, Math.sin(Math.PI * v1))) - .2 ? FILL : 0;
            }
            case EARTH -> {
                if (!inside(STONE, v, w / W)) return 0;
                double r = w / W - .16 + .35 * (v - .5);
                return Math.abs(r) * W < .5 ? EDGE : r > 0 ? v > .55 ? STEP : FACE_DARK : v < .4 ? FACE_LIGHT : FILL;
            }
            default -> {
                double c = Math.sin(t * 8 - v * 5) * W * .22 * v1 * v1;
                return Math.abs(w - c) < W * body * (1 + .04 * Math.sin(t * 3)) ? FILL : 0;
            }
        }
    }

    private static Grid build(Key key) {
        double L = key.length / 8.0, W = key.wide / 16.0, from = key.from / 16.0, t = key.beat / BEAT + (key.back ? 3.3 : 0), mv = key.moving / 4.0;
        Grid g = new Grid(56, 150, 28, 20);
        int low = Math.max(-15, floor((from - L * .05) / CS) - 1), high = Math.min(144 - 20, floor((from + L * 1.4) / CS) + 1);
        for (int j = low; j <= high; j++) for (int i = -23; i < 23; i++) {
            int v = shape(key.nature, (j + .5) * CS - from, (i + .5) * CS, L, W, t, key.glove, mv);
            if (v != 0) g.set(i, j, v);
        }
        g.rim();
        g.halo(key.back ? 1 : 3, -19);
        return g;
    }

    private static Grid grid(int nature, double tq, double L, double W, double from, boolean glove, double moving, boolean back) {
        return GRIDS.get(new Key(nature, round(tq * BEAT), round(L * 8), round(W * 16), round(from * 16), glove, round(moving * 4), back), LimbAura::build);
    }

    private static void sheet(VertexConsumer vc, Frame f, Grid g, double q, int[] colors) {
        int[] r = g.runs();
        Vector3f p = new Vector3f();
        for (int i = 0; i < r.length; i += 4) {
            int c = colors[r[i + 3]];
            if (c == 0) continue;
            double x0 = r[i] * CS, x1 = (r[i] + r[i + 2]) * CS, y0 = r[i + 1] * CS, y1 = (r[i + 1] + 1) * CS;
            vertex(vc, f.at(y1, x0, q, p), c);
            vertex(vc, f.at(y1, x1, q, p), c);
            vertex(vc, f.at(y0, x1, q, p), c);
            vertex(vc, f.at(y0, x0, q, p), c);
        }
    }

    private static void aura(VertexConsumer vc, Frame f, int e, double s, double t, Size o, Vector3f back) {
        double b = .5 + .5 * s, z = .86 + .14 * s, tq = floor(t * BEAT) / BEAT, L = o.length * z + o.wind, W = o.wide * z;
        double th = o.thin > 0 ? 1 - .55 * o.thin : o.depth < 0 ? .62 : 1;
        int fl = mix(MID, DEEP, .45);
        int[] c = new int[CODES];
        c[FILL] = argb(.16 * b, DEEP);
        c[STEP] = c[EDGE] = argb(.18 * b, DEEP);
        c[RIM] = argb(.24 * b, MID);
        c[FACE_LIGHT] = c[FACE_DARK] = argb(.16 * b, DEEP);
        c[HALO] = argb(.1 * b, DEEP);
        sheet(vc, f, grid(e, tq, L * 1.06, W * 1.2, o.from - L * .03, o.glove, o.moving, true), -o.far * PX, c);
        if (f.end > .7) end(vc, f, f.at(o.from + L * .35, 0, -o.depth * PX, new Vector3f()), W * 1.7 * f.k, .7 * b * (f.end - .7) / .3);
        c[FILL] = argb(.4 * b * th, fl);
        c[STEP] = argb(.5 * b * th, mix(fl, MID, .6));
        c[RIM] = argb(b, mix(MID, HOT, .6));
        c[EDGE] = argb(.56 * b, mix(MID, HOT, .3));
        c[FACE_LIGHT] = argb(.48 * b * th, mix(MID, HOT, .2));
        c[FACE_DARK] = argb(.48 * b * th, DEEP);
        c[HALO] = argb(.42 * b, MID);
        c[HALO + 1] = argb(.28 * b, DEEP);
        c[HALO + 2] = argb(.13 * b, DEEP);
        sheet(vc, f, grid(e, tq, L, W, o.from, o.glove, o.moving, false), -o.depth * PX, c);
        new Accent(f, e, L, W, o.from, s, o.glove, o.thin > .5).draw(vc, t);
        if (back != null && e != EARTH) bits(vc, f, e, L, W, o.from, t, back);
    }

    /** Ось смотрит в глаз: лезвие сжалось в точку, его держит круглое сияние ступенями. */
    private static void end(VertexConsumer vc, Frame f, Vector3f c, double r, double alpha) {
        Vector3f up = new Vector3f(f.z).cross(f.s).normalize();
        double cell = r / 7;
        for (int y = -7; y < 7; y++) for (int x = -7; x < 7; x++) {
            double far = Math.hypot(x + .5, y + .5) / 7;
            if (far >= 1) continue;
            double a = alpha * Math.ceil(Math.pow(1 - far, 1.6) * 5) / 5;
            quad(vc, new Vector3f(c).fma((float) ((x + .5) * cell), f.s).fma((float) ((y + .5) * cell), up), f.s, up, cell / 2, argb(a, MID));
        }
    }

    private static void quad(VertexConsumer vc, Vector3f p, Vector3f right, Vector3f up, double half, int color) {
        float h = (float) half;
        vertex(vc, new Vector3f(p).fma(-h, right).fma(h, up), color);
        vertex(vc, new Vector3f(p).fma(h, right).fma(h, up), color);
        vertex(vc, new Vector3f(p).fma(h, right).fma(-h, up), color);
        vertex(vc, new Vector3f(p).fma(-h, right).fma(-h, up), color);
    }

    private static void square(VertexConsumer vc, Frame f, Vector3f p, double size, int color) {
        quad(vc, p, f.s, new Vector3f(f.z).cross(f.s).normalize(), size / 2, color);
    }

    /** Кусочки, что отрываются на ходу назад. */
    private static void bits(VertexConsumer vc, Frame f, int e, double L, double W, double from, double t, Vector3f back) {
        for (int i = 0; i < 4; i++) {
            double c = t * 2.6 + i / 4.0, a = c - Math.floor(c), w = 1.7 * (1 - a * .8) * f.k;
            int q = floor(c) * 5 + i;
            double turn = hash(q, 0) * TAU;
            Vector3f p = f.at(from + L * .25, Math.cos(turn) * W * .6, 0, new Vector3f()).fma((float) (Math.sin(turn) * W * .6 * f.k), f.n)
                    .fma((float) (a * 15 * PX), back).add(0f, (float) (2 * a * PX), 0f);
            if (e == BOLT) {
                for (int j = 0; j < 4; j++) {
                    Vector3f at = new Vector3f(p).fma((float) (j * w * .6), back).fma((float) ((j % 2 == 1 ? .5 : -.5) * w), f.s);
                    square(vc, f, at, w * .7, argb(1 - a, HUE[BOLT][j % 2 == 1 ? 0 : 1]));
                }
            } else {
                square(vc, f, p, w * 1.7, argb(.55 * (1 - a), MID));
                square(vc, f, p.fma(.2f * PX, f.z), w, argb(.95 * (1 - a), i % 2 == 1 && e != CHAKRA ? HUE[e][1] : HOT));
            }
        }
    }

    // ------------------------------------------------------------------ акцент

    /** Акцент стихии вокруг оси: сплошные пиксели той же сетки, часть перед осью, часть за ней. */
    private static final class Accent {
        private record Cell(int i, int j, boolean front, int rgb, double alpha, int rank) {}

        private final Map<Integer, Cell> cells = new HashMap<>();
        private final Frame f;
        private final int e, hot, mid, deep;
        private final double L, W, from, s;
        private final boolean glove, fine;
        /** Линия: прошлая клетка. На изломе добавляется угловая, чтобы пиксели касались сторонами. */
        private boolean line, started;
        private int lastI, lastJ;

        Accent(Frame f, int e, double L, double W, double from, double s, boolean glove, boolean fine) {
            this.f = f;
            this.e = e;
            this.L = L;
            this.W = W;
            this.from = from;
            this.s = s;
            this.glove = glove;
            this.fine = fine;
            hot = HUE[e][0];
            mid = HUE[e][1];
            deep = HUE[e][2];
        }

        private void set(int i, int j, boolean front, int rgb, double alpha, int rank) {
            int key = ((j + 99) * 400 + i + 99) * 2 + (front ? 1 : 0);
            Cell was = cells.get(key);
            if (was == null || was.rank < rank) cells.put(key, new Cell(i, j, front, rgb, alpha, rank));
        }

        private void put(double u, double w, boolean front, int rgb, double alpha, int rank) {
            int i = floor(w / CS), j = floor((from + u) / CS);
            if (line) {
                if (started && Math.abs(i - lastI) == 1 && Math.abs(j - lastJ) == 1) set(i, lastJ, front, rgb, alpha, rank);
                started = true;
                lastI = i;
                lastJ = j;
            }
            set(i, j, front, rgb, alpha, rank);
        }

        private void at(double u, double a, double r, int rgb, double alpha, int wide, int rank) {
            boolean front = Math.sin(a) * (f.n.dot(f.z) < 0 ? -1 : 1) >= 0;
            for (int k = 0; k < wide; k++) put(u, Math.cos(a) * r + (k - (wide - 1) / 2.0) * CS, front, rgb, alpha, rank);
        }

        private void line(boolean on) {
            line = on;
            started = false;
        }

        private void sparks(double t, int n, double v, double r, int seed) {
            for (int i = 0; i < n; i++) {
                double c = t * v + hash(i, seed), a = c - Math.floor(c);
                int q = floor(c);
                at(L * (.1 + .5 * hash(i, q) + .55 * a), hash(i, q, seed) * TAU, W * r * (1 - .4 * a), a < .5 ? hot : mid, 1 - a * .8, fine ? 1 : 2, 1);
            }
        }

        void draw(VertexConsumer vc, double t) {
            switch (e) {
                case FIRE -> {
                    for (int i = 0; i < 2 + round(s); i++) {
                        double c = t * 1.3 + hash(i, 8), a = c - Math.floor(c);
                        int q = floor(c);
                        double turn = hash(i, q) * TAU, H = L * .36 * Math.sin(Math.PI * a), b = L * (.08 + .4 * hash(i, q, 2) + .2 * a);
                        for (double y = 0; y < H; y += CS * .8) {
                            double r = y / H;
                            at(b + y, turn + Math.sin(y * .8 - t * 9) * .25 * r, W * (.82 - .25 * r), r < .35 ? hot : r < .75 ? mid : deep, .92,
                                    r < .4 ? fine ? 2 : 3 : r < .75 && !fine ? 2 : 1, 1);
                        }
                    }
                    sparks(t, 5, 1.2, 1.1, 5);
                }
                case WATER -> {
                    line(true);
                    for (int i = 0; i <= 220; i++) {
                        double a = i / 220.0, turn = a * TAU * 1.6 - t * 4, u = L * (.02 + .86 * a), r = W * (1.02 - .62 * a), th = Math.min(1, Math.sin(Math.PI * a) * 1.5);
                        at(u, turn, r, mix(mid, hot, .68), .85 * th, 1, 2);
                        if (fine) continue;
                        line = false;
                        at(u - CS, turn, r, mid, .6 * th, 1, 1);
                        line = true;
                    }
                    line(false);
                    sparks(t, 3, .7, 1.1, 3);
                }
                case WIND -> {
                    for (int k = 0; k < 2; k++) {
                        double c = t * 1.1 + k / 2.0, a = c - Math.floor(c), u = L * (.04 + .62 * a), r = W * (1.14 - .8 * a), fade = Math.min(1, Math.sin(Math.PI * a) * 1.8);
                        line(true);
                        for (int i = 0; i <= 120; i++) {
                            double v = i / 120.0;
                            if (Math.sin(Math.PI * v) * fade > .12) at(u + v * 1.6, t * 12 + k * 2.4 - v * 3.8, r, v < .6 ? hot : mid, fade * (v < .6 ? .95 : .65), 1, 1);
                        }
                        line(false);
                    }
                }
                case BOLT -> {
                    for (int k = 0; k < (s > .6 && !fine ? 2 : 1); k++) arc(t, k);
                    for (Cell c : cells.values().toArray(new Cell[0])) {
                        if (c.rank != 3) continue;
                        set(c.i + 1, c.j, c.front, deep, .62, 1);
                        set(c.i, c.j - 1, c.front, deep, .62, 1);
                        if (fine) continue;
                        set(c.i - 1, c.j, c.front, deep, .62, 1);
                        set(c.i, c.j + 1, c.front, deep, .62, 1);
                    }
                }
                case EARTH -> pebbles(t);
                default -> sparks(t, 4, .8, 1.05, 1);
            }
            double q = W * f.k * 1.25;
            // Под сплошными пикселями молнии тёмная подложка чуть шире: стыков не видно.
            if (e == BOLT) for (Cell c : cells.values()) if (c.rank == 3) cell(vc, c, (c.front ? q : -q) - .05 * PX, .12, argb(1, deep));
            for (Cell c : cells.values()) if (c.alpha > .03) cell(vc, c, c.front ? q : -q, c.alpha >= .9 ? .03 : 0, argb(c.alpha, c.rgb));
        }

        private void cell(VertexConsumer vc, Cell c, double q, double grow, int color) {
            Vector3f p = new Vector3f();
            vertex(vc, f.ray(c.i - grow, c.j + 1 + grow, q, p), color);
            vertex(vc, f.ray(c.i + 1 + grow, c.j + 1 + grow, q, p), color);
            vertex(vc, f.ray(c.i + 1 + grow, c.j - grow, q, p), color);
            vertex(vc, f.ray(c.i - grow, c.j - grow, q, p), color);
        }

        /** Дуга молнии: ломаная по сетке, форма меняется 8 раз в секунду. */
        private void arc(double t, int k) {
            int q = floor(t * 8 + k * .5), side = f.n.dot(f.z) < 0 ? -1 : 1;
            double a0 = k * Math.PI + hash(k * 7, q, k) * 2, turn = (1 + 1.4 * hash(k * 7 + 1, q, k)) * (hash(k * 7 + 2, q, k) < .5 ? -1 : 1);
            double b = L * .25 * hash(k * 7 + 3, q, k), l = L * (.55 + .25 * hash(k * 7 + 4, q, k));
            double[][] p = new double[8][];
            for (int i = 0; i <= 7; i++) {
                double v = i / 7.0, a = a0 + turn * v + (hash(i, q, 3 + k) - .5) * .9, r = W * (1.12 + .8 * (hash(i, q, 2 + k) - .5) - .3 * v);
                p[i] = new double[]{b + l * v + (hash(i, q, 1 + k) - .5) * 2, Math.cos(a) * r, Math.sin(a) * r * side};
            }
            line(true);
            for (int i = 0; i < 7; i++) {
                int n = (int) Math.ceil(Math.max(Math.abs(p[i + 1][0] - p[i][0]), Math.abs(p[i + 1][1] - p[i][1])) / CS) + 1;
                for (int j = 0; j <= n; j++) {
                    double v = j / (double) n;
                    put(lerp(v, p[i][0], p[i + 1][0]), lerp(v, p[i][1], p[i + 1][1]), lerp(v, p[i][2], p[i + 1][2]) >= 0, hot, 1, 3);
                }
            }
            line(false);
        }

        /** Земля: камешки на медленной орбите, свет всегда сверху. */
        private void pebbles(double t) {
            int n = s > .6 ? 3 : 2, side = f.n.dot(f.z) < 0 ? -1 : 1;
            boolean flip = f.d.y < -.2f || Math.abs(f.d.y) <= .2f && f.s.y < 0f;
            double[] along = glove ? new double[]{.3, .62, .46} : new double[]{.22, .5, .74}, out = glove ? new double[]{1.12, 1.12, 1.12} : new double[]{1.3, 1.35, 1.05};
            for (int k = 0; k < n; k++) {
                String[] rows = PEBBLES[glove ? k % 2 : 2 + k % 2];
                double a = t * (glove ? 1.5 : 1.9) + k * TAU / n, u = L * along[k] + Math.sin(t * 2 + k * 2) * CS;
                int ci = round(Math.cos(a) * W * out[k] / CS), cj = round((from + u) / CS), high = rows.length, wide = rows[0].length();
                boolean front = Math.sin(a) * side >= 0;
                for (int y = 0; y < high; y++) for (int x = 0; x < wide; x++) {
                    char c = rows[flip ? high - 1 - y : y].charAt(x);
                    if (c != '.') set(ci + x - (wide >> 1), cj + (high >> 1) - y, front, c == 'h' ? STONE_LIGHT : c == 'm' ? STONE_MID : STONE_DARK, 1, 4);
                }
            }
        }
    }
}
