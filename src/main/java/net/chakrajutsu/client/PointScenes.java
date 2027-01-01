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
import static net.chakrajutsu.client.PointReply.ease;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Отклики остальных десяти точек (Собака и Дракон — в PointReply): точка вспыхивает и показывает своё дело призрачной сценкой из чакры.
 * Места сценок — в root: y вниз, земля на 24, перед −z, пиксель 1/16. Классов игры здесь нет.
 */
final class PointScenes {
    static final int WHITE = 0xFFFFFF, GOLD = 0xFFD140, GOLD_LIGHT = 0xFFF2B0, GOLD_LOW = 0xB87A10, GHOST = 0x7CC4FF;
    private static final String[] HEART = {".XX.XX.", "XOXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."};
    private static final String[] EYE = {"...RRRRR...", ".RRWWWWWRR.", "RWWWWWWWWWR", "RWWWWWWWWWR", "RWWWWWWWWWR", ".RRWWWWWRR.", "...RRRRR..."};
    private static final double GROUND = 23.8;

    private final VertexConsumer vc;
    private final Matrix4f[] parts;
    private final Matrix4f root;
    private final Vector3f right, up;
    private final boolean own;
    private final double sec, out;
    /** Насколько плотна заливка призрака. */
    private double fill = .45;

    PointScenes(VertexConsumer vc, Matrix4f[] parts, Matrix4f root, Vector3f right, Vector3f up, boolean own, double sec) {
        this.vc = vc;
        this.parts = parts;
        this.root = root;
        this.right = right;
        this.up = up;
        this.own = own;
        this.sec = sec;
        out = 1 - ease((sec - 1.9) / .4);
    }

    void play(int seal, Vector3f[] others) {
        if (!own) for (float[] g : PointReply.POINTS[seal])
            PointReply.point(vc, PointReply.at(parts, (int) g[0], g[1], g[2], g[3]), right, up, 1.7 + 1.5 * Math.max(0, 1 - sec * 3), ease(sec * 8) * out);
        switch (seal) {
            case 0 -> rat();
            case 1 -> ox();
            case 2 -> tiger();
            case 3 -> hare();
            case 5 -> snake();
            case 6 -> horse();
            case 7 -> ram();
            case 8 -> monkey();
            case 9 -> bird(others);
            default -> boar();
        }
    }

    // ------------------------------------------------------------------ кисти

    Vector3f at(double x, double y, double z) {
        return root.transformPosition(new Vector3f((float) x, (float) y, (float) z).div(16));
    }

    void dot(Vector3f p, double size, double a, int rgb) {
        PointReply.dot(vc, p, right, up, size, argb(a, rgb));
    }

    /** Пиксель, лежащий на земле (wall = false) или на стене впереди. */
    void tile(double x, double y, double z, double size, boolean wall, double a, int rgb) {
        double h = size / 2, dy = wall ? h : 0, dz = wall ? 0 : h;
        PointReply.quad(vc, at(x - h, y - dy, z - dz), at(x - h, y + dy, z + dz), at(x + h, y + dy, z + dz), at(x + h, y - dy, z - dz), argb(a, rgb));
    }

    /** Кольцо по земле радиуса r. */
    void ring(double x, double z, double r, double a, int rgb, int seed) {
        if (a < .03 || r < .5) return;
        int n = Math.max(8, Math.min(260, (int) (r * 5)));
        double size = Math.max(1.05, r / 45);
        for (int i = 0; i < n; i++) {
            double q = TAU * i / n;
            if (hash(i, seed) > .12) tile(x + Math.round(Math.cos(q) * r), GROUND - .1 * hash(i, seed, 2), z + Math.round(Math.sin(q) * r), size, false, a * (.6 + .4 * hash(i, seed, 3)), rgb);
        }
    }

    void box(double x0, double y0, double z0, double x1, double y1, double z1, double a, int rgb) {
        ghost(root, new float[]{(float) x0, (float) y0, (float) z0, (float) (x1 - x0), (float) (y1 - y0), (float) (z1 - z0)}, new Vector3f(), 0, a, rgb);
    }

    /** Призрак тела, сдвинутый на (x, y, z) в пикселях; fat — насколько шире тела. */
    void body(double x, double y, double z, double fat, double a, int rgb) {
        Vector3f move = root.transformDirection(new Vector3f((float) x, (float) y, (float) z).div(16));
        for (int p = 0; p < 6; p++) ghost(parts[p], PointReply.BOX[p], move, fat, a, rgb);
    }

