package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.DEEP;
import static net.chakrajutsu.client.ChakraPixels.HOT;
import static net.chakrajutsu.client.ChakraPixels.MID;
import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.argb;
import static net.chakrajutsu.client.ChakraPixels.clamp;
import static net.chakrajutsu.client.ChakraPixels.floor;
import static net.chakrajutsu.client.ChakraPixels.hash;
import static net.chakrajutsu.client.ChakraPixels.mix;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Отклик точки, когда её зарядили впервые после мысли (0.9.1.11): около двух секунд показывает, что эта точка делает.
 * parts — части тела в пространстве камеры, как у ChakraSpots: голова, туловище, руки, ноги. sec — секунды от начала. Классов игры здесь нет.
 */
final class PointReply {
    static final double TIME = 2.3;
    private static final int WHITE = 0xFFFFFF;
    /** Части: x, y, z угла и размеры, в пикселях. */
    static final float[][] BOX = {{-4, -8, -4, 8, 8, 8}, {-4, 0, -2, 8, 12, 4}, {-3, -2, -2, 4, 12, 4}, {-1, -2, -2, 4, 12, 4}, {-2, 0, -2, 4, 12, 4}, {-2, 0, -2, 4, 12, 4}};
    /** Где точка на теле, порядок HandSeal: часть, x, y, z; пары — по две. */
    static final float[][][] POINTS = {{{0, 0, -6.5f, -4.3f}}, {{1, 1.5f, 3, -2.4f}}, {{4, 0, 3, -2.4f}, {5, 0, 3, -2.4f}}, {{0, -4.4f, -4, 0}, {0, 4.4f, -4, 0}}, {{1, 0, .3f, -2.4f}},
            {{4, 0, 10.5f, -2.4f}, {5, 0, 10.5f, -2.4f}}, {{1, -1.5f, 3.4f, -2.4f}}, {{1, 0, 6.2f, -2.4f}}, {{2, -1, 9, -2.4f}, {3, 1, 9, -2.4f}},
            {{0, -2, -3.5f, -4.3f}, {0, 2, -3.5f, -4.3f}}, {{1, 0, 9, -2.4f}}, {{2, -1, -.5f, -2.4f}, {3, 1, -.5f, -2.4f}}};
    /** Щит по пикселям: кромка, поле, середина. */
    private static final String[] SHIELD = {".RRRRRRRRRR.", "RFFFFFFFFFFR", "RFFFFMMFFFFR", "RFFFFMMFFFFR", "RFFMMMMMMFFR", "RFFMMMMMMFFR", "RFFFFMMFFFFR", "RFFFFMMFFFFR", "RFFFFMMFFFFR", "RRFFFMMFFFRR", ".RFFFFFFFFR.",
            ".RRFFFFFFRR.", "..RRFFFFRR..", "...RRRRRR..."};

    private PointReply() {}

    static double ease(double v) {
        v = clamp(v);
        return v * v * (3 - 2 * v);
    }

    static Vector3f at(Matrix4f[] parts, int part, double x, double y, double z) {
        return parts[part].transformPosition(new Vector3f((float) x, (float) y, (float) z).div(16));
    }

    static void quad(VertexConsumer vc, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color) {
        if (color >>> 24 < 5) return;
        ChakraPixels.vertex(vc, a, color);
        ChakraPixels.vertex(vc, b, color);
        ChakraPixels.vertex(vc, c, color);
        ChakraPixels.vertex(vc, d, color);
    }

    /** Пиксель лицом к камере; size — в пикселях скина. */
    static void dot(VertexConsumer vc, Vector3f p, Vector3f right, Vector3f up, double size, int color) {
        float h = (float) (size / 32);
        quad(vc, new Vector3f(p).fma(-h, right).fma(h, up), new Vector3f(p).fma(-h, right).fma(-h, up), new Vector3f(p).fma(h, right).fma(-h, up), new Vector3f(p).fma(h, right).fma(h, up), color);
    }

