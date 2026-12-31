package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.chakrajutsu.jutsu.Dojutsu;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Чужая чакра глазами Шарингана и Бьякугана (0.9.0.17). Перенос утверждённого превью художника (preview-chakra-fx/speed-code/Sight.java.txt,
 * Дизайн.md «Чакра внутри тела»): та же сетка пикселей лицом к камере, что у ChakraSpots, но вместо пятен Птицы —
 * <ul>
 *   <li><b>Шаринган:</b> контур всего тела и точки печатей цвета стихии. Пустые точки и каналы не видны.</li>
 *   <li><b>Бьякуган:</b> тело тёмное, внутри все каналы и все точки (пустые — чёрные гнёзда). Вдали точки 1×1 пропадают: каналы и свечение полных.</li>
 * </ul>
 * Точка: 1×1 пиксель; заряжается — голубеет и ярчает; полная — с ореолом, при многих заряженных ореолы слабее. Файлы художника не тронуты.
 */
final class DojutsuSight {
    /** Какой взгляд: 0 — обычная Птица (ChakraSpots), 1 — Шаринган, 2 — Бьякуган. */
    static final int BIRD = 0, SHARINGAN = 1, BYAKUGAN = 2;
    /** Тёмная заливка тела у Бьякугана: тип без метки ByakuganMask (имя chakrajutsu_hud…) — тело под ней остаётся чёрно-белым, цветные только каналы и точки. */
    private static final int BODY_FILL = 0x0A1020;
    private static final RenderType FILL = fillType("chakrajutsu_hud_sight_fill", RenderStateShard.LEQUAL_DEPTH_TEST), FILL_WALL = fillType("chakrajutsu_hud_sight_fill_wall", RenderStateShard.GREATER_DEPTH_TEST);
    /** Заливку тела отложить до drawFill (свой буфер нельзя брать посреди чужого: MultiBufferSource закрывает прежний). */
    private static boolean split, drawn;
    private static float lastNear;
    private static double lastSee;

