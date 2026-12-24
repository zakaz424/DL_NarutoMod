package net.chakrajutsu.client;

import org.joml.Vector3f;

import static net.chakrajutsu.client.ChakraPixels.DEEP;
import static net.chakrajutsu.client.ChakraPixels.HOT;
import static net.chakrajutsu.client.ChakraPixels.MID;
import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.clamp;
import static net.chakrajutsu.client.ChakraPixels.floor;
import static net.chakrajutsu.client.ChakraPixels.hash;
import static net.chakrajutsu.client.ChakraPixels.mix;
import static net.chakrajutsu.client.ChakraPixels.round;

/**
 * Рисунок вспышек чакры (хозяин 24.12, образец — preview-chakra-fx/flash.html): чакра видна только в тот миг, когда сработала. След Змеи, пластина
 * щита Собаки, удар по покрову Быка, толчок прыжка, удар Кабана насквозь. Где и когда — ChakraFlash. Время a — в секундах от начала.
 */
final class ChakraShapes {
    /** Щит цел, в трещинах, разбит. */
    static final int WHOLE = 0, CRACKED = 1, BROKEN = 2;
    static final double PRINT = .95, SHIELD = .75, OX = .6, PUSH = .7, PIERCE = .85;

    private ChakraShapes() {}

    /** След Змеи: стопа из пикселей на поверхности с нормалью n, носком по fw; рассыпается. */
    static void print(PixelPen pen, Vector3f c, Vector3f fw, Vector3f n, double seconds, int seed) {
        double a = seconds / PRINT;
        if (a < 0 || a > 1) return;
        double k = a < .12 ? a / .12 : 1;
        Vector3f o = new Vector3f(c).fma(.014f, n), sd = new Vector3f(n).cross(fw).normalize();
        for (int i = -6; i < 6; i++) for (int j = -7; j < 7; j++) {
            double ax = Math.max(Math.abs(i + .5) - 1.5, 0), ay = Math.max(Math.abs(j + .5) - 2.5, 0), d = Math.hypot(ax, ay);
            if (d > 3.4 + a || hash(i, j, seed) < a * 1.5 - .5) continue;
            int rgb = d < .5 ? mix(MID, HOT, .2) : d < 1.3 ? HOT : d < 2.4 ? MID : DEEP;
            pen.square(new Vector3f(o).fma((i + .5f) * PixelPen.PX, sd).fma((j + .5f) * PixelPen.PX, fw), sd, fw, 1, (d < .5 ? .62 : d < 1.3 ? .98 : d < 2.4 ? .5 : .25) * k * (1 - a * a), rgb);
        }
        for (int q = 0; q < 5; q++) {
            double h = a * (.35 + .3 * hash(q, seed, 2));
            pen.square(new Vector3f(o).fma((float) (hash(q, seed) - .5) * .35f, sd).fma((float) (hash(q, seed, 1) - .5) * .4f, fw).fma((float) h, n), pen.right, pen.up, 1, (1 - a) * .9, HOT);
        }
    }

    private static boolean crack(double i, double j, int n, int seed, double reach) {
        if (Math.hypot(i, j) > reach) return false;
        for (int k = 0; k < n; k++) {
            double a = TAU * (k + .5 * hash(k, seed)) / n, l = i * Math.cos(a) + j * Math.sin(a), o = -i * Math.sin(a) + j * Math.cos(a) - (hash(floor(l / 2.5), k, seed) - .5) * 2.6;
            if (l > -.3 && Math.abs(o) < .5) return true;
        }
        return false;
    }