    /** Точка на теле: белая середина, голубой квадрат, ореол. near — сдвиг к камере в блоках, чтобы не тонула в скине. */
    static void point(VertexConsumer vc, Vector3f p, Vector3f right, Vector3f up, double size, double alpha) {
        Vector3f q = new Vector3f(p).mul(1 - .09f / Math.max(.3f, p.length()));
        dot(vc, q, right, up, size * 2.6, argb(.22 * alpha, DEEP));
        dot(vc, q.mul(.999f), right, up, size * 1.7, argb(.5 * alpha, MID));
        dot(vc, q.mul(.999f), right, up, size, argb(alpha, WHITE));
    }

    /**
     * Отклик точки seal (порядок HandSeal). root — тело целиком: y вниз, земля на 24, перед −z, мерка 1/16; others — ступни тех, кто рядом, в пространстве камеры (для Птицы); own — от первого лица.
     */
    static void draw(VertexConsumer vc, int seal, Matrix4f[] parts, Matrix4f root, Vector3f right, Vector3f up, boolean own, Vector3f[] others, double sec) {
        if (sec < 0 || sec >= TIME) return;
        if (seal == 10) dog(vc, parts, right, up, sec);
        else if (seal == 4) dragon(vc, parts, right, up, own, sec);
        else new PointScenes(vc, parts, root, right, up, own, sec).play(seal, others);
    }

    // ------------------------------------------------------------------ Собака

    /** Пластины бегут от живота по телу и смыкаются, перед грудью встаёт щит, и от него отскакивает призрачная стрела. */
    static void dog(VertexConsumer vc, Matrix4f[] parts, Vector3f right, Vector3f up, double sec) {
        double out = 1 - ease((sec - 1.75) / .5), hit = sec - 1.05;
        for (float[] g : POINTS[10]) point(vc, at(parts, (int) g[0], g[1], g[2], g[3]), right, up, 1.6 + 1.2 * Math.max(0, 1 - sec * 3), ease(sec * 8) * (1 - ease((sec - .3) / .3)));
        Vector3f belly = at(parts, 1, 0, 9, -2);
        for (int part = 0; part < 6; part++) for (int side = 0; side < 4; side++) plates(vc, parts, part, side, belly, sec, hit, out);
        shield(vc, parts, sec, hit, out);
        arrow(vc, parts, sec, hit);
    }

