package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;

import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.clamp;
import static net.chakrajutsu.client.ChakraPixels.floor;
import static net.chakrajutsu.client.ChakraPixels.hash;
import static net.chakrajutsu.client.ChakraPixels.round;

/**
 * Рисунок воды (хозяин 24.12, образец — preview-chakra-fx/flash.html): брызги шага, бега и приземления, крылья на большой скорости, острые языки
 * стены воды и слайда, столбы пены на предельной скорости. Где и когда — WaterFx. Время — в секундах, размеры — в блоках.
 */
final class WaterShapes {
    static final int DARK = 0x1F4FC4, MID = 0x3F7BEA, LIGHT = 0x8FC4FF, FOAM = 0xEAF6FF;
    private static final int WHITE = 0xF2FAFF, GREY = 0xCFE4F2, BLUE = 0x8DB6EC, DEEP = 0x5C8EE0;

    private WaterShapes() {}

    /**
     * Острый язык воды: стоит в (x, z) на поверхности y, клонится на (dx, dz), высота h, ширина w; встаёт за rise, держится до hold и оседает.
     * drift — на сколько блоков расходится в сторону (sx, sz) за жизнь. born — задержка от начала события.
     */
    record Spike(double x, double y, double z, double dx, double dz, double h, double w, double born, double rise, double hold, double sx, double sz, int seed) {
        double life() {
            return born + hold + FALL;
        }
    }

    /** Столб пены: высота top, ширина wide, наклон макушки (lx, lz). */
    record Plume(double x, double y, double z, double top, double wide, double born, double hold, double lx, double lz, int seed) {
        double life() {
            return born + hold + FALL;
        }
    }

    /** За сколько вода оседает. */
    static final double FALL = .6;
    private static final double SPREAD = .9;

    // ------------------------------------------------------------------ из чего складываются события

    /** Высота волны слайда от его скорости (блоков за тик): медленный — 3 блока, средний — 5, от RUSH — 10. */
    static double slideHeight(double speed) {
        return speed < .6 ? 3 + 2 * clamp((speed - .25) / .35) : 5 + 5 * clamp((speed - .6) / (RUSH - .6));
    }

    /** С такой скорости по воде (блоков за тик) — столбы пены за спиной и самая высокая волна слайда (хозяин 24.12): бег Лошади с Тигром у Санина и выше. */
    static final double RUSH = 1.32;

    /**
     * На сколько дальше за спиной встаёт столб. На бегу он вырос бы вплотную к игроку и закрыл бы ему вид из-за спины; на пределе за время роста
     * игрок улетает вперёд сам.
     */
    static double columnGap(double speed) {
        return 6.5 * clamp((3.6 - speed) / (3.6 - RUSH));
    }

    /** Волна слайда у точки пути: по языку с каждой стороны, растут за спиной. (dx, dz) — куда скользит. */
    static void slide(List<Spike> to, double x, double y, double z, double dx, double dz, double height, int seed) {
        int rows = height > 4 ? 2 : 1; // высокая волна — в два ряда языков
        for (int i = 0; i < rows * 2; i++) {
            int side = i % 2 == 0 ? -1 : 1, sd = seed * 4 + i;
            double ox = -dz * side, oz = dx * side, back = -.5 - (.5 + height * .12) * hash(sd, 1), out = .5 + (.4 + height * .08) * hash(sd, 2) + i / 2 * .4;
            double h = height * (.55 + .49 * hash(sd, 3)) * (i > 1 ? .72 : 1), in = .38 + i / 2 * .35, along = (hash(sd, 6) - .5) * .5;
            to.add(new Spike(x + ox * in + dx * along, y, z + oz * in + dz * along, dx * back + ox * out, dz * back + oz * out, h, 1.05 + h * .1 + .7 * hash(sd, 4), 0, .16 + h * .03,
                    .42 + .02 * h + .15 * hash(sd, 5), ox * SPREAD, oz * SPREAD, sd));
        }
    }

