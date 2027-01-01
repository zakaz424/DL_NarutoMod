package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.argb;
import static net.chakrajutsu.client.ChakraPixels.clamp;
import static net.chakrajutsu.client.ChakraPixels.floor;
import static net.chakrajutsu.client.ChakraPixels.hash;
import static net.chakrajutsu.client.ChakraPixels.inside;
import static net.chakrajutsu.client.ChakraPixels.lerp;
import static net.chakrajutsu.client.ChakraPixels.mix;
import static net.chakrajutsu.client.ChakraPixels.round;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.chakrajutsu.client.ChakraPixels.Grid;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Покров Курамы по стадиям (утверждён хозяином 25.12; образец — preview-chakra-fx/biju.html, правила — «Дизайн.md», «Покров хвостатого»): 1–3 хвоста —
 * красная чакра с пузырями, 4–5 — вторая стадия без кожи: хвосты и уши плотные, как у скелета, вокруг рваный дым (хозяин 26.12), 6–8 — скелет поверх, 9 — золотой союз. Место всему дают матрицы частей модели, поэтому
 * покров держится любой позы. Камера — в начале координат. Мерка — пиксель скина, точки тела — как в превью: x к левой руке, y вверх от
 * ступней, z вперёд. Классов игры здесь нет: рисунок можно снять без запуска.
 */
