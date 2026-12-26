package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.*;

import java.util.Arrays;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Чакра внутри тела, какой её видит Птица (образец — preview-chakra-fx/inside.html, хозяин 24.12): размытые пиксельные пятна там, где чакра собрана.
 * Место видно, точная печать — нет. Все пятна ложатся на одну сетку лицом к камере, поэтому соседние не складываются в белое.
 * Классов игры здесь нет: рисунок можно снять без запуска.
 */
final class ChakraSpots {
    /** Где чакра печати (порядок HandSeal): {часть тела, x, y, z} в пикселях части; части — голова, туловище, руки, ноги. У Быка пятна нет: у него покров. */
    private static final float[][][] AT = {{{0, 0, -6.5f, -3}}, {}, {{4, 0, 3, 0}, {5, 0, 3, 0}}, {{0, -4, -4, 0}, {0, 4, -4, 0}}, {{1, 0, .3f, -1}},
            {{4, 0, 10.5f, 0}, {5, 0, 10.5f, 0}}, {{1, 0, 3, -1}}, {{1, 0, 6, -1}}, {{2, -1, 9, 0}, {3, 1, 9, 0}}, {{0, -2, -3.5f, -4}, {0, 2, -3.5f, -4}},
            {{1, 0, 9, -1}}, {{2, -1, -.5f, 0}, {3, 1, -.5f, 0}}};
    /** Размер пятен целиком (ядро, ореол, дрожь): хозяин 24.12, 0.9.0.9 — «меньше на 30%». */
    private static final double SPOT_SCALE = 0.7;
    private static final double[] SIZE = {2.2, 1.7, 2.6, 1.7, 1.8, 2.3, 2.8, 2.4, 2.8, 1.3, 2.8, 2.4};
    /** Слабая сенсорика видит только «заряжен»: ровная дымка по всему телу. */
    private static final float[][] WHOLE = {{0, 0, -4, 0}, {1, 0, 3, 0}, {1, 0, 9, 0}, {2, -1, 2, 0}, {2, -1, 8, 0}, {3, 1, 2, 0}, {3, 1, 8, 0},
            {4, 0, 3, 0}, {4, 0, 9, 0}, {5, 0, 3, 0}, {5, 0, 9, 0}};
    static final int SEALS = AT.length;
    private static final BendPart[] STRAIGHT = new BendPart[6];
    private static final int W = 96, H = 96;
    private static final float PX = .9375f / 16;
    private static final double[] alpha = new double[W * H];
    /** Цвет белого ядра пятна и во сколько он слабее остального (0.9.0.14). */
    private static final int CORE = mix(MID, HOT, .35);
    private static final double CORE_DIM = 0.67;
    private static final int[] rgb = new int[W * H];
    /** Во сколько раз пятно крупнее обычного в этом вызове draw. */
    private static float scale = 1f;

    private ChakraSpots() {}

    /**
     * parts — части тела в пространстве камеры; q — заряд каждой печати 0…1; bright — насколько ярко видно; coarse — без мест; feeding — копит прямо сейчас;
     * far — далеко: пиксели вдвое крупнее.
     */
    static void draw(VertexConsumer vc, Matrix4f[] parts, float[] q, Vector3f cameraUp, double bright, boolean coarse,
                     boolean feeding, boolean far, double t) {
        draw(vc, parts, q, cameraUp, bright, coarse, feeding, far, t, false);
    }

    /** wall — слой сквозь стены: своя непрозрачность spotWallAlpha (0.9.0.16), а не spotAlpha поверх прежнего множителя 0,5. */
    static void draw(VertexConsumer vc, Matrix4f[] parts, float[] q, Vector3f cameraUp, double bright, boolean coarse,
                     boolean feeding, boolean far, double t, boolean wall) {
        draw(vc, parts, q, cameraUp, bright, coarse, feeding, far ? 2f : 1f, t, wall);
    }

    /** Дальше 8 блоков пиксель растёт с расстоянием, и пятно на экране не мельчает (0.9.1.6): у Бога моб в 24 блоках был точкой. */
    static float grow(double dist) {
        return (float) Mth.clamp(dist / 8, 1, 12);
    }

    /** grow — во сколько раз пиксель пятна крупнее обычного. */
    static void draw(VertexConsumer vc, Matrix4f[] parts, float[] q, Vector3f cameraUp, double bright, boolean coarse,
                     boolean feeding, float grow, double t, boolean wall) {
        draw(vc, parts, STRAIGHT, q, cameraUp, bright, coarse, feeding, grow, t, wall);
    }

