package net.chakrajutsu.client;

import static net.chakrajutsu.client.HudStyle.*;

import net.minecraft.util.Mth;

/**
 * «Три звезды» у дерева: что видно на коре. Всё из меток дуэли (Duel, HudStyle): красная линия — палочка напарника, стрелка поперёк — куда
 * вести, предплечье у её начала — какой стороной руки бить (светится передний край), мышка под ней — какой кнопкой, лента — твоя линия. Вместе с красной она даёт крест, и он остаётся до
 * конца серии. Шесть мест в шести сторонах. Пока игрок не ударил первым, картинка неподвижна: ничего не мигает и не отсчитывает (хозяин 01.01).
 * Дальше время видно по самой стрелке: её заливает от кисти к острию, и рукой идёшь вместе с заливкой. Мерки — в блоках от середины картинки.
 */
final class TreeMarks {
    private TreeMarks() {}

    private static final float D = (float) Math.sqrt(.5);
    /**
     * Шесть ударов: место {x, y} и куда вести {x, y}, y вверх. На каждую руку два снизу и один сверху, порядок «низ, верх, низ», как в хунгаре (чау,
     * тиу, пек); руки, стороны и стрелки поправил хозяин 01.01. Правая: внизу справа вниз к середине, вверху слева направо согнутой рукой, внизу
     * слева вниз к середине; левая — зеркально.
     */
    static final float[][] HITS = {
            {.14f, -.30f, -D, -D}, {-.22f, .38f, 1, 0}, {-.25f, -.10f, .35f, -.94f},
            {-.14f, -.30f, D, -D}, {.22f, .38f, -1, 0}, {.25f, -.10f, -.35f, -.94f}};

    /** Чем бьёт: первый удар руки внутренней стороной предплечья, второй и третий внешней (хозяин 01.01). */
    static boolean inner(int k) {
        return k % 3 == 0;
    }

    /**
     * Кнопка по руке: правая — ЛКМ, левая — ПКМ (хозяин 01.01: «руки можно разделить»; какая рука какой кнопкой — прочтение Claude). Цвет тоже по
     * руке: правая зелёная, левая синяя. Деления на атаку и защиту больше нет.
     */
    static boolean leftHand(int k) {
        return k >= 3;
    }

    private static float[] aim(int k) {
        return MARK;
    }

    private static float[] own(int k) {
        return leftHand(k) ? GUARD : GO;
    }

    /** Половина красной линии, половина стрелки, сколько гаснет промах и горит серия, мс. */
    private static final float BAR = .13f, WAY = .13f;
    private static final long FX_MS = 420, SHAKE_MS = 260, MISS_MS = 700, CHIP_MS = 750, LEAF_MS = 2600;
    private static final int WOOD = 0xB08A55, WOOD_DARK = 0x2A1C10;
    private static final int[] LEAF = {0x3F8A2E, 0x5CAA3C, 0x2F6B26};
    private static final float[] MARK = {1f, .35f, .2f}, GUARD = {.4f, .8f, 1f}, BLOOD = {.9f, .05f, .05f}, GO = rgb(GREEN), CUT = rgb(WOOD_DARK), CORE = rgb(0xFFF3D8), DEAD = rgb(0x8C8680);

    /** Место на коре → {x, y} на экране. */
    interface Bark {
        float[] at(float x, float y);
    }

    /** Удар засчитан: линия пересекла красную и шла в нужную сторону (до 60° мимо). s — {x0, y0, x1, y1} в блоках. */
    static boolean hit(int k, float[] s) {
        float[] h = HITS[k];
        float dx = s[2] - s[0], dy = s[3] - s[1], len = Mth.sqrt(dx * dx + dy * dy);
        if (len < .1f || (dx * h[2] + dy * h[3]) / len < .5f) return false;
        float a = (s[0] - h[0]) * h[2] + (s[1] - h[1]) * h[3], b = (s[2] - h[0]) * h[2] + (s[3] - h[1]) * h[3];
        if (a >= 0 || b <= 0) return false;
        float f = a / (a - b), x = s[0] + dx * f - h[0], y = s[1] + dy * f - h[1];
        return Math.abs(x * h[3] - y * h[2]) <= BAR + .03f;
    }