    /** Щит Собаки: пластина с серединой c, повёрнута к удару (n), только там, куда попали. */
    static void shield(PixelPen pen, Vector3f c, Vector3f n, double a, int mode, int seed) {
        double life = mode == BROKEN ? SHIELD : .55;
        if (a < 0 || a > life) return;
        Vector3f r = new Vector3f(PixelPen.Y).cross(n);
        r = r.length() < .05f ? new Vector3f(PixelPen.X) : r.normalize();
        Vector3f up = new Vector3f(n).cross(r).normalize();
        double R = 8.6, wave = a * 62, fade = clamp((life - a) / (life - .14)), b = mode == WHOLE ? 1 : .82;
        for (int i = -13; i < 13; i++) for (int j = -13; j < 13; j++) {
            double x = i + .5, y = j + .5, d = Math.hypot(x, y);
            if (d > R + 3 || d > wave + 1) continue;
            boolean cr = mode != WHOLE && crack(x, y, mode == CRACKED ? 4 : 7, seed, R);
            if (cr && mode == BROKEN || hash(i, j, seed) < .75 - fade * 1.6) continue;
            double al;
            int rgb;
            if (d > R + 1.6) {
                al = .16;
                rgb = DEEP;
            } else if (d > R) {
                al = .38;
                rgb = MID;
            } else if (d > R - 1.1) {
                al = 1;
                rgb = HOT;
            } else {
                boolean seam = Math.floorMod(i, 5) == 0 || Math.floorMod(j, 5) == 0;
                double core = clamp(1 - d / 4) * clamp(1 - a / .2);
                al = (seam ? .68 : .42) + .5 * core;
                rgb = mix(seam ? mix(MID, HOT, .35) : mix(MID, DEEP, .35), HOT, Math.max(core, clamp(1 - Math.abs(d - wave) / 2.2)));
            }
            if (cr) {
                al = 1;
                rgb = mix(HOT, 0xFFFFFF, .6);
            }
            Vector3f o = new Vector3f(c).fma((float) (-d * d * .018 / 16), n);
            if (mode == BROKEN && a > .12) { // куски разлетаются
                double q = a - .12;
                int pc = floor((Math.atan2(y, x) + Math.PI) / TAU * 7);
                double pa = (pc + .5) / 7 * TAU - Math.PI, sp = 26 + 16 * hash(pc, seed);
                x += Math.cos(pa) * sp * q;
                y += Math.sin(pa) * sp * q - 95 * q * q;
                o.fma((float) (q * (.5 + .6 * hash(pc, seed, 2))), n);
            }
            pen.square(o.fma((float) (x / 16), r).fma((float) (y / 16), up), r, up, 1, al * b * Math.min(1, fade * 1.3), rgb);
        }
        for (int q = 0; q < (mode == BROKEN ? 16 : 9); q++) {
            double an = TAU * hash(q, seed, 5), sp = .9 + 1.4 * hash(q, seed, 6);
            pen.face(new Vector3f(c).fma((float) (Math.cos(an) * sp * a), r).fma((float) (Math.sin(an) * sp * a - 2.2 * a * a), up).fma((float) (a * .8 * hash(q, seed, 7)), n), 0, 0, 1, fade, q % 2 == 0 ? HOT : MID);
        }
    }

    /** Удар по покрову Быка: вспышка у c и две волны по покрову, он — овал вокруг body (середина тела). */
    static void ox(PixelPen pen, Vector3f c, Vector3f body, double a, int seed) {
        if (a < 0 || a > OX) return;
        Vector3f off = new Vector3f(c).sub(body);
        double cx = off.dot(pen.right) * 16, cy = off.dot(pen.up) * 16;
        for (int k = 0; k < 2; k++) {
            double r = a * 58 - k * 7;
            if (r <= 1) continue;
            int dots = (int) (r * 6.3);
            for (int i = 0; i < dots; i++) {
                double an = TAU * i / dots, x = round(Math.cos(an) * r), y = round(Math.sin(an) * r), bx = (cx + x) / 11, by = (cy + y) / 17.5;
                if (bx * bx + by * by > 1) continue;
                pen.face(c, x, y, 1, (1 - a / OX) * (k == 0 ? 1 : .6), HOT);
                pen.face(c, x + Math.signum(Math.cos(an)), y, 1, .5 * (1 - a / OX) * (k == 0 ? 1 : .6), MID);
            }
        }
        burst(pen, c, a, seed, .42);
    }

    /** Насколько покров Быка вздрогнул через a секунд после удара, в блоках. */
    static double shudder(double a) {
        return a < 0 || a > .7 ? 0 : .13 * Math.exp(-a * 7) * Math.cos(a * 24);
    }

    static void burst(PixelPen pen, Vector3f c, double a, int seed, double power) {
        if (a < 0 || a > .5) return;
        for (int q = 0; q < 18; q++) {
            double an = TAU * (q + .6 * hash(q, seed)) / 18, r0 = (3 + 44 * a) * (.7 + .5 * hash(q, seed, 1)) * power, L = (3 + 9 * hash(q, seed, 2)) * (1 - a / .5) * power;
            for (int j = 0; j < L; j++) pen.face(c, Math.cos(an) * (r0 + j), Math.sin(an) * (r0 + j), j < L * .5 ? 1.5 : 1, 1 - a / .5, j < L * .5 ? HOT : MID);
        }
        if (a < .12) for (int i = -7; i < 8; i++) for (int j = -7; j < 8; j++) if (Math.hypot(i, j) + Math.abs(i * j) * .35 < 8 * (1 - a / .12) * power) pen.face(c, i, j, 1, .95, 0xFFFFFF);
    }