    private static void plates(VertexConsumer vc, Matrix4f[] parts, int part, int side, Vector3f belly, double sec, double hit, double out) {
        float[] b = BOX[part];
        double w = side < 2 ? b[3] : b[5], g = .75;
        int nx = Math.max(1, (int) Math.round(w / 4)), ny = (int) Math.round(b[4] / 4);
        for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) {
            double u0 = i * w / nx + .22, u1 = (i + 1) * w / nx - .22, v0 = b[1] + j * b[4] / ny + .22, v1 = b[1] + (j + 1) * b[4] / ny - .22;
            Vector3f mid = spot(parts, part, side, b, (u0 + u1) / 2, (v0 + v1) / 2, g, w);
            double born = .12 + mid.distance(belly) * .42, a = ease((sec - born) / .12) * out;
            if (a <= .02) continue;
            double flash = Math.max(0, 1 - Math.abs(sec - born - .1) / .14), wave = hit < 0 ? 0 : Math.max(0, 1 - Math.abs(hit - mid.distance(belly) * .28) / .09);
            double lift = g + 1.6 * (1 - ease((sec - born) / .2));
            double grow = .5 + .5 * ease((sec - born) / .16), cu = (u0 + u1) / 2, cv = (v0 + v1) / 2, hu = (u1 - u0) / 2 * grow, hv = (v1 - v0) / 2 * grow;
            double white = Math.max(flash, wave);
            rect(vc, parts, part, side, b, cu - hu, cv - hv, cu + hu, cv + hv, lift, w, argb(a * (.34 + .4 * white), mix(MID, WHITE, white)));
            double e = .55; // кромка пластины: сверху и слева светлая, снизу и справа тёмная
            int lt = argb(a * .9, mix(HOT, WHITE, white)), dk = argb(a * .8, mix(DEEP, WHITE, white));
            rect(vc, parts, part, side, b, cu - hu, cv - hv, cu + hu, cv - hv + e, lift + .03, w, lt);
            rect(vc, parts, part, side, b, cu - hu, cv - hv + e, cu - hu + e, cv + hv, lift + .03, w, lt);
            rect(vc, parts, part, side, b, cu - hu + e, cv + hv - e, cu + hu, cv + hv, lift + .03, w, dk);
            rect(vc, parts, part, side, b, cu + hu - e, cv - hv + e, cu + hu, cv + hv - e, lift + .03, w, dk);
        }
    }

    /** Точка на боку части: side 0 — перед, 1 — зад, 2 и 3 — бока; u вдоль бока, lift — насколько снаружи. */
    private static Vector3f spot(Matrix4f[] parts, int part, int side, float[] b, double u, double v, double lift, double w) {
        return switch (side) {
            case 0 -> at(parts, part, b[0] + u, v, b[2] - lift);
            case 1 -> at(parts, part, b[0] + u, v, b[2] + b[5] + lift);
            case 2 -> at(parts, part, b[0] - lift, v, b[2] + u);
            default -> at(parts, part, b[0] + b[3] + lift, v, b[2] + u);
        };
    }

    private static void rect(VertexConsumer vc, Matrix4f[] parts, int part, int side, float[] b, double u0, double v0, double u1, double v1, double lift, double w, int color) {
        Vector3f a = spot(parts, part, side, b, u0, v0, lift, w), c = spot(parts, part, side, b, u1, v1, lift, w), d = spot(parts, part, side, b, u0, v1, lift, w), e = spot(parts, part, side, b, u1, v0, lift, w);
        Vector3f n = new Vector3f(a).sub(spot(parts, part, side, b, u0, v0, lift - 1, w));
        if (n.dot(a) >= 0) return; // от камеры отвёрнута
        quad(vc, a, d, c, e, color);
    }

    private static void shield(VertexConsumer vc, Matrix4f[] parts, double sec, double hit, double out) {
        double rise = ease((sec - .62) / .2), back = hit < 0 ? 0 : 1.4 * Math.exp(-hit * 9) * Math.cos(hit * 26), z = -7.5 + 3 * (1 - rise) + back;
        if (rise <= 0) return;
        for (int j = 0; j < SHIELD.length; j++) for (int i = 0; i < 12; i++) {
            char c = SHIELD[j].charAt(i);
            if (c == '.') continue;
            double d = Math.hypot(i - 5.5, j - 6), wave = hit < 0 ? 0 : Math.max(0, 1 - Math.abs(d - hit * 34) / 2.2), seen = clamp((rise * 9 - d) / 1.5) * out;
            int rgb = mix(c == 'R' ? HOT : c == 'M' ? 0x8CCBFF : MID, WHITE, wave);
            double x = i - 6, y = j - 1.5;
            quad(vc, at(parts, 1, x, y, z), at(parts, 1, x, y + 1, z), at(parts, 1, x + 1, y + 1, z), at(parts, 1, x + 1, y, z), argb(seen * (c == 'R' ? .95 : c == 'M' ? .62 : .42) + .3 * wave * seen, rgb));
        }
    }

    /** Призрачная стрела из чакры: прилетает, бьёт в щит и, кувыркаясь, отлетает. */
    private static void arrow(VertexConsumer vc, Matrix4f[] parts, double sec, double hit) {
        double x = 0, y = 4.5, z, turn = 0, a;
        if (hit < 0) {
            if (hit > 0 || hit < -.42) return;
            z = -7.7 + hit * 210;
            a = clamp((hit + .42) * 10);
        } else {
            x = 16 * hit;
            y = 4.5 - 52 * hit + 70 * hit * hit;
            z = -7.7 - 42 * hit;
            turn = hit * 17;
            a = 1 - ease((hit - .35) / .4);
        }
        if (a <= .02) return;
        double c = Math.cos(turn), s = Math.sin(turn);
        for (int i = 0; i < 13; i++) { // i = 0 — остриё
            double w = i < 3 ? .5 + .6 * i : i == 12 ? 1.9 : i > 9 ? 1.4 : .45, l = -i - .5;
            int rgb = i < 3 ? WHITE : i > 9 ? MID : 0xA8DCFF;
            for (int plane = 0; plane < 2; plane++) {
                Vector3f[] p = new Vector3f[4];
                for (int k = 0; k < 4; k++) {
                    double along = l + (k == 0 || k == 3 ? .5 : -.5) + (hit < 0 ? 0 : 6.5), side = k < 2 ? -w : w;
                    double dy = plane == 0 ? side : 0, dx = plane == 0 ? 0 : side;
                    p[k] = at(parts, 1, x + dx, y + along * s + dy * c, z + along * c - dy * s);
                }
                quad(vc, p[0], p[1], p[2], p[3], argb(a * .9, rgb));
            }
        }
        if (hit >= 0 && hit < .3) for (int i = 0; i < 14; i++) { // искры от удара
            double q = hash(i, 1) * TAU, r = (3 + 9 * hash(i, 2)) * hit * 5;
            Vector3f p = at(parts, 1, Math.cos(q) * r, 4.5 + Math.sin(q) * r, -8.3 - 6 * hash(i, 3) * hit * 5);
            Vector3f u = new Vector3f(at(parts, 1, 1, 0, 0)).sub(at(parts, 1, 0, 0, 0)).normalize(), v = new Vector3f(at(parts, 1, 0, -1, 0)).sub(at(parts, 1, 0, 0, 0)).normalize();
            dot(vc, p, u, v, 1.1 * (1 - hit / .3) + .3, argb(1 - hit / .3, i % 3 == 0 ? WHITE : HOT));
        }
    }

    // ------------------------------------------------------------------ Дракон

    /** Порядок, в котором волна от горла доходит до точек, и нити между ними: пары {печать, которая из пары, печать, которая из пары}. */
    private static final int[][] THREADS = {{4, 0, 9, 0}, {4, 0, 9, 1}, {9, 0, 3, 0}, {9, 1, 3, 1}, {9, 0, 0, 0}, {9, 1, 0, 0}, {4, 0, 6, 0}, {4, 0, 1, 0}, {6, 0, 7, 0}, {1, 0, 7, 0}, {7, 0, 10, 0},
            {4, 0, 11, 0}, {4, 0, 11, 1}, {11, 0, 8, 0}, {11, 1, 8, 1}, {10, 0, 2, 0}, {10, 0, 2, 1}, {2, 0, 5, 0}, {2, 1, 5, 1}};

    /** Двенадцать точек дрожат и рвутся клочьями; вспыхивает горло, и по телу проходит волна: точки замирают и горят ровно, по ним тянутся нити; изо рта ровный пар. own — от первого лица. */
    static void dragon(VertexConsumer vc, Matrix4f[] parts, Vector3f right, Vector3f up, boolean own, double sec) {
        if (own) {
            streams(vc, right, up, sec);
            return;
        }
        double in = ease(sec / .18), out = 1 - ease((sec - 1.9) / .4), go = sec - .75;
        Vector3f throat = at(parts, 1, 0, .3, -2.4);
        for (int[] l : THREADS) {
            float[] a = POINTS[l[0]][l[1]], b = POINTS[l[2]][l[3]];
            Vector3f p = at(parts, (int) a[0], a[1], a[2], a[3]), q = at(parts, (int) b[0], b[1], b[2], b[3]);
            double d0 = p.distance(throat) * .42, d1 = q.distance(throat) * .42 + .05, k = clamp((go - d0) / Math.max(.06, d1 - d0));
            int n = Math.max(2, (int) (p.distance(q) * 16 / .9));
            for (int i = 0; i <= n * k; i++) {
                double f = i / (double) n, run = Math.max(0, 1 - Math.abs((go * 1.6 - d0 * 1.6 - f * .5) % .55) * 9);
                Vector3f m = new Vector3f(p).lerp(q, (float) f);
                dot(vc, m.mul(1 - .07f / Math.max(.3f, m.length())), right, up, .62, argb(out * (.55 + .4 * run), mix(MID, WHITE, run)));
            }
        }
        for (int s = 0; s < 12; s++) for (int side = 0; side < POINTS[s].length; side++) {
            float[] g = POINTS[s][side];
            Vector3f p = at(parts, (int) g[0], g[1], g[2], g[3]);
            double calm = ease((go - p.distance(throat) * .42) / .1), pop = Math.max(0, 1 - Math.abs(go - p.distance(throat) * .42 - .06) / .12);
            int beat = floor(sec * 22), id = s * 2 + side;
            double wild = 1 - calm, jx = (hash(id, beat) - .5) * 3.6 * wild, jy = (hash(id, beat, 3) - .5) * 3.6 * wild, size = 1.25 * calm + wild * (.7 + 1.5 * hash(id, beat, 5)) + 1.4 * pop;
            Vector3f q = new Vector3f(p).fma((float) (jx / 16), right).fma((float) (jy / 16), up);
            point(vc, q, right, up, size, in * out * (calm + wild * (.45 + .5 * hash(id, beat, 7))));
            for (int i = 0; i < 4 && wild > .05; i++) { // клочья: чакра утекает
                double c = sec * 2.4 + hash(id, i), f = c - Math.floor(c), dir = hash(id, i, floor(c)) * TAU, r = 1 + 5 * f;
                Vector3f m = new Vector3f(p).fma((float) (Math.cos(dir) * r / 16), right).fma((float) ((Math.sin(dir) * r + 2 * f) / 16), up);
                dot(vc, m.mul(1 - .07f / Math.max(.3f, m.length())), right, up, 1 - .5 * f, argb(in * wild * (1 - f) * .8, i % 2 == 0 ? MID : DEEP));
            }
        }
        if (go > -.12 && go < .25) point(vc, throat, right, up, 3.4 * (1 - Math.abs(go - .02) / .24), 1);
        double breath = go - .25;
        if (breath > 0) for (int i = 0; i < 34; i++) { // ровный пар: две спокойные струи
            double born = i * .026, age = breath - born;
            if (age <= 0 || age > .8) continue;
            double f = age / .8, side = i % 2 == 0 ? -1 : 1, x = side * (.7 + 2.6 * f) + Math.sin(f * 7) * .35 * side, y = -1.7 - 1.2 * f * f, z = -4.4 - 13 * f;
            dot(vc, at(parts, 0, x, y, z), right, up, 1 + 1.9 * f, argb(.62 * (1 - f) * out, mix(WHITE, HOT, f)));
        }
    }

    /** Дракон от первого лица: своих точек не видно, поэтому от рук вперёд идут две струи чакры, рваные и дрожащие; после вспышки они текут ровно. */
    private static void streams(VertexConsumer vc, Vector3f right, Vector3f up, double sec) {
        Vector3f ahead = new Vector3f(right).cross(up).negate();
        double in = ease(sec / .25), out = 1 - ease((sec - 1.9) / .4);
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 64; i++) {
            double f = i / 63.0, calm = ease((sec - .75 - f * .3) / .1), wild = 1 - calm, pop = Math.max(0, 1 - Math.abs(sec - .8 - f * .3) / .1);
            int beat = floor(sec * 20), lump = i / 3;
            double torn = hash(lump, beat / 3, side) < .34 * wild ? 0 : 1;
            double x = side * (.62 - .5 * f) + wild * (hash(lump, beat, side) - .5) * .3, y = -.5 + .34 * f + wild * (hash(lump, beat, side + 7) - .5) * .3, z = .75 + 1.1 * f;
            double run = Math.max(0, 1 - Math.abs((f * 2 - sec * 2.2) - Math.floor(f * 2 - sec * 2.2) - .5) * 4);
            Vector3f p = new Vector3f(right).mul((float) x).fma((float) y, up).fma((float) z, ahead);
            double a = in * out * torn * clamp(f * 8) * (f > .8 ? (1 - f) * 5 : 1), size = (calm * 1.1 + wild * (.5 + 1.3 * hash(i, beat))) * (1 + .7 * pop);
            dot(vc, p, right, up, size * 2.2, argb(.3 * a, DEEP));
            dot(vc, p, right, up, size, argb(.9 * a, mix(mix(MID, HOT, .8 * run * calm), 0xFFFFFF, pop)));
            if (wild > .1 && i % 2 == 0) {
                double c = sec * 2.5 + hash(i, side), g = c - Math.floor(c), dir = hash(i, floor(c), side) * TAU;
                dot(vc, new Vector3f(p).fma((float) (Math.cos(dir) * g * .22), right).fma((float) (Math.sin(dir) * g * .22), up), right, up, .9 * (1 - .5 * g), argb(in * wild * (1 - g) * .8, MID));
            }
        }
        double breath = sec - 1;
        if (breath > 0) for (int i = 0; i < 26; i++) {
            double f = (breath - i * .032) / .8;
            if (f <= 0 || f >= 1) continue;
            Vector3f p = new Vector3f(right).mul((float) ((i % 2 * 2 - 1) * (.03 + .16 * f))).fma((float) (-.24 - .03 * f), up).fma((float) (.55 + 1.2 * f), ahead);
            dot(vc, p, right, up, 1 + 1.6 * f, argb(.4 * (1 - f) * out, mix(0xFFFFFF, HOT, f)));
        }
    }

    // ------------------------------------------------------------------ печати

    static final double BLINK = .4;

    /** Сложена печать seal (порядок HandSeal): её точка на теле вспыхивает белым. Вдали пятно не мельче заметного, чтобы технику можно было прочитать у врага. */
    static void blink(VertexConsumer vc, Matrix4f[] parts, Vector3f right, Vector3f up, int seal, double sec) {
        if (sec < 0 || sec >= BLINK) return;
        double a = sec < .05 ? sec / .05 : 1 - ease((sec - .14) / (BLINK - .14)), swell = 1 + .7 * Math.max(0, 1 - sec / .12);
        for (float[] g : POINTS[seal]) {
            Vector3f p = at(parts, (int) g[0], g[1], g[2], g[3]);
            double size = Math.max(1.8, p.length() * .17) * swell, r = size * (1 + 5 * sec);
            Vector3f face = at(parts, (int) g[0], g[1], g[2], g[3] - 1).sub(p);
            boolean front = (int) g[0] == 1 && face.dot(p) < 0; // грудь и живот спереди закрыты сложенными руками: вспышка выходит перед ними
            p.mul(1 - (front ? .5f : .09f) / Math.max(.8f, p.length()));
            dot(vc, p, right, up, size * 2.4, argb(.35 * a, HOT));
            dot(vc, p.mul(.999f), right, up, size, argb(a, WHITE));
            for (int i = 0; i < 4; i++) { // лучики крестом
                Vector3f q = new Vector3f(p).fma((float) ((i < 2 ? i * 2 - 1 : 0) * r / 16), right).fma((float) ((i < 2 ? 0 : i * 2 - 5) * r / 16), up);
                dot(vc, q, right, up, size * .45, argb(.9 * a, WHITE));
            }
        }
    }
}