    /**
     * Кадр. k — какой удар ждём (−1 — никакой: пауза между сериями); left — сколько времени осталось, 1…0, или −1, пока ритм не пошёл; since — когда
     * линия появилась; done — проведённые линии серии {x0, y0, x1, y1} и when — когда; stroke — та, что ведёт сейчас, или null; cursor — где рука;
     * missK и missAt — последний промах (−1 — не было); lost — линии серии, которую он оборвал (или null); clear — когда сложилась вся серия (0 — нет).
     */
    static void draw(Ink ink, Bark bark, int k, float left, long since, float[][] done, long[] when, int count, float[] stroke, float[] cursor,
                     int missK, long missAt, float[][] lost, long clear, long t) {
        float[] o = bark.at(0, 0), e = bark.at(0, 1);
        float u = Math.abs(e[1] - o[1]), w = Mth.clamp(u * .045f, 3f, 14f); // блок и толщина ленты на экране
        for (int i = 0; i < count; i++) cross(ink, bark, i, done[i], w, t - when[i], clear > 0 ? t - clear : -1);
        for (int i = 0; i < count; i++) impact(ink, bark, i, done[i], w, t - when[i]);
        if (clear > 0) finale(ink, bark, w, t - clear);
        if (missK >= 0 && t - missAt < MISS_MS) miss(ink, bark, missK, w, t - missAt, lost);
        if (k >= 0) {
            float p = pop(t - since);
            if (left >= 0 && k < 5) bar(ink, bark, k + 1, w * .8f, mix(aim(k + 1), WHITE, .4f), .5f); // куда дальше
            bar(ink, bark, k, w * p, aim(k), .95f);
            way(ink, bark, k, left, w * p, 1f);
        }
        if (stroke != null) swoosh(ink, bark, stroke, w, own(Math.max(0, k)));
        if (cursor != null) {
            float[] c = bark.at(cursor[0], cursor[1]);
            float[] hand = own(Math.max(0, k)); // в цвет руки, которая бьёт
            float r = w * .6f; // тот же курсор, что в колесе печатей: белая середина, тёмный контур, цветное кольцо
            ink.put(FILL, c[0], c[1], r * 2 + 4, dark(hand), .85f);
            ink.put(FILL, c[0], c[1], r * 2 + 1.5f, hand, 1f);
            ink.put(FILL, c[0], c[1], r * 1.25f, WHITE, 1f);
        }
    }

    /** Три удара одной руки: картинка для справки. Обе серии сразу не показать, места рук рядом. */
    static void all(Ink ink, Bark bark, boolean left) {
        float u = Math.abs(bark.at(0, 1)[1] - bark.at(0, 0)[1]), w = Mth.clamp(u * .045f, 3f, 14f);
        for (int i = left ? 3 : 0, end = i + 3; i < end; i++) {
            bar(ink, bark, i, w, aim(i), .95f);
            way(ink, bark, i, -1, w, 1f);
        }
    }

    private static void line(Ink ink, Bark bark, float[] s, float w, float[] c, float a) {
        ribbon(ink, bark.at(s[0], s[1]), bark.at(s[2], s[3]), w, c, a, true);
    }

    /** Красная линия: палочка, которую надо перечеркнуть. */
    private static void bar(Ink ink, Bark bark, int k, float w, float[] c, float a) {
        float[] h = HITS[k];
        line(ink, bark, new float[]{h[0] - h[3] * BAR, h[1] + h[2] * BAR, h[0] + h[3] * BAR, h[1] - h[2] * BAR}, w, c, a);
    }

