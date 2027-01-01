package net.chakrajutsu.client;

/**
 * Полоска силы движения внизу экрана (0.9.1.11), на месте лошадиной: зажал — растёт, на светлой метке — идеально, дальше слабеет.
 * 182×5, как у ванильной лошади: x — середина экрана − 91, y — высота экрана − 29. Классов игры здесь нет, рисует через Ink.
 */
final class MoveBar {
    static final int W = 182, H = 5;
    /** Сколько секунд держится итог после отпускания. */
    static final double RESULT = .42;
    private static final int DARK = 0x06070C, RIM = 0xE8F0FF, BOTTOM = 0x0C1018, CHAKRA = 0x3FA9FF, CHAKRA_LOW = 0x174A94, GOLD = 0xFFD140, GOLD_LOW = 0x9A6A10, DULL = 0x8A93A6, DULL_LOW = 0x3A4150;

    /** Прямоугольник с градиентом сверху вниз, цвета ARGB: GuiGraphics::fillGradient. */
    interface Ink {
        void fill(int x0, int y0, int x1, int y1, int top, int bottom);
    }

    private MoveBar() {}

    /**
     * value — где сейчас заливка, peak — где вершина, near — полуширина «идеально» (доли 0…1). since — секунды после отпускания, −1 — ещё держит.
     */
    static void draw(Ink ink, int x, int y, double value, double peak, double near, double since, double alpha) {
        double fade = since < 0 ? 1 : 1 - Math.pow(Math.min(1, since / RESULT), 3), a = alpha * fade, flash = since < 0 ? 0 : Math.max(0, 1 - since / .3);
        if (a < .02) return;
        int at = px(value), from = px(peak - near), to = Math.min(W, Math.max(from + 4, px(peak + near)));
        boolean good = value >= peak - near && value <= peak + near, late = value > peak + near;
        one(ink, x - 2, y - 2, x + W + 2, y + H + 2, .6 * a, DARK);
        one(ink, x - 1, y - 1, x + W + 1, y, .45 * a, RIM);
        one(ink, x, y, x + W, y + H, .65 * a, BOTTOM);
        ink.fill(x + from, y, x + to, y + H, argb(.42 * a, GOLD), argb(.42 * a, GOLD_LOW)); // куда целиться видно заранее
        int top = good ? GOLD : late ? DULL : CHAKRA, low = good ? GOLD_LOW : late ? DULL_LOW : CHAKRA_LOW;
        if (at > 0) {
            ink.fill(x, y, x + at, y + H, argb(.95 * a, top), argb(.95 * a, low));
            one(ink, x, y, x + at, y + 1, .45 * a, 0xFFFFFF);
            one(ink, x + Math.max(0, at - 2), y - 1, x + at, y + H + 1, a, 0xFFFFFF); // бегущий край
        }
        for (int edge : new int[]{from - 1, to}) { // засечки вершины торчат за рамку: видны и на снегу, и под заливкой
            one(ink, x + edge - 1, y - 4, x + edge + 2, y + H + 4, .6 * a, DARK);
            one(ink, x + edge, y - 3, x + edge + 1, y + H + 3, a, good ? 0xFFFFFF : GOLD);
        }
        if (flash > 0 && good) {
            int grow = (int) Math.round(5 * (1 - flash));
            one(ink, x - 2 - grow, y - 2 - grow, x + W + 2 + grow, y + H + 2 + grow, .3 * flash * alpha, GOLD);
            one(ink, x, y, x + W, y + H, .8 * flash * alpha, 0xFFFFFF);
        }
    }

    private static int px(double v) {
        return (int) Math.round(Math.max(0, Math.min(1, v)) * W);
    }

    private static void one(Ink ink, int x0, int y0, int x1, int y1, double a, int rgb) {
        int c = argb(a, rgb);
        ink.fill(x0, y0, x1, y1, c, c);
    }

    private static int argb(double a, int rgb) {
        return ChakraPixels.argb(a, rgb);
    }
}
