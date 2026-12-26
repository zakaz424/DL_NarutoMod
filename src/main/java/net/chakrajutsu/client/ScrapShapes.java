package net.chakrajutsu.client;

import org.joml.Vector3f;

import static net.chakrajutsu.client.ChakraPixels.DEEP;
import static net.chakrajutsu.client.ChakraPixels.HOT;
import static net.chakrajutsu.client.ChakraPixels.MID;
import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.clamp;
import static net.chakrajutsu.client.ChakraPixels.floor;
import static net.chakrajutsu.client.ChakraPixels.hash;

/**
 * Клочья чакры вместо плоских квадратов (хозяин 24.12, образец — preview-chakra-fx/particles.html, вариант «Вперемешку»): острый нос, рваный
 * раздвоенный хвост, светлая середина. Всегда синие, стихией не красятся. Когда и сколько — ChakraScraps.
 */
final class ScrapShapes {
    /** Клочок длиннее стольких пикселей — крупный: стягивается только с боков и сзади, чтобы не закрывать лицо и грудь. */
    static final double BIG = 10;
    /** Сколько секунд живёт клочок выплеска; у самого тела стянутый клочок уже почти погас. */
    static final double BURST = .95;
    private static final double END = .16;
    /** Дальше стольких блоков клочок рисуется вдвое более крупными пикселями: вчетверо дешевле, а глазу почти всё равно. */
    private static final double FAR = 16;

    /** Насколько клочья плотные: чуть просвечивают (хозяин 26.12). */
    private static final double CLEAR = .72;

    private ScrapShapes() {}

    /** Клочок носом по way: length и width в пикселях, tear 0…1 — насколько рассыпался, t — секунды для дрожи. */
    static void scrap(PixelPen pen, Vector3f o, Vector3f way, double length, double width, double al, double tear, int seed, double t) {
        double dx = way.dot(pen.right), dy = way.dot(pen.up), n = Math.hypot(dx, dy);
        if (n < .05) {
            dx = 0;
            dy = n = 1;
        }
        dx /= n;
        dy /= n;
        length *= .55 + .45 * Math.min(1, n);
        al *= CLEAR;
        if (length < 1.5 || al < .03) return;
        int k = o.lengthSquared() > FAR * FAR ? 2 : 1, r = (int) Math.ceil((length * .6 + width * .7 + 1) / k), beat = floor(t * 9 + hash(seed, 9) * 5) / 2;
        double bend = (hash(seed, 1) < .5 ? -1 : 1) * (.5 + .7 * hash(seed, 8)) + .3 * Math.sin(t * 7 + seed);
        double longer = .72 + .28 * hash(seed, 3), shorter = .5 + .35 * hash(seed, 4);
        boolean flip = hash(seed, 5) < .5, hole = hash(seed, 2) < .45 && length > 7;
        int hot = pen.color(al * .95, HOT), mid = pen.color(al * .8, MID), deep = pen.color(al * .62, DEEP), halo = tear <= 0 ? pen.color(al * .16, DEEP) : 0;
        for (int j = -r; j <= r; j++) {
            int from = 0, was = 0; // одинаковые соседние пиксели строки рисуются одной полосой
            for (int i = -r; i <= r + 1; i++) {
                int c = i > r ? 0 : pixel(i * k, j * k, (i * dx + j * dy) * k, (-i * dy + j * dx) * k, length, width, tear, seed, beat, bend, flip ? longer : shorter, flip ? shorter : longer, hole, hot, mid, deep, halo);
                if (c == was) continue;
                if (was != 0) pen.rect(o, pen.right, (from - .5) * k * PixelPen.PX, (i - .5) * k * PixelPen.PX, pen.up, (j - .5) * k * PixelPen.PX, (j + .5) * k * PixelPen.PX, was);
                from = i;
                was = c;
            }
        }
    }