    /** Стрелка поперёк и предплечье у её начала. Время заливает стрелку: бледная впереди, яркая позади, к концу краснеет. */
    private static void way(Ink ink, Bark bark, int k, float left, float w, float a) {
        float[] h = HITS[k], from = bark.at(h[0] - h[2] * WAY, h[1] - h[3] * WAY), to = bark.at(h[0] + h[2] * WAY, h[1] + h[3] * WAY);
        float rot = (float) Math.atan2(to[1] - from[1], to[0] - from[0]), r = w * 2f;
        float[] own = own(k), c = left >= 0 && left < .3f ? mix(rgb(RED), own, left / .3f) : own;
        boolean runs = left >= 0;
        ribbon(ink, from, to, w * .6f, c, runs ? .4f * a : a, true);
        arrow(ink, to[0], to[1], w * 2.6f, rot, c, runs ? .6f * a : a, !runs);
        if (runs) {
            float f = 1 - left;
            float[] at = {Mth.lerp(f, from[0], to[0]), Mth.lerp(f, from[1], to[1])};
            ribbon(ink, from, at, w * .8f, mix(c, WHITE, .25f), a, true);
            ink.put(GLOW, at[0], at[1], w * 3.4f, WHITE, .8f * a);
            ink.put(FILL, at[0], at[1], w * .9f, WHITE, a);
        }
        from = bark.at(h[0] - h[2] * (WAY + .07f), h[1] - h[3] * (WAY + .07f)); // рука позади стрелки, чтобы её не закрыть
        ink.put(GLOW, from[0], from[1], r * 4.2f, c, .55f * a);
        float sin = Mth.sin(rot), cos = Mth.cos(rot), flip = (cos < 0) == h[1] < 0 ? 1 : -1; // внизу кулак опущен, вверху рука согнута кулаком вверх
        ink.put(inner(k) ? ARM_IN : ARM_OUT, from[0], from[1], r * 2.9f, flip * r * 2.9f, rot, WHITE, a);
        ink.put(PIX, from[0] + cos * r * 1.05f, from[1] + sin * r * 1.05f, r * .36f, r * 2.5f, rot, dark(c), a); // этим краем и бьют
        ink.put(PIX, from[0] + cos * r * 1.05f, from[1] + sin * r * 1.05f, r * .2f, r * 2.3f, rot, mix(c, WHITE, .25f), a);
        float mx = from[0] + Math.signum(h[0]) * r * 2.9f, my = from[1]; // мышка с горящей кнопкой сбоку, снаружи ствола
        ink.put(MOUSE, mx, my, (leftHand(k) ? -1 : 1) * r * 2.6f, r * 2.6f, 0f, WHITE, a);
        ink.put(PIX, mx + (leftHand(k) ? 1 : -1) * r * .48f, my - r * .57f, r * .82f, r * .97f, 0f, mix(c, WHITE, .2f), a);
    }

    /** Промах: красная вспышка, линия переламывается и половинки падают серыми, по коре трещина; кресты серии сереют и гаснут. */
    private static void miss(Ink ink, Bark bark, int k, float w, long age, float[][] lost) {
        float f = age / (float) MISS_MS, fade = 1 - f * f, q = age / 1000f, shake = age < SHAKE_MS ? .018f * (1 - age / (float) SHAKE_MS) * Mth.sin(age * .09f) : 0;
        if (lost != null) for (int i = 0; i < lost.length; i++) {
            bar(ink, bark, i, w * .75f, DEAD, .8f * (1 - f));
            line(ink, bark, lost[i], w * .75f, DEAD, .8f * (1 - f));
        }
        float[] h = HITS[k], c = bark.at(h[0] + shake, h[1]);
        float flash = Mth.clamp(1 - age / 220f, 0f, 1f);
        ink.put(GLOW, c[0], c[1], w * 15, BLOOD, flash);
        ink.put(CRACK, c[0], c[1], w * 13, CUT, fade);
        ink.put(CRACK, c[0], c[1], w * 11, mix(WHITE, BLOOD, .25f), fade);
        for (int side = -1; side <= 1; side += 2) {
            float mid = side * (BAR * .55f + .05f * Math.min(1, q * 8)), turn = side * (.35f * Math.min(1, q * 8) + 1.6f * q), fall = 1.1f * q * q;
            float x = h[0] + h[3] * mid + shake, y = h[1] - h[2] * mid - fall, cos = Mth.cos(turn) * BAR * .45f, sin = Mth.sin(turn) * BAR * .45f;
            float dx = h[3] * cos + h[2] * sin, dy = -h[2] * cos + h[3] * sin;
            line(ink, bark, new float[]{x - dx, y - dy, x + dx, y + dy}, w, mix(DEAD, BLOOD, flash), fade);
        }
    }

    /** След руки: сходит на нет сзади, у самой руки широкий и белый. */
    private static void swoosh(Ink ink, Bark bark, float[] s, float w, float[] c) {
        float[] a = bark.at(s[0], s[1]), b = bark.at(s[2], s[3]);
        for (int n = 0; n < 6; n++) {
            float f = n / 6f, g = (n + 1.15f) / 6f;
            ribbon(ink, new float[]{Mth.lerp(f, a[0], b[0]), Mth.lerp(f, a[1], b[1])}, new float[]{Mth.lerp(g, a[0], b[0]), Mth.lerp(g, a[1], b[1])},
                    w * (.35f + 1.1f * f), mix(c, WHITE, f * .8f), .5f + .5f * f, n > 3);
        }
        ink.put(GLOW, b[0], b[1], w * 6, c, .8f);
    }