    private static RenderType fillType(String name, RenderStateShard.DepthTestStateShard depth) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 14,
                false, true, RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(depth).setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    }

    /** Следующий draw оставит заливку тела на потом: её дорисует fillAfter своим типом. */
    static void splitFill() {
        split = true;
        drawn = false;
    }

    /** Дорисовать отложенную заливку тела прошлого draw (тип без метки Бьякугана). */
    static void fillAfter(MultiBufferSource buffers, boolean wall) {
        boolean was = drawn;
        split = drawn = false;
        if (!was) return;
        VertexConsumer vc = buffers.getBuffer(wall ? FILL_WALL : FILL);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; ) {
            int i = y * W + x, from = x++;
            if (alpha[i] <= .02 || rgb[i] != BODY_FILL) continue;
            while (x < W && alpha[y * W + x] == alpha[i] && rgb[y * W + x] == rgb[i]) x++;
            plate(vc, lastNear, from, x, y, argb(Math.min(1, alpha[i]) * lastSee, rgb[i]));
        }
    }
    private static final float PX = .9375f / 16;
    private static final int W = 112, H = 112;
    /** {часть, x, y, z}: где чакра печати (порядок HandSeal), из превью. */
    private static final float[][][] AT = {{{0, 0, -6.5f, -3}}, {{1, 0, 2, 1.5f}, {1, 0, 5, 1.5f}, {1, 0, 8, 1.5f}}, {{4, 0, 3, 0}, {5, 0, 3, 0}},
            {{0, -4, -4, 0}, {0, 4, -4, 0}}, {{1, 0, .3f, -1}}, {{4, 0, 10.5f, 0}, {5, 0, 10.5f, 0}}, {{1, 0, 3, -1}}, {{1, 0, 6, -1}},
            {{2, -1, 9, 0}, {3, 1, 9, 0}}, {{0, -2, -3.5f, -4}, {0, 2, -3.5f, -4}}, {{1, 0, 9, -1}}, {{2, -1, -.5f, 0}, {3, 1, -.5f, 0}}};
    private static final double[] SIZE = {2.2, 1.7, 2.6, 1.7, 1.8, 2.3, 2.8, 2.4, 2.8, 1.3, 2.8, 2.4};
    /** Каналы: от солнечного сплетения вверх к голове и рукам, вниз к ногам (превью). */
    private static final float[][][] TREE = {{{1, 0, 6, 0}, {1, 0, 3, 0}, {1, 0, .3f, 0}, {0, 0, -3.5f, 0}, {0, 0, -6.5f, 0}},
            {{1, 0, 1.5f, 0}, {2, -1, -.5f, 0}, {2, -1, 4.5f, 0}, {2, -1, 9, 0}}, {{1, 0, 1.5f, 0}, {3, 1, -.5f, 0}, {3, 1, 4.5f, 0}, {3, 1, 9, 0}},
            {{1, 0, 6, 0}, {1, 0, 9, 0}, {4, 0, .5f, 0}, {4, 0, 5.5f, 0}, {4, 0, 10.5f, 0}}, {{1, 0, 6, 0}, {1, 0, 9, 0}, {5, 0, .5f, 0}, {5, 0, 5.5f, 0}, {5, 0, 10.5f, 0}},
            {{0, 0, -3.5f, 0}, {0, -4, -4, 0}}, {{0, 0, -3.5f, 0}, {0, 4, -4, 0}}, {{0, 0, -3.5f, 0}, {0, -2, -3.5f, -4}}, {{0, 0, -3.5f, 0}, {0, 2, -3.5f, -4}}};
    /** Части тела в пикселях модели: голова, туловище, руки, ноги. */
    private static final float[][] BOX = {{-4, -8, -4, 4, 0, 4}, {-4, 0, -2, 4, 12, 2}, {-3, -2, -2, 1, 10, 2}, {-1, -2, -2, 3, 10, 2},
            {-2, 0, -2, 2, 12, 2}, {-2, 0, -2, 2, 12, 2}};
    /** Часть тела, где чакра печати (для контура Шарингана). */
    private static final int[][] PARTS = {{0}, {1}, {4, 5}, {0}, {0, 1}, {4, 5}, {1}, {1}, {2, 3}, {0}, {1}, {2, 3}};
    /** Область покрова, по которой видна стихия печати (BodyNature: голова, туловище, руки, ноги, всё тело); −1 — своей стихии нет. */
    private static final int[] REGION = {-1, 4, 3, -1, 0, 3, 3, -1, 2, 0, 1, -1};

    private static final double[] alpha = new double[W * H];
    private static final int[] rgb = new int[W * H];
    private static final byte[] body = new byte[W * H];
    private static Vector3f mid, right, up, z;
    private static float dist;
    /** Сгибы частей в этом вызове draw. */
    private static BendPart[] bends;

    private DojutsuSight() {}

    /** Взгляд своих глаз сейчас: Шаринган (любой из трёх) или Бьякуган, пока в Птице есть чакра; иначе обычная Птица. */
    static int mode() {
        var me = net.minecraft.client.Minecraft.getInstance().player;
        if (me == null || !EyeGlow.eyesLit(me)) return BIRD;
        int k = EyeGlow.selfKind();
        if (k == Dojutsu.BYAKUGAN) return BYAKUGAN;
        return k == Dojutsu.SHARINGAN || k == Dojutsu.SHARINGAN_1 || k == Dojutsu.SHARINGAN_2 ? SHARINGAN : BIRD;
    }

    /** Стихия каждой печати по покровам игрока (ClientState.shroud): номер Nature, 0 — обычная чакра. */
    static int[] natures(int shroud) {
        int[] out = new int[REGION.length];
        for (int s = 0; s < out.length; s++) if (REGION[s] >= 0) out[s] = Math.max(0, (shroud >> REGION[s] * 3 & 7) - 1);
        return out;
    }

    /**
     * parts — части тела в пространстве камеры; q — заряд печатей 0…1; nat — стихия печатей; bright — насколько ярко видно;
     * far — далеко (точки 1×1 пропадают); wall — слой сквозь стены.
     */
    static void draw(VertexConsumer vc, Matrix4f[] parts, float[] q, int[] nat, Vector3f cameraUp, double bright, int look, boolean far, double t, boolean wall) {
        draw(vc, parts, q, nat, cameraUp, bright, look, far, t, wall, false);
    }

    /** feeding — копит прямо сейчас: Бьякуган видит сгустки, бегущие по каналам от солнечного сплетения, Шаринган — пиксели, летящие к заряжаемым точкам. */
    static void draw(VertexConsumer vc, Matrix4f[] parts, float[] q, int[] nat, Vector3f cameraUp, double bright, int look, boolean far, double t, boolean wall,
                     boolean feeding) {
        draw(vc, parts, new BendPart[BOX.length], q, nat, cameraUp, bright, look, far, t, wall, feeding);
    }

    /** bends — где части согнуты (локти, колени, запястья); null внутри — часть прямая. */
    static void draw(VertexConsumer vc, Matrix4f[] parts, BendPart[] bends, float[] q, int[] nat, Vector3f cameraUp, double bright, int look, boolean far, double t,
                     boolean wall, boolean feeding) {
        DojutsuSight.bends = bends;
        mid = parts[1].transformPosition(new Vector3f(0, 6 / 16f, 0));
        dist = mid.length();
        if (dist < .3f || look == BIRD) return;
        z = new Vector3f(mid).div(-dist);
        right = new Vector3f(cameraUp).cross(z);
        if (right.lengthSquared() < 1.0E-6f) return;
        right.normalize();
        up = new Vector3f(z).cross(right);
        Arrays.fill(alpha, 0);
        Arrays.fill(body, (byte) 0);
        for (int i = 0; i < BOX.length; i++) {
            float[] cuts = LimbBend.cuts(bends[i], BOX[i][1], BOX[i][4]); // согнутая рука или нога — куски до сустава и за ним
            for (int k = 0; k + 1 < cuts.length; k++) fillBox(parts[i], bends[i], BOX[i], cuts[k], cuts[k + 1], (byte) (i + 1));
        }
        int lit = 0;
        for (float v : q) if (v > .05f) lit++;
        boolean many = lit > 3;
        double pulse = .5 + .5 * Math.sin(t * Math.PI * 4);
        if (look == SHARINGAN) {
            double[] hot = new double[BOX.length];
            for (int s = 0; s < q.length; s++) for (int p : PARTS[s]) hot[p] = Math.max(hot[p], q[s]);
            int[] hue = HUE[0];
            for (int y = 1; y < H - 1; y++) for (int x = 1; x < W - 1; x++) {
                int i = y * W + x;
                if (body[i] != 0) continue;
                int n = body[i - 1] != 0 ? body[i - 1] : body[i + 1] != 0 ? body[i + 1] : body[i - W] != 0 ? body[i - W] : body[i + W];
                if (n == 0) continue;
                double h = hot[n - 1];
                put(i, h > .05 ? .3 + .7 * h : .22, h > .05 ? mix(mix(hue[2], hue[1], h), hue[0], h < 1 ? 0 : .5 * pulse) : hue[2]);
            }
            for (int s = 0; s < q.length; s++) if (q[s] >= .05f) for (float[] g : AT[s]) point(parts, g, s, q[s], HUE[Math.min(HUE.length - 1, nat[s])], pulse, false, many, far);
            if (feeding && !far) for (int s = 0; s < q.length; s++) if (q[s] >= .05f && q[s] < .99f) for (float[] g : AT[s]) { // пиксели слетаются к точке
                double[] c = proj(parts, g);
                if (c == null) continue;
                int[] h = HUE[Math.min(HUE.length - 1, nat[s])];
                for (int k = 0; k < 3; k++) {
                    double ph = (t * 1.6 + k / 3.0 + s * .37) % 1, ang = 6.283 * hash(s, k, floor(t * 1.6 + k / 3.0 + s * .37)), rr = 7 * (1 - ph);
                    put(floor(c[0] + Math.cos(ang) * rr), floor(c[1] + Math.sin(ang) * rr), .35 + .55 * ph, h[1]);
                }
            }
        } else {
            for (int i = 0; i < W * H; i++) if (body[i] != 0) put(i, .74, BODY_FILL);
            int dim = mix(DEEP, 0x0A1430, .35);
            for (float[][] b : TREE) for (int i = 0; i + 1 < b.length; i++) line(proj(parts, b[i]), proj(parts, b[i + 1]), .62, dim);
            if (feeding) for (int n = 0; n < TREE.length; n++) { // сгустки бегут по каналу от сплетения
                float[][] b = TREE[n];
                double ph = (t * 1.2 + n * .23) % 1 * (b.length - 1);
                int seg = Math.min(b.length - 2, (int) ph);
                double[] a0 = proj(parts, b[seg]), a1 = proj(parts, b[seg + 1]);
                if (a0 == null || a1 == null) continue;
                double k = ph - seg;
                int x = floor(lerp(k, a0[0], a1[0])), y = floor(lerp(k, a0[1], a1[1]));
                put(x, y, .95, HOT);
                put(x + 1, y, .55, MID); put(x - 1, y, .55, MID); put(x, y + 1, .55, MID); put(x, y - 1, .55, MID);
            }
            for (int s = 0; s < q.length; s++) for (float[] g : AT[s]) point(parts, g, s, q[s], HUE[0], pulse, true, many, far);
        }
        float near = Math.max(.3f, 1 - .75f / dist);
        double see = bright * (wall ? ClientConfig.spotWallAlpha() : 1.0);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; ) {
            int i = y * W + x, from = x++;
            if (alpha[i] <= .02) continue;
            while (x < W && alpha[y * W + x] == alpha[i] && rgb[y * W + x] == rgb[i]) x++;
            if (split && rgb[i] == BODY_FILL) continue;
            plate(vc, near, from, x, y, argb(Math.min(1, alpha[i]) * see, rgb[i]));
        }
        lastNear = near;
        lastSee = see;
        drawn = split;
    }

    /** Точка печати (из превью): пустая — чёрное гнездо (только Бьякуган); с чакрой голубеет и разгорается; полная светится ореолом. */
    private static void point(Matrix4f[] parts, float[] g, int s, double q, int[] h, double pulse, boolean empty, boolean many, boolean far) {
        double[] c = proj(parts, g);
        if (c == null) return;
        pointAt(c, s, q, h, pulse, empty, many, far);
    }

    /**
     * Одна точка чакры глазами Бьякугана — у обычного моба (корова, паук): без тела и каналов, в середине тела center (пространство камеры).
     * Вид точки тот же, что у точек игрока (pointAt), размер — как у печати Лошади (у сердца).
     */
    static void one(VertexConsumer vc, Vector3f center, double q, Vector3f cameraUp, double bright, boolean far, double t, boolean wall) {
        one(vc, center, 0f, q, cameraUp, bright, far, t, wall);
    }

    /** reach — на сколько блоков точку вынести к камере: точка в середине тела иначе прячется в нём (паук, слизень), её закрывает само тело. */
    static void one(VertexConsumer vc, Vector3f center, float reach, double q, Vector3f cameraUp, double bright, boolean far, double t, boolean wall) {
        float len = center.length();
        mid = len > reach + .3f ? new Vector3f(center).mul((len - reach) / len) : new Vector3f(center);
        dist = mid.length();
        if (dist < .3f) return;
        z = new Vector3f(mid).div(-dist);
        right = new Vector3f(cameraUp).cross(z);
        if (right.lengthSquared() < 1.0E-6f) return;
        right.normalize();
        up = new Vector3f(z).cross(right);
        Arrays.fill(alpha, 0);
        pointAt(new double[]{0, 0}, net.chakrajutsu.jutsu.HandSeal.HORSE.ordinal(), q, HUE[0], .5 + .5 * Math.sin(t * Math.PI * 4), true, false, far);
        float near = Math.max(.3f, 1 - .75f / dist);
        double see = bright * (wall ? ClientConfig.spotWallAlpha() : 1.0);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; ) {
            int i = y * W + x, from = x++;
            if (alpha[i] <= .02) continue;
            while (x < W && alpha[y * W + x] == alpha[i] && rgb[y * W + x] == rgb[i]) x++;
            plate(vc, near, from, x, y, argb(Math.min(1, alpha[i]) * see, rgb[i]));
        }
    }

    private static void pointAt(double[] c, int s, double q, int[] h, double pulse, boolean empty, boolean many, boolean far) {
        int X = floor(c[0]), Y = floor(c[1]);
        if (q < .05) {
            if (!empty || far) return;
            for (int y = -1; y < 2; y++) for (int x = -1; x < 2; x++) {
                if (x == 0 && y == 0) put(X, Y, 1, 0x000002);
                else if (x == 0 || y == 0) put(X + x, Y + y, .63, 0x3C4C6C);
            }
            return;
        }
        double full = clamp((q - .7) / .3);
        if (far && full <= 0) return; // вдали видно только свечение полных
        double r = .45 + (many ? .1 : .9) * full * (SIZE[s] / 2.8) + .12 * pulse * full, soft = many ? .5 : 1;
        int core = mix(mix(h[2], h[1], clamp(q * 1.5)), h[0], .15 * q + .85 * full * full), ring = mix(0x04060C, mix(h[1], h[2], .2), clamp(q * 1.05 - .12));
        for (int y = (int) (c[1] - r - 5); y <= c[1] + r + 5; y++) for (int x = (int) (c[0] - r - 5); x <= c[0] + r + 5; x++) {
            double d = Math.hypot(x - X, y - Y);
            if (d < .5) { if (!far) put(x, y, 1, core); }
            else if (d < r + .75) put(x, y, full > 0 ? 1 - .25 * full : .72, ring);
            else if (full > 0 && d < r + 1.8) put(x, y, .55 * full * soft, h[1]);
            else if (full > 0 && d < r + 2.9) put(x, y, .3 * full * soft, h[2]);
            else if (full > 0 && d < r + 4) put(x, y, .14 * full * soft, h[2]);
        }
    }

    private static void line(double[] a, double[] b, double al, int color) {
        if (a == null || b == null) return;
        int n = (int) Math.ceil(Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1]))) + 1;
        for (int i = 0; i <= n; i++) {
            double k = i / (double) n;
            put(floor(lerp(k, a[0], b[0])), floor(lerp(k, a[1], b[1])), al, color);
        }
    }

    /** Точка части тела → клетка сетки (как ChakraSpots.spot); null — за камерой. */
    private static double[] proj(Matrix4f[] parts, float[] g) {
        return proj(parts[(int) g[0]], bends[(int) g[0]], g[1], g[2], g[3]);
    }

    private static double[] proj(Matrix4f part, BendPart bend, float x, float y, float zz) {
        Vector3f p = part.transformPosition(LimbBend.move(new Vector3f(x, y, zz), bend).div(16f));
        float deep = -p.dot(z);
        if (deep < .15f) return null;
        p.mul(dist / deep).sub(mid);
        return new double[]{p.dot(right) / PX, p.dot(up) / PX};
    }

    /** Силуэт куска части от y0 до y1: выпуклая оболочка восьми углов коробки на сетке. */
    private static void fillBox(Matrix4f part, BendPart bend, float[] b, float y0, float y1, byte id) {
        List<double[]> pts = new ArrayList<>(8);
        for (int k = 0; k < 8; k++) {
            double[] c = proj(part, bend, (k & 1) == 0 ? b[0] : b[3], (k & 2) == 0 ? y0 : y1, (k & 4) == 0 ? b[2] : b[5]);
            if (c == null) return;
            pts.add(c);
        }
        List<double[]> hull = hull(pts);
        double minY = 1e9, maxY = -1e9;
        for (double[] c : hull) { minY = Math.min(minY, c[1]); maxY = Math.max(maxY, c[1]); }
        for (int y = Math.max(-H / 2, floor(minY)); y <= Math.min(H / 2 - 1, maxY); y++) {
            double cy = y + .5, lo = 1e9, hi = -1e9;
            for (int i = 0; i < hull.size(); i++) {
                double[] a = hull.get(i), c = hull.get((i + 1) % hull.size());
                if ((a[1] <= cy) == (c[1] <= cy)) continue;
                double x = a[0] + (cy - a[1]) / (c[1] - a[1]) * (c[0] - a[0]);
                lo = Math.min(lo, x);
                hi = Math.max(hi, x);
            }
            for (int x = Math.max(-W / 2, (int) Math.round(lo)); x < Math.min(W / 2, Math.round(hi)); x++) body[(y + H / 2) * W + x + W / 2] = id;
        }
    }

    private static List<double[]> hull(List<double[]> p) {
        p.sort((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
        double[][] h = new double[p.size() * 2][];
        int k = 0;
        for (int i = 0; i < p.size(); i++) {
            while (k >= 2 && cross(h[k - 2], h[k - 1], p.get(i)) <= 0) k--;
            h[k++] = p.get(i);
        }
        for (int i = p.size() - 2, low = k + 1; i >= 0; i--) {
            while (k >= low && cross(h[k - 2], h[k - 1], p.get(i)) <= 0) k--;
            h[k++] = p.get(i);
        }
        return new ArrayList<>(Arrays.asList(h).subList(0, Math.max(1, k - 1)));
    }

    private static double cross(double[] o, double[] a, double[] b) {
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    }

    private static void put(int x, int y, double a, int color) {
        if (x < -W / 2 || x >= W / 2 || y < -H / 2 || y >= H / 2) return;
        put((y + H / 2) * W + x + W / 2, a, color);
    }

    private static void put(int i, double a, int color) {
        if (a <= .02 || alpha[i] >= a) return;
        alpha[i] = a;
        rgb[i] = color;
    }

    private static void plate(VertexConsumer vc, float near, int x0, int x1, int y, int color) {
        float a = (x0 - W / 2) * PX, b = (x1 - W / 2) * PX, c = (y - H / 2) * PX, d = c + PX;
        Vector3f p = new Vector3f();
        vertex(vc, p.set(mid).fma(a, right).fma(c, up).mul(near), color);
        vertex(vc, p.set(mid).fma(b, right).fma(c, up).mul(near), color);
        vertex(vc, p.set(mid).fma(b, right).fma(d, up).mul(near), color);
        vertex(vc, p.set(mid).fma(a, right).fma(d, up).mul(near), color);
    }
}