final class BijuShapes {
    static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5;
    /** Шарнир части в модели. */
    private static final float[][] PIVOT = {{0, 0, 0}, {0, 0, 0}, {-5, 2, 0}, {5, 2, 0}, {-1.9f, 12, 0}, {1.9f, 12, 0}};
    /** Части тела: x, y, z нижнего угла и ширина, высота, глубина. */
    private static final double[][] BOX = {{-4, 24, -4, 8, 8, 8}, {-4, 12, -2, 8, 12, 4}, {-8, 12, -2, 4, 12, 4}, {4, 12, -2, 4, 12, 4}, {-3.9, 0, -2, 4, 12, 4}, {-.1, 0, -2, 4, 12, 4}};
    /** На сколько одежда скина толще тела. */
    private static final double[] OVER = {.5, .25, .25, .25, .25, .25};
    private static final double[] SIDE_LIGHT = {.95, .68, .68, .8, 1, .5};
    private static final double[][] NORMAL = {{0, 0, 1}, {-1, 0, 0}, {1, 0, 0}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}};

    /** Светлый, средний и тёмный цвет чакры: красный покров, вторая стадия, союз. */
    private static final int[] RED = {0xFFE8C8, 0xFF5C26, 0xBA0E0A}, DARK = {0xFFB082, 0xDE2216, 0x54020C}, GOLD = {0xFFFCD6, 0xFFC43A, 0xF0700E};
    private static final int EYE = 0xFF2C18;

    private BijuShapes() {}

    /**
     * Сгиб части, как его рисует BendDraw.cubes: at и wristAt — сустав и запястье вниз от шарнира в пикселях (wristAt = 0 — запястья нет), bend и wrist —
     * углы, over — насколько половины заходят друг за друга в суставе.
     */
    record Joint(float at, float bend, float over, float wristAt, float wrist) {
        int pieces() {
            return wristAt > 0 ? 3 : 2;
        }

        int piece(double down) {
            return wristAt > 0 && down > wristAt ? 2 : down > at ? 1 : 0;
        }

        void move(Vector3f p, int piece) {
            if (piece == 2) p.sub(0, wristAt, 0).rotateX(wrist).add(0, wristAt, 0);
            p.sub(0, at, 0).rotateX(bend).add(0, at, 0);
        }

        /** Откуда и докуда идёт кусок вниз от шарнира; pad — запас, чтобы срез лёг поверх среза скина. */
        double from(int piece, double pad) {
            return piece == 0 ? -100 : piece == 1 ? at - over - pad : wristAt - pad;
        }

        double to(int piece, double pad) {
            return piece == 0 ? at + over + pad : piece == 1 && wristAt > 0 ? wristAt + pad : 100;
        }
    }

    /**
     * Скелет на бегу: куда упираются костяные лапы, правая и левая, — x (влево), y (вверх), z (вперёд) от ступней в пикселях и насколько лапа в воздухе 0…1;
     * последнее — насколько открыта пасть 0…1 (BijuRun.bones). weight — насколько поза встала 0…1, остальное — прежний вид.
     */
    record Reach(float[] at, double weight) {}

    /**
     * Чьё тело: parts — матрицы частей (как у модели после позы); right, up, toward — оси экрана; feet — ступни, ahead — куда повёрнуто тело (по земле);
     * sun — свет места 0…1; armor — сверху броня, корка должна лечь поверх; shown — какие части видны (от первого лица не все); joints — сгибы
     * частей: null — все прямые, null у части — прямая она; reach — опоры костяных лап, null — лапы сами по себе.
     */
    record Body(Matrix4f[] parts, boolean slim, boolean armor, Vector3f right, Vector3f up, Vector3f toward, Vector3f feet, Vector3f ahead, double sun, boolean[] shown, Joint[] joints, Reach reach) {
        /** Лапы скелета сами по себе. */
        Body(Matrix4f[] parts, boolean slim, boolean armor, Vector3f right, Vector3f up, Vector3f toward, Vector3f feet, Vector3f ahead, double sun, boolean[] shown, Joint[] joints) {
            this(parts, slim, armor, right, up, toward, feet, ahead, sun, shown, joints, null);
        }

        /** Все части прямые. */
        Body(Matrix4f[] parts, boolean slim, boolean armor, Vector3f right, Vector3f up, Vector3f toward, Vector3f feet, Vector3f ahead, double sun, boolean[] shown) {
            this(parts, slim, armor, right, up, toward, feet, ahead, sun, shown, null, null);
        }

        /** Насколько открыта пасть скелета. */
        double open() {
            return reach == null ? 0 : reach.at[8] * reach.weight;
        }

        Joint joint(int part) {
            return joints == null ? null : joints[part];
        }

        Vector3f at(int part, double x, double y, double z) {
            Joint j = joint(part);
            return at(part, x, y, z, j == null ? 0 : j.piece(24 - y - PIVOT[part][1]));
        }

        /** Точка куска части: 0 — до сустава, 1 — за ним, 2 — за запястьем. */
        Vector3f at(int part, double x, double y, double z, int piece) {
            float[] p = PIVOT[part];
            Vector3f v = new Vector3f((float) (x - p[0]), (float) (24 - y - p[1]), (float) -z);
            if (piece > 0) joints[part].move(v, piece);
            return parts[part].transformPosition(v.div(16f));
        }

        /** Пиксель скина в блоках. */
        double unit() {
            return parts[BODY].transformDirection(new Vector3f(0, 1 / 16f, 0)).length();
        }

        /** Сдвиг на пиксели по земле: x — влево от тела, y — вверх, z — вперёд. */
        Vector3f shift(Vector3f from, double x, double y, double z) {
            double k = unit();
            return new Vector3f((float) (from.x + (ahead.z * x + ahead.x * z) * k), (float) (from.y + y * k), (float) (from.z + (-ahead.x * x + ahead.z * z) * k));
        }
    }

    // ------------------------------------------------------------------ твёрдое: корка, кости

    private interface Paint {
        /** Цвет клетки, меньше нуля — пусто. */
        int at(int x, int y);
    }

    private interface Bone {
        int at(int x, int y, int side);
    }

    private static Vector3f between(Vector3f a, Vector3f b, double k) {
        return new Vector3f(a).lerp(b, (float) k);
    }

    private static int lit(int rgb, double k) {
        return k >= 1 ? rgb : mix(0, rgb, k);
    }

    private static void quad(VertexConsumer vc, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color) {
        vc.addVertex(a.x, a.y, a.z).setColor(color);
        vc.addVertex(b.x, b.y, b.z).setColor(color);
        vc.addVertex(c.x, c.y, c.z).setColor(color);
        vc.addVertex(d.x, d.y, d.z).setColor(color);
    }

    private static Vector3f on(Vector3f[] k, double u, double v) {
        double a = (1 - u) * (1 - v), b = u * (1 - v), c = u * v, d = (1 - u) * v;
        return new Vector3f((float) (k[0].x * a + k[1].x * b + k[2].x * c + k[3].x * d), (float) (k[0].y * a + k[1].y * b + k[2].y * c + k[3].y * d),
                (float) (k[0].z * a + k[1].z * b + k[2].z * c + k[3].z * d));
    }

    /** Клетки w × h на четырёхугольнике (верх-лево, верх-право, низ-право, низ-лево); одинаковые соседи — одним куском. */
    private static void cells(VertexConsumer vc, Vector3f[] k, int w, int h, double alpha, Paint paint) {
        cells(vc, k, w, 0, h, alpha, paint);
    }

    /** То же, но на четырёхугольнике только ряды от top до bottom, крайние могут быть неполными. */
    private static void cells(VertexConsumer vc, Vector3f[] k, int w, double top, double bottom, double alpha, Paint paint) {
        for (int y = floor(top); y < bottom; y++) {
            double v0 = (Math.max(y, top) - top) / (bottom - top), v1 = (Math.min(y + 1, bottom) - top) / (bottom - top);
            for (int x = 0; x < w; ) {
                int c = paint.at(x, y), from = x++;
                if (c < 0) continue;
                while (x < w && paint.at(x, y) == c) x++;
                quad(vc, on(k, from / (double) w, v0), on(k, x / (double) w, v0), on(k, x / (double) w, v1), on(k, from / (double) w, v1), argb(alpha, c));
            }
        }
    }

    /** На сколько срез покрова в суставе дальше среза скина. */
    private static final double CUT = .05;

    /** Грань части тела или её куска: углы и какие ряды пикселей (сверху вниз, из h) на ней лежат. */
    private record Face(Vector3f[] k, double top, double bottom) {}

    private static int pieces(Body b, int part) {
        Joint j = b.joint(part);
        return j == null ? 1 : j.pieces();
    }

    /** Грань side куска piece части, раздутой на g; null — на этот кусок ничего не пришлось. */
    private static Face face(Body b, int part, int side, double g, int piece) {
        double[] q = BOX[part];
        double x = q[0] - g, X = q[0] + q[3] + g, y = q[1] - g, Y = q[1] + q[4] + g, z = q[2] - g, Z = q[2] + q[5] + g, h = side > 3 ? q[5] : q[4], top = 0, bottom = h;
        if (b.slim && part == RIGHT_ARM) x++;
        if (b.slim && part == LEFT_ARM) X--;
        Joint j = b.joint(part);
        if (j != null) {
            double zero = 24 - PIVOT[part][1], high = Math.min(Y, zero - j.from(piece, CUT)), low = Math.max(y, zero - j.to(piece, CUT));
            if (high - low < 1.0E-3) return null;
            if (side < 4) {
                top = (Y - high) / (Y - y) * h;
                bottom = (Y - low) / (Y - y) * h;
            }
            y = low;
            Y = high;
            // Куски чуть тоньше один другого, как в BendDraw: бока у них в одной плоскости и мерцали бы.
            double thin = 1 - .015 * piece, mid = (x + X) / 2;
            x = mid + (x - mid) * thin;
            X = mid + (X - mid) * thin;
            z *= thin;
            Z *= thin;
        }
        double[][] c = switch (side) {
            case 0 -> new double[][] {{x, Y, Z}, {X, Y, Z}, {X, y, Z}, {x, y, Z}};
            case 1 -> new double[][] {{x, Y, z}, {x, Y, Z}, {x, y, Z}, {x, y, z}};
            case 2 -> new double[][] {{X, Y, Z}, {X, Y, z}, {X, y, z}, {X, y, Z}};
            case 3 -> new double[][] {{X, Y, z}, {x, Y, z}, {x, y, z}, {X, y, z}};
            case 4 -> new double[][] {{x, Y, z}, {X, Y, z}, {X, Y, Z}, {x, Y, Z}};
            default -> new double[][] {{x, y, Z}, {X, y, Z}, {X, y, z}, {x, y, z}};
        };
        Vector3f[] k = new Vector3f[4];
        for (int i = 0; i < 4; i++) k[i] = b.at(part, c[i][0], c[i][1], c[i][2], piece);
        return new Face(k, top, bottom);
    }

    /** Углы грани side прямой части тела, раздутой на g. */
    private static Vector3f[] corners(Body b, int part, int side, double g) {
        return face(b, part, side, g, 0).k;
    }

    private static boolean facing(Vector3f[] k) {
        return new Vector3f(k[3]).sub(k[0]).cross(new Vector3f(k[1]).sub(k[0])).dot(k[0]) < 0;
    }

    private static double wide(Body b, int part, double over) {
        return b.armor ? 1.12 : OVER[part] + over;
    }

    /** Тело без кожи: тёмная корка второй стадии или золото союза, каждый пиксель скина закрыт. */
    private static void crust(VertexConsumer vc, Body b, boolean gold, double t) {
        for (int part = 0; part < 6; part++) if (b.shown[part]) crust(vc, b, part, gold, t);
    }

    private static void crust(VertexConsumer vc, Body b, int part, boolean gold, double t) {
        double[] q = BOX[part];
        boolean head = part == HEAD, arm = part == RIGHT_ARM || part == LEFT_ARM;
        for (int piece = 0; piece < pieces(b, part); piece++) for (int side = 0; side < 6; side++) {
            Face f = face(b, part, side, wide(b, part, .12), piece);
            if (f == null || !facing(f.k)) continue;
            int i = side, w = (int) (side == 1 || side == 2 ? q[5] : q[3]) - (b.slim && arm && side != 1 && side != 2 ? 1 : 0);
            double shade = Math.max(.6, SIDE_LIGHT[side] * b.sun);
            cells(vc, f.k, w, f.top, f.bottom, 1, (x, y) -> {
                double r = hash(x + i * 13, y + part * 31, part), v = hash(x + i * 7, floor(y + t * 5 + hash(x, i, part) * 9), part);
                if (!gold) {
                    int c = v > .95 && !head ? 0xFF6834 : v > (head ? .93 : .86) ? 0x96120E : r > .55 ? 0x34040A : 0x1E0208;
                    return v > .86 ? c : lit(c, shade);
                }
                boolean mark = part == BODY && i == 0 && ((x == 3 || x == 4) && y < 9 || y == 2 && x > 0 && x < 7 || y == 9 && (x == 2 || x == 5))
                        || arm && (y == 3 || y == 8) || part >= RIGHT_LEG && y == 4 || head && i == 0 && (y == 5 || y == 6) && (x == 0 || x == 7);
                return mark ? 0x2C120A : mix(0xFFAC26, 0xFFD65C, floor((r * .6 + .4 * Math.max(0, Math.sin(y * .7 - t * 4 + x * .3))) * 8) / 8.0);
            });
        }
    }

    private static final String[] FACE = {"................", "................", "................", "................", "..WWW......WWW..", ".WWWWW....WWWWW.", ".WWWWW....WWWWW.",
            ".WWWWW....WWWWW.", "..WWW......WWW..", "................", "WW............WW", "WW..W..W..W..WWW", "WWW.WW.WW.WW.WWW", ".WWWWWWWWWWWWWW.", "..WWWWWWWWWWWW..", "................"};

    /** Белые глаза и пасть с одним рядом зубов. */
    private static void face(VertexConsumer vc, Body b) {
        double g = wide(b, HEAD, .17) + (b.armor ? .05 : 0);
        Vector3f[] k = corners(b, HEAD, 0, g);
        if (facing(k)) cells(vc, k, 16, 16, 1, (x, y) -> FACE[y].charAt(x) == 'W' ? 0xFFFCF6 : -1);
        for (int side = 1; side < 3; side++) {
            int i = side;
            k = corners(b, HEAD, side, g);
            if (facing(k)) cells(vc, k, 16, 16, 1, (x, y) -> {
                int d = i == 1 ? 15 - x : x;
                return d < 5 && Math.abs(y - (10.8 - d * .5)) < 1.5 - d * .25 ? 0xFFFCF6 : -1;
            });
        }
    }

    /** Лёгкое белое свечение из глаз и пасти зверя (просьба хозяина 01.01); сбоку слабеет, сзади его нет. */
    private static void faceGlow(VertexConsumer vc, Body b, double k, boolean far, double t) {
        if (!b.shown[HEAD]) return;
        Vector3f m = b.at(HEAD, 0, 26.4, 4.3), eye = new Vector3f(m).negate().normalize();
        double seen = Math.max(0, Math.min(1, (b.at(HEAD, 0, 26.4, 5.3).sub(m).normalize().dot(eye) + .1) * 1.8)) * k * (.94 + .06 * Math.sin(t * 3));
        if (seen < .05) return;
        glow(vc, b, b.at(HEAD, 0, 28, 4.3), 10, 8.5, 0xFFC4B0, (far ? .26 : .12) * seen, 1.4, 1.2);
        if (far) return;
        double z = wide(b, HEAD, .17) + 4.12 + (b.armor ? .05 : 0);
        for (int y = 0; y < HALO.length; y++) for (int x = 0; x < HALO.length; ) {
            int from = x, h = HALO[y][x++];
            while (x < HALO.length && HALO[y][x] == h) x++;
            if (h == 0) continue;
            double x0 = (from - REACH) / 2.0 - 4, x1 = (x - REACH) / 2.0 - 4, y0 = 32 - (y - REACH) / 2.0;
            quad(vc, b.at(HEAD, x0, y0, z), b.at(HEAD, x1, y0, z), b.at(HEAD, x1, y0 - .5, z), b.at(HEAD, x0, y0 - .5, z), argb(new double[] {.44, .2, .1, .05}[h - 1] * seen, h == 1 ? 0xFFEDE4 : h == 2 ? 0xFFD2C2 : 0xFFB49E));
        }
    }

    /** Ореол повторяет форму глаз и пасти: 1…4 — сколько клеток до белого, 0 — света нет; поля в REACH клеток выходят за голову. */
    private static final int REACH = 4;
    private static final int[][] HALO = new int[16 + 2 * REACH][16 + 2 * REACH];

    static {
        for (int y = 0; y < HALO.length; y++) for (int x = 0; x < HALO.length; x++) {
            double d = 99;
            for (int j = 0; j < 16; j++) for (int i = 0; i < 16; i++) if (FACE[j].charAt(i) == 'W') d = Math.min(d, Math.hypot(x - REACH - i, y - REACH - j));
            HALO[y][x] = d < .5 || d > 4 ? 0 : (int) Math.ceil(d - .25);
        }
    }

    /** Отсвет чакры на теле: ярче к краям частей. */
    private static void light(VertexConsumer vc, Body b, int part, int rgb, double al) {
        if (!b.shown[part]) return;
        for (int piece = 0; piece < pieces(b, part); piece++) for (int side = 0; side < 6; side++) {
            Face f = face(b, part, side, OVER[part] + .05, piece);
            if (f == null || !facing(f.k)) continue;
            Vector3f[] k = f.k;
            for (int q = 0; q < 8; q++) {
                double u = q / 8.0, v = u + 1 / 8.0;
                int e = Math.min(q, 7 - q);
                quad(vc, on(k, u, 0), on(k, v, 0), on(k, v, 1), on(k, u, 1), argb(al * Math.pow(1 - e / 4.0, 1.5), rgb));
            }
        }
    }

    private static final Bone OLD = (x, y, i) -> {
        double h = hash(x + i * 5, y, i);
        return h > .84 ? 0xB8A078 : h > .4 ? 0xF2E8CE : 0xE2D4B2;
    }, SKULL = (x, y, i) -> {
        double h = hash(x * 3 + i, y, 7);
        return h > .9 ? 0xCEBC96 : h > .55 ? 0xF4EBD2 : 0xEADFC2;
    }, TOOTH = (x, y, i) -> 0xFFFAE8;

    /** Кость от a до b: брусок из пикселей; на сужении — ступеньками. */
    private static void beam(VertexConsumer vc, Body body, Vector3f a, Vector3f b, double w0, double w1, Bone paint) {
        double u = body.unit(), len = a.distance(b) / u;
        if (len < .01) return;
        if (w1 < w0 * .72) {
            int n = len > 2.6 ? 3 : 2;
            for (int i = 0; i < n; i++) {
                double w = w0 + (Math.max(w1, w0 * .4) - w0) * i / (n - 1);
                int up = i * 3;
                beam(vc, body, between(a, b, i / (double) n), between(a, b, (i + 1) / (double) n), w, w, (x, y, q) -> paint.at(x, y + up, q));
            }
            return;
        }
        Vector3f d = new Vector3f(b).sub(a).normalize(), s = new Vector3f(d).cross(Math.abs(d.y) > .92f ? new Vector3f(0, 0, 1) : new Vector3f(0, 1, 0)).normalize(), v = new Vector3f(d).cross(s);
        int h = Math.max(1, round(len)), w = Math.max(1, round(w0 * 1.4));
        int[][] ring = {{1, 1}, {1, -1}, {-1, -1}, {-1, 1}};
        Vector3f[] p = new Vector3f[4], q = new Vector3f[4];
        for (int i = 0; i < 4; i++) {
            p[i] = new Vector3f(a).fma((float) (ring[i][0] * w0 * u / 2), s).fma((float) (ring[i][1] * w0 * u / 2), v);
            q[i] = new Vector3f(b).fma((float) (ring[i][0] * w1 * u / 2), s).fma((float) (ring[i][1] * w1 * u / 2), v);
        }
        Vector3f mid = between(a, b, .5);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4, side = i;
            Vector3f n = new Vector3f().fma((ring[i][0] + ring[j][0]) / 2f, s).fma((ring[i][1] + ring[j][1]) / 2f, v);
            if (n.dot(mid) > w0 * u / 2 * 1.5) continue; // смотрит от камеры
            double l = Math.max(.74, (.8 + .2 * n.y) * body.sun);
            cells(vc, new Vector3f[] {p[i], p[j], q[j], q[i]}, w, h, 1, (x, y) -> lit(paint.at(x + side * 3, y, side), l));
        }
        for (int e = 0; e < 2; e++) {
            Vector3f[] c = e == 0 ? p : q;
            int g = e == 0 ? -1 : 1, y0 = e == 0 ? 0 : h - 1, n = Math.max(1, round((e == 0 ? w0 : w1) * 1.4));
            if (g * d.dot(e == 0 ? a : b) > 0) continue;
            double l = Math.max(.74, (.8 + .2 * d.y * g) * body.sun);
            cells(vc, c, n, n, 1, (x, z) -> lit(paint.at(x + z * 3, y0, 1), l));
        }
    }

    private static void chain(VertexConsumer vc, Body b, double w0, double w1, Bone paint, Vector3f... p) {
        int m = p.length - 1;
        for (int i = 0; i < m; i++) beam(vc, b, p[i], p[i + 1], w0 + (w1 - w0) * i / m, w0 + (w1 - w0) * (i + 1) / m, paint);
    }

    // ------------------------------------------------------------------ скелет

    /** Место на черепе: он сидит на голове как шлем и чуть покачивается, с открытой пастью запрокинут. */
    private static Vector3f skull(Body b, double t, double x, double y, double z) {
        double p = -.02 + .02 * Math.sin(t * 2.2) - .35 * b.open(), c = Math.cos(p), s = Math.sin(p), k = 1.14;
        return b.at(HEAD, x * k, 32 + (y * c - z * s) * k, (z * c + y * s) * k);
    }

    /** Узлы пластин черепа (правая половина): лоб, темя, скула, морда, челюсть. */
    private static final double[] F = {1.3, 6.6, 0}, FB = {1.6, 6, -4.4}, C = {1.2, 4.9, 4.4}, B = {4.9, 5.7, 3.2}, TB = {4.8, 4.6, -4.2}, K = {5.5, 1.6, 2.8}, KB = {5, -.2, -4.2},
            S = {2.6, 1.4, 5.6}, N = {1.5, 2.8, 10.4}, NB = {2.1, .1, 10}, M = {4.2, -.2, 4.6};

    private static void plate(VertexConsumer vc, Body b, double t, int seed, int w, int h, double light, int s0, double[] a, int s1, double[] c, int s2, double[] d, int s3, double[] e) {
        double l = Math.max(.62, light * b.sun);
        boolean nose = seed == 4;
        cells(vc, new Vector3f[] {skull(b, t, s0 * a[0], a[1], a[2]), skull(b, t, s1 * c[0], c[1], c[2]), skull(b, t, s2 * d[0], d[1], d[2]), skull(b, t, s3 * e[0], e[1], e[2])}, w, h, 1, (x, y) -> {
            if (nose && y == 1 && (x == 1 || x == 2)) return -1;
            double r = hash(x + seed * 7, y, seed);
            return lit(r > .88 ? 0xCCBA92 : r > .5 ? 0xF5ECD4 : 0xE8DDBE, l);
        });
    }

    private static void head(VertexConsumer vc, Body b, double t) {
        plate(vc, b, t, 1, 3, 7, 1, -1, C, 1, C, 1, N, -1, N);
        plate(vc, b, t, 2, 3, 5, 1, -1, F, 1, F, 1, C, -1, C);
        plate(vc, b, t, 3, 3, 5, .96, -1, FB, 1, FB, 1, F, -1, F);
        plate(vc, b, t, 4, 4, 3, .9, -1, N, 1, N, 1, NB, -1, NB);
        plate(vc, b, t, 11, 9, 5, .8, -1, TB, 1, TB, 1, KB, -1, KB);
        plate(vc, b, t, 12, 9, 2, .95, -1, FB, 1, FB, 1, TB, -1, TB);
        plate(vc, b, t, 13, 6, 5, .68, -1, M, 1, M, 1, NB, -1, NB);
        plate(vc, b, t, 14, 9, 8, .66, -1, KB, 1, KB, 1, M, -1, M);
        for (int s = -1; s <= 1; s += 2) {
            double l = s < 0 ? .74 : .8;
            plate(vc, b, t, 15, 7, 2, .7, s, KB, s, K, s, M, s, M);
            plate(vc, b, t, 5, 4, 5, .98, s, F, s, B, s, B, s, C);
            plate(vc, b, t, 6, 4, 8, .92, s, FB, s, TB, s, B, s, F);
            plate(vc, b, t, 7, 8, 5, l, s, TB, s, B, s, K, s, KB);
            plate(vc, b, t, 8, 6, 3, l * .94, s, K, s, S, s, M, s, KB);
            plate(vc, b, t, 9, 7, 3, l, s, C, s, N, s, NB, s, S);
            plate(vc, b, t, 10, 7, 2, l * .9, s, S, s, NB, s, NB, s, M);
            // Тонкая кромка глазницы, вровень с костью.
            double[][] ring = {C, B, K, S};
            Vector3f mid = new Vector3f();
            for (double[] r : ring) mid.add(skull(b, t, s * r[0], r[1], r[2]).mul(.25f));
            for (int q = 0; q < 4; q++) {
                double[] r = ring[q], n = ring[(q + 1) % 4];
                beam(vc, b, between(skull(b, t, s * r[0], r[1], r[2]), mid, .1), between(skull(b, t, s * n[0], n[1], n[2]), mid, .1), .6, .6, SKULL);
            }
            chain(vc, b, 1.5, .6, SKULL, skull(b, t, s * 2, 5.8, -3), skull(b, t, s * 2.6, 7.4, -5.4), skull(b, t, s * 2.8, 8.2, -8));
            // Верхние зубы и клыки.
            chain(vc, b, 1.15, .3, TOOTH, skull(b, t, s * 2, .6, 9.6), skull(b, t, s * 2.35, -1.5, 9.95), skull(b, t, s * 1.8, -3, 9.4));
            double[][] more = {{2.6, 8}, {3.2, 6.4}, {3.8, 5}};
            for (double[] m : more) beam(vc, b, skull(b, t, s * m[0], .4, m[1]), skull(b, t, s * m[0], -1.1, m[1]), .8, .25, TOOTH);
            beam(vc, b, skull(b, t, s * .5, .4, 10.3), skull(b, t, s * .5, -.7, 10.3), .5, .3, TOOTH);
        }
        jaw(vc, b, t);
    }

    private static final double[][] JAW = {{3.5, 3, -.4}, {3.2, .2, 1.6}, {2.5, -.2, 5.6}, {1.1, .1, 9}};

    /** Нижняя челюсть: тонкая дуга, ни к чему не прикреплена, висит криво и чуть качается. */
    private static void jaw(VertexConsumer vc, Body b, double t) {
        Vector3f[] p = new Vector3f[8];
        for (int i = 0; i < 4; i++) {
            p[i] = jaw(b, t, -JAW[i][0], JAW[i][1], JAW[i][2]);
            p[7 - i] = jaw(b, t, JAW[i][0], JAW[i][1], JAW[i][2]);
        }
        for (int q = 0; q < 7; q++) beam(vc, b, p[q], p[q + 1], q == 0 || q == 6 ? 1.3 : .95, q == 0 || q == 6 ? 1.1 : .95, SKULL);
        for (int s = -1; s <= 1; s += 2) {
            beam(vc, b, jaw(b, t, s * 1.2, .3, 8.8), jaw(b, t, s * 1.5, 2.9, 9.1), .8, .25, TOOTH);
            for (double z = 7; z > 4; z -= 1.4) beam(vc, b, jaw(b, t, s * (2.9 - .13 * z), .2, z), jaw(b, t, s * (2.9 - .13 * z), 1.4, z), .65, .25, TOOTH);
        }
    }

    private static Vector3f jaw(Body b, double t, double x, double y, double z) {
        double wide = b.open(), open = .14 + .04 * Math.sin(t * 2.6) + .6 * wide, roll = .17 + .04 * Math.sin(t * 1.9), c = Math.cos(open), s = Math.sin(open), Y = y * c - z * s, Z = z * c + y * s;
        c = Math.cos(roll);
        s = Math.sin(roll);
        return b.at(HEAD, .6 + x * c - Y * s, 24.2 - 1.5 * wide + x * s + Y * c, 1.2 + Z);
    }

    /** Рука скелета: плечо вбок и вверх, предплечье из двух костей до земли; на бегу кисть стоит там, куда её ставит reach. */
    private static void boneArm(VertexConsumer vc, Body b, int side, double run, double t) {
        double w = t * 12 + (side > 0 ? .7 : 0), u = b.unit();
        Vector3f s = b.at(BODY, side * 4.6, 22, -3), e = b.shift(s, side * lerp(run, 12, 10), lerp(run, 1.5, 2.5), lerp(run, 1, 2 + 3 * Math.sin(w)));
        Vector3f h = b.shift(s, side * lerp(run, 16, 11), 0, lerp(run, 7, 6 + 9 * Math.sin(w)));
        h.y = (float) (b.feet.y + (.6 + run * Math.max(0, Math.cos(w)) * 4) * u);
        double air = 0;
        if (b.reach != null) {
            float[] r = b.reach.at;
            int i = side > 0 ? 4 : 0;
            double k = b.reach.weight;
            Vector3f to = b.shift(b.feet, r[i], r[i + 1], r[i + 2]);
            double dz = new Vector3f(to).sub(s).dot(b.ahead) / u;
            e.lerp(b.shift(s, side * (11 - Math.min(3, Math.abs(dz) * .1)), 2.2 + 2 * r[i + 3], 1 + .3 * dz), (float) k);
            h.lerp(to, (float) k);
            air = r[i + 3] * k;
        }
        beam(vc, b, s, e, 2.2, 1.8, OLD);
        beam(vc, b, b.shift(e, 0, 1.2, 0), b.shift(e, 0, -1.2, 0), 2.8, 2.8, OLD);
        beam(vc, b, b.shift(e, side * .9, 0, .6), b.shift(h, side * .9, 0, .6), 1.5, 1.1, OLD);
        beam(vc, b, b.shift(e, side * -.9, 0, -.6), b.shift(h, side * -.9, 0, -.6), 1.1, .9, OLD);
        beam(vc, b, e, b.shift(e, side * 3.4, 4.6, -2), 1.4, .3, OLD);
        beam(vc, b, b.shift(e, side * .6, -3, 0), b.shift(e, side * 4.4, -1, -1), 1.1, .3, OLD);
        Vector3f m = between(s, e, .45);
        beam(vc, b, m, b.shift(m, side * .8, 4.4, -1.6), 1.2, .3, OLD);
        // Пальцы: на опоре лежат, в воздухе свисают.
        for (double a = -.7; a < 1; a += .7) beam(vc, b, h, b.shift(h, side * (1.4 + 2.6 * Math.cos(a)) * (1 - .4 * air), -.1 - 3.2 * air, (3.4 + 2.6 * Math.sin(a)) * (1 - .55 * air)), 1, .35, OLD);
    }

    /** Грива из рёбер вдоль спины. */
    private static void mane(VertexConsumer vc, Body b, double t) {
        for (int j = 0; j < 6; j++) {
            double y = 13.5 + j * 1.9, h = 3.4 + j * .7 + .3 * Math.sin(t * 3 + j);
            beam(vc, b, b.at(BODY, 0, y, -2), b.at(BODY, 0, y + .8, -3.4 - h), 1.7, .4, OLD);
            for (int s = -1; s <= 1; s += 2) {
                if (j < 4) beam(vc, b, b.at(BODY, s * 1.6, y, -2.2), b.at(BODY, s * (3 + .25 * j), y + 1.6, -2.6 - h * .85), 1.3, .35, OLD);
                if (j < 5) chain(vc, b, 1.1, .7, OLD, b.at(BODY, s * .6, y, -2.7), b.at(BODY, s * 4.6, y - .3, -2), b.at(BODY, s * 4.9, y - .8, 2.2));
            }
        }
        for (int s = -1; s <= 1; s += 2) beam(vc, b, b.at(BODY, s, 22.6, -3), b.at(BODY, s * 5, 22.4, -3.2), 2.4, 2, OLD);
    }

    // ------------------------------------------------------------------ чакра на планшете

    /** Сетка пикселей лицом к камере: фигура из кругов, у каждой клетки своя глубина. Один на поток отрисовки. */
    private static final class Pad {
        static final int N = 128, W = 2 * N;
        final byte[] code = new byte[W * W];
        final int[] color = new int[W * W];
        final float[] depth = new float[W * W], near = new float[W * W];
        final Vector3f o = new Vector3f(), q = new Vector3f();
        VertexConsumer vc;
        Body body;
        double unit, cell, dist;
        int x0, y0, x1, y1;
        final List<double[]> dots = new ArrayList<>();

        void begin(VertexConsumer vc, Body body, Vector3f o, double s) {
            this.vc = vc;
            this.body = body;
            this.o.set(o);
            unit = body.unit();
            cell = s * unit;
            dist = Math.max(.05, -o.dot(body.toward));
            dots.clear();
        }

        /** Круг радиуса r (мерки) вокруг точки мира; back — насколько отодвинуть от глаза. */
        void dot(Vector3f p, double r, double back) {
            double w = -p.dot(body.toward);
            if (w < .05) return;
            double k = dist / w, x = p.x * k - o.x, y = p.y * k - o.y, z = p.z * k - o.z;
            dots.add(new double[] {(x * body.right.x + y * body.right.y + z * body.right.z) / cell, (x * body.up.x + y * body.up.y + z * body.up.z) / cell, r * unit / cell, (dist - w) / unit - back});
        }

        private void stamp() {
            x0 = y0 = W;
            x1 = y1 = 0;
            int m = 0;
            for (double[] c : dots) {
                int index = m++;
                int i0 = Math.max(4, floor(c[0] - c[2]) + N), i1 = Math.min(W - 5, floor(c[0] + c[2]) + N), j0 = Math.max(4, floor(c[1] - c[2]) + N), j1 = Math.min(W - 5, floor(c[1] + c[2]) + N);
                for (int j = j0; j <= j1; j++) for (int i = i0; i <= i1; i++) {
                    double dx = i - N + .5 - c[0], dy = j - N + .5 - c[1], d = Math.hypot(dx, dy);
                    if (d > c[2]) continue;
                    int k = j * W + i;
                    if (code[k] == 0) {
                        code[k] = 1;
                        depth[k] = (float) c[3];
                        near[k] = Float.MAX_VALUE;
                        x0 = Math.min(x0, i);
                        x1 = Math.max(x1, i);
                        y0 = Math.min(y0, j);
                        y1 = Math.max(y1, j);
                    } else depth[k] = Math.max(depth[k], (float) c[3]);
                    if (d < near[k]) {
                        near[k] = (float) d;
                        double h = hash(round(dx * (Math.floorMod(j, 2) == 1 ? 1 : .9) * 1.3), index / 5, dots.size());
                        color[k] = h > .8 ? 0x80140E : h > .62 ? 0x4A0A0C : 0x1A0408; // штриховка тёмного хвоста
                    }
                }
            }
        }

        /** Кромка, вторая ступень и три (steps) ступени ореола. */
        private void trace(int steps) {
            for (int j = y0; j <= y1; j++) for (int i = x0; i <= x1; i++) {
                int k = j * W + i;
                if (code[k] == 1 && (code[k + 1] == 0 || code[k - 1] == 0 || code[k + W] == 0 || code[k - W] == 0)) code[k] = 3;
            }
            for (int j = y0; j <= y1; j++) for (int i = x0; i <= x1; i++) {
                int k = j * W + i;
                if (code[k] == 1 && (code[k + 1] == 3 || code[k - 1] == 3 || code[k + W] == 3 || code[k - W] == 3)) code[k] = 2;
            }
            for (int s = 0; s < steps; s++) {
                int is = s == 0 ? 3 : 4 + s;
                x0--;
                y0--;
                x1++;
                y1++;
                for (int j = y0; j <= y1; j++) for (int i = x0; i <= x1; i++) {
                    int k = j * W + i;
                    if (code[k] != 0) continue;
                    int from = is(k + 1, is) ? k + 1 : is(k - 1, is) ? k - 1 : is(k + W, is) ? k + W : is(k - W, is) ? k - W : -1;
                    if (from < 0) continue;
                    code[k] = (byte) (5 + s);
                    depth[k] = depth[from];
                }
            }
        }

        private boolean is(int k, int v) {
            return code[k] == v;
        }

        private void corner(double i, double j, double d, int c) {
            q.set(o).fma((float) (i * cell), body.right).fma((float) (j * cell), body.up).mul((float) (1 - Math.min(.6, d * unit / dist)));
            vc.addVertex(q.x, q.y, q.z).setColor(c);
        }

        /** colors — по коду; ноль — свой цвет клетки (own). */
        private void emit(int[] colors, double haloBack) {
            for (int j = y0; j <= y1; j++) {
                for (int i = x0; i <= x1; ) {
                    int k = j * W + i, v = code[k], from = i++;
                    if (v == 0) continue;
                    int c = colors[v] == 0 ? argb(.97, color[k]) : colors[v];
                    float d = depth[k];
                    while (i <= x1 && code[k = j * W + i] == v && Math.abs(depth[k] - d) < 2.5f && (colors[v] != 0 || argb(.97, color[k]) == c)) i++;
                    if (c >>> 24 < 6) continue;
                    double z = d - (v >= 5 ? haloBack : 0);
                    corner(from - N, j - N + 1, z, c);
                    corner(i - N, j - N + 1, z, c);
                    corner(i - N, j - N, z, c);
                    corner(from - N, j - N, z, c);
                }
            }
            for (int j = y0; j <= y1; j++) java.util.Arrays.fill(code, j * W + x0, j * W + x1 + 1, (byte) 0);
            dots.clear();
        }

        /** Чакра как у покрова: заливка, вторая ступень, светлая рамка, ореол. */
        void blob(int[] pal, double b, boolean far) {
            if (dots.isEmpty()) return;
            stamp();
            if (x1 < x0) {
                dots.clear();
                return;
            }
            trace(far ? 1 : 3);
            int fill = mix(pal[1], pal[2], .45);
            emit(new int[] {0, argb(.5 * b, fill), argb(.6 * b, mix(fill, pal[1], .6)), argb(b, mix(pal[1], pal[0], .6)), 0, argb(.42 * b, pal[1]), argb(.3 * b, pal[2]), argb(.15 * b, pal[2])}, .2);
        }

        /** Рваный дым: внутри кругов держится клочьями, край у него беспорядочный и всё время другой. */
        void smoke(double b, double t) {
            x0 = y0 = W;
            x1 = y1 = 0;
            for (double[] c : dots) {
                int i0 = Math.max(4, floor(c[0] - c[2]) + N), i1 = Math.min(W - 5, floor(c[0] + c[2]) + N), j0 = Math.max(4, floor(c[1] - c[2]) + N), j1 = Math.min(W - 5, floor(c[1] + c[2]) + N);
                for (int j = j0; j <= j1; j++) for (int i = i0; i <= i1; i++) {
                    double dx = i - N + .5 - c[0], dy = j - N + .5 - c[1], q = dx * dx + dy * dy;
                    int k = j * W + i;
                    if (q >= c[2] * c[2]) continue;
                    double d = 1 - Math.sqrt(q) / c[2];
                    if (code[k] == 0) {
                        code[k] = 1;
                        near[k] = 0;
                        depth[k] = (float) c[3];
                    }
                    near[k] = Math.max(near[k], (float) d);
                    depth[k] = Math.max(depth[k], (float) c[3]);
                }
                x0 = Math.min(x0, i0);
                x1 = Math.max(x1, i1);
                y0 = Math.min(y0, j0);
                y1 = Math.max(y1, j1);
            }
            if (x1 < x0) {
                dots.clear();
                return;
            }
            double s = cell / unit, bend = 0;
            for (int j = y0; j <= y1; j++) for (int i = x0, last = -9; i <= x1; i++) {
                int k = j * W + i;
                if (code[k] == 0) continue;
                double x = (i - N) * s, y = (j - N) * s;
                if (i - last > 3) { // плавный изгиб: хватает раза на четыре клетки
                    last = i;
                    bend = JutsuSheet.noise(x * .07 + 20, y * .07, t * .5) * 5;
                }
                double v = Math.min(1, near[k] * 2.4) * .6 + JutsuSheet.noise(x * .14 + bend, y * .14 - t * 1.3, t * .9) - .86;
                if (v > -.16) v += JutsuSheet.noise(x * .36 + 7, y * .36 - t * 2.4 + bend, t * 1.6) * .4;
                code[k] = (byte) (v > .56 ? 4 : v > .4 ? 3 : v > .24 ? 2 : 0);
            }
            emit(new int[] {0, 0, argb(.2 * b, 0xB4140A), argb(.36 * b, 0xE02A12), argb(.55 * b, 0xFF4E24)}, 0);
        }

        /** Тёмный плотный хвост с красным краем. */
        void dark(double b, boolean far) {
            if (dots.isEmpty()) return;
            stamp();
            if (x1 < x0) {
                dots.clear();
                return;
            }
            trace(far ? 1 : 2);
            emit(new int[] {0, 0, 0, argb(.95, 0xCE301A), 0, argb(.4 * b, 0xD6180E), argb(.2 * b, 0xD6180E), 0}, 6);
        }
    }

    private static final Pad PAD = new Pad();

    private static double thick(boolean big, double u) {
        double r = big ? 2.6 + 3.1 * Math.pow(Math.sin(Math.PI * Math.min(1, u * .9 + .08)), 1.2) : 1.6 + 2.6 * Math.pow(Math.max(0, Math.sin(Math.PI * Math.min(1, u * .92 + .05))), 1.4), end = big ? .72 : .8;
        return Math.max(.55, u > end ? r * (1 - Math.pow((u - end) / (1 - end), big ? 1.5 : 1.6) * (big ? .95 : .93)) : r);
    }

    /** Точка хвоста i из n: u — от корня 0 до кончика 1. */
    private static Vector3f tail(Body b, int i, int n, boolean bones, double run, double t, double u) {
        double len = (bones ? 40 : 32) * (n > 5 ? .95 : 1), low = b.feet.y + b.unit();
        double c = i - (n - 1) / 2.0, fan = n > 1 ? c / ((n - 1) / 2.0) : .62, ph = i * 1.7, a = fan * (n > 5 ? 1.28 : .95);
        double w = Math.sin(t * 2.1 - u * 4.2 + ph) * 3.4 * u, q = Math.sin(t * 9 - u * 4.2 + ph) * 2.6 * u;
        double x = lerp(run, Math.sin(a) * len * Math.pow(u, 1.05) + w, fan * (6 + 9 * u) * u + q * .5);
        double y = lerp(run, len * (.2 * u + .72 * Math.pow(u, 1.7)) * Math.cos(a * .92) - 4 * Math.sin(Math.PI * Math.min(1, u * 1.3)) * (1 - u), 5 * Math.sin(u * 2.1) + (1 - Math.abs(fan)) * 9 * u + q * .6);
        double z = lerp(run, -len * .3 * Math.sin(u * 2), -len * u * .95);
        Vector3f p = b.shift(b.at(BODY, c * .35, 12.5, -2.6), x, y, z);
        if (p.y < low) p.y = (float) (low + (low - p.y) * .1);
        return p;
    }

    /** Хвосты веером; на бегу стелются назад. Дальние от середины — первыми. */
    private static void tails(VertexConsumer vc, Body b, int n, int[] pal, double bright, boolean bones, double run, double t, boolean far) {
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        java.util.Arrays.sort(order, (x, y) -> Double.compare(Math.abs(y - (n - 1) / 2.0), Math.abs(x - (n - 1) / 2.0)));
        for (int i : order) {
            PAD.begin(vc, b, b.at(BODY, 0, 16, 0), far ? 2 : 1);
            int m = far ? 30 : 54;
            for (int j = 0; j <= m; j++) {
                double u = j / (double) m;
                PAD.dot(tail(b, i, n, bones, run, t, u), thick(bones, u), 0);
            }
            if (bones) PAD.dark(bright, far);
            else PAD.blob(pal, bright, far);
        }
    }

    private static final double[][] EAR = {{3.2, 1.4, 1.6}, {3.5, 3.1, 4.6}, {4.3, 5.8, 6.6}, {5.4, 9.2, 6}, {6.4, 12.2, 3.4}, {7, 14.4, .2}};

    /** Плавная линия через шесть узлов, u — 0…1. */
    private static double[] curve(double[][] g, double u) {
        int i = Math.min(4, floor(u * 5));
        double f = u * 5 - i;
        double[] p = new double[3], g0 = g[Math.max(0, i - 1)], g1 = g[i], g2 = g[i + 1], g3 = g[Math.min(5, i + 2)];
        for (int a = 0; a < 3; a++) p[a] = .5 * (2 * g1[a] + (g2[a] - g0[a]) * f + (2 * g0[a] - 5 * g1[a] + 4 * g2[a] - g3[a]) * f * f + (3 * g1[a] - g0[a] - 3 * g2[a] + g3[a]) * f * f * f);
        return p;
    }

    /** Уши из той же чакры, что и хвосты: выходят сквозь глазницы черепа и загибаются назад. */
    private static void ears(VertexConsumer vc, Body b, double t, double bright, boolean far) {
        for (int s = -1; s <= 1; s += 2) {
            PAD.begin(vc, b, skull(b, t, s * 4.6, 7, 5), far ? 1.24 : .62);
            for (int j = 0; j <= 30; j++) {
                double u = j / 30.0, w = Math.sin(t * 2.6 - u * 3.4 + s) * 1.1 * u;
                double[] p = curve(EAR, u);
                double r = (1.25 + .75 * Math.sin(Math.PI * Math.min(1, u * 1.15))) * (u > .55 ? 1 - Math.pow((u - .55) / .45, 1.5) * .93 : 1);
                PAD.dot(skull(b, t, s * (p[0] + w * .5), p[1], p[2] + w), Math.max(.31, r * 1.14), 0);
            }
            PAD.dark(bright, far);
        }
    }

    private static final double[][] BARE_EAR = {{2.5, 6.4, .4}, {3.3, 9, .6}, {4.6, 12, .2}, {5.8, 15, -.8}, {6.9, 17.6, -2.2}, {7.6, 19.4, -3.8}};

    /** Уши второй стадии: растут прямо из головы, на бегу прижаты назад. */
    private static void bareEars(VertexConsumer vc, Body b, double run, double t, double bright, boolean far) {
        for (int s = -1; s <= 1; s += 2) {
            PAD.begin(vc, b, b.at(HEAD, s * 4, 34, 0), far ? 1.24 : .62);
            for (int j = 0; j <= 30; j++) {
                double u = j / 30.0, w = Math.sin(t * 2.6 - u * 3.4 + s) * u, r = (1.7 + 1.1 * Math.sin(Math.PI * Math.min(1, u * 1.15))) * (u > .55 ? 1 - Math.pow((u - .55) / .45, 1.5) * .93 : 1);
                double[] p = curve(BARE_EAR, u);
                PAD.dot(b.at(HEAD, s * (p[0] + w * .4), 24 + p[1] - 4 * run * u * u, p[2] + w - 6 * run * u), Math.max(.31, r), 0);
            }
            PAD.dark(bright, far);
        }
    }

    private static void path(double r0, double r1, double back, Vector3f... l) {
        for (int i = 0; i < l.length - 1; i++) for (int j = 0; j <= 8; j++) PAD.dot(between(l[i], l[i + 1], j / 8.0), lerp((i + j / 8.0) / (l.length - 1), r0, r1), back);
    }

    /** Круги вокруг корпуса, головы, рук и ног в любой позе; z — насколько толсто. */
    private static void wrap(Body b, double z, double back, double t) {
        for (int y = 11; y <= 24; y++) PAD.dot(b.at(BODY, 0, y, -.8), (5.4 + 2.2 * (y - 11) / 13.0 + .35 * Math.sin(t * 9 + y)) * z, back);
        PAD.dot(b.at(HEAD, 0, 28, -.5), 6.6 * z, back);
        for (int part = RIGHT_ARM; part <= LEFT_LEG; part++) {
            double c = BOX[part][0] + 2, lo = BOX[part][1];
            Joint j = b.joint(part);
            if (j == null) path(4 * z, 2.9 * z, back, b.at(part, c, lo + 11, 0), b.at(part, c, lo + 1, 0));
            else {
                double zero = 24 - PIVOT[part][1];
                Vector3f from = b.at(part, c, lo + 11, 0), bend = b.at(part, c, zero - j.at, 0), to = b.at(part, c, lo + 1, 0);
                if (j.wristAt > 0) path(4 * z, 2.9 * z, back, from, bend, b.at(part, c, zero - j.wristAt, 0), to);
                else path(4 * z, 2.9 * z, back, from, bend, to);
            }
            path(3 * z, 1.9 * z, back, b.at(part, c, lo + 1, 0), b.at(part, c, lo + .6, 3));
        }
    }

    /** Аура четырёх хвостов (хозяин 26.12, кадр из аниме): не оболочка, а рваный полупрозрачный дым вдоль хвостов. */
    private static void tailSmoke(VertexConsumer vc, Body b, int n, double run, double t, double bright, boolean far) {
        PAD.begin(vc, b, b.at(BODY, 0, 16, 0), far ? 2 : 1);
        for (int i = 0; i < n; i++) for (int j = 0; j <= 16; j++) {
            double u = j / 16.0;
            PAD.dot(tail(b, i, n, true, run, t, u), thick(true, u) + 6 + 2 * Math.sin(t * 3 + j * 1.3 + i), 7);
        }
        PAD.smoke(bright, t);
    }

    /** Тот же дым вокруг тела и клочья, которые срываются с него в разные стороны. */
    private static void bodySmoke(VertexConsumer vc, Body b, double run, double t, double bright, boolean far) {
        double back = 7;
        PAD.begin(vc, b, b.at(BODY, 0, 16, 0), far ? 2 : 1);
        wrap(b, 1.75, back, t);
        for (int i = 0; i < 30; i++) {
            double c = t * (.8 + .7 * hash(i, 2)) + hash(i, 4), f = c - Math.floor(c), n = Math.floor(c), grow = Math.sin(Math.PI * Math.sqrt(f)), l = 11 + 11 * hash(i, n, 3);
            int part = i % 6;
            double[] q = BOX[part];
            Vector3f o = b.at(part, q[0] + q[3] * hash(i, n, 5), q[1] + q[4] * hash(i, n, 6), q[2] + q[5] * hash(i, n, 7));
            double a = hash(i, n, 8) * TAU, h = hash(i, n, 9) * 1.5 - .5, wide = Math.sqrt(Math.max(.1, 1 - h * h)), curl = (hash(i, n, 10) - .5) * 9;
            for (int j = 0; j <= 7; j++) {
                double u = j / 7.0, d = l * u * (.4 + .6 * f) + 4 * f;
                PAD.dot(b.shift(o, Math.cos(a) * wide * d + curl * u * u, h * d + 2 * u * u, Math.sin(a) * wide * d - run * (8 * u + 6 * f)), (6.5 - 4 * u) * grow + .3, back);
            }
        }
        PAD.smoke(bright, t);
    }

    /** Покров в беге: чакра облегает тело, голову с мордой и лапы, уши прижаты, языки со спины сносит назад. */
    private static void hug(VertexConsumer vc, Body b, int[] pal, double bright, double s, double t, boolean far) {
        double z = .85 + .15 * s, back = 9;
        PAD.begin(vc, b, b.at(BODY, 0, 16, 0), far ? 2 : 1);
        wrap(b, z, back, t);
        path(4 * z, 2 * z, back, b.at(HEAD, 0, 27, 3), b.at(HEAD, 0, 25.8, 9.5));
        double flap = 1.2 * (1 + .3 * Math.sin(t * 10)) / 8;
        for (int d = -1; d <= 1; d += 2) path(2.9, .5, back, b.at(HEAD, d * 3.4, 30, -1), b.at(HEAD, d * 5.6, 35, -4 - 3 * flap), b.at(HEAD, d * 8, 39, -10 - 7 * flap));
        for (int i = 0; i < 5; i++) {
            double c = t * 1.9 + i * .37, f = c - Math.floor(c), l = (7 + 6 * hash(i, floor(c))) * Math.pow(Math.sin(Math.PI * f), .7);
            Vector3f o = b.at(BODY, i % 2 == 1 ? 2 : -2, 12 + i * 1.9, -3);
            for (int j = 0; j <= 10; j++) {
                double u = j / 10.0;
                PAD.dot(b.shift(o, Math.sin(t * 12 + i + u * 4) * .8 * u, 1 + l * .2 * u + f, -l * u - f * 5), 2.5 * (1 - u) + .4, back);
            }
        }
        PAD.blob(pal, bright, far);
    }

    // ------------------------------------------------------------------ покров стоя: рисунок в плоскости тела

    private static final double[][] CREST = {{3, 33}, {4, 40}, {7, 49}, {11, 42}, {12, 31}};

    private record Key(int strength, int beat, boolean gold, boolean back) {}

    private static final ChakraPixels.Cache<Key, Grid> SHEETS = new ChakraPixels.Cache<>(48);

    /** Яйцо обычной чакры с лисьими ушами. */
    private static Grid egg(Key key) {
        double s = key.strength / 16.0, t = key.beat / ChakraPixels.BEAT + (key.back ? 3.3 : 0), z = (.88 + .12 * s) , H = 40 * z;
        Grid g = new Grid(88, 70, 44, 4);
        for (int y = 0; y < H; y++) {
            double u = (y + .5) / H, w = 13.9 * Math.pow(Math.max(0, Math.sin(Math.PI * Math.min(1, u * .9 + .09))), .6) * (.78 + .22 * u) * z * (1 + .03 * Math.sin(t * 2.2));
            for (int d = -1; d <= 1; d += 2) {
                int n = round(w + 1.5 * Math.sin(y * .38 - t * (key.gold ? 3 : 6.5) + d * 1.3) * Math.sin(Math.PI * u));
                for (int q = 0; q < n; q++) g.set(d > 0 ? q : -q - 1, y, ChakraPixels.FILL);
            }
        }
        double sway = .7 * Math.sin(t * 5);
        for (int y = 26; y < 58; y++) for (int x = -24; x < 24; x++) for (int d = -1; d <= 1; d += 2) {
            double k = Math.max(0, y + .5 - 36) / 14;
            if (inside(CREST, (x + .5) * d - sway * k * k, (y + .5) / z)) g.set(x, y, ChakraPixels.FILL);
        }
        byte[] was = g.g.clone();
        g.rim();
        for (int i = g.w; i < was.length - g.w; i++) if (g.g[i] == ChakraPixels.FILL && (g.g[i + 1] == ChakraPixels.RIM || g.g[i - 1] == ChakraPixels.RIM || g.g[i + g.w] == ChakraPixels.RIM || g.g[i - g.w] == ChakraPixels.RIM)) g.g[i] = ChakraPixels.STEP;
        g.halo(3, 0);
        return g;
    }

    /** Плоскость покрова: от ступней к макушке, лицом к камере. */
    private static final class Plane {
        final Vector3f o, up, right, fwd;
        final double k;

        Plane(Body b) {
            Vector3f feet = under(b), top = b.at(HEAD, 0, 32, 0);
            o = feet;
            k = b.unit();
            up = new Vector3f(top).sub(feet).normalize();
            up.fma(Math.abs(up.dot(b.toward)) * 1.1f, b.up).normalize();
            right = new Vector3f(up).cross(b.toward);
            if (right.lengthSquared() < 1.0E-6f) right.set(b.right);
            right.normalize();
            fwd = new Vector3f(right).cross(up);
        }

        /**
         * Низ покрова: от бёдер вниз на длину ног. Середина между ступнями не годится: на шаге ноги расходятся, она поднимается, и весь покров
         * подпрыгивал дважды за шаг (хозяин 26.12).
         */
        private static Vector3f under(Body b) {
            Vector3f hip = new Vector3f(), way = new Vector3f();
            float long2 = 0;
            for (int part = RIGHT_LEG; part <= LEFT_LEG; part++) {
                double x = part == RIGHT_LEG ? -2 : 2;
                Vector3f h = b.at(part, x, 12, 0), leg = b.at(part, x, 0, 0).sub(h);
                hip.fma(.5f, h);
                way.add(leg);
                long2 += leg.length() / 2;
            }
            return way.length() < long2 * .2f ? hip.add(0, -long2, 0) : hip.fma(long2 / way.length(), way);
        }

        private void corner(VertexConsumer vc, double x, double y, double d, int c) {
            vc.addVertex((float) (o.x + (right.x * x + up.x * y + fwd.x * d) * k), (float) (o.y + (right.y * x + up.y * y + fwd.y * d) * k), (float) (o.z + (right.z * x + up.z * y + fwd.z * d) * k)).setColor(c);
        }

        void plate(VertexConsumer vc, double x, double y, double w, double h, double d, int c) {
            if (c >>> 24 < 4) return;
            corner(vc, x, y + h, d, c);
            corner(vc, x + w, y + h, d, c);
            corner(vc, x + w, y, d, c);
            corner(vc, x, y, d, c);
        }

        void sheet(VertexConsumer vc, Grid g, double d, double s, int[] c) {
            int[] r = g.runs();
            for (int i = 0; i < r.length; i += 4) plate(vc, r[i] * s, r[i + 1] * s, r[i + 2] * s, s, d, c[r[i + 3]]);
        }
    }

    private static void stand(VertexConsumer vc, Body b, int[] pal, double bright, double s, boolean gold, double t, boolean far) {
        Plane p = new Plane(b);
        int beat = floor(t * ChakraPixels.BEAT), str = round(s * 16), fill = mix(pal[1], pal[2], .45);
        int[] c = new int[ChakraPixels.CODES];
        if (!far) {
            c[ChakraPixels.FILL] = argb(.2 * bright, pal[2]);
            c[ChakraPixels.STEP] = argb(.22 * bright, pal[2]);
            c[ChakraPixels.RIM] = argb(.32 * bright, pal[1]);
            c[ChakraPixels.HALO] = argb(.16 * bright, pal[2]);
            c[ChakraPixels.HALO + 1] = argb(.09 * bright, pal[2]);
            p.sheet(vc, SHEETS.get(new Key(round(s * .9 * 16), beat, gold, true), BijuShapes::egg), -10, 1.08, c);
        }
        c[ChakraPixels.FILL] = argb(.38 * bright, fill);
        c[ChakraPixels.STEP] = argb(.52 * bright, mix(fill, pal[1], .6));
        c[ChakraPixels.RIM] = argb(bright, mix(pal[1], pal[0], .6));
        c[ChakraPixels.HALO] = argb(.44 * bright, pal[1]);
        c[ChakraPixels.HALO + 1] = far ? 0 : argb(.32 * bright, pal[2]);
        c[ChakraPixels.HALO + 2] = far ? 0 : argb(.16 * bright, pal[2]);
        p.sheet(vc, SHEETS.get(new Key(str, beat, gold, false), BijuShapes::egg), -5, 1, c);
        if (far) return;
        if (gold) {
            for (int i = 0; i < 9; i++) {
                double q = t * .5 + hash(i, 3), f = q - Math.floor(q), a = hash(i, floor(q)) * TAU;
                p.plate(vc, floor(Math.cos(a) * 15), floor(4 + 30 * hash(i, floor(q), 2) + f * 10), 1, 1, Math.sin(a) > 0 ? 8 : -8, argb((1 - f * .7) * bright, f < .5 ? pal[0] : pal[1]));
            }
            return;
        }
        // Пузыри растут по краю покрова и рвутся на четыре точки.
        int rim = mix(pal[1], pal[0], .62);
        for (int i = 0; i < 9; i++) {
            double q = t * (.55 + .35 * hash(i, 2)) + hash(i, 4) * 7, f = q - Math.floor(q), n = Math.floor(q), y = 4 + 30 * hash(i, n, 2) + f * 4;
            double x = (hash(i, n) < .5 ? -1 : 1) * 12.5 * Math.pow(Math.max(0, Math.sin(Math.PI * Math.min(1, y / 40 * .9 + .09))), .6) * (.82 + .3 * hash(i, n, 5)), R = 1 + 1.9 * hash(i, n, 3), r = Math.min(1, f * 1.7) * R;
            if (f < .78) {
                for (int v = -3; v <= 3; v++) for (int u = -3; u <= 3; u++) {
                    double m = Math.hypot(u, v);
                    if (m <= r + .3) p.plate(vc, floor(x) + u, floor(y) + v, 1, 1, -4.3, m > r - .75 ? argb(.95 * bright, rim) : argb(.42 * bright, pal[1]));
                }
                if (r > 1.6) p.plate(vc, floor(x) - 1, floor(y) + 1, 1, 1, -4.1, argb(bright, 0xFFFFFF));
            } else {
                double e = (R + (f - .78) * 14) * .7;
                for (int u = -1; u <= 1; u += 2) for (int v = -1; v <= 1; v += 2) p.plate(vc, floor(x + u * e), floor(y + v * e), 1, 1, -4.3, argb((1 - (f - .78) * 4) * bright, pal[0]));
            }
        }
    }

    // ------------------------------------------------------------------ глаза

    private static final double CELL = 2.9 / 21;
    /** Яркость контура глаза от цвета глаза; та же у глаза хвостатого в EyeGlow. */
    static final float RIM = .26f;

    /** Глаз Курамы: форма шарингана в тонком тёмном контуре, вместо томоэ чёрная щель. Издалека — пятно и щель. */
    private static void eyes(VertexConsumer vc, Body b, boolean far) {
        double u = b.unit(), up = wide(b, HEAD, .22) + 4, near = b.at(HEAD, 0, 27.5, up).length();
        double slit = CELL * (1 - .255 * Math.max(0, Math.min(1, near - 2.5))); // как чернила додзюцу: вплотную крупнее
        for (int s = -1; s <= 1; s += 2) {
            Vector3f p = b.at(HEAD, s * 2, 27.5, up);
            if (b.at(HEAD, s * 2, 27.5, up + 1).sub(p).dot(p) >= 0) continue;
            double pw = far ? .85 : .5;
            glow(vc, b, p, far ? 5 : 4.8, far ? 3.6 : 3.4, EYE, pw, 2.1, .5);
            glow(vc, b, p, 7, .8, EYE, pw * .6, 1.3, .6);
            Vector3f z = new Vector3f(b.toward).mul((float) u);
            if (far) {
                eyeRow(vc, b, s, up, z, -1, 1, -.7, .7, 1.1f, argb(1, EYE));
                eyeRow(vc, b, s, up, z, -.225, .225, -.7, .7, 1.2f, argb(1, 0x0A0003));
                continue;
            }
            for (int y = -6; y <= 6; y++) {
                for (int x = -9; x <= 9; ) {
                    int c = eye(x, y), from = x++;
                    if (c == 0) continue;
                    while (x <= 9 && eye(x, y) == c) x++;
                    eyeRow(vc, b, s, up, z, (from - .5) * CELL, (x - .5) * CELL, (y - .5) * CELL, (y + .5) * CELL, 1.05f, c);
                }
            }
            for (int y = -5; y <= 5; y++) {
                int w = 0;
                while (beast(w, y) == 2) w++;
                if (w > 0) eyeRow(vc, b, s, up, z, (.5 - w) * slit, (w - .5) * slit, (y - .5) * slit, (y + .5) * slit, 1.1f, argb(1, 0x0A0003));
            }
        }
    }

    /** Глаз зверя по клеткам сетки додзюцу: 0 — нет, 1 — фон, 2 — щель, 4 — тёмный контур в клетку. Форма та же, что у шарингана (EyeGlow); контур хозяин просил 01.01, чтобы глаз не казался большим. */
    static int beast(int x, int y) {
        if (!inEye(x, y)) return 0;
        if (!inEye(x - 1, y) || !inEye(x + 1, y) || !inEye(x, y - 1) || !inEye(x, y + 1)) return 4;
        return Math.abs(x) <= (Math.abs(y) <= 3 ? 1 : 0) ? 2 : 1;
    }

    private static boolean inEye(int x, int y) {
        return Math.abs(y) <= 5 && Math.hypot(x, y / .78) <= 7.6; // видимая часть шарингана, на клетку меньше: край у него тает раньше 9.2
    }

    /** Свет глаза: к краю растворяется в сиянии, как у додзюцу. */
    private static int eye(int x, int y) {
        double r = Math.hypot(x, y) / 9.4;
        int p = beast(x, y);
        if (p == 4) return argb(1, lit(EYE, RIM));
        return p == 0 || r >= .98 ? 0 : argb(Math.min(1, (1 - r) * 3.2), mix(EYE, 0xFFFFFF, .5 * (1 - r)));
    }

    private static void eyeRow(VertexConsumer vc, Body b, int s, double z, Vector3f toward, double x0, double x1, double y0, double y1, float out, int c) {
        quad(vc, b.at(HEAD, s * 2 + x0, 27.5 + y1, z).fma(out, toward), b.at(HEAD, s * 2 + x1, 27.5 + y1, z).fma(out, toward), b.at(HEAD, s * 2 + x1, 27.5 + y0, z).fma(out, toward), b.at(HEAD, s * 2 + x0, 27.5 + y0, z).fma(out, toward), c);
    }

    /** Свет ступенями лицом к камере; w, h — полуразмеры в пикселях, fwd — сдвиг к глазу. */
    private static void glow(VertexConsumer vc, Body b, Vector3f at, double w, double h, int rgb, double al, double pow, double fwd) {
        double k = b.unit(), s = Math.max(.5, Math.max(w, h) / 7);
        int nx = (int) Math.ceil(w / s), ny = (int) Math.ceil(h / s);
        Vector3f o = new Vector3f(at).fma((float) (fwd * k), b.toward);
        for (int j = -ny; j < ny; j++) for (int i = -nx; i < nx; i++) {
            double r = Math.hypot((i + .5) * s / w, (j + .5) * s / h);
            if (r >= 1) continue;
            double a = round(Math.pow(1 - r, pow) * 6) / 6.0 * al;
            if (a <= .02) continue;
            float x0 = (float) (i * s * k), x1 = (float) ((i + 1) * s * k), y0 = (float) (j * s * k), y1 = (float) ((j + 1) * s * k);
            quad(vc, new Vector3f(o).fma(x0, b.right).fma(y1, b.up), new Vector3f(o).fma(x1, b.right).fma(y1, b.up), new Vector3f(o).fma(x1, b.right).fma(y0, b.up), new Vector3f(o).fma(x0, b.right).fma(y0, b.up), argb(a, rgb));
        }
    }

    // ------------------------------------------------------------------ всё вместе

    /** Скина не видно: вторая стадия, скелет, союз. */
    static boolean covers(int stage) {
        return stage >= 4;
    }

    /**
     * Покров Курамы со stage хвостами. solid — непрозрачное (пишет глубину), vc — чакра поверх; s — сила 0…1; run — насколько бежит 0…1; close — насколько
     * чакра облегает тело (бег и четвереньки) вместо столба вокруг, 0…1; eyes — рисовать ли глаза Курамы; far — далеко, проще.
     */
    static void draw(VertexConsumer solid, VertexConsumer vc, Body b, int stage, double s, double run, double close, boolean eyes, boolean far, double t) {
        if (stage <= 0) return;
        double k = .55 + .45 * s, tq = floor(t * ChakraPixels.BEAT) / ChakraPixels.BEAT;
        boolean gold = stage >= 9, bones = stage >= 6 && !gold, dark = stage >= 4 && !gold, bare = dark && !bones;
        int[] pal = gold ? GOLD : dark ? DARK : RED;
        if (covers(stage)) crust(solid, b, gold, tq);
        if (dark && b.shown[HEAD]) face(solid, b);
        Vector3f root = b.at(BODY, 0, 14, -3);
        boolean behind = root.dot(b.toward) > b.at(BODY, 0, 14, 3).dot(b.toward); // камера за спиной: хвосты ближе покрова
        if (bones) {
            head(solid, b, t);
            mane(solid, b, t);
            for (int side = -1; side <= 1; side += 2) boneArm(solid, b, side, run, t);
            Vector3f m = b.at(BODY, 0, 17, 0);
            glow(vc, b, m, 46, 38, 0xC4120C, .5 * k, 1.5, -14);
            glow(vc, b, m, 24, 20, 0xFF7846, .55 * k, 1.6, -13);
            if (!behind) tails(vc, b, stage, pal, k, true, run, tq, far);
            if (!far) for (int i = 0; i < 26; i++) {
                double c = t * (.8 + .6 * hash(i, 2)) + hash(i, 4), f = c - Math.floor(c), a = hash(i, floor(c)) * TAU, r = 12 + 20 * hash(i, floor(c), 2), h = (i % 2 == 1 ? 1.1 : .55) * (1 - f * .5) * b.unit();
                Vector3f p = b.shift(new Vector3f(m.x, b.feet.y, m.z), Math.cos(a) * r, 2 + 34 * f, Math.sin(a) * r * .6 - run * 20 * f);
                Vector3f x = new Vector3f(b.right).mul((float) h), y = new Vector3f(b.up).mul((float) h);
                quad(vc, new Vector3f(p).sub(x).add(y), new Vector3f(p).add(x).add(y), new Vector3f(p).add(x).sub(y), new Vector3f(p).sub(x).sub(y), argb(1 - f, i % 3 != 0 ? 0xFF5628 : 0xFFE2C8));
            }
            ears(vc, b, tq, k, far);
            if (behind) tails(vc, b, stage, pal, k, true, run, tq, far);
            faceGlow(vc, b, k, far, t);
            return;
        }
        if (bare) { // дым за хвостами и за телом; что ближе к глазу — последним
            if (behind) bodySmoke(vc, b, run, tq, k, far);
            tailSmoke(vc, b, stage, run, tq, k, far);
            if (behind) bareEars(vc, b, run, tq, k, far);
            tails(vc, b, stage, pal, k, true, run, tq, far);
            if (!behind) {
                bodySmoke(vc, b, run, tq, k, far);
                bareEars(vc, b, run, tq, k, far);
            }
            faceGlow(vc, b, k, far, t);
            return;
        }
        if (!behind) tails(vc, b, stage, pal, k * (gold ? .85 : 1), false, run, tq, far);
        if (close < 1) stand(vc, b, pal, k * (1 - close), s, gold, tq, far);
        if (close > 0) hug(vc, b, pal, k * close, s, tq, far);
        if (!dark && !gold && !far) for (int part = 0; part < 6; part++) light(vc, b, part, pal[1], .42 * k);
        if (!dark && eyes) eyes(vc, b, far);
        if (behind) tails(vc, b, stage, pal, k * (gold ? .85 : 1), false, run, tq, far);
    }

    /** От первого лица: только то, что лежит на самих руках и теле. */
    static void own(VertexConsumer solid, VertexConsumer vc, Body b, int stage, double s, double t) {
        double tq = floor(t * ChakraPixels.BEAT) / ChakraPixels.BEAT;
        if (covers(stage)) crust(solid, b, stage >= 9, tq);
        else for (int part = 0; part < 6; part++) light(vc, b, part, RED[1], .42 * (.55 + .45 * s));
    }
}