    void ghost(Matrix4f m, float[] b, Vector3f move, double fat, double a, int rgb) {
        if (a < .03) return;
        for (int s = 0; s < 6; s++) {
            int axis = s / 2, u = (axis + 1) % 3, v = (axis + 2) % 3;
            double[] n = new double[3];
            n[axis] = s % 2 == 0 ? b[axis] + b[axis + 3] + fat : b[axis] - fat;
            double u0 = b[u] - fat, u1 = b[u] + b[u + 3] + fat, v0 = b[v] - fat, v1 = b[v] + b[v + 3] + fat, e = .6;
            n[u] = (u0 + u1) / 2;
            n[v] = (v0 + v1) / 2;
            Vector3f mid = put(m, n, u, n[u], v, n[v], move), face = m.transformDirection(new Vector3f(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0)).mul(s % 2 == 0 ? 1 : -1);
            if (face.dot(mid) >= 0) continue;
            plate(m, n, u, u0, u1, v, v0, v1, move, argb(a * fill, rgb));
            int rim = argb(a, mix(rgb, WHITE, fill > .5 ? .12 : .45));
            plate(m, n, u, u0, u1, v, v0, v0 + e, move, rim);
            plate(m, n, u, u0, u1, v, v1 - e, v1, move, rim);
            plate(m, n, u, u0, u0 + e, v, v0 + e, v1 - e, move, rim);
            plate(m, n, u, u1 - e, u1, v, v0 + e, v1 - e, move, rim);
        }
    }

    private static Vector3f put(Matrix4f m, double[] n, int u, double a, int v, double b, Vector3f move) {
        float[] p = {(float) n[0], (float) n[1], (float) n[2]};
        p[u] = (float) a;
        p[v] = (float) b;
        return m.transformPosition(new Vector3f(p[0], p[1], p[2]).div(16)).add(move);
    }

    private void plate(Matrix4f m, double[] n, int u, double u0, double u1, int v, double v0, double v1, Vector3f move, int c) {
        PointReply.quad(vc, put(m, n, u, u0, v, v0, move), put(m, n, u, u1, v, v0, move), put(m, n, u, u1, v, v1, move), put(m, n, u, u0, v, v1, move), c);
    }

    void heart(Vector3f c, double px, double a, int rgb, int light) {
        for (int j = 0; j < HEART.length; j++) for (int i = 0; i < 7; i++) {
            char k = HEART[j].charAt(i);
            if (k == '.') continue;
            Vector3f p = new Vector3f(c).fma((float) ((i - 3) * px / 16), right).fma((float) ((2.5 - j) * px / 16), up);
            dot(p, px * 1.02, a, k == 'O' ? light : j > 3 ? mix(rgb, 0, .22) : rgb);
        }
    }

    /** Осколки из точки c: f 0…1. */
    void shards(Vector3f c, double f, double reach, int count, int rgb) {
        if (f <= 0 || f >= 1) return;
        for (int i = 0; i < count; i++) {
            double q = hash(i, 41) * TAU, r = reach * (.4 + .6 * hash(i, 42)) * (1 - (1 - f) * (1 - f)) / 16;
            dot(new Vector3f(c).fma((float) (Math.cos(q) * r), right).fma((float) (Math.sin(q) * r - f * f * reach * .4 / 16), up), 1.6 * (1 - .6 * f), 1 - f, i % 3 == 0 ? WHITE : rgb);
        }
    }

    // ------------------------------------------------------------------ сценки