    /** Влёт вдоль воды: языки встают по пути тела длиной len, к концу ниже. */
    static List<Spike> trail(double x, double y, double z, double dx, double dz, double len, double top, int seed) {
        List<Spike> l = new ArrayList<>();
        int n = 20;
        for (int i = 0; i < n; i++) {
            double k = i / (n - 1.0), born = .42 * (1 - Math.sqrt(1 - k * .97));
            for (int side = -1; side <= 1; side++) {
                if (side == 0 && i % 2 == 1) continue;
                int sd = seed * 97 + i * 3 + side + 40;
                double along = len * k + (hash(sd, 2) - .5) * .3, off = side * (.3 + .25 * hash(sd, 3)), lean = .55 + .7 * hash(sd, 4) - (k < .12 ? 1.3 : 0), out = side * (.55 + .6 * hash(sd, 5));
                double h = top * (1 - .3 * k) * (side == 0 ? 1 : .66) * (.5 + .65 * hash(sd, 1));
                l.add(new Spike(x + dx * along - dz * off, y, z + dz * along + dx * off, dx * lean - dz * out, dz * lean + dx * out, h, .95 + .75 * hash(sd, 6), born + .03 * hash(sd, 7), .16,
                        .62 + .2 * hash(sd, 8) - .15 * k, 0, 0, sd));
            }
        }
        return l;
    }

    /** Падение сверху: круглая корона в три ряда, внутри никого не видно. */
    static List<Spike> crown(double x, double y, double z, double top, int seed) {
        List<Spike> l = new ArrayList<>();
        for (int r = 0; r < 3; r++) {
            int n = 7 + r * 4;
            for (int i = 0; i < n; i++) {
                int sd = seed * 97 + r * 50 + i + 300;
                double an = TAU * (i + .6 * hash(sd, 1)) / n, R = .35 + r * .5, o = .25 + r * .65, c = Math.cos(an), s = Math.sin(an);
                l.add(new Spike(x + c * R, y, z + s * R, c * o, s * o, top * (1 - r * .24) * (.62 + .45 * hash(sd, 2)), 1.05 + .75 * hash(sd, 3), r * .05, .16, .8 - r * .1 + .15 * hash(sd, 4), 0, 0, sd));
            }
        }
        return l;
    }

    /** Резкая остановка на предельной скорости: столбы бегут вперёд по (dx, dz) и опадают. */
    static List<Plume> surge(double x, double y, double z, double dx, double dz, int seed) {
        List<Plume> l = new ArrayList<>();
        for (int i = 0; i < 17; i++) {
            double t = i * .055, along = .8 + 11 * t * (1 - .28 * t);
            int sd = seed * 97 + i;
            double off = (hash(sd, 1) - .5) * 1.8;
            l.add(new Plume(x + dx * along - dz * off, y, z + dz * along + dx * off, 10 * (1 - .5 * t) * (.75 + .3 * hash(sd, 2)), 3 + hash(sd, 3), t, .32, dx * 1.9, dz * 1.9, sd));
        }
        return l;
    }

    // ------------------------------------------------------------------ рисунок