    /** Крест остаётся вмятиной в коре: тёмный вдавленный след, в нём догорает цвет. Вся серия — золотом. */
    private static void cross(Ink ink, Bark bark, int k, float[] s, float w, long age, long clear) {
        float[] h = HITS[k];
        float[][] lines = {{h[0] - h[3] * BAR, h[1] + h[2] * BAR, h[0] + h[3] * BAR, h[1] - h[2] * BAR}, s};
        float a = clear >= 0 ? Mth.clamp(1.9f - clear / 700f, 0f, 1f) : 1f, hot = Mth.clamp(1 - age / 500f, 0f, 1f);
        if (a <= .01f) return;
        for (float[] l : lines) strip(ink, bark, l, w * 1.5f, CUT, .8f * a, w * .1f);
        for (int i = 0; i < 2; i++) {
            float[] c = clear >= 0 ? mix(GOLD, WHITE, Mth.clamp(1 - clear / 350f, 0f, 1f)) : mix(i == 0 ? aim(k) : own(k), WHITE, hot);
            line(ink, bark, lines[i], w * (.75f + .9f * hot * hot), c, a * (.75f + .25f * hot));
        }
    }

    private static void strip(Ink ink, Bark bark, float[] s, float w, float[] c, float a, float down) {
        float[] p = bark.at(s[0], s[1]), q = bark.at(s[2], s[3]);
        float dx = q[0] - p[0], dy = q[1] - p[1];
        ink.put(PIX, (p[0] + q[0]) / 2, (p[1] + q[1]) / 2 + down, Mth.sqrt(dx * dx + dy * dy) + w * .5f, w, (float) Math.atan2(dy, dx), c, a);
    }

    /** Удар: белая вспышка вдоль линии, кольцо, осколки, звезда, щепки от коры и листья из кроны. Каждый следующий в серии сильнее. */
    private static void impact(Ink ink, Bark bark, int k, float[] s, float w, long age) {
        float[] h = HITS[k], at = bark.at(h[0], h[1]);
        float power = (1 + k * .14f) * 1.2f;
        if (age < 130) { // разрез длиннее самой линии
            float f = age / 130f, more = .06f * (1 - f) * power, dx = h[2] * more, dy = h[3] * more;
            line(ink, bark, new float[]{s[0] - dx, s[1] - dy, s[2] + dx, s[3] + dy}, w * 1.5f * (1 - f * .7f), WHITE, 1 - f * .5f);
            ink.put(GLOW, at[0], at[1], w * 17 * power, CORE, .9f * (1 - f));
        }
        if (age < FX_MS) {
            float f = age / (float) FX_MS;
            burst(ink, at, w * power, f, mix(own(k), WHITE, .6f), k * 37L);
            float size = w * 5.2f * power * (f < .18f ? f / .18f * 1.25f : 1.25f - .35f * f), y = at[1] - w * 2.6f * f;
            ink.put(STAR, at[0], y, size * 1.18f, size * 1.18f, (f - .2f) * .5f, CUT, .7f * (1 - f * f));
            ink.put(STAR, at[0], y, size, size, (f - .2f) * .5f, mix(WHITE, GOLD, Math.min(1, f * 4)), 1 - f * f);
        }
        if (age < CHIP_MS) for (int n = 0; n < 18; n++) { // щепки: куда шла рука, потом вниз
            float q = age / 1000f, a1 = rnd(k, n, 1) * 2 - 1, v = .5f + 1.1f * rnd(k, n, 2);
            float x = h[0] + (h[2] * v + a1 * .55f) * q, y = h[1] + (h[3] * v + .35f + rnd(k, n, 3) * .7f) * q - 2.6f * q * q;
            float[] p = bark.at(x, y);
            float sz = w * (.35f + .5f * rnd(k, n, 4));
            ink.put(PIX, p[0], p[1], sz * 1.6f, sz, a1 * 9 + q * 14 * a1, rgb(n % 3 == 0 ? 0x5A4226 : WOOD), Math.min(1, 3 * (1 - age / (float) CHIP_MS)));
        }
        int leaves = 2 + k;
        if (age < LEAF_MS) for (int n = 0; n < leaves; n++) { // листья сверху, качаясь
            float q = age / 1000f - .12f * n * rnd(k, n, 5), x = (rnd(k, n, 6) - .5f) * 2.3f;
            if (q < 0) continue;
            float[] p = bark.at(x + .1f * Mth.sin(q * 5 + n * 2), 1.15f - q * (.75f + .45f * rnd(k, n, 7)));
            float sz = w * (.8f + .5f * rnd(k, n, 8)), rot = .9f * Mth.sin(q * 5 + n * 2 + 1);
            ink.put(PIX, p[0], p[1], sz * 1.5f, sz, rot, rgb(LEAF[n % 3]), .95f * Mth.clamp(3 * (1 - age / (float) LEAF_MS), 0f, 1f));
            ink.put(PIX, p[0], p[1], sz * 1.5f, sz * .2f, rot, rgb(0x2A5A20), .8f * Mth.clamp(3 * (1 - age / (float) LEAF_MS), 0f, 1f));
        }
    }

