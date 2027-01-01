package net.chakrajutsu.client;

import net.minecraft.util.Mth;

/**
 * Искривление пространства: кусок уже нарисованного кадра рисуется поверх себя же сеткой, у которой сдвинуты координаты картинки. Своего шейдера
 * не нужно: хватает копии кадра и обычной картинки с цветом. Здесь только расчёт сетки, снимает копию кадра и рисует тот, кто подключает.
 * Сила power (1 — обычная, 0 — ничего) и радиус задаются снаружи, поэтому один и тот же эффект годится удару, быстрому персонажу и Камуи.
 */
final class SpaceWarp {
    private SpaceWarp() {}

    /** Волна от удара; воздух перед быстрым телом; закручивание внутрь (Камуи). */
    enum Kind { WAVE, RUSH, SWIRL }

    /** Клеток сетки по стороне. */
    static final int CELLS = 32;

    /** Угол клетки: место на экране, откуда взять картинку (те же пиксели экрана) и яркость (1 — как было, бывает чуть больше). */
    interface Sink {
        void vertex(float x, float y, float fromX, float fromY, float shade);
    }

    /**
     * Сетка вокруг (cx, cy), четыре угла на клетку. f — ход эффекта 0…1; angle — куда летит тело (только RUSH), радианы на экране. Сдвиг у края
     * круга сходит на нет, поэтому шва с остальным кадром нет.
     */
    static void mesh(Sink sink, Kind kind, float cx, float cy, float radius, float angle, float f, float power) {
        if (power <= 0 || radius < 2 || f < 0 || f > 1) return;
        float[] a = new float[3];
        for (int j = 0; j < CELLS; j++) for (int i = 0; i < CELLS; i++) for (int k = 0; k < 4; k++) {
            float nx = (i + (k == 1 || k == 2 ? 1 : 0)) * 2f / CELLS - 1, ny = (j + (k >= 2 ? 1 : 0)) * 2f / CELLS - 1;
            shift(kind, nx, ny, angle, f, power, a);
            sink.vertex(cx + nx * radius, cy + ny * radius, cx + (nx + a[0]) * radius, cy + (ny + a[1]) * radius, a[2]);
        }
    }

    /** Сдвиг в точке (nx, ny), в долях радиуса → out {dx, dy, яркость}. */
    static void shift(Kind kind, float nx, float ny, float angle, float f, float power, float[] out) {
        float d = Mth.sqrt(nx * nx + ny * ny), edge = Mth.clamp((1 - d) * 5, 0f, 1f);
        out[0] = out[1] = 0;
        out[2] = 1;
        if (edge <= 0) return;
        switch (kind) {
            case WAVE -> { // пузырь расходится: у кромки картинку выталкивает наружу
                float at = .08f + .78f * (1 - (1 - f) * (1 - f)), s = (d - at) / .15f, g = (float) Math.exp(-s * s) * (1 - f) * power * edge;
                if (d < 1e-4f) return;
                out[0] = -nx / d * g * .2f;
                out[1] = -ny / d * g * .2f;
                out[2] = 1 + .45f * g * s;
            }
            case RUSH -> { // дуга сжатого воздуха впереди и рябь позади
                float cos = Mth.cos(angle), sin = Mth.sin(angle), x = nx * cos + ny * sin, y = -nx * sin + ny * cos;
                float s = (x - .6f + 1.1f * y * y) / .13f, bow = (float) Math.exp(-s * s);
                float wake = x < .2f ? (float) Math.exp(-y * y / .12f) * Mth.sin(x * 17 + f * 40) * Mth.clamp((.2f - x) * 3, 0f, 1f) * .45f : 0;
                float fade = Mth.sin(Mth.PI * f), g = power * edge * fade;
                float along = -.12f * bow * g, across = .1f * wake * g;
                out[0] = along * cos - across * sin;
                out[1] = along * sin + across * cos;
                out[2] = 1 + (.3f * bow * s + .08f * wake) * g;
            }
            case SWIRL -> { // середина закручивается и проваливается
                float in = (1 - d) * (1 - d), turn = 5.5f * in * f * power, pull = 1 + 1.6f * f * power * (1 - d) * Math.min(1, 1.5f * (1 - d));
                float cos = Mth.cos(turn), sin = Mth.sin(turn);
                out[0] = (nx * cos - ny * sin) * pull - nx;
                out[1] = (nx * sin + ny * cos) * pull - ny;
                out[2] = 1 - .75f * f * Math.min(1, power) * in * in;
            }
        }
    }
}