    /** Бык: золотое сердце бьётся, из него вылетает ряд сердец вокруг тела; удар разбивает одно из них, а не тебя. */
    private void ox() {
        double beat = 1 + .35 * Math.max(0, Math.sin(sec * 11)), hit = sec - 1.35;
        if (!own) heart(at(0, 4, -4.5), 1.1 * beat, ease(sec / .1) * (1 - ease((sec - .6) / .3)), GOLD, GOLD_LIGHT);
        for (int i = 0; i < 9; i++) {
            double go = ease((sec - .25 - .05 * Math.abs(i - 4)) / .3), q = (i - 4) * .37, r = own ? 17 : 14;
            if (go <= 0) continue;
            Vector3f p = at(Math.sin(q) * r * go, own ? 8 : 6 - 1.5 * Math.sin(sec * 5 + i * .7), -4 - (Math.cos(q) * r - 4) * go);
            double near = hit > 0 ? Math.max(0, 1 - Math.abs(hit - Math.abs(i - 4) * .05) / .1) : 0;
            if (i == 4 && hit > 0) shards(p, hit / .5, 12, 22, GOLD);
            else heart(p, .8 * (1 + .35 * near), go * out, mix(GOLD, WHITE, near), GOLD_LIGHT);
        }
        if (hit > -.3 && hit < .12) for (int i = 0; i < 16; i++) { // призрачный удар
            double f = clamp((hit + .3) / .3), z = -60 + 42 * f - i * .0;
            dot(at((i % 4 - 1.5) * 1.5, 5 + (i / 4 - 1.5) * 1.5, z), 1.6, hit < 0 ? .9 : 1 - hit / .12, i % 3 == 0 ? WHITE : GHOST);
            dot(at((i % 4 - 1.5) * 1.5, 5 + (i / 4 - 1.5) * 1.5, z - 4 - 9 * hash(i, 3)), 1, .5 * (hit < 0 ? 1 : 0), MID);
        }
    }

    /** Тигр: от ног кольцо, и призрак перемахивает через высокую преграду. */
    private void tiger() {
        double go = sec - .45;
        box(-9, GROUND - 32, -56, 9, GROUND, -40, .5 * ease(sec / .2) * out, GHOST);
        if (go < 0) { // ноги наливаются
            for (int i = 0; i < 26; i++) {
                double f = (sec * 2.6 + hash(i, 1)) % 1, q = hash(i, 2) * TAU, r = 14 * (1 - f);
                dot(at(Math.cos(q) * r, 23 - 8 * hash(i, 3) * f, Math.sin(q) * r), 1.2, ease(sec / .15) * f, i % 3 == 0 ? HOT : MID);
            }
            return;
        }
        for (int k = 0; k < 2; k++) ring(0, 0, 34 * (1 - Math.exp(-5 * (go - k * .09))), k * .09 < go ? 1 - ease(go / .8) : 0, k == 0 ? HOT : MID, k);
        for (int k = 5; k >= 0; k--) {
            double f = clamp((go - k * .07) / .8), y = -72 * 4 * f * (1 - f) * .88, z = -104 * f;
            if (f <= 0) continue;
            double gone = 1 - ease((go - .8 - k * .07) / .35);
            body(0, y, z, k == 0 ? .3 : -.3, (k == 0 ? .95 : .42 - .06 * k) * gone * out * (own ? ease((f - .3) / .15) : 1), k == 0 ? GHOST : MID);
        }
        ring(0, -104, 22 * (1 - Math.exp(-6 * (go - .8))), go > .8 ? 1 - ease((go - .8) / .6) : 0, HOT, 7);
    }

    /** Заяц: мир гаснет до звуков — шаги кого-то невидимого подходят сбоку, и с той стороны у уха расходятся дуги. */
    private void hare() {
        for (int i = 0; i < 7; i++) {
            double born = .2 + i * .24, age = sec - born, f = i / 6.0;
            if (age < 0) continue;
            double x = 62 - 44 * f + (i % 2) * 5, z = -58 + 36 * f, a = (1 - ease(age / 1.1)) * out;
            for (int k = 0; k < 6; k++) tile(x + k % 2 * 1.5, GROUND - .2, z + k / 2 * 1.6, 1.5, false, a, k % 3 == 0 ? WHITE : HOT);
            for (int k = 0; k < 3; k++) ring(x + .7, z + 1.6, 4 + 26 * (age - k * .12), age > k * .12 ? a * (.9 - .25 * k) : 0, k == 0 ? HOT : MID, i * 3 + k);
            for (int k = 0; k < 3; k++) { // дуги у уха
                double g = (age - .1 - k * .07) / .4, r = own ? .1 + .05 * k : 4 + 2.6 * k;
                if (g <= 0 || g >= 1) continue;
                for (int j = -5; j <= 5; j++) {
                    double q = j * .16;
                    Vector3f p = own ? eye(-.62 - Math.cos(q) * r + .14 * g, Math.sin(q) * r * 2.2, 1) : PointReply.at(parts, 0, 4.6 + Math.cos(q) * r * (1.25 - .25 * g), -4 + Math.sin(q) * r, 0);
                    dot(p, own ? .55 : .95, (1 - g) * (1 - .2 * k), k == 0 ? WHITE : HOT);
                }
            }
        }
    }

