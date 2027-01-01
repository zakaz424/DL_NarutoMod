package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.DEEP;
import static net.chakrajutsu.client.ChakraPixels.HOT;
import static net.chakrajutsu.client.ChakraPixels.MID;
import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.argb;
import static net.chakrajutsu.client.ChakraPixels.clamp;
import static net.chakrajutsu.client.ChakraPixels.hash;
import static net.chakrajutsu.client.ChakraPixels.mix;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Аура от долгого вливания (идея хозяина 01.01): вокруг тела беспорядочно летают рваные куски чакры. От тела они отдельно, чтобы не путать с покровом Быка.
 * Кусок — горсть вокселей, летит рывками по своему кольцу, крутится, крошится и гаснет, на его месте рождается другой. Камера в начале координат. Классов игры здесь нет.
 */
final class ChakraChunks {
    static final int MOST = 30;
    private static final double VOXEL = 1 / 16.0;

    private ChakraChunks() {}

    /** feet — ступни относительно камеры; grow 0…1 — как давно вливает (к концу растут число, размер и скорость); alpha — общее угасание; own — свой вид из глаз: куски не лезут в лицо. */
    static void draw(VertexConsumer vc, Vector3f feet, double grow, double alpha, boolean own, double sec) {
        for (int i = 0; i < MOST; i++) {
            double here = clamp((grow * (MOST + 4) - i) / 4) * alpha;
            if (here <= .02) continue;
            double span = 1.1 + 1.3 * hash(i, 1), life = sec / span + hash(i, 2), f = life - Math.floor(life);
            int born = (int) Math.floor(life);
            double in = clamp(f * 6), out = clamp((1 - f) * 3.2), way = hash(i, born, 3) > .3 ? 1 : -1;
            double gust = f + .09 * Math.sin(f * 19 + i), spin = way * (1.6 + 2.4 * hash(i, born, 4)) * (.7 + .6 * grow);
            double a = hash(i, born, 5) * TAU + gust * spin, r = (own ? 1.05 : .72) + .55 * hash(i, born, 6) + .22 * Math.sin(f * 9 + i * 2), y = .1 + 1.75 * hash(i, born, 7) + (hash(i, born, 8) - .25) * 1.1 * gust;
            Vector3f at = new Vector3f(feet).add((float) (Math.cos(a) * r), (float) y, (float) (Math.sin(a) * r));
            if (at.length() < .55) continue;
            Matrix4f m = new Matrix4f().translate(at).rotateY((float) (-a + f * 3 * way)).rotateX((float) (hash(i, born, 9) * 6 + f * 4)).rotateZ((float) (f * 2.6 * way));
            chunk(vc, m, i * 97 + born, in * out * here, out, (own ? .55 : 1) * (.75 + .6 * hash(i, born, 10) + .35 * grow));
            for (int k = 1; k < 4; k++) { // крошки позади
                double b = a - way * k * .13, h = y - .03 * k * (hash(i, k) - .3);
                Vector3f p = new Vector3f(feet).add((float) (Math.cos(b) * r), (float) h, (float) (Math.sin(b) * r));
                if (p.length() > .55) cube(vc, new Matrix4f().translate(p), 0, 0, 0, (.8 - .18 * k) * VOXEL, k == 1 ? MID : DEEP, in * out * here * (.75 - .18 * k));
            }
        }
    }

    /** Горсть вокселей 4×3×2: середина светлая, край синий; к концу жизни осыпается. */
    private static void chunk(VertexConsumer vc, Matrix4f m, int seed, double alpha, double whole, double size) {
        for (int x = 0; x < 5; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 2; z++) {
            double d = Math.abs(x - 2) * .5 + Math.abs(y - 1) * .7 + z * .25, odd = hash(seed, x + y * 5, z);
            if (d + odd * .9 > 1.45 * (.35 + .65 * whole)) continue;
            int c = d < .3 ? 0xFFFFFF : d < .75 ? mix(HOT, MID, odd) : odd > .5 ? MID : DEEP;
            cube(vc, m, (x - 2) * VOXEL * size, (y - 1) * VOXEL * size, (z - .5) * VOXEL * size, VOXEL * size, c, alpha * .92);
        }
    }

    private static void cube(VertexConsumer vc, Matrix4f m, double x, double y, double z, double size, int rgb, double alpha) {
        if (alpha < .03) return;
        float h = (float) (size / 2);
        for (int s = 0; s < 6; s++) {
            int axis = s / 2, sign = s % 2 == 0 ? 1 : -1;
            float[] n = new float[3], u = new float[3], v = new float[3];
            n[axis] = sign * h;
            u[(axis + 1) % 3] = h;
            v[(axis + 2) % 3] = h;
            Vector3f mid = m.transformPosition(new Vector3f((float) x + n[0], (float) y + n[1], (float) z + n[2]));
            Vector3f face = m.transformDirection(new Vector3f(n[0], n[1], n[2]));
            if (face.dot(mid) >= 0) continue;
            int c = argb(alpha, mix(rgb, DEEP, .24 * clamp(.5 - face.y / (2 * h)))); // снизу темнее
            for (int q = 0; q < 4; q++) {
                int p = q == 0 || q == 3 ? -1 : 1, w = q < 2 ? -1 : 1;
                ChakraPixels.vertex(vc, m.transformPosition(new Vector3f((float) x + n[0] + u[0] * p + v[0] * w, (float) y + n[1] + u[1] * p + v[1] * w, (float) z + n[2] + u[2] * p + v[2] * w)), c);
            }
        }
    }
}
