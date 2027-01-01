package net.chakrajutsu.client;

/** Белое мигание точки на схеме тела, когда складывают её печать (0.9.1.11): дважды вспыхивает, от первой вспышки отходит рамка. Классов игры здесь нет. */
final class SchemeBlink {
    static final double TIME = .5;

    interface Ink {
        void fill(int x0, int y0, int x1, int y1, int argb);
    }

    private SchemeBlink() {}

    /** cx, cy — пиксель середины точки; ring — Бык: вместо квадрата мигает его кольцо; sec — секунды после печати. */
    static void draw(Ink ink, int cx, int cy, boolean ring, double sec) {
        if (sec < 0 || sec >= TIME) return;
        double a = sec < .2 ? 1 - .75 * sec / .2 : sec < .26 ? .25 : Math.max(0, 1 - (sec - .26) / (TIME - .26));
        int white = ChakraPixels.argb(a, 0xFFFFFF);
        if (ring) frame(ink, cx - 3, cy - 3, cx + 3, cy + 3, white);
        else {
            frame(ink, cx - 2, cy - 2, cx + 3, cy + 3, ChakraPixels.argb(.45 * a, 0x9FD8FF));
            ink.fill(cx - 1, cy - 1, cx + 2, cy + 2, white);
        }
        double f = sec / .28;
        if (f < 1) {
            int r = (ring ? 4 : 3) + (int) Math.round(3 * f);
            frame(ink, cx - r, cy - r, cx + r + (ring ? 0 : 1), cy + r + (ring ? 0 : 1), ChakraPixels.argb(.8 * (1 - f), 0xFFFFFF));
        }
    }

    private static void frame(Ink ink, int x0, int y0, int x1, int y1, int c) {
        ink.fill(x0, y0, x1, y0 + 1, c);
        ink.fill(x0, y1 - 1, x1, y1, c);
        ink.fill(x0, y0 + 1, x0 + 1, y1 - 1, c);
        ink.fill(x1 - 1, y0 + 1, x1, y1 - 1, c);
    }
}
