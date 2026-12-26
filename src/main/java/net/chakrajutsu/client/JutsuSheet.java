package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.argb;
import static net.chakrajutsu.client.ChakraPixels.floor;
import static net.chakrajutsu.client.ChakraPixels.lerp;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/** Общее для больших техник: сетка пикселей лицом к камере (у клетки сила и глубина, сила рисуется ступенями цвета) и плавный шум. Одна на поток отрисовки. */
final class JutsuSheet {
    static final int N = 72, W = 2 * N;
    final float[] heat = new float[W * W], depth = new float[W * W];
    final int[] used = new int[W * W];
    /** Ступени от самой жаркой: порог, цвет, непрозрачность. */
    private final double[] step, solid;
    private final int[] hue;
    int count;
    JutsuShapes.View view;
    final Vector3f o = new Vector3f(), q = new Vector3f();
    double cell, dist;

    JutsuSheet(double[] step, int[] hue, double[] solid) {
        this.step = step;
        this.hue = hue;
        this.solid = solid;
    }

    void begin(JutsuShapes.View view, Vector3f o, double cell) {
        this.view = view;
        this.o.set(o);
        this.cell = cell;
        dist = Math.max(.05, -o.dot(view.back()));
    }

    /** Остаётся самое жаркое; depth — ближе к глазу, в блоках. */
    void put(int i, int j, double h, double d) {
        if (h <= step[step.length - 1] || i < -N || j < -N || i >= N || j >= N) return;
        int k = (j + N) * W + i + N;
        if (heat[k] == 0) used[count++] = k;
        else if (h <= heat[k]) return;
        heat[k] = (float) h;
        depth[k] = (float) d;
    }

    private void corner(VertexConsumer vc, double i, double j, double d, int c) {
        q.set(o).fma((float) (i * cell), view.right()).fma((float) (j * cell), view.up()).mul((float) (1 - Math.min(.7, d / dist)));
        vc.addVertex(q.x, q.y, q.z).setColor(c);
    }

    void draw(VertexConsumer vc, double alpha) {
        for (int n = 0; n < count; n++) {
            int k = used[n], i = k % W - N, j = k / W - N, s = 0;
            while (heat[k] < step[s]) s++;
            int c = argb(solid[s] * alpha, hue[s]);
            double d = depth[k];
            corner(vc, i, j + 1, d, c);
            corner(vc, i + 1, j + 1, d, c);
            corner(vc, i + 1, j, d, c);
            corner(vc, i, j, d, c);
            heat[k] = 0;
        }
        count = 0;
    }

    private static double lattice(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1103515245;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
    }

    /** Плавный шум 0…1. */
    static double noise(double x, double y, double z) {
        int i = floor(x), j = floor(y), k = floor(z);
        double u = x - i, v = y - j, w = z - k;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        w = w * w * (3 - 2 * w);
        double a = lerp(v, lerp(u, lattice(i, j, k), lattice(i + 1, j, k)), lerp(u, lattice(i, j + 1, k), lattice(i + 1, j + 1, k)));
        double b = lerp(v, lerp(u, lattice(i, j, k + 1), lattice(i + 1, j, k + 1)), lerp(u, lattice(i, j + 1, k + 1), lattice(i + 1, j + 1, k + 1)));
        return lerp(w, a, b);
    }

    static void square(VertexConsumer vc, Vector3f o, Vector3f r, Vector3f u, double h, int c) {
        float x = (float) h;
        vc.addVertex(o.x + (u.x - r.x) * x, o.y + (u.y - r.y) * x, o.z + (u.z - r.z) * x).setColor(c);
        vc.addVertex(o.x + (u.x + r.x) * x, o.y + (u.y + r.y) * x, o.z + (u.z + r.z) * x).setColor(c);
        vc.addVertex(o.x + (r.x - u.x) * x, o.y + (r.y - u.y) * x, o.z + (r.z - u.z) * x).setColor(c);
        vc.addVertex(o.x - (u.x + r.x) * x, o.y - (u.y + r.y) * x, o.z - (u.z + r.z) * x).setColor(c);
    }
}