    /** Язык воды через t секунд после начала события; n — клеток в блоке (вблизи 8, вдали меньше). */
    static void spike(PixelPen pen, Spike s, double t, double n) {
        double a = t - s.born;
        if (a < 0) return;
        double up = 1 - Math.pow(1 - Math.min(1, a / s.rise), 3), d = clamp((a - s.hold) / FALL);
        if (d >= 1) return;
        double H = s.h * n * up * (1 - d * d), wide = s.w * n * (.55 + .45 * up) * (1 + .35 * d), cell = 1 / n, far = Math.min(1, a * 1.7), part = n / 8, low = Math.min(1, 3.6 / s.h); // low — у высокого языка синева только внизу
        double x = s.x + s.sx * far, z = s.z + s.sz * far;
        int rows = (int) H;
        for (int j = 0; j < rows; j++) {
            if (d > 0 && hash(j, s.seed, 2) < d * 1.1 - .25) continue;
            double q = (j + .5) / Math.max(1, H), half = Math.max(.5, wide / 2 * Math.pow(1 - q, 1.05)), lean = (q * q * .6 + q * .4) * up;
            double l = round(-half + (hash(j / 2, s.seed) - .5) * 1.4), r = Math.max(l + 1, round(half + (hash(j / 2, s.seed, 1) - .5) * 1.4));
            Vector3f o = pen.at(x + s.dx * lean, s.y + .01, z + s.dz * lean);
            double core = (r - l) * .5 - (1.1 + q * 1.5) * part;
            if (core >= .6 && q < .72 - .3 * (1 - low)) { // белые края, голубая середина, у основания темнее
                double m = round((l + r) / 2), wd = round(Math.max(1, core)), cl = Math.max(l + 1, m - wd), cr = Math.min(r - 1, m + wd);
                pen.strip(o, l, cl, j, cell, 1, WHITE);
                pen.strip(o, cl, cr, j, cell, 1, q < (.2 + .12 * hash(j / 2, s.seed, 4) + (s.seed % 3 == 2 ? .45 : 0)) * low ? DEEP : BLUE);
                pen.strip(o, cr, r, j, cell, 1, GREY);
            } else {
                double m = round(l + (r - l) * .62);
                pen.strip(o, l, m, j, cell, 1, WHITE);
                pen.strip(o, m, r, j, cell, 1, GREY);
            }
        }
    }

    /** Капли и пена у подножия языка — просвечивают, рисуются отдельно. */
    static void spray(PixelPen pen, Spike s, double t) {
        double a = t - s.born;
        if (a <= 0 || a > 1.6) return;
        for (int q = 0; q < 2; q++) {
            double r = .2 + a * (.7 + .4 * q), an = TAU * hash(s.seed, q);
            pen.flat(s.x + Math.cos(an) * r, s.y + .012, s.z + Math.sin(an) * r, 3, clamp(1 - a / 1.6), q == 0 ? WHITE : BLUE);
        }
        if (a < .9) for (int q = 0; q < 3; q++) {
            double an = hash(s.seed, q, 5) - .5, sp = 2.2 + s.h * .75 * hash(s.seed, q, 6), y = s.h * .35 + sp * a * 1.25 - 5.2 * a * a, k = .6 + a * 1.5;
            if (y > 0) pen.face(pen.at(s.x + s.dx * k + an * a * 2, s.y + y, s.z + s.dz * k), 0, 0, hash(s.seed, q, 7) > .5 ? 3 : 2, 1, q == 0 ? BLUE : WHITE);
        }
    }

    /** Клуб пены: круг из строк, снизу справа тень; near — чуть ближе к камере, чтобы соседние не спорили за глубину. */
    private static void puff(PixelPen pen, Vector3f o, double cx, double cy, double r, double low, double d, double cell, int seed) {
        for (int j = (int) -r; j <= r; j++) {
            double y = floor(cy + j);
            if (y < 0) continue;
            double hw = Math.sqrt(Math.max(0, r * r - j * j)) + (hash(j / 2, seed) - .5) * 1.6;
            if (hw < 1 || d > 0 && hash(j, seed, 2) < d * 1.15 - .2) continue;
            double l = round(cx - hw), rr = round(cx + hw), g = (j + r) / (2 * r), jag = (hash(floor(j / 3.0), seed, 3) - .5) * .35;
            double sh = Math.max(l, Math.min(round(cx + hw * (-.55 + 1.6 * g + jag)), rr)), sb = Math.max(sh, Math.min(round(cx + hw * (.55 - low * 1.25 + 1.5 * g + jag)), rr));
            pen.strip(o, l, sh, y, cell, 1, WHITE);
            pen.strip(o, sh, sb, y, cell, 1, GREY);
            pen.strip(o, sb, rr, y, cell, 1, j < -r * .4 && low > .7 ? DEEP : BLUE);
        }
    }