    /** Место перед глазами: вправо, вверх, вперёд, в блоках. */
    Vector3f eye(double x, double y, double ahead) {
        return new Vector3f(right).cross(up).mul((float) -ahead).fma((float) x, right).fma((float) y, up);
    }

    /** Змея: чакра стекает к стопам, и светящиеся следы уходят по земле и вверх по призрачной стене. */
    private void snake() {
        double wall = -34, a0 = ease(sec / .25) * out;
        for (int i = 0; i < 12; i++) for (int j = 0; j < 22; j++) { // стена пунктиром
            if ((i + j) % 2 == 0 || hash(i, j) < .25) continue;
            tile((i - 5.5) * 2.6, GROUND - 1.5 - j * 2.6, wall, 1.5, true, .6 * a0, MID);
        }
        for (int i = 0; i < 30; i++) {
            double f = (sec * 1.8 + hash(i, 1)) % 1, leg = i % 2 == 0 ? -2 : 2;
            dot(at(leg + Math.sin(f * 9 + i) * 3.4 * (1 - f), 6 + 17.5 * f, -2.6 + Math.cos(f * 9 + i) * 3), 1, f * a0 * .9, i % 3 == 0 ? HOT : MID);
        }
        for (int i = 0; i < 12; i++) {
            double age = sec - .35 - i * .12;
            if (age < 0) continue;
            boolean up2 = i > 2;
            double x = i % 2 == 0 ? -3 : 3, go = up2 ? GROUND - 3 - (i - 3) * 5.6 : -8 - i * 8, pop = Math.max(0, 1 - age / .16), a = (.95 - .25 * ease(age / 1.2)) * out;
            for (int k = 0; k < 15; k++) { // стопа 3×5
                double dx = (k % 3 - 1) * 1.15, d = (k / 3 - 2) * 1.15;
                if (k / 3 == 0 && k % 3 != 1) continue;
                int c = mix(k % 3 == 1 ? HOT : MID, WHITE, pop);
                if (up2) tile(x + dx, go + d, wall + .3, 1.18, true, a, c);
                else tile(x + dx, GROUND - .2, go + d, 1.18, false, a, c);
            }
            if (pop > 0) for (int k = 0; k < 10; k++) {
                double q = TAU * k / 10, r = 2 + 6 * (1 - pop);
                if (up2) tile(x + Math.cos(q) * r, go + Math.sin(q) * r, wall + .4, .9, true, pop, WHITE);
                else tile(x + Math.cos(q) * r, GROUND - .3, go + Math.sin(q) * r, .9, false, pop, WHITE);
            }
        }
    }

    /** Лошадь: сердце стучит всё чаще, и от ног вперёд скачут следы копыт, быстрее и быстрее. */
    private void horse() {
        double phase = sec * 1.1 + sec * sec * 1.15, beat = Math.pow(Math.max(0, 1 - phase % 1 * 1.6), 2);
        heart(own ? eye(0, -.34, 1) : at(0, 4, -5), (own ? .55 : 1.05) * (1 + .5 * beat), ease(sec / .15) * out, mix(0x2E8CFF, WHITE, beat * .7), WHITE);
        for (int k = 0; k < 2; k++) ring(0, 0, 8 + 22 * (phase % 1), .5 * beat * out, MID, 20 + k);
        for (int i = 0; i < 22; i++) {
            double born = .3 + 1.25 * Math.sqrt(i / 21.0) * .95, age = sec - born, z = -10 - i * 8.5, x = (i % 4 < 2 ? -1 : 1) * (4.5 + (i % 2) * 2.5);
            if (age < 0) continue;
            double a = (1 - ease(age / .9)) * out, pop = Math.max(0, 1 - age / .12);
            for (int k = 0; k < 11; k++) { // подкова
                double q = -.55 + k * 4.2 / 10, r = 3;
                tile(x + Math.cos(q - .0) * r, GROUND - .2, z - Math.sin(q) * r + 1, 1.7, false, a, mix(HOT, WHITE, pop));
            }
            for (int k = 0; k < 6; k++) dot(at(x + (hash(i, k) - .5) * 9, GROUND - 1 - 9 * hash(i, k, 2) * Math.sin(Math.PI * clamp(age / .4)), z + 2 + 12 * age), 1.1, clamp(1 - age / .4), k % 2 == 0 ? HOT : MID);
        }
        double rush = ease((sec - .7) / .5) * out;
        for (int i = 0; i < 18; i++) { // воздух навстречу
            double f = (sec * (1.6 + hash(i, 1)) + hash(i, 2)) % 1, q = hash(i, 3) * TAU, r = 16 + 12 * hash(i, 4), z = -120 + 130 * f;
            for (int k = 0; k < 7; k++) dot(at(Math.cos(q) * r, 8 + Math.sin(q) * r * .8, z - k * 1.6), .8, rush * Math.sin(Math.PI * f) * (1 - k / 7.0) * .8, k == 0 ? WHITE : HOT);
        }
    }