    /** bends — где части согнуты (локти, колени, запястья); null внутри — часть прямая. */
    static void draw(VertexConsumer vc, Matrix4f[] parts, BendPart[] bends, float[] q, Vector3f cameraUp, double bright, boolean coarse,
                     boolean feeding, float grow, double t, boolean wall) {
        Vector3f mid = parts[1].transformPosition(new Vector3f(0, 6 / 16f, 0));
        float dist = mid.length();
        if (dist < .3f) return;
        Vector3f z = new Vector3f(mid).div(-dist), right = new Vector3f(cameraUp).cross(z);
        if (right.lengthSquared() < 1.0E-6f) return;
        right.normalize();
        Vector3f up = new Vector3f(z).cross(right);
        // Пиксель крупнее вдвое не больше (как было «далеко»), а само пятно растёт на всё grow: на экране оно с расстоянием не мельчает.
        float cell = PX * Mth.clamp(grow, 1f, 2f);
        scale = Math.max(1f, grow);
        Arrays.fill(alpha, 0);
        int lit = 0;
        float most = 0;
        for (float v : q) {
            if (v > .02f) lit++;
            most = Math.max(most, v);
        }
        if (lit == 0) return;
        double tight = lit > 3 ? .8 : 1, pulse = .5 + .5 * Math.sin(t * 5.5), shake = feeding ? 1.1 * Math.abs(Math.sin(t * 9)) : 0;
        if (coarse) for (float[] g : WHOLE) spot(parts, bends, g, 2.4, .5f * most, mid, z, right, up, dist, cell, 1, pulse, shake, t);
        else for (int s = 0; s < SEALS; s++) if (q[s] > .02f) for (float[] g : AT[s]) spot(parts, bends, g, SIZE[s], q[s], mid, z, right, up, dist, cell, tight, pulse, shake, t);
        // Ближе к камере, чем тело, но на том же месте экрана: пятно не прячется в самом теле.
        float near = Math.max(.3f, 1 - .75f / dist);
        // Прозрачнее (хозяин 24.12, 0.9.0.14: «я всё-таки гирлянда»): общий множитель из конфига, белое ядро — ещё на треть слабее.
        double see = bright * (wall ? ClientConfig.spotWallAlpha() : ClientConfig.spotAlpha());
        for (int y = 0; y < H; y++) for (int x = 0; x < W; ) {
            int i = y * W + x, from = x++;
            if (alpha[i] <= .02) continue;
            while (x < W && alpha[y * W + x] == alpha[i] && rgb[y * W + x] == rgb[i]) x++;
            plate(vc, mid, right, up, cell, near, from, x, y, argb(alpha[i] * see * (rgb[i] == CORE ? CORE_DIM : 1), rgb[i]));
        }
    }

    private static void spot(Matrix4f[] parts, BendPart[] bends, float[] g, double size, float q, Vector3f mid, Vector3f z, Vector3f right, Vector3f up, float dist, float cell,
                             double tight, double pulse, double shake, double t) {
        Vector3f p = parts[(int) g[0]].transformPosition(LimbBend.move(new Vector3f(g[1], g[2], g[3]), bends[(int) g[0]]).div(16f));
        float deep = -p.dot(z);
        if (deep < .15f) return;
        p.mul(dist / deep).sub(mid);
        double k = PX / cell * SPOT_SCALE * scale, cx = p.dot(right) / cell, cy = p.dot(up) / cell;
        double r = ((size + 1.4 + .5 * pulse) * tight * (.5 + .6 * q) + shake * q) * k, a = .72 * (.4 + .6 * q) * Math.min(1, q * 6);
        int reach = (int) (r + 3 * k + 2), step = floor(t * 3.5);
        for (int y = floor(cy) - reach; y <= cy + reach; y++) for (int x = floor(cx) - reach; x <= cx + reach; x++) {
            int i = (y + H / 2) * W + x + W / 2;
            if (x < -W / 2 || x >= W / 2 || y < -H / 2 || y >= H / 2) continue;
            double d = Math.hypot(x + .5 - cx, y + .5 - cy) + (hash(x, y, step) - .5) * 1.6 * k;
            if (d >= r + 3 * k) continue;
            double b = a * (d < r * .5 ? .72 : d < r ? .5 : d < r + 1.5 * k ? .3 : .14);
            if (b <= alpha[i]) continue;
            alpha[i] = b;
            rgb[i] = d < r * .5 ? CORE : d < r ? MID : DEEP;
        }
    }

    private static void plate(VertexConsumer vc, Vector3f mid, Vector3f right, Vector3f up, float cell, float near, int x0, int x1, int y, int color) {
        float a = (x0 - W / 2) * cell, b = (x1 - W / 2) * cell, c = (y - H / 2) * cell, d = c + cell;
        Vector3f p = new Vector3f();
        vertex(vc, p.set(mid).fma(a, right).fma(c, up).mul(near), color);
        vertex(vc, p.set(mid).fma(b, right).fma(c, up).mul(near), color);
        vertex(vc, p.set(mid).fma(b, right).fma(d, up).mul(near), color);
        vertex(vc, p.set(mid).fma(a, right).fma(d, up).mul(near), color);
    }
}