    /** Столб пены из клубов снизу вверх. */
    static void plume(PixelPen pen, Plume p, double t, double n) {
        double a = t - p.born;
        if (a < 0) return;
        double up = 1 - Math.pow(1 - Math.min(1, a / .2), 2.4), d = clamp((a - p.hold) / FALL);
        if (d >= 1) return;
        int puffs = n > 6 ? 16 : n > 3 ? 11 : 8;
        double big = 1 + (16 - puffs) * .035;
        for (int i = puffs - 1; i >= 0; i--) {
            double q = i / (puffs - 1.0), r = p.wide * n * (.42 - .22 * q) * (.75 + .5 * hash(i, p.seed)) * (.5 + .5 * up) * (1 - .25 * d) * big;
            double y = q * (p.top * n - r) * up * (1 - d * d) + r * .45 * (1 - q), cx = (hash(i, p.seed, 1) - .5) * p.wide * n * (1.05 - .65 * q), lean = q * q * up;
            Vector3f o = pen.at(p.x + p.lx * lean, p.y + .01, p.z + p.lz * lean);
            o.mul(1 + i * .0004f); // верхние клубы на волос дальше нижних
            puff(pen, o, cx, y, r, clamp(1 - q * 2.2), d, 1 / n, p.seed * 13 + i);
        }
    }

    static void plumeSpray(PixelPen pen, Plume p, double t) {
        for (int i = 0; i < 7; i++) {
            double b = t - p.born - .1 - .05 * i;
            if (b < 0 || b > 1) continue;
            double an = TAU * hash(i, p.seed, 5), sx = Math.cos(an) * 2.5 * (.4 + b), sz = Math.sin(an) * 2.5 * (.4 + b);
            double y = p.top * (.7 + .35 * hash(i, p.seed, 6)) * Math.min(1, b / .15) + 2.5 * b - 7 * b * b;
            if (y > 0) pen.face(pen.at(p.x + p.lx + sx, p.y + y, p.z + p.lz + sz), 0, 0, hash(i, p.seed, 7) > .5 ? 5 : 3, 1, i % 3 == 0 ? GREY : WHITE);
        }
    }

    private static void drop(PixelPen pen, double x, double y, double z, double s, int q) {
        pen.face(pen.at(x, y, z), 0, 0, s, .95, q % 3 == 0 ? FOAM : q % 3 == 1 ? LIGHT : MID);
    }

    /** Сколько живёт всплеск силы power. */
    static double splashLife(double power) {
        return .8 + .45 * power;
    }

