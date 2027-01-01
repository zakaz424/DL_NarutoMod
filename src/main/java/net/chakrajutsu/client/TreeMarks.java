package net.chakrajutsu.client;

import static net.chakrajutsu.client.HudStyle.*;

import net.minecraft.util.Mth;

/**
 * «Три звезды» у дерева: что видно на коре. Всё из меток дуэли (Duel, HudStyle): красная линия — палочка напарника, зелёная стрелка поперёк — куда
 * вести, кисть в кружке у её начала — какой рукой (правая или левая), синяя лента — твоя линия. Вместе с красной она даёт крест, и он остаётся до
 * конца серии. Шесть мест в шести сторонах. Пока игрок не ударил первым, картинка неподвижна: ничего не мигает и не отсчитывает (хозяин 01.01).
 * Дальше время видно по самой стрелке: её заливает от кисти к острию, и рукой идёшь вместе с заливкой. Мерки — в блоках от середины картинки.
 */
final class TreeMarks {
    private TreeMarks() {}

    private static final float COL = .25f, ROW = .44f, D = (float) Math.sqrt(.5);
    /** Шесть ударов: место {x, y} и куда вести {x, y}, y вверх. Правая: снизу внутрь, сверху наружу, снизу вверх; левая — зеркально. */
    static final float[][] HITS = {
            {-COL, -ROW, -D, D}, {COL, ROW, D, -D}, {COL, 0, 0, 1},
            {COL, -ROW, D, D}, {-COL, ROW, -D, -D}, {-COL, 0, 0, 1}};
    /** Половина красной линии, половина стрелки, сколько гаснет промах и горит серия, мс. */
    private static final float BAR = .17f, WAY = .15f;
    private static final long FX_MS = 420, SHAKE_MS = 260, MISS_MS = 600;
    private static final float[] MARK = {1f, .35f, .2f}, GUARD = {.4f, .8f, 1f}, BLOOD = {.9f, .05f, .05f}, GO = rgb(GREEN);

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
     * missK и missAt — последний промах (−1 — не было); clear — когда сложилась вся серия (0 — нет).
     */
    static void draw(Ink ink, Bark bark, int k, float left, long since, float[][] done, long[] when, int count, float[] stroke, float[] cursor,
                     int missK, long missAt, long clear, long t) {
        float[] o = bark.at(0, 0), e = bark.at(0, 1);
        float u = Math.abs(e[1] - o[1]), w = Mth.clamp(u * .045f, 3f, 14f); // блок и толщина ленты на экране
        for (int i = 0; i < count; i++) {
            float age = (t - when[i]) / (float) FX_MS;
            cross(ink, bark, i, done[i], w, clear > 0 ? GOLD : null, clear > 0 ? Mth.clamp(1.6f - (t - clear) / 500f, 0f, 1f) : .5f + .5f * Mth.clamp(1 - age, 0f, 1f));
            if (age < 1) burst(ink, bark.at(HITS[i][0], HITS[i][1]), w, age, WHITE, when[i]);
            if (clear > 0 && t - clear < FX_MS) burst(ink, bark.at(HITS[i][0], HITS[i][1]), w, (t - clear) / (float) FX_MS, GOLD, i * 37L);
        }
        if (missK >= 0 && t - missAt < MISS_MS) { // краснеет, трескается, коротко трясётся
            long age = t - missAt;
            float fade = 1 - age / (float) MISS_MS, shake = age < SHAKE_MS ? 2.5f * (1 - age / (float) SHAKE_MS) : 0;
            float sx = shake * Mth.sin(age * .35f), sy = shake * Mth.cos(age * .47f);
            bar(ink, (x, y) -> new float[]{bark.at(x, y)[0] + sx, bark.at(x, y)[1] + sy}, missK, w, BLOOD, fade);
            float[] c = bark.at(HITS[missK][0], HITS[missK][1]);
            ink.put(CRACK, c[0] + sx, c[1] + sy, w * 6f, WHITE, fade * .9f);
        }
        if (k >= 0) {
            float p = pop(t - since);
            if (left >= 0 && k < 5) bar(ink, bark, k + 1, w * .7f, MARK, .28f); // куда дальше
            bar(ink, bark, k, w * p, MARK, .95f);
            way(ink, bark, k, left, w * p, 1f);
        }
        if (stroke != null) line(ink, bark, stroke, w, GUARD, .95f);
        if (cursor != null) {
            float[] c = bark.at(cursor[0], cursor[1]);
            float r = w * .55f; // тот же курсор, что в колесе печатей: белая середина, тёмный контур, цветное кольцо
            ink.put(FILL, c[0], c[1], r * 2 + 4, dark(GUARD), .85f);
            ink.put(FILL, c[0], c[1], r * 2 + 1.5f, GUARD, 1f);
            ink.put(FILL, c[0], c[1], r * 1.25f, WHITE, 1f);
        }
    }

    /** Все шесть сразу: картинка для справки. */
    static void all(Ink ink, Bark bark) {
        float u = Math.abs(bark.at(0, 1)[1] - bark.at(0, 0)[1]), w = Mth.clamp(u * .045f, 3f, 14f);
        for (int i = 0; i < 6; i++) {
            bar(ink, bark, i, w, MARK, .95f);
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

    /** Зелёная стрелка поперёк и кисть у её начала. Время заливает стрелку: бледная впереди, яркая позади, к концу краснеет. */
    private static void way(Ink ink, Bark bark, int k, float left, float w, float a) {
        float[] h = HITS[k], from = bark.at(h[0] - h[2] * WAY, h[1] - h[3] * WAY), to = bark.at(h[0] + h[2] * WAY, h[1] + h[3] * WAY);
        float rot = (float) Math.atan2(to[1] - from[1], to[0] - from[0]), r = w * 1.5f;
        float[] c = left >= 0 && left < .3f ? mix(rgb(RED), GO, left / .3f) : GO;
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
        ink.put(FILL, from[0], from[1], r * 2.35f, dark(c), .9f * a);
        ink.put(FRAME, from[0], from[1], r * 2.5f, mix(c, WHITE, .55f), a);
        ink.put(HAND, from[0], from[1], (k < 3 ? 1 : -1) * r * 1.75f, r * 1.75f, 0f, WHITE, a); // левая — зеркально
    }

    private static void cross(Ink ink, Bark bark, int k, float[] s, float w, float[] c, float a) {
        if (a <= .01f) return;
        bar(ink, bark, k, w * .9f, c == null ? MARK : c, a);
        line(ink, bark, s, w * .9f, c == null ? GUARD : c, a);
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