    /** Цвет пикселя (i, j); a и b — он же вдоль и поперёк клочка; 0 — пусто. */
    private static int pixel(int i, int j, double a, double b, double length, double width, double tear, int seed, int beat, double bend, double left, double right, boolean hole,
                             int hot, int mid, int deep, int halo) {
        double q = (length / 2 - a) / length;
        if (q < -.05 || q > 1.1) return 0;
        double e = b - bend * width * q * q, far = Math.abs(e);
        if (far > 1.7 * Math.max(.45, width * .675)) return 0; // точно мимо: дальше дорогие степень и шум
        double half = width / 2 * (q < .4 ? Math.pow(clamp(q / .4), .8) : 1 + .35 * (q - .4) / .6), side = e > 0 ? left : right;
        double d = far / Math.max(.45, half);
        if (d > 1.7) return 0;
        d += (hash(floor(q * 6), e > 0 ? 1 : 0, seed * 31 + beat) - .5) * .5 * clamp(q * 2.5);
        if (q > side) d += (q - side) * 9;
        if (q > .42 && far < (q - .42) / .58 * width * .42) return 0; // раздвоенный хвост
        if (hole && Math.hypot((q - .42) * length, e) < Math.max(1.1, width * .17)) return 0;
        if (d < 1 && q >= -.02) return tear > 0 && hash(i + 40, j + 40, seed) < tear * 1.2 ? 0 : d < .42 && q > .08 && q < .42 ? hot : q < .68 && d < .9 ? mid : deep;
        return d < 1.45 && q < .85 ? halo : 0;
    }

    /** Откуда летит клочок: угол по кругу и высота от точки, к которой стягивается. */
    private static Vector3f start(int seed, double radius, boolean big, double yaw, double low) {
        double turn = seed * .381966 % 1, high = seed * .7549 % 1;
        // Крупный — только позади и сбоку от тела: yaw смотрит вперёд, спереди пустой сектор.
        double an = big ? yaw + Math.PI + (turn - .5) * TAU * .62 : TAU * turn, r = radius * (.85 + .3 * hash(seed, 8));
        return new Vector3f((float) (-Math.sin(an) * r), (float) Math.max(low, big ? -.7 + 1.1 * high : -.85 + 1.75 * high), (float) (Math.cos(an) * r));
    }

    /** Место клочка от точки в доле пути a: сперва плывёт медленно, у тела быстрее, чуть закручиваясь. */
    private static Vector3f way(int seed, double a, double radius, boolean big, double yaw, double low) {
        double g = 1 - Math.pow(a, 1.7) * (1 - END), w = (1 - g) * (big ? .4 : .8) * (hash(seed, 7) < .5 ? 1 : -1);
        return start(seed, radius, big, yaw, low).mul((float) g).rotateY((float) w);
    }

    /** Клочок стягивается к точке to (от камеры); a — доля пути, low — ниже этого от точки не начинает (пол), yaw — куда смотрит тело, радианы. */
    static void gather(PixelPen pen, Vector3f to, double a, double radius, double length, double yaw, double low, int seed, double t) {
        if (a < 0 || a >= 1) return;
        boolean big = length > BIG;
        Vector3f at = way(seed, a, radius, big, yaw, low), dir = way(seed, Math.min(1, a + .03), radius, big, yaw, low).sub(at);
        double near = clamp((1 - a) / .18), len = .75 + .5 * hash(seed, 6);
        scrap(pen, at.add(to), dir.normalize(), length * len * (.45 + .55 * near), length * .33 * len * (.5 + .5 * near), clamp(a / .22) * (.35 + .65 * near) * near(at), 0, seed, t);
    }

    /** Клочок выплеска: рвётся от точки наружу, тормозит и рассыпается. */
    static void burst(PixelPen pen, Vector3f from, double seconds, double reach, double length, int seed) {
        double a = (seconds - .06 * hash(seed, 3)) / BURST;
        if (a <= 0 || a >= 1) return;
        double turn = TAU * (seed * .381966 % 1), len = .8 + .6 * hash(seed, 6);
        Vector3f dir = new Vector3f((float) Math.cos(turn), (float) (-.6 + 1.75 * (seed * .7549 % 1)), (float) Math.sin(turn)).normalize();
        Vector3f at = new Vector3f(dir).mul((float) (reach * (.16 + .84 * (1 - Math.pow(1 - a, 2.6))))).add(from);
        scrap(pen, at, dir, length * len * (1 - .3 * a), length * .31 * len, clamp((1 - a) / .45) * near(at), clamp((a - .35) / .65), seed, seconds);
    }

    /** У самых глаз клочок гаснет: от первого лица не хлопает в лицо. */
    private static double near(Vector3f at) {
        return clamp((at.length() - .5) / .8);
    }
}