package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.DEEP;
import static net.chakrajutsu.client.ChakraPixels.HOT;
import static net.chakrajutsu.client.ChakraPixels.MID;
import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.argb;
import static net.chakrajutsu.client.ChakraPixels.floor;
import static net.chakrajutsu.client.ChakraPixels.hash;
import static net.chakrajutsu.client.ChakraPixels.lerp;
import static net.chakrajutsu.client.ChakraPixels.mix;
import static net.chakrajutsu.client.ChakraPixels.round;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Расенган и Чидори в руке (утверждены хозяином 25.12; образец — preview-chakra-fx/biju.html, правила — «Дизайн.md»). Камера в начале координат,
 * как у BodyAura и LimbAura. Мерка — пиксель скина. Классов игры здесь нет: рисунок можно снять без запуска.
 */
final class JutsuShapes {
    private static final int WHITE = 0xFFFFFF, VIOLET = 0x543CFF, PALE = 0x96BEFF;
    private static final float PX = 1 / 16f;

    /** Взгляд: вправо, вверх, к глазу; опора под рукой — высота от камеры (NaN — далеко) и место камеры в мире, чтобы пятна лежали по сетке блоков. */
    record View(Vector3f right, Vector3f up, Vector3f back, double ground, double camX, double camZ) {}

    private JutsuShapes() {}

    // ------------------------------------------------------------------ планшет

    /** Сетка пикселей лицом к камере; у каждой клетки своя глубина вдоль луча зрения. Один на поток отрисовки. */
    private static final class Pad {
        static final int N = 96, W = 2 * N;
        final int[] color = new int[W * W], rim = new int[W * W], used = new int[W * W];
        final float[] alpha = new float[W * W], depth = new float[W * W];
        final byte[] rank = new byte[W * W];
        int count;
        VertexConsumer vc;
        View view;
        final Vector3f o = new Vector3f(), q = new Vector3f();
        double cell, unit, dist;
        /** Кайма тоньше пикселя для того, что ставят сейчас: 0 — нет. */
        int edge;

        /** unit — мерка в блоках, s — клетка в мерках. */
        void begin(VertexConsumer vc, View view, Vector3f o, double unit, double s) {
            this.vc = vc;
            this.view = view;
            this.o.set(o);
            this.unit = unit;
            cell = s * unit;
            dist = Math.max(.05, -o.dot(view.back));
            edge = 0;
        }

        void put(double x, double y, double d, int rgb, double al, int z) {
            int i = floor(x) + N, j = floor(y) + N;
            if (al < .03 || i < 1 || j < 1 || i >= W - 1 || j >= W - 1) return;
            int k = j * W + i;
            if (rank[k] == 0) used[count++] = k;
            else if (z < rank[k] || z == rank[k] && d <= depth[k]) return;
            color[k] = rgb;
            alpha[k] = (float) Math.min(1, al);
            depth[k] = (float) d;
            rank[k] = (byte) z;
            rim[k] = edge;
        }

        /** Точка мира — в клетках планшета: вправо, вверх, глубина к глазу в мерках. */
        double[] loc(Vector3f p) {
            double w = -p.dot(view.back), k = dist / Math.max(.02, w);
            double x = p.x * k - o.x, y = p.y * k - o.y, z = p.z * k - o.z;
            return new double[] {(x * view.right.x + y * view.right.y + z * view.right.z) / cell, (x * view.up.x + y * view.up.y + z * view.up.z) / cell, (dist - w) / unit};
        }