    /** Баран: чакра со всех сторон стекается к животу, и тело наполняется снизу вверх. */
    private void ram() {
        Vector3f c = own ? at(0, 8, -17) : at(0, 6.2, -3);
        for (int i = 0; i < 90; i++) {
            double born = .1 + 1.2 * hash(i, 1), f = (sec - born) / .55;
            if (f <= 0 || f >= 1) continue;
            double q = hash(i, 2) * TAU + 2.2 * f, h = (hash(i, 3) - .4) * 2, r = (30 + 22 * hash(i, 4)) * (1 - f * f);
            for (int k = 0; k < 4; k++) {
                double rr = r + k * 2.2 * f, qq = q - k * .05;
                dot(new Vector3f(c).add(root.transformDirection(new Vector3f((float) (Math.cos(qq) * rr), (float) (h * rr * .6), (float) (Math.sin(qq) * rr)).div(16))), 1.3 - .25 * k, clamp(f * 5) * (1 - .22 * k), k == 0 ? WHITE : k == 1 ? HOT : MID);
            }
        }
        double full = ease((sec - .3) / 1.1), pulse = Math.max(0, Math.sin(sec * 9)) * .35;
        dot(c, 4 + 6 * full + 2 * pulse, .25 * full * out, DEEP);
        dot(new Vector3f(c).mul(.995f), 2.5 + 3.5 * full + pulse, .6 * full * out, MID);
        dot(new Vector3f(c).mul(.99f), 1.3 + 2 * full + pulse, full * out, WHITE);
        if (!own) for (int p = 0; p < 6; p++) { // уровень чакры в теле
            float[] b = PointReply.BOX[p];
            double low = p > 3 ? 24 : p == 0 ? 0 : p == 1 ? 12 : 10, level = 24 - 33 * full, top = p > 3 ? 12 : p == 0 ? -8 : p == 1 ? 0 : 0;
            if (level >= low) continue;
            float cut = (float) Math.max(0, Math.round(level - top));
            ghost(parts[p], new float[]{b[0], b[1] + cut, b[2], b[3], b[4] - cut, b[5]}, new Vector3f(), .35, .55 * out, MID);
        }
        double wave = sec - 1.4;
        if (wave > 0) ring(0, 0, 40 * (1 - Math.exp(-4 * wave)), (1 - ease(wave / .6)), HOT, 31);
    }

    /** Обезьяна: из ладони вырастает клинок чакры, взмах — и призрачный блок распадается надвое. */
    private void monkey() {
        double grow = ease((sec - .15) / .35), cut = sec - .85;
        int n = (int) (17 * grow);
        for (int i = 0; i < n; i++) { // клинок продолжает руку
            double w = i > 14 ? .9 : 2.1;
            Vector3f p = own ? eye(.42 - i * .012, -.42 + i * .035, .9 + i * .012) : PointReply.at(parts, 2, -1, 10.5 + i, 0);
            double a = out * (.75 + .25 * Math.sin(sec * 30 + i));
            dot(p, (own ? .55 : 1) * w * 1.7, .35 * a, DEEP);
            dot(p, (own ? .55 : 1) * w, a, i == n - 1 || i % 5 == floor(sec * 18) % 5 ? WHITE : HOT);
        }
        double split = cut < 0 ? 0 : 7 * (1 - Math.exp(-6 * cut)), a = ease(sec / .25) * out * (1 - .5 * ease((cut - .3) / .6)), y = own ? 8 : 6;
        for (int side = -1; side <= 1; side += 2) box(side < 0 ? -8 - split : split, y - 8 + (side > 0 ? split * .5 : 0), -46, side < 0 ? -split : 8 + split, y + 8 + (side > 0 ? split * .5 : 0), -30, .8 * a, GHOST);
        if (cut > -.12 && cut < .4) { // полумесяц взмаха
            double f = clamp((cut + .12) / .2), fade = 1 - ease((cut - .05) / .35);
            for (int i = 0; i < 46 * f; i++) {
                double q = -1.25 + i * 2.5 / 46, thick = 3.6 * Math.sin(Math.PI * i / 46);
                for (int k = 0; k < thick + 1; k++) dot(at(4 - Math.cos(q) * 5, y + Math.sin(q) * 17, -14 - Math.cos(q) * (14 - k)), 1.15, fade * (1 - .2 * k), k == 0 ? WHITE : k < 3 ? HOT : MID);
            }
        }
        if (cut > 0) shards(at(0, y, -30), cut / .5, 15, 20, HOT);
    }

