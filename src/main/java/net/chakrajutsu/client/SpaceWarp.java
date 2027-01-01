package net.chakrajutsu.client;

import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * Волна от удара (вид принят хозяином 01.01): изгиб пространства даёт вес, тонкие линии дают форму и движение, а сама волна сложена из пикселей мира.
 * Здесь только расчёт, в мире, от камеры; снимает копию кадра и рисует тот, кто подключает. Плитка показывает копию кадра со сдвигом, поэтому
 * фигуры рядом с ударом надо оставить чёткими, нужна и копия глубины. Правило на каждую точку экрана: если она ближе, чем глубина плитки + KEEP,
 * ничего не рисовать; если ближе та точка, откуда плитка берёт картинку, взять картинку без сдвига (иначе к краю прилипают куски тела).
 * Линии: только первая половина правила. Быстрый персонаж и Камуи ещё дорабатываются, их набросок: preview-air/AIR-3.java.txt.
 */
final class SpaceWarp {
    private SpaceWarp() {}

    /** Пиксель мира, блоков. С размером волны не растёт: вокруг большой волны плиток просто больше. */
    static final float TILE = 1 / 16f;
    /** Насколько дальше плитки должна быть точка кадра, чтобы её сдвинуло, блоков: примерно толщина тела. */
    static final float KEEP = .9f;
    /** Радиус в начале и прибавка к концу, блоков; сдвиг на гребне, блоков; осветление; толщина гребня, блоков. */
    private static final float START = .12f, GROW = 1f, SHIFT = .055f, LIGHT = .17f, CREST = .075f;
    private static final int CHIPS = 26, ARCS = 4, TICKS = 7, ARC_STEPS = 24;

    interface Sink {
        /** Квадрат: четыре угла по кругу {x, y, z}×4 от камеры; какую точку мира показать вместо своей: угол + (sx, sy, sz); light — сколько белого. */
        void tile(float[] corners, float sx, float sy, float sz, float light);

        /** Белая линия через точки {x, y, z}×n; width — в пикселях экрана высотой 640, к концам сходит на нет (taper), alpha — в середине. */
        void line(float[] points, float width, float alpha);
    }

    /** Толщина и непрозрачность линии по её длине, q 0…1. */
    static float taper(float q) {
        return Mth.sin(Mth.PI * (float) Math.pow(q, .8));
    }

    /**
     * at — место удара от камеры, dir — куда он шёл (длина 1); size — 1 у сильного удара (радиус до 1,1 блока); power — сила 0…1;
     * f — ход 0…1; seed — чтобы соседние удары отличались.
     */
    static void blow(Sink sink, Vector3f at, Vector3f dir, float size, float power, float f, int seed) {
        if (f < 0 || f >= 1 || power <= 0 || size <= 0) return;
        float r = size * (START + GROW * (1 - (float) Math.pow(1 - f, 2.4))), fade = (1 - f * f) * power;
        Vector3f a = new Vector3f(dir).cross(0, 1, 0);
        if (a.lengthSquared() < 1e-4f) a.set(1, 0, 0); // удар прямо вверх или вниз
        a.normalize();
        Vector3f b = new Vector3f(a).cross(dir).normalize(), c = new Vector3f(at).fma(.1f * (1 + f), dir);

        // гребень: каждая плитка сдвинута целиком и на свою силу
        int m = (int) ((r + 3 * CREST) / TILE) + 1;
        for (int j = -m; j < m; j++) for (int i = -m; i < m; i++) {
            float u = (i + .5f) * TILE, v = (j + .5f) * TILE, d = Mth.sqrt(u * u + v * v);
            float x = (d - r) / CREST, y = (d - r * .74f) / .05f, z = (d - r - .02f) / .04f;
            if (x > 3 || d < 1e-3f) continue;
            float g = fade * (SHIFT * (float) Math.exp(-x * x) + .018f * (float) Math.exp(-y * y)) * (.45f + .9f * rnd(i, j, seed));
            float light = LIGHT * fade * (float) Math.exp(-z * z) * (.35f + 1.1f * rnd(i, j, seed + 1));
            if (g > .002f || light > .004f) tile(sink, c, a, b, u, v, TILE, -g * u / d, -g * v / d, light);
        }
        // редкие пиксели срываются с гребня
        for (int n = 0; n < CHIPS; n++) {
            if (rnd(n, 31, seed) > 1.1f * fade) continue;
            float an = (n + rnd(n, 32, seed)) * Mth.TWO_PI / CHIPS, d = r * (1 + .16f * rnd(n, 33, seed)) + .02f, cos = Mth.cos(an), sin = Mth.sin(an);
            tile(sink, c, a, b, d * cos, d * sin, .05f * (1 - .7f * f) * (.55f + .45f * rnd(n, 34, seed)), -.08f * cos, -.08f * sin, .3f * fade);
        }
        // дуги едут по самому гребню, от них короткие штрихи наружу
        for (int n = 0; n < ARCS; n++) {
            float from = n * Mth.TWO_PI / ARCS + rnd(n, 1, seed) * .8f + f * .2f, len = .5f + .55f * rnd(n, 2, seed), d = r * (.99f + .05f * rnd(n, 3, seed));
            float[] p = new float[ARC_STEPS * 3];
            for (int i = 0; i < ARC_STEPS; i++) put(p, i, c, a, b, d, from + len * i / (ARC_STEPS - 1));
            sink.line(p, 1.1f + .7f * rnd(n, 4, seed), .8f * fade);
        }
        for (int n = 0; n < TICKS; n++) {
            float an = n * Mth.TWO_PI / TICKS + rnd(n, 5, seed) * .4f, d = r * (1.07f + .08f * rnd(n, 6, seed)), len = size * (.06f + .16f * rnd(n, 7, seed)) * (1 - f);
            float[] p = new float[9];
            for (int i = 0; i < 3; i++) put(p, i, c, a, b, d + len * i / 2, an + .01f * i);
            sink.line(p, .9f, .65f * fade);
        }
    }

    private static void put(float[] p, int i, Vector3f c, Vector3f a, Vector3f b, float d, float angle) {
        float u = d * Mth.cos(angle), v = d * Mth.sin(angle);
        p[i * 3] = c.x + a.x * u + b.x * v;
        p[i * 3 + 1] = c.y + a.y * u + b.y * v;
        p[i * 3 + 2] = c.z + a.z * u + b.z * v;
    }

    private static void tile(Sink sink, Vector3f c, Vector3f a, Vector3f b, float u, float v, float s, float su, float sv, float light) {
        float[] p = new float[12];
        for (int k = 0; k < 4; k++) {
            float x = u + (k == 1 || k == 2 ? s : -s) / 2, y = v + (k >= 2 ? s : -s) / 2;
            p[k * 3] = c.x + a.x * x + b.x * y;
            p[k * 3 + 1] = c.y + a.y * x + b.y * y;
            p[k * 3 + 2] = c.z + a.z * x + b.z * y;
        }
        sink.tile(p, a.x * su + b.x * sv, a.y * su + b.y * sv, a.z * su + b.z * sv, light);
    }

    private static float rnd(int a, int b, int seed) {
        return (float) ChakraPixels.hash(a * 13 + 5, b * 7 + 3, seed % 97);
    }
}