    /** Толчок прыжка по земле от (x, y, z); power 0…1 — сила: чем сильнее, тем шире круг. */
    static void push(PixelPen pen, double x, double y, double z, double a, double power) {
        if (a < 0 || a > PUSH) return;
        double R = (.55 + 1.75 * power) * 16 * (1 - Math.exp(-7 * a)), k = 1 - a / PUSH;
        int m = (int) R + 6;
        for (int i = -m; i < m; i++) for (int j = -m; j < m; j++) {
            double d = Math.hypot(i + .5, j + .5), q = d - R - 1.3 * Math.sin(Math.atan2(j, i) * 9 + power);
            if (q > 3 || q < -9 - 6 * power || hash(i, j, 4) < 1 - k * 1.7) continue;
            pen.flat(x + i / 16.0, y + .015, z + j / 16.0, 1, (q > 1.6 ? .2 : q > .6 ? .45 : q > -1.2 ? 1 : q > -4 ? .45 : .2) * k * 1.1, q > .6 ? DEEP : q > -1.2 ? HOT : MID);
        }
        int n = (int) (12 + 14 * power);
        for (int q = 0; q < n; q++) {
            double an = TAU * (q + .4 * hash(q, 3)) / n, h = (4 + 15 * power) * (.5 + .5 * hash(q, 9)) * Math.sin(Math.PI * Math.min(1, a / .42 + .12));
            Vector3f o = pen.at(x + Math.cos(an) * R / 16, y + .03, z + Math.sin(an) * R / 16);
            for (int j = 0; j < h; j++) {
                double t = j / h, w = t > .75 ? .5 : 1;
                pen.rect(o, pen.across, -w / 16, w / 16, PixelPen.Y, j / 16.0, (j + 1) / 16.0, pen.color((1 - t * .6) * k, t < .3 ? HOT : t < .7 ? MID : DEEP));
            }
        }
        for (int q = 0; q < 8 + 18 * power; q++) {
            double an = TAU * hash(q, 11), sp = (.8 + 2.2 * power) * (.4 + .6 * hash(q, 12)), up = .1 + (1.6 + 2.4 * power) * hash(q, 13) * a - 3 * a * a;
            if (up > 0) pen.face(pen.at(x + Math.cos(an) * sp * a, y + up, z + Math.sin(an) * sp * a), 0, 0, 1, k, q % 3 == 0 ? HOT : MID);
        }
    }

    /** Струя из-под ступни f вниз. */
    static void jet(PixelPen pen, Vector3f f, double a, double power, int seed) {
        if (a < 0 || a > .45) return;
        double L = (8 + 26 * power) * (1 - a / .45);
        for (int j = 0; j < L; j++) {
            double t = j / L;
            int w = t < .35 ? 2 : 1;
            for (int i = -w; i < w; i++) {
                if (hash(i, j, floor(a * 28) + seed) <= t * .8) continue;
                pen.rect(f, pen.across, i / 16.0, (i + 1) / 16.0, PixelPen.Y, -(j + 1) / 16.0, -j / 16.0, pen.color((1 - t) * .95, t < .25 ? HOT : t < .6 ? MID : DEEP));
            }
        }
    }

    /** Клин Кабана перед плечом: c — остриё, way — куда летит, side — поперёк, g — сила 0…1. */
    static void wedge(PixelPen pen, Vector3f c, Vector3f way, Vector3f side, double g, double t) {
        if (g <= 0) return;
        for (int k = -9; k <= 9; k++) {
            double q = Math.abs(k) / 9.0;
            int tip = round(-q * q * 9 + Math.sin(t * 30 + k) * .6), len = round((4 + 12 * (1 - q)) * g);
            for (int x = -2; x < len + 3; x++) {
                double al = x < 0 ? .2 * (3 + x) : x < 2 ? 1 : x < 5 ? .75 : .5 * (1 - (x - 5.0) / (len + 3));
                pen.square(new Vector3f(c).fma((tip - x) / 16f, way).fma(k / 16f, side), way, side, 1, al * g, x < 0 ? x == -1 ? MID : DEEP : x < 2 ? HOT : x < 6 ? MID : DEEP);
            }
        }
    }

    /** След удара насквозь: полосы вдоль way от -back до ahead вокруг точки c (середина цели), вспышка в самой цели. */
    static void pierce(PixelPen pen, Vector3f c, Vector3f way, double back, double ahead, double a, int seed) {
        if (a < 0 || a > PIERCE) return;
        double k = clamp(1 - (a - .05) / .75), end = Math.min(ahead, -back + 1 + 24 * (a + .06));
        Vector3f side = new Vector3f(way).cross(PixelPen.Y);
        side = side.length() < .05f ? new Vector3f(PixelPen.X) : side.normalize();
        Vector3f up = new Vector3f(side).cross(way).normalize();
        for (int q = 0; q < 16; q++) {
            double an = TAU * hash(q, seed, 1), rr = .2 + .5 * hash(q, seed, 2), s0 = -back + hash(q, seed, 3) * .9, e0 = end - .1 - hash(q, seed, 4) * .5;
            Vector3f o = new Vector3f(c).fma((float) (Math.cos(an) * rr * .7), side).fma((float) (Math.sin(an) * rr * 1.05), up);
            Vector3f face = new Vector3f(way).cross(o).normalize(); // полоса повёрнута к камере
            double w = q % 4 == 0 ? .7 / 16 : .5 / 16;
            for (double s = s0; s < e0; s += .25) {
                double u = (s - s0) / Math.max(.1, e0 - s0);
                if (hash(floor(s * 4), q, seed) < 1 - k * 1.35) continue;
                pen.rect(o, way, s, Math.min(e0, s + .25), face, -w, w, pen.color(k * (.25 + .7 * u), u > .7 || q % 3 == 0 ? HOT : q % 3 == 1 ? MID : DEEP));
            }
        }
        burst(pen, new Vector3f(c), a, seed, 1.05);
        burst(pen, new Vector3f(c).fma(.45f, way), a - .05, seed + 2, .7);
    }
}