    /** Птица: от глаз расходится волна, и те, до кого она дошла, загораются синим, хоть и за стеной. */
    private void bird(Vector3f[] others) {
        double wave = 190 * ease((sec - .15) / 1.3);
        for (int k = 0; k < 3; k++) ring(0, 0, wave - k * 6, .15 < sec ? (1 - .3 * k) * (1 - ease((sec - .5) / 1)) : 0, k == 0 ? WHITE : k == 1 ? HOT : MID, 50 + k);
        if (!own) body(0, 0, 0, .5, .55 * ease((sec - .2) / .2) * out, MID);
        for (int i = 0; i < others.length; i++) {
            Vector3f feet = new Vector3f(others[i]), me = at(0, 24, 0);
            double reach = feet.distance(me) * 16, lit = ease((wave - reach) / 14) * out, pop = Math.max(0, 1 - Math.abs(wave - reach - 8) / 22);
            if (lit <= 0) continue;
            for (int j = 0; j < 30; j++) for (int q = -6; q <= 6; q++) { // пламя в рост человека, середина — точка
                double h = j / 30.0, wide = (h > .74 ? 3.6 : h > .36 ? 5.8 : 3.4) + .9 * hash(q, j, floor(sec * 12) + i);
                if (Math.abs(q) > wide) continue;
                boolean edge = Math.abs(q) > wide - 1.4;
                Vector3f p = new Vector3f(feet).fma((float) (q / 16.0), right).add(0, (float) ((j + .5) / 16), 0);
                dot(p, 1.04, lit * (edge ? .95 : .5), mix(edge ? HOT : MID, WHITE, pop));
            }
            dot(new Vector3f(feet).add(0, 17 / 16f, 0), 3 + 1.2 * Math.sin(sec * 8 + i), lit, WHITE);
        }
    }

    /** Кабан: призрачный кулак, трещины по земле, и призрак врага улетает. */
    private void boar() {
        double hit = sec - .7, y = own ? 4 : 5;
        if (hit < 0) {
            double f = ease((sec - .4) / .3), z = own ? -26 - 8 * f : -8 - 24 * f, a = ease(sec / .2), big = own ? 2.6 : 4;
            box(-1 - big, y - big, z - 2 * big, -1 + big, y + big, z, a, HOT);
            for (int i = 0; i < 24; i++) dot(at(-1 + (hash(i, 1) - .5) * 8, y + (hash(i, 2) - .5) * 8, z + 2 + 14 * hash(i, 3) * f), 1.1, a * f * (1 - .7 * hash(i, 3)), i % 3 == 0 ? HOT : MID);
        }
        double fly = Math.max(0, hit), away = 150 * (1 - Math.exp(-1.7 * fly)), high = -58 * fly + 46 * fly * fly;
        body(0, Math.min(0, high), -42 - away, 0, .85 * ease(sec / .25) * out, hit > 0 && hit < .1 ? WHITE : GHOST);
        if (hit <= 0) return;
        Vector3f c = at(0, y, -36);
        shards(c, hit / .45, 26, 34, HOT);
        for (int k = 0; k < 2; k++) for (int i = 0; i < 56; i++) { // круг удара, стоит поперёк
            double r = 26 * (1 - Math.exp(-7 * (hit - k * .07))), q = TAU * i / 56;
            if (r > 0) tile(Math.cos(q) * r, y + Math.sin(q) * r, -36, 1.5, true, (1 - ease(hit / .5)) * (1 - .4 * k), k == 0 ? WHITE : MID);
        }
        for (int b = 0; b < 5; b++) { // трещины
            double x = 0, z = -12, way = (b - 2) * .32;
            int len = (int) (62 * ease(hit / .35) * (1 - .12 * Math.abs(b - 2)));
            for (int i = 0; i < len; i++) {
                if (i % 5 == 0) way = (b - 2) * .32 + (hash(b, i) - .5) * 1.3;
                x += Math.sin(way);
                z -= Math.cos(way);
                double a = (1 - .5 * ease((hit - .6) / .8)) * out;
                tile(x, GROUND - .15, z, 2.6, false, .5 * a, 0x0A1830);
                tile(x, GROUND - .25, z, 1.15, false, a, i > len - 6 || hash(b, i, 3) > .8 ? WHITE : HOT);
            }
        }
    }