    /** Вся серия: из шести крестов вылетают звёзды, сходятся в середине, и загорается одна большая с лучами. */
    private static void finale(Ink ink, Bark bark, float w, long age) {
        float[] o = bark.at(0, 0);
        float fly = Mth.clamp((age - 120) / 330f, 0f, 1f), q = (age - 450) / 850f;
        fly *= fly;
        if (q < 0) for (int i = 0; i < 6; i++) {
            float[] p = bark.at(HITS[i][0] * (1 - fly), HITS[i][1] * (1 - fly));
            float sz = w * 3.6f * Math.min(1, age / 100f);
            ink.put(GLOW, p[0], p[1], sz * 2, GOLD, .7f);
            ink.put(STAR, p[0], p[1], sz * 1.25f, sz * 1.25f, fly * 5, CUT, .7f);
            ink.put(STAR, p[0], p[1], sz, sz, fly * 5, GOLD, 1f);
        }
        if (q < 0 || q > 1) return;
        float fade = 1 - q * q, grow = q < .12f ? .5f + q / .12f * .75f : 1.25f - .25f * Math.min(1, (q - .12f) * 5), sz = w * 11 * grow;
        for (int n = 0; n < 12; n++) { // лучи
            float ang = n * Mth.TWO_PI / 12 + q * .5f, len = w * (n % 2 == 0 ? 15 : 10) * Math.min(1, q * 9), mid = w * 4 + len / 2;
            ink.put(SHARD, o[0] + Mth.cos(ang) * mid, o[1] + Mth.sin(ang) * mid, len, w * 1.7f, ang, GOLD, .75f * fade);
        }
        ink.put(GLOW, o[0], o[1], w * 30, GOLD, .7f * fade);
        burst(ink, o, w * 3, Math.min(1, q * 1.8f), GOLD, 11);
        ink.put(STAR, o[0], o[1], sz * 1.16f, sz * 1.16f, 0, CUT, .85f * fade);
        ink.put(STAR, o[0], o[1], sz, sz, 0, mix(WHITE, GOLD, Math.min(1, q * 6)), fade);
    }

    /** Толчок камеры от удара, в пикселях интерфейса {x, y}: по ходу руки и назад. age — мс после удара k. */
    static float[] kick(int k, long age) {
        if (k < 0 || age < 0 || age > 220) return new float[2];
        float f = 1 - age / 220f, a = (2.6f + k * .45f) * 1.25f * f * f * Mth.cos(age * .045f);
        return new float[]{HITS[k][2] * a, -HITS[k][3] * a};
    }

    private static float rnd(int a, int b, int c) {
        float v = Mth.sin(a * 127.1f + b * 311.7f + c * 74.7f + 1.3f) * 43758.547f;
        return v - (float) Math.floor(v);
    }

    /** Отбил: кольцо и осколки, как в дуэли. */
    private static void burst(Ink ink, float[] at, float w, float f, float[] c, long seed) {
        float fade = 1 - f, r = w * 1.3f;
        ink.put(GLOW, at[0], at[1], r * (3 + 3 * f), c, fade * .6f);
        ink.put(APPROACH, at[0], at[1], r * (2 + 4 * f), c, fade);
        for (int n = 0; n < 7; n++) {
            float ang = n * Mth.TWO_PI / 7 + seed % 100 * .01f, d = r * (.8f + 3.2f * f);
            ink.put(SHARD, at[0] + Mth.cos(ang) * d, at[1] + Mth.sin(ang) * d, r * .9f, r * .55f, ang, c, fade);
        }
    }
}
