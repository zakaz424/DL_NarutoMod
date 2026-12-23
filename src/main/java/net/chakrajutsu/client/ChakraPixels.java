package net.chakrajutsu.client;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/**
 * Общее для чакры из пикселей (покров BodyAura, кунай и рука LimbAura; образец — preview-chakra-fx, правила — «Дизайн.md»):
 * цвета стихий, сетка с кромкой и ореолом, постоянный шум. Чакра всегда синяя, стихия видна по форме, цветной только акцент.
 * Порядок стихий — как в Nature: 0 обычная, 1 огонь, 2 ветер, 3 молния, 4 земля, 5 вода. Классов игры здесь нет: рисунок можно снять без запуска.
 */
final class ChakraPixels {
    static final int CHAKRA = 0, FIRE = 1, WIND = 2, BOLT = 3, EARTH = 4, WATER = 5;
    static final double TAU = Math.PI * 2;

    /** Ядро, середина, край акцента; у обычной чакры — цвета самой чакры. */
    static final int[][] HUE = {{0xE1F6FF, 0x54B0FF, 0x1C54E6}, {0xFFF0AA, 0xFF8A24, 0xCD2808}, {0xF8FFFC, 0xACEED8, 0x4AA092},
            {0xFFFFFF, 0x96AAFF, 0x543CFF}, {0xFFE2A0, 0xD0984E, 0x74481E}, {0xCDEEFF, 0x2C7CFF, 0x0C2CAA}};
    static final int HOT = HUE[0][0], MID = HUE[0][1], DEEP = HUE[0][2];
    /** Коды пикселей: заливка, вторая ступень, кромка, ребро, три ступени ореола, грани камня. */
    static final int FILL = 1, STEP = 2, RIM = 3, EDGE = 4, HALO = 5, FACE_LIGHT = 12, FACE_DARK = 13, CODES = 14;

    private ChakraPixels() {}

    static double hash(double x, double y, double z) {
        double s = Math.sin(x * 127.1 + y * 311.7 + z * 74.7) * 43758.5453;
        return s - Math.floor(s);
    }

    static double hash(double x, double y) {
        return hash(x, y, 0);
    }

    static int floor(double v) {
        return (int) Math.floor(v);
    }

    static int round(double v) {
        return (int) Math.floor(v + 0.5);
    }

    static double clamp(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    static double lerp(double k, double a, double b) {
        return a + (b - a) * k;
    }

    static int mix(int a, int b, double k) {
        int r = round(lerp(k, a >> 16 & 255, b >> 16 & 255)), g = round(lerp(k, a >> 8 & 255, b >> 8 & 255)), c = round(lerp(k, a & 255, b & 255));
        return r << 16 | g << 8 | c;
    }

    static int argb(double alpha, int rgb) {
        return round(clamp(alpha) * 255) << 24 | rgb;
    }

    static boolean inside(double[][] poly, double x, double y) {
        boolean in = false;
        for (int i = 0, j = poly.length - 1; i < poly.length; j = i++) {
            double a = poly[i][0], b = poly[i][1], c = poly[j][0], d = poly[j][1];
            if (b > y != d > y && x < (c - a) * (y - b) / (d - b) + a) in = !in;
        }
        return in;
    }

    static void vertex(VertexConsumer vc, Vector3f p, int color) {
        vc.addVertex(p.x, p.y, p.z).setColor(color);
    }

    /** Сетка пикселей; начало координат — клетка (gx, gy). */
    static final class Grid {
        final int w, h, gx, gy;
        final byte[] g;
        /** Полосы одинаковых соседних пикселей: x, y, длина, код — по четыре числа; строятся один раз. */
        private int[] runs;

        Grid(int w, int h, int gx, int gy) {
            this.w = w;
            this.h = h;
            this.gx = gx;
            this.gy = gy;
            g = new byte[w * h];
        }

        int at(int x, int y) {
            return (y + gy) * w + x + gx;
        }

        /** Клетка внутри сетки с запасом на ореол. */
        boolean in(int x, int y) {
            return x > -gx + 4 && x < w - gx - 4 && y > -gy + 3 && y < h - gy - 4;
        }

        void set(int x, int y, int v) {
            if (in(x, y)) g[at(x, y)] = (byte) v;
        }

        int get(int x, int y) {
            return in(x, y) ? g[at(x, y)] : 0;
        }

        static boolean solid(int v) {
            return v != 0 && !(v >= HALO && v < HALO + 3);
        }

        /** Светлая кромка по краю фигуры. */
        void rim() {
            byte[] was = g.clone();
            for (int i = w; i < g.length - w; i++) {
                if (was[i] != 0 && (was[i + 1] == 0 || was[i - 1] == 0 || was[i + w] == 0 || was[i - w] == 0)) g[i] = RIM;
            }
        }

        /** Рёбра между гранями камня. */
        void edges() {
            byte[] was = g.clone();
            for (int i = w; i < g.length - w; i++) {
                if (was[i] != 0 && (was[i + 1] != 0 && was[i + 1] != was[i] || was[i - w] != 0 && was[i - w] != was[i])) g[i] = EDGE;
            }
        }

        /** Ореол ступенями наружу, не ниже строки low. */
        void halo(int steps, int low) {
            for (int k = HALO; k < HALO + steps; k++) {
                byte[] was = g.clone();
                for (int i = Math.max(w, (low + gy) * w); i < g.length - w; i++) {
                    if (was[i] == 0 && (was[i + 1] != 0 || was[i - 1] != 0 || was[i + w] != 0 || was[i - w] != 0)) g[i] = (byte) k;
                }
            }
        }

        int[] runs() {
            if (runs != null) return runs;
            int[] out = new int[256];
            int n = 0;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; ) {
                    int v = g[y * w + x], from = x++;
                    if (v == 0) continue;
                    while (x < w && g[y * w + x] == v) x++;
                    if (n + 4 > out.length) out = java.util.Arrays.copyOf(out, out.length * 2);
                    out[n++] = from - gx;
                    out[n++] = y - gy;
                    out[n++] = x - from;
                    out[n++] = v;
                }
            }
            return runs = java.util.Arrays.copyOf(out, n);
        }
    }

    /** Последние построенные сетки: форма меняется 14 раз в секунду, а кадров больше, и у разных игроков она часто одна. */
    static final class Cache<K, V> {
        private final Map<K, V> map;

        Cache(int most) {
            map = new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<K, V> e) {
                    return size() > most;
                }
            };
        }

        V get(K key, Function<K, V> build) {
            V v = map.get(key);
            if (v == null) map.put(key, v = build.apply(key));
            return v;
        }
    }

    /** Поперечник единицы: ступени времени формы в секунду. */
    static final double BEAT = 14;
}