    private static final int SCULK = 0x29DFEB, SCULK_LOW = 0x0E6F8C;

    private static final int COAT = 0x23262E, FELT = 0x3A3F4B, PALE = 0xDDE3EC;

    /** Крыса, первая зарядка: тебя ищет глаз; сверху садятся шляпа и очки, как у режима инкогнито, свечение осыпается, тело темнеет, и глаз ни с чем закрывается (хозяин 01.01). */
    private void rat() {
        double gone = clamp((sec - .6) / .5), open = ease((sec - .05) / .15) * (1 - ease((sec - 1.6) / .15)), level = -9 + 34 * gone;
        double fall = clamp((sec - .3) / .28), bounce = sec > .58 ? 1.3 * Math.exp(-(sec - .58) * 9) * Math.abs(Math.sin((sec - .58) * 17)) : 0, drop = -13 * (1 - fall * fall) - bounce, worn = ease((sec - .3) / .1) * out;
        if (!own) {
            for (int p = 0; p < 6; p++) {
                float[] b = PointReply.BOX[p];
                double top = p > 3 ? 12 : p == 0 ? -8 : 0;
                float cut = (float) Math.max(0, Math.min(b[4], Math.round(level - top)));
                if (cut < b[4]) ghost(parts[p], new float[]{b[0], b[1] + cut, b[2], b[3], b[4] - cut, b[5]}, new Vector3f(), .8, ease(sec / .2) * (.6 + .2 * Math.sin(sec * 25)), MID);
                if (cut > 0) solid(parts[p], b[0], b[1], b[2], b[3], cut, b[5], .35, .86 * out, COAT); // уже не видно
            }
            solid(parts[0], -7, -8.9 + drop, -7, 14, 1, 14, 0, worn, FELT); // поля, лента, тулья
            solid(parts[0], -4.7, -10.4 + drop, -4.7, 9.4, 1.5, 9.4, 0, worn, PALE);
            solid(parts[0], -4.5, -13.6 + drop, -4.5, 9, 3.2, 9, 0, worn, FELT);
            for (int side = -1; side <= 1; side += 2) {
                solid(parts[0], side * 2.35 - 1.9, -5.3 + drop * 1.3, -5.4, 3.8, 3, .9, .3, worn, PALE);
                solid(parts[0], side * 2.35 - 1.6, -5 + drop * 1.3, -5.9, 3.2, 2.4, .5, 0, worn, 0x12141A);
            }
            solid(parts[0], -.5, -4.6 + drop * 1.3, -5.4, 1, .8, .8, 0, worn, PALE);
        }
        for (int i = 0; i < 80; i++) { // осыпается: уносит вверх и гасит
            double h = hash(i, 1), age = sec - .6 - .5 * h;
            if (age <= 0 || age > .6) continue;
            double q = hash(i, 2) * TAU, r = (own ? 15 : 5) + 9 * age;
            dot(at(Math.cos(q) * r, -8 + 32 * h - 14 * age, Math.sin(q) * r * .8), 1.3 * (1 - age), 1 - age / .6, i % 3 == 0 ? HOT : i % 3 == 1 ? MID : DEEP);
        }
        boolean hunt = sec < .7;
        Vector3f c = own ? at(0, -2.5, -44) : at(0, -27, 0);
        double px = own ? 1.9 : 1.25, look = hunt ? 0 : 2.6 * Math.signum(Math.sin((sec - .7) * 7));
        for (int j = 0; j < 7; j++) for (int i = 0; i < 11; i++) {
            char k = EYE[j].charAt(i);
            if (k == '.' || open < .05) continue;
            boolean pupil = Math.abs(i - 5 - look) < 1.6 && Math.abs(j - 3) < 2;
            Vector3f p = new Vector3f(c).fma((float) ((i - 5) * px / 16), right).fma((float) ((3 - j) * open * px / 16), up);
            dot(p, px * 1.03, open, pupil ? hunt ? 0xFF4040 : 0x22305A : k == 'R' ? hunt ? 0xFFB0A0 : 0x9AA4B4 : hunt ? WHITE : 0xC8D0DC);
        }
        if (own) glasses(worn * (1 - ease((sec - 1.5) / .4)), drop / 13);
    }