        /** Отрезок: клетки касаются сторонами. */
        void line(double[] a, double[] b, int rgb, double al0, double al1, int z) {
            double span = Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1]));
            if (!(span < 4 * W)) return;
            int n = (int) Math.ceil(span) + 1, pi = 0, pj = 0;
            for (int s = 0; s <= n; s++) {
                double k = s / (double) n, d = lerp(k, a[2], b[2]), al = lerp(k, al0, al1);
                int i = floor(lerp(k, a[0], b[0])), j = floor(lerp(k, a[1], b[1]));
                if (s > 0 && i != pi && j != pj) put(i, pj, d, rgb, al, z);
                put(i, j, d, rgb, al, z);
                pi = i;
                pj = j;
            }
        }

        private void corner(double i, double j, double d, int c) {
            q.set(o).fma((float) (i * cell), view.right).fma((float) (j * cell), view.up).mul((float) (1 - Math.min(.6, d * unit / dist)));
            vc.addVertex(q.x, q.y, q.z).setColor(c);
        }

        private void quad(double i0, double j0, double i1, double j1, double d, int c) {
            corner(i0, j1, d, c);
            corner(i1, j1, d, c);
            corner(i1, j0, d, c);
            corner(i0, j0, d, c);
        }

        void draw() {
            double w = .45;
            for (int n = 0; n < count; n++) {
                int k = used[n];
                if (rim[k] == 0) continue;
                int i = k % W - N, j = k / W - N, c = argb(alpha[k] * .8, rim[k]);
                double d = depth[k] - .1;
                if (rank[k + 1] == 0) quad(i + 1, j, i + 1 + w, j + 1, d, c);
                if (rank[k - 1] == 0) quad(i - w, j, i, j + 1, d, c);
                if (rank[k + W] == 0) quad(i, j + 1, i + 1, j + 1 + w, d, c);
                if (rank[k - W] == 0) quad(i, j - w, i + 1, j, d, c);
            }
            for (int n = 0; n < count; n++) {
                int k = used[n];
                quad(k % W - N, k / W - N, k % W - N + 1, k / W - N + 1, depth[k], argb(alpha[k], color[k]));
            }
            for (int n = 0; n < count; n++) rank[used[n]] = 0;
            count = 0;
        }
    }

    private static final Pad PAD = new Pad();

    /** Свет ступенями: полуширина r в мерках, fwd — сдвиг к глазу. */
    private static void glow(VertexConsumer vc, View v, Vector3f at, double unit, double r, int rgb, double al, double pow, double fwd) {
        if (al < .02 || r < .1) return;
        double s = Math.max(.5, r / 7);
        int n = (int) Math.ceil(r / s);
        float h = (float) (s * unit / 2);
        Vector3f o = new Vector3f(at).fma((float) (fwd * unit), v.back), p = new Vector3f();
        for (int j = -n; j < n; j++) for (int i = -n; i < n; i++) {
            double x = (i + .5) * s, y = (j + .5) * s, k = Math.hypot(x, y) / r;
            if (k >= 1) continue;
            double a = round(Math.pow(1 - k, pow) * 6) / 6.0 * al;
            if (a > .02) square(vc, p.set(o).fma((float) (x * unit), v.right).fma((float) (y * unit), v.up), v.right, v.up, h, argb(a, rgb));
        }
    }

    private static void square(VertexConsumer vc, Vector3f o, Vector3f r, Vector3f u, float h, int c) {
        vc.addVertex(o.x + (u.x - r.x) * h, o.y + (u.y - r.y) * h, o.z + (u.z - r.z) * h).setColor(c);
        vc.addVertex(o.x + (u.x + r.x) * h, o.y + (u.y + r.y) * h, o.z + (u.z + r.z) * h).setColor(c);
        vc.addVertex(o.x + (r.x - u.x) * h, o.y + (r.y - u.y) * h, o.z + (r.z - u.z) * h).setColor(c);
        vc.addVertex(o.x - (u.x + r.x) * h, o.y - (u.y + r.y) * h, o.z - (u.z + r.z) * h).setColor(c);
    }

    private static final Vector3f EAST = new Vector3f(1, 0, 0), SOUTH = new Vector3f(0, 0, 1);

    /** Пиксель на опоре: x и z — номера пикселей мира. */
    private static void flat(VertexConsumer vc, View v, int x, int z, double lift, int rgb, double al) {
        if (al < .02) return;
        square(vc, new Vector3f((float) ((x + .5) / 16 - v.camX), (float) (v.ground + lift), (float) ((z + .5) / 16 - v.camZ)), EAST, SOUTH, PX / 2, argb(al, rgb));
    }

    private static Vector3f shift(Vector3f o, double k, double x, double y, double z) {
        return new Vector3f((float) (o.x + x * k), (float) (o.y + y * k), (float) (o.z + z * k));
    }

    // ------------------------------------------------------------------ расенган

    private static final Vector3f[][] ORBIT = new Vector3f[7][2];

    static {
        for (int h = 0; h < 7; h++) {
            Vector3f a = new Vector3f((float) (hash(h, 1) - .5), (float) (hash(h, 2) - .5), (float) ((hash(h, 3) - .5) * .8)).normalize();
            ORBIT[h][0] = new Vector3f(a).cross(.3f, .9f, .2f).normalize();
            ORBIT[h][1] = new Vector3f(a).cross(ORBIT[h][0]);
        }
    }

    /**
     * Расенган у ладони: полупрозрачный шар с тающим краем, внутри вихри и белая точка, вокруг просвет и ореол. m — пространство руки (как у
     * LimbAura.hand), x — середина руки поперёк, tip — y кончиков пальцев; s — сила 0…1; hit — удар 0…1, меньше нуля — нет; near — от первого лица.
     */
    static void rasengan(VertexConsumer vc, View v, Matrix4f m, double x, double tip, double s, double hit, boolean near, double t) {
        Vector3f fw = m.transformDirection(0f, PX, 0f, new Vector3f());
        double k = fw.length();
        if (k < 1.0E-5) return;
        fw.normalize();
        Vector3f o = m.transformPosition((float) x * PX, (float) (tip + (near ? 2.6 : 4.8)) * PX, near ? 0f : -1.8f * PX, new Vector3f());
        double cell = near ? .42 : .55, born = Math.min(1, s * 4), r0 = (4.3 + .08 * Math.sin(t * 12)) * (.5 + .5 * s) * (near ? .8 : 1) * born, r = r0 / cell;
        if (r > 1) {
            int n = (int) Math.ceil(r * 2.1), beat = floor(t * 6);
            PAD.begin(vc, v, o, k, cell);
            for (int j = -n; j < n; j++) for (int i = -n; i < n; i++) {
                double d = Math.hypot(i + .5, j + .5) / r;
                if (d < 1) {
                    PAD.put(i, j, .1, mix(mix(MID, HOT, .5), MID, d * d), d < .6 ? .64 : d < .74 ? .55 : d < .86 ? .41 : d < .94 ? .26 : .13, 1);
                    continue;
                }
                if (d < 1.24 || d >= 2) continue;
                int q = floor((Math.atan2(j + .5, i + .5) / TAU + 1) * 44 + t * 2);
                boolean tick = q % 2 == 0;
                double al = d < 1.34 ? .24 : d < 1.56 ? tick ? .66 : .4 : d < 1.7 ? tick ? .36 : .14 : hash(q % 44, beat) > .86 ? .4 : 0;
                PAD.put(i, j, -1, 0x96D4FF, al * (.55 + .45 * s), 1);
            }
            PAD.draw();
            PAD.begin(vc, v, o, k, cell);
            for (int j = -3; j < 3; j++) for (int i = -3; i < 3; i++) {
                double d = Math.hypot(i + .5, j + .5);
                if (d < 2.3) PAD.put(i, j, .6, d < 1.7 ? 0x96D6FF : 0x74C0FF, .85, 7);
            }
            for (int j = -1; j < 1; j++) for (int i = -1; i < 1; i++) PAD.put(i, j, .7, WHITE, 1, 8);
            orbits(r * 1.05, floor(t * 20) / 20.0, 1.05 * (.5 + .5 * s), cell);
            PAD.draw();
        }
        if (hit >= 0 && hit < 1) burst(vc, v, o, fw, k, hit, t);
    }

    /** Вихри внутри шара: случайные орбиты, за спиной шара тусклее. */
    private static void orbits(double r, double t, double al, double cell) {
        double[][] l = new double[27][3];
        for (int h = 0; h < 7; h++) {
            Vector3f u = ORBIT[h][0], v = ORBIT[h][1];
            double way = h % 2 == 1 ? 1 : -1, far = r * (.62 + .16 * hash(h, 6)), at = way * t * (6 + 2 * hash(h, 4)) + h;
            for (int i = 0; i <= 26; i++) {
                double a = at - way * i / 26.0 * 2.4, c = Math.cos(a) * far, s = Math.sin(a) * far;
                l[i][0] = u.x * c + v.x * s;
                l[i][1] = u.y * c + v.y * s;
                l[i][2] = (u.z * c + v.z * s) * cell;
            }
            for (int i = 0; i < 26; i++) {
                boolean front = l[i][2] > 0;
                double a = (front ? 1 : .55) * (.35 + .65 * (1 - i / 26.0)) * al;
                PAD.line(l[i], l[i + 1], i < 9 ? 0xCEEEFF : i < 17 ? 0x96D6FF : 0x68BAFF, a, a, front ? 4 : 1);
            }
        }
    }

    /** Попадание расенгана: два кольца поперёк удара и ленты, раскрученные наружу. */
    private static void burst(VertexConsumer vc, View v, Vector3f o, Vector3f fw, double k, double f, double t) {
        Vector3f a = across(fw), b = new Vector3f(fw).cross(a);
        PAD.begin(vc, v, o, k, .8);
        for (int h = 0; h < 2; h++) {
            double g = f * 1.25 - h * .22;
            if (g <= 0 || g > 1) continue;
            double[] was = null;
            PAD.edge = DEEP;
            for (int i = 0; i <= 40; i++) {
                double[] at = PAD.loc(polar(o, a, b, fw, k, i / 40.0 * TAU, 3 + g * 19, 3 - h * 3));
                if (was != null) PAD.line(was, at, h == 1 ? MID : HOT, 1 - g * g, 1 - g * g, 3);
                was = at;
            }
        }
        PAD.edge = MID;
        for (int h = 0; h < 4; h++) {
            double[] was = null;
            for (int i = 0; i <= 22; i++) {
                double u = i / 22.0;
                double[] at = PAD.loc(polar(o, a, b, fw, k, h * TAU / 4 + t * 7 + u * 2.6, 2 + u * (5 + f * 13), 2 + u * 4));
                if (was != null) PAD.line(was, at, WHITE, (1 - f) * (1 - (u - 1 / 22.0) * .6), (1 - f) * (1 - u * .6), 4);
                was = at;
            }
        }
        PAD.draw();
        glow(vc, v, o, k, 17 * (1 - f) + 4, HOT, .6 * (1 - f), 1.8, 1);
    }

    private static Vector3f across(Vector3f fw) {
        Vector3f a = new Vector3f(fw).cross(0f, 1f, 0f);
        return a.length() < .1f ? new Vector3f(1, 0, 0) : a.normalize();
    }

    private static Vector3f polar(Vector3f o, Vector3f a, Vector3f b, Vector3f fw, double k, double angle, double r, double ahead) {
        return new Vector3f(o).fma((float) (Math.cos(angle) * r * k), a).fma((float) (Math.sin(angle) * r * k), b).fma((float) (ahead * k), fw);
    }

    // ------------------------------------------------------------------ чидори

    /** Молния: прямые куски с острыми изломами, от неё одна ветка. Место — в мире, amp — размах излома в мерках. */
    private static void zap(Vector3f a, Vector3f b, double k, int seed, double amp, double al, int z, boolean fork, int rgb) {
        double len = a.distance(b) / k;
        int n = Math.min(24, Math.max(3, round(len / 2.6)));
        Vector3f[] l = new Vector3f[n + 1];
        for (int i = 0; i <= n; i++) {
            l[i] = new Vector3f(a).lerp(b, i / (float) n);
            if (i > 0 && i < n) l[i] = shift(l[i], 2 * amp * k, hash(seed, i, 3) - .5, hash(seed, i, 4) - .5, hash(seed, i, 5) - .5);
        }
        PAD.edge = VIOLET;
        double[] was = PAD.loc(l[0]);
        for (int i = 1; i <= n; i++) {
            double[] at = PAD.loc(l[i]);
            PAD.line(was, at, rgb, al, al, z);
            was = at;
        }
        PAD.edge = 0;
        if (!fork || n <= 3) return;
        Vector3f p = l[1 + floor(hash(seed, 7) * (n - 2))], e = new Vector3f(b).sub(a).mul(.3f).add(p);
        zap(p, shift(e, 6 * k, hash(seed, 1) - .5, hash(seed, 2) - .5, hash(seed, 3) - .5), k, seed + 41, amp * .7, al * .9, z - 2, false, PALE);
    }

    /** Раскалённое ядро: рваная звезда, каждый миг другая. */
    private static void star(double r, int beat) {
        int n = 14, far = Math.min(40, (int) Math.ceil(r * 1.75));
        double[] l = new double[n];
        for (int i = 0; i < n; i++) l[i] = r * (i % 2 == 1 ? .62 + .2 * hash(i, beat) : .95 + .75 * hash(i, beat, 2));
        PAD.edge = VIOLET;
        for (int j = -far; j < far; j++) for (int i = -far; i < far; i++) {
            double x = i + .5, y = j + .5, a = (Math.atan2(y, x) / TAU + 1) % 1 * n;
            int q = floor(a);
            double u = Math.hypot(x, y) / lerp(a - q, l[q % n], l[(q + 1) % n]);
            if (u < 1) PAD.put(i, j, .4, u < .5 ? WHITE : u < .74 ? HOT : PALE, 1, 4);
        }
        PAD.edge = 0;
    }

    /**
     * Чидори вокруг кисти. Мерки и удар — как у расенгана. run — куда сносит разряды на бегу (единичный, назад; null — стоит), pace — насколько
     * быстро 0…1, way — пройденный путь в мерках: разряды за рукой привязаны к нему, а не к кадру.
     */
    static void chidori(VertexConsumer vc, View v, Matrix4f m, double x, double tip, double s, double hit, boolean near, Vector3f run, double pace, double way, double t) {
        Vector3f fw = m.transformDirection(0f, PX, 0f, new Vector3f());
        double k = fw.length();
        if (k < 1.0E-5) return;
        fw.normalize();
        Vector3f o = m.transformPosition((float) x * PX, (float) (tip + (near ? 2.2 : 1.4)) * PX, 0f, new Vector3f());
        double born = Math.min(1, s * 4), size = (near ? .62 : 1) * born, power = .55 + .45 * s, fl = .8 + .4 * hash(floor(t * 15), 5), cell = near ? .42 : .6;
        int beat = floor(t * 12);
        boolean runs = run != null && pace > .15, striking = hit >= 0 && hit < 1, low = !near && !Double.isNaN(v.ground);
        if (born > .1) {
            if (low) shine(vc, v, o, .34 * fl * born);
            glow(vc, v, o, k, 15 * size * power * fl, VIOLET, .55, 2, -1);
            glow(vc, v, o, k, 9 * size * fl, MID, .75, 1.6, -.5);
            PAD.begin(vc, v, o, k, cell);
            star((near ? 6 : 5.6) * power * born * (.9 + .2 * hash(beat, 9)), beat);
            int arcs = striking ? 2 : round(6 * s);
            for (int i = 0; i < arcs; i++) {
                int h = floor(t * 12 + i * .4);
                Vector3f d = new Vector3f((float) (hash(i, h, 1) - .5), (float) (hash(i, h, 2) - .4), (float) (hash(i, h, 3) - .5));
                if (runs) d.fma((float) (.5 * pace), run);
                if (d.length() < .01f) continue;
                zap(o, new Vector3f(o).fma((float) ((8 + 7 * hash(i, h, 6)) * size * (.5 + .5 * s) * k), d.normalize()), k, i * 17 + h * 3, 2.1 * size, 1, 5, true, WHITE);
            }
            if (low) for (int i = 0; i < (runs ? 2 : 1 + round(s)); i++) ground(vc, v, o, k, i, runs ? run : null, t);
            if (runs) stream(o, k, run, pace, way);
            PAD.draw();
            for (int i = 0; i < 6; i++) {
                double c = t * 2.2 + hash(i, 3), f = c % 1, a = hash(i, floor(c)) * TAU, r = (4 + 9 * f) * size;
                Vector3f p = new Vector3f(o).fma((float) (Math.cos(a) * r * k), v.right).fma((float) ((Math.sin(a) * r - 4 * f * f * size) * k), v.up);
                square(vc, p, v.right, v.up, (float) (.3 * size * k), argb(1 - f, i % 2 == 1 ? WHITE : PALE));
            }
        }
        if (striking) pierce(vc, v, o, fw, k, hit, beat);
    }

    /** Свет на опоре под рукой. */
    private static void shine(VertexConsumer vc, View v, Vector3f o, double al) {
        int cx = floor((o.x + v.camX) * 16), cz = floor((o.z + v.camZ) * 16);
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
            double r = Math.hypot(x, z) / 7.5;
            if (r < 1) flat(vc, v, cx + x, cz + z, .008, MID, round((1 - r) * 5) / 5.0 * al);
        }
    }

    /** Разряд в опору: пятно и искры там, куда ударил. */
    private static void ground(VertexConsumer vc, View v, Vector3f o, double k, int i, Vector3f run, double t) {
        double c = t * 7 + i * .5, f = c % 1;
        int h = floor(c);
        Vector3f g = new Vector3f((float) (o.x + (hash(i, h, 1) - .5) * 20 * k), (float) (v.ground + .02), (float) (o.z + (hash(i, h, 2) - .5) * 14 * k));
        if (run != null) g.add((float) (run.x * 8 * k), 0, (float) (run.z * 8 * k));
        if (g.distance(o) > 34 * k) return;
        zap(o, g, k, i * 29 + h, 2.6, 1, 5, true, WHITE);
        int cx = floor((g.x + v.camX) * 16), cz = floor((g.z + v.camZ) * 16);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            int r = Math.abs(x) + Math.abs(z);
            if (r < 3) flat(vc, v, cx + x, cz + z, .012, r < 1 ? WHITE : r < 2 ? PALE : VIOLET, r < 1 ? 1 : r < 2 ? .85 : .5);
        }
        for (int j = 0; j < 7; j++) {
            double a = j / 7.0 * TAU + h, r = 1.5 + f * 5;
            double[] p = PAD.loc(shift(g, k, Math.cos(a) * r, .3 + Math.sin(Math.PI * f) * 4 * hash(j, h), Math.sin(a) * r));
            PAD.put(p[0], p[1], p[2], j % 2 == 1 ? WHITE : PALE, 1 - f * .6, 6);
        }
    }

    /** На бегу три разряда тянутся за рукой; изломы стоят на месте, пока рука уходит вперёд. */
    private static void stream(Vector3f o, double k, Vector3f run, double pace, double way) {
        Vector3f side = across(run), up = new Vector3f(side).cross(run);
        int n = 6 + round(10 * pace);
        double step = 2.6;
        PAD.edge = VIOLET;
        for (int h = 0; h < 3; h++) {
            double[] was = PAD.loc(o);
            for (int i = 1; i <= n; i++) {
                int g = floor(way / step) - i;
                double in = Math.min(1, i / 2.0), u = (i - 1) / (double) n;
                double[] at = PAD.loc(new Vector3f(o).fma((float) (i * step * k), run).fma((float) ((hash(g, h) - .5) * 4.2 * in * k), side).fma((float) ((hash(g, h, 4) - .5) * 4.6 * in * k), up));
                PAD.line(was, at, u < .45 ? WHITE : u < .75 ? PALE : VIOLET, 1 - u * .55, 1 - u * .55, h > 0 ? 3 : 4);
                was = at;
            }
        }
        PAD.edge = 0;
    }

    /** Удар: вспышка и молнии вперёд, сквозь цель. */
    private static void pierce(VertexConsumer vc, View v, Vector3f o, Vector3f fw, double k, double f, int beat) {
        Vector3f a = across(fw), b = new Vector3f(fw).cross(a), c = new Vector3f(o).fma((float) (3 * k), fw);
        PAD.begin(vc, v, o, k, .7);
        for (int i = 0; i < 6; i++) {
            double l = (9 + 15 * f) * (.7 + .6 * hash(i, beat, 2)) * .8;
            zap(c, polar(o, a, b, fw, k, i / 6.0 * TAU + hash(i, beat), l, 5 + 9 * hash(i, beat, 3)), k, i * 7 + beat * 3, 1.8, f < .75 ? 1 : .5, 5, false, f < .5 ? WHITE : PALE);
        }
        PAD.draw();
        glow(vc, v, c, k, 22 * (1 - f) + 4, HOT, .7 * (1 - f), 1.7, 1);
    }

    // ------------------------------------------------------------------ борозда

    /** След руки на опоре: место в мире, путь от начала (в пикселях) и цвет земли. gap — между этой точкой и прошлой опоры не было. */
    record Mark(double x, double y, double z, double way, int soil, boolean gap) {}

    /** Сколько пикселей пути видна борозда, если бежать не спеша. */
    static final double FURROW = 40;

    /**
     * Борозда за рукой (marks — от старых к новым): перёд скруглён и раскалён, края рваные, хвост сужается. length — длина в пикселях, front — где
     * сейчас рука по пути, fade — угасание, когда рука уже не пашет.
     */
    static void furrow(PixelPen pen, java.util.List<Mark> marks, double front, double length, double fade, double t) {
        double k = FURROW / length;
        for (int n = marks.size() - 1; n > 0; n--) {
            Mark b = marks.get(n), a = marks.get(n - 1);
            if (b.gap || front - b.way > length) continue;
            double len = b.way - a.way, dx = (b.x - a.x) * 16, dz = (b.z - a.z) * 16, flat = Math.hypot(dx, dz);
            if (len < .01 || flat < .01) continue;
            for (int row = (int) Math.ceil(a.way); row < b.way; row++) {
                double u = (row - a.way) / len, real = front - row, d = real < 14 ? real : 14 + (real - 14) * k;
                if (real < 0 || d > FURROW) continue;
                double e = 1 - Math.min(1, d / 6), w = (2.7 * Math.sqrt(1 - e * e) + (d > 4 ? (hash(row, 5) - .4) * 1.2 : 0)) * (1 - Math.max(0, (d - 24) / 16));
                if (w < .35) continue;
                int bend = d > 7 ? round(hash(Math.floorDiv(row, 5), 6) - .5) : 0;
                double old = 1 - (d / FURROW) * (d / FURROW);
                for (int x = -4; x <= 4; x++) {
                    int q = Math.abs(x);
                    if (q > w) continue;
                    boolean edge = q > w - 1;
                    int soil = mix(0, b.soil, edge ? .62 : .32), c = d < 3 ? edge ? PALE : WHITE : d < 8 ? edge ? VIOLET : HOT : d < 14 && !edge ? PALE : soil;
                    pen.flat(lerp(u, a.x, b.x) - dz / flat * (x + bend) / 16, lerp(u, a.y, b.y) + .01, lerp(u, a.z, b.z) + dx / flat * (x + bend) / 16, 1.03, (d < 14 ? .95 : .9 * old) * fade, c);
                }
            }
        }
        if (marks.isEmpty() || fade < 1) return;
        Mark last = marks.get(marks.size() - 1);
        // Комья земли из-под руки.
        for (int j = 0; j < 9; j++) {
            double c = t * 3.2 + hash(j, 77) * 9, f = c % 1, at = front - 24 * f;
            int h = floor(c);
            Mark m = last;
            for (int n = marks.size() - 1; n >= 0 && marks.get(n).way > at; n--) m = marks.get(n);
            double a = hash(j, h) * TAU, r = (1 + 5 * f) / 16;
            pen.face(pen.at(m.x + Math.cos(a) * r, m.y + (.6 + 18 * f * (1 - f) * (.4 + .6 * hash(j, h, 3))) / 16, m.z + Math.sin(a) * r), 0, 0, 1.2 * (1 - f * .4), 1, mix(0, m.soil, j % 3 == 0 ? .85 : .65));
        }
    }
}