    /** Всплеск: корона из столбиков, круги по воде и капли; power: шаг 0,06, бег 0,36, приземление до 1. */
    static void splash(PixelPen pen, double x, double y, double z, double a, double power, int seed, boolean far) {
        double life = .45 + .45 * power;
        if (a < 0 || a > life + .35) return;
        double R = (.16 + .75 * power) * 16 * (1 - Math.exp(-5 * a)) + 2;
        for (int w = 0; w < (far ? 1 : 2); w++) { // круги по воде
            double r = R * (w == 0 ? 1.35 : .8) + a * 9, al = clamp(1 - a / (life + .35)) * (w == 0 ? .95 : .55);
            int dots = (int) (r * 5.6);
            for (int i = 0; i < dots; i++) {
                if (hash(i, seed + w) <= a * .7) continue;
                double an = TAU * i / dots;
                pen.flat(x + Math.cos(an) * r / 16, y + .012 + w * .001, z + Math.sin(an) * r / 16, 1, al, w == 0 ? FOAM : LIGHT);
            }
        }
        if (a < life) {
            int n = (int) (9 + 13 * power);
            for (int q = 0; q < n; q++) {
                double an = TAU * (q + .5 * hash(q, seed)) / n, c = Math.cos(an), s = Math.sin(an);
                double h = (power < .5 ? 2.5 + 11 * power : 4 + 22 * power) * (.45 + .55 * hash(q, seed, 1)) * Math.sin(Math.PI * Math.min(1, a / life * .85 + .15));
                int wide = power > .6 || power > .3 && q % 2 == 0 ? 3 : 2;
                for (int j = 0; j < h; j++) {
                    double t = j / h;
                    Vector3f o = pen.at(x + c * (R / 16 + t * t * .12), y + .02, z + s * (R / 16 + t * t * .12));
                    int w = t > .7 ? wide - 1 : wide;
                    pen.rect(o, pen.across, -wide / 32.0, (w - wide / 2.0) / 16, PixelPen.Y, j / 16.0, (j + 1) / 16.0, pen.color(.92, t > .8 ? FOAM : t > .45 || hash(j, seed, q) > .7 ? LIGHT : MID));
                }
            }
        }
        for (int q = 0; q < (8 + 26 * power) * (far ? .5 : 1); q++) {
            double an = TAU * hash(q, seed, 3), sp = (.5 + 1.7 * power) * (.3 + .7 * hash(q, seed, 4)), vy = (1.5 + 3.2 * power) * (.5 + .5 * hash(q, seed, 5)), up = .06 + vy * a - 6.5 * a * a;
            if (up > 0) drop(pen, x + Math.cos(an) * sp * a, y + up, z + Math.sin(an) * sp * a, hash(q, seed, 6) > .6 ? 2 : 1, q);
        }
    }

    /** Крылья на большой скорости: две стены воды по бокам бегущего по (dx, dz), растут назад; way — сколько блоков он пробежал. */
    static void wings(PixelPen pen, double x, double y, double z, double dx, double dz, double way, double t, double speed, double power) {
        Vector3f along = new Vector3f((float) dx, 0, (float) dz);
        Vector3f from = pen.at(x, y, z);
        int first = -dz * from.x + dx * from.z > 0 ? 1 : -1; // дальняя от камеры стена — первой
        for (int side = first; Math.abs(side) == 1; side -= 2 * first) for (int i = 0; i < 62; i++) {
            double b = i / 62.0, back = -.15 - i / 16.0, out = side * (.2 + b), ph = way * 16 - i;
            double h = (3 + 19 * Math.sin(Math.PI * Math.min(1, b * 1.25 + .08))) * (.72 + .28 * Math.sin(floor(ph / 3) * 1.7 + side)) * (1 - b * .35) * power;
            if (b > .8) h *= (1 - b) / .2;
            double wx = x + dx * back - dz * out, wz = z + dz * back + dx * out;
            Vector3f lean = new Vector3f((float) (-dz * side), 0, (float) (dx * side));
            for (int j = 0; j < h; j += 2) {
                double q = j / h;
                if (q > .75 && hash(floor(ph), j) > .62) continue;
                int c = q > .82 ? FOAM : hash(floor(ph / 2), j / 2) > .72 ? LIGHT : q < .3 ? DARK : MID;
                pen.rect(pen.at(wx, y + .02, wz).fma((float) (q * q * .3), lean), along, -PixelPen.PX / 2, PixelPen.PX / 2, PixelPen.Y, j / 16.0, Math.min(h, j + 2) / 16.0, pen.color(.86, c));
            }
            pen.flat(wx, y + .014, wz, 1, .9 * power, FOAM);
        }
        for (int q = 0; q < 34 * power; q++) {
            double c = t * 2.1 + hash(q, 1), a = (c - Math.floor(c)) * .5;
            int g = floor(c);
            double back = -.3 - speed * a * .8 - hash(q, g, 2), out = (hash(q, g) > .5 ? 1 : -1) * (.35 + hash(q, g, 4) * .6 + a), up = .35 + (1.5 + 2 * hash(q, g, 3)) * a - 6 * a * a;
            if (up > 0) drop(pen, x + dx * back - dz * out, y + up, z + dz * back + dx * out, hash(q, g, 5) > .6 ? 2 : 1, q);
        }
    }
}