    /** Из глаз: сверху опускаются поля шляпы и очки, мир сквозь них темнее. high −1…0 — ещё над глазами. */
    private void glasses(double a, double high) {
        if (a < .03) return;
        double px = .034, lift = -high * .9;
        for (int i = -34; i <= 34; i++) for (int j = -9; j <= 24; j++) {
            double x = Math.abs(i) - 13.5, y = j;
            boolean brim = j >= 18 + i * i / 260;
            double lens = Math.max(Math.abs(x) / 11.0, Math.abs(y) / 8.0), corner = Math.abs(x) / 11.0 + Math.abs(y) / 8.0;
            boolean in = lens <= 1 && corner < 1.72, rim = in && (Math.abs(x) > 9.5 || Math.abs(y) > 6.5 || corner > 1.5), bridge = Math.abs(i) < 3 && j > 1 && j < 4, arm = Math.abs(i) > 24 && j > 2 && j < 5;
            if (!brim && !in && !bridge && !arm) continue;
            Vector3f p = eye(i * px, j * px + lift, 1);
            boolean shine = in && !rim && (i - j == (i > 0 ? 9 : -17) || i - j == (i > 0 ? 11 : -15));
            PointReply.dot(vc, p, right, up, px * 16.02, argb(brim ? .96 * a : rim || bridge || arm ? .95 * a : shine ? .5 * a : .42 * a, brim ? FELT : rim || bridge || arm ? PALE : shine ? WHITE : 0x0A0C12));
        }
    }

    /** Плотная коробка: почти не просвечивает. */
    private void solid(Matrix4f m, double x, double y, double z, double w, double h, double d, double fat, double a, int rgb) {
        fill = .95;
        ghost(m, new float[]{(float) x, (float) y, (float) z, (float) w, (float) h, (float) d}, new Vector3f(), fat, a, rgb);
        fill = .45;
    }

    /** Волна от одного шага; quiet 0…1 — насколько шаг уже тихий: радиус от трёх блоков до ладони. */
    void hush(double age, double quiet, int step) {
        if (age < 0 || age > .85) return;
        double reach = 50 * Math.pow(1 - quiet, 1.5) + 3.5, loud = 1 - .55 * quiet, x = step % 2 == 0 ? -2.5 : 2.5, z = own ? -20 : 0, go = 1 - Math.exp(-4.5 * age), fade = 1 - ease((age - .25) / .6);
        for (int k = 0; k < 3; k++) { // три гребня, передний ярче; гребень дрожит
            double r = reach * go - k * (1.5 + 3.5 * (1 - quiet));
            if (r < 1) continue;
            int n = Math.max(10, Math.min(300, (int) (r * 5.5)));
            double size = Math.max(1.1, r / 30), teeth = Math.max(6, Math.round(r / 2.2));
            for (int i = 0; i < n; i++) {
                double q = TAU * i / n, shake = Math.signum(Math.sin(q * teeth + step)) * (1 - quiet) * .9;
                tile(x + Math.cos(q) * (r + shake), GROUND - .1 - .1 * k, z + Math.sin(q) * (r + shake), size, false, loud * fade * (1 - .3 * k), k == 0 ? mix(SCULK, WHITE, .55 * (1 - quiet)) : k == 1 ? SCULK : SCULK_LOW);
            }
        }
        if (age < .3) for (int i = 0; i < 9; i++) tile(x + (i % 3 - 1) * 1.1, GROUND - .3, z + (i / 3 - 1) * 1.4, 1.2, false, loud * (1 - age / .3), i == 4 ? WHITE : SCULK); // сам шаг
    }
}
