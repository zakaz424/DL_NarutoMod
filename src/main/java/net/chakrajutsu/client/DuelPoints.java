package net.chakrajutsu.client;

import static net.chakrajutsu.client.HudStyle.*;

import net.minecraft.util.Mth;

/**
 * Тайдзюцу: какая точка врага под прицелом и какая задета, искры блока, кольцо сильного удара. Набросок художника (01.01), в игру не подключён.
 * Рисуется поверх мира метками дуэли (HudStyle.Ink), размеры — от величины блока на экране, поэтому вдали всё мельче. Сами точки тела рисует
 * DojutsuSight. Место p везде {x, y, сколько пикселей интерфейса в блоке}; dir — куда шёл удар на экране {x, y}, длина 1.
 */
final class DuelPoints {
    private DuelPoints() {}

    /** Картинка печати (SealIcons) серединой в (x, y). */
    interface Icon {
        void put(int seal, float x, float y, float size, float a);
    }

    static final long EXACT_MS = 900, DULL_MS = 320, BLOCK_MS = 420, RING_MS = 480, KICK_MS = 200;
    private static final float[] MINE = rgb(GREEN), HOT = rgb(ChakraPixels.HOT), MID = rgb(ChakraPixels.MID), DEEP = rgb(ChakraPixels.DEEP), GUARD = {.4f, .8f, 1f},
            INK = rgb(0x060A16), GREY = rgb(0xD8D2C4), EMBER = rgb(0xFF8A24), HURT = rgb(0xE03A30);

    private static float w(float[] p) {
        return Mth.clamp(p[2] * .035f, 1.6f, 6f);
    }

    /**
     * Прицел прилип к точке: уголки сходятся к ней, от перекрестья тянется пунктир, рядом с перекрестьем её печать. icon — null, если печать
     * показывать нельзя (глаз нет): тогда видно только, куда придёт удар. since — мс с тех пор, как точка поймана.
     */
    static void aim(Ink ink, float[] p, float[] cross, int seal, Icon icon, long since, long t) {
        float w = w(p), in = Math.min(1, since / 110f), r = w * (2.9f + 3.2f * (1 - in) * (1 - in)) + w * .25f * Mth.sin(t * .012f), s = Math.max(1, w * .55f);
        ink.put(GLOW, p[0], p[1], w * 9, icon != null ? MID : MINE, .75f * in);
        if (icon != null) ink.put(FILL, p[0], p[1], w * 1.7f, mix(MID, WHITE, .65f), in);
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < 4; i++) { // четыре уголка, сначала тёмная кайма
            int sx = (i & 1) == 0 ? -1 : 1, sy = (i & 2) == 0 ? -1 : 1;
            float pad = pass == 0 ? s : 0, x = p[0] + sx * r, y = p[1] + sy * r, len = w * 1.5f;
            float[] c = pass == 0 ? INK : mix(MINE, WHITE, .25f);
            float a = (pass == 0 ? .7f : 1f) * in;
            ink.put(PIX, x - sx * len / 2, y, len + s + pad, s + pad, 0, c, a);
            ink.put(PIX, x, y - sy * len / 2, s + pad, len + s + pad, 0, c, a);
        }
        float dx = p[0] - cross[0], dy = p[1] - cross[1], d = Mth.sqrt(dx * dx + dy * dy);
        for (float k = w * 2.5f; k < d - r - w; k += w * 1.6f) ink.put(PIX, cross[0] + dx / d * k, cross[1] + dy / d * k, s, s, 0, MINE, .75f * in);
        if (icon != null) badge(ink, cross, seal, icon, 1f, .8f * in, MINE);
    }

    /** Печать в кружке справа снизу от перекрестья. */
    private static void badge(Ink ink, float[] cross, int seal, Icon icon, float size, float a, float[] c) {
        float x = cross[0] + 24, y = cross[1] + 18, r = 10 * size;
        ink.put(FILL, x, y, r * 2.35f, dark(c), .9f * a);
        ink.put(FRAME, x, y, r * 2.5f, mix(c, WHITE, .55f), a);
        icon.put(seal, x, y, r * 1.75f, a);
    }

    /** Раненая точка, пока открыты глаза: тёмное гнездо с красными трещинами, чем тяжелее рана, тем они длиннее; из неё сочится чакра. wound — 0…1. */
    static void wound(Ink ink, float[] p, float wound, int seed, long t) {
        if (wound <= .02f) return;
        float w = w(p), k = .6f + .4f * wound, beat = .5f + .5f * Mth.sin(t * .006f + seed);
        ink.put(FILL, p[0], p[1], w * 6.4f * k, INK, 1f); // гасит свечение самой точки
        ink.put(FILL, p[0], p[1], w * 6.4f * k, INK, 1f);
        ink.put(CRACK, p[0], p[1], w * 10.5f * k, w * 10.5f * k, seed * 1.3f, INK, 1f);
        ink.put(CRACK, p[0], p[1], w * 9 * k, w * 9 * k, seed * 1.3f, mix(HURT, WHITE, .12f + .2f * beat), 1f);
        ink.put(FILL, p[0], p[1], w * 1.5f, mix(HURT, INK, .35f * beat), 1f);
        for (int n = 0; n < 3; n++) { // капли
            float q = (t / 1100f + n / 3f + seed * .17f) % 1, sz = Math.max(1, w * .5f);
            ink.put(PIX, grid(p[0] + w * (rnd(seed, n, 1) - .5f) * 2, sz), grid(p[1] + w * (1 + 7 * q * q), sz), sz, sz, 0, mix(HOT, DEEP, q), (1 - q) * wound);
        }
    }

    /**
     * Попал точно в точку: она вспыхивает, по ходу удара из неё брызжет чакра, остаётся трещина; у перекрестья печать этой точки выскакивает
     * крупнее и гаснет. icon — null без глаз: вспышка та же, печати нет.
     */
    static void exact(Ink ink, float[] p, float[] cross, int seal, Icon icon, float[] dir, long age) {
        if (age < 0 || age >= EXACT_MS) return;
        float w = w(p), f = age / (float) EXACT_MS, q = age / 1000f, hit = Mth.clamp(1 - age / 160f, 0f, 1f);
        ink.put(GLOW, p[0], p[1], w * (14 + 10 * hit), MID, (1 - f) * (1 - f));
        ink.put(GLOW, p[0], p[1], w * 12, WHITE, hit);
        ink.put(CRACK, p[0], p[1], w * 11, INK, .85f * (1 - f * f));
        ink.put(CRACK, p[0], p[1], w * 9.5f, mix(MID, WHITE, Math.max(hit, .35f)), 1 - f * f);
        if (age < 380) {
            float g = age / 380f;
            ink.put(APPROACH, p[0], p[1], w * (4 + 13 * (float) Math.sqrt(g)), HOT, 1 - g);
            float s = w * 7.5f * (g < .2f ? .6f + g * 3 : 1.2f - .5f * g);
            ink.put(STAR, p[0], p[1], s * 1.2f, s * 1.2f, g * .5f, INK, .8f * (1 - g * g));
            ink.put(STAR, p[0], p[1], s, s, g * .5f, mix(WHITE, HOT, g), 1 - g * g);
        }
        for (int n = 0; n < 26; n++) { // брызги чакры: веером по ходу удара, потом вниз; крупные квадратики по сетке
            float life = .35f + .5f * rnd(seal, n, 2), a = 1 - q / life;
            if (a <= 0) continue;
            float ang = (rnd(seal, n, 1) - .5f) * 1.9f, v = w * (14 + 40 * rnd(seal, n, 3)), cos = Mth.cos(ang), sin = Mth.sin(ang), go = v * q * (1 - .45f * q / life);
            float x = p[0] + (dir[0] * cos - dir[1] * sin) * go, y = p[1] + (dir[0] * sin + dir[1] * cos) * go + w * 60 * q * q, sz = Math.max(1, w * (n % 4 == 0 ? .95f : .6f));
            ink.put(PIX, grid(x, sz), grid(y, sz), sz * 2, sz * 2, 0, DEEP, .45f * a);
            ink.put(PIX, grid(x, sz), grid(y, sz), sz, sz, 0, mix(MID, HOT, a), Math.min(1, a * 2));
        }
        if (icon != null) badge(ink, cross, seal, icon, age < 90 ? 1 + age / 90f * .7f : Math.max(1.25f, 1.7f - (age - 90) / 300f), Math.min(1, 3 * (1 - f)), HOT);
    }

    /** Мимо точки: тусклая искра, без печати и чакры. */
    static void dull(Ink ink, float[] p, long age) {
        if (age < 0 || age >= DULL_MS) return;
        float w = w(p), f = age / (float) DULL_MS, s = w * (5.6f - 2f * f);
        ink.put(STAR, p[0], p[1], s * 1.25f, s * 1.25f, .4f, INK, .6f * (1 - f));
        ink.put(STAR, p[0], p[1], s, s, .4f, GREY, .85f * (1 - f));
        for (int n = 0; n < 5; n++) {
            float ang = n * 1.257f + .5f, d = w * (2.4f + 4.5f * f), sz = Math.max(1, w * .5f);
            ink.put(PIX, grid(p[0] + Mth.cos(ang) * d, sz), grid(p[1] + Mth.sin(ang) * d + w * 3 * f * f, sz), sz, sz, 0, GREY, 1 - f);
        }
    }

    /** Отбито: синяя вспышка защиты и сноп искр назад, навстречу удару. */
    static void block(Ink ink, float[] p, float[] dir, long age) {
        if (age < 0 || age >= BLOCK_MS) return;
        float w = w(p), f = age / (float) BLOCK_MS, q = age / 1000f, hit = Mth.clamp(1 - age / 120f, 0f, 1f);
        ink.put(GLOW, p[0], p[1], w * 16, GUARD, .8f * (1 - f));
        ink.put(GLOW, p[0], p[1], w * 9, WHITE, hit);
        ink.put(FRAME, p[0], p[1], w * (5 + 5 * f), mix(GUARD, WHITE, .4f), 1 - f);
        for (int n = 0; n < 18; n++) {
            float life = .18f + .24f * rnd(n, 7, 1), a = 1 - q / life;
            if (a <= 0) continue;
            float ang = (rnd(n, 7, 2) - .5f) * 2.6f, v = w * (35 + 55 * rnd(n, 7, 3)), cos = Mth.cos(ang), sin = Mth.sin(ang);
            float vx = -(dir[0] * cos - dir[1] * sin) * v, vy = -(dir[0] * sin + dir[1] * cos) * v + w * 130 * q;
            float x = p[0] + vx * q, y = p[1] + vy * q - w * 65 * q * q, len = w * (1 + 2.6f * a), rot = (float) Math.atan2(vy, vx);
            ink.put(PIX, x, y, len * 1.5f, w * 1.1f, rot, EMBER, .45f * a);
            ink.put(PIX, x, y, len, w * .5f, rot, mix(GOLD, WHITE, a * .8f), Math.min(1, a * 2.5f));
        }
    }

    /** Сильный удар: два кольца одно за другим и пыль из-под удара. */
    static void ring(Ink ink, float[] p, long age) {
        if (age < 0 || age >= RING_MS) return;
        float w = w(p), hit = Mth.clamp(1 - age / 110f, 0f, 1f);
        ink.put(GLOW, p[0], p[1], w * 26, WHITE, .8f * hit);
        for (int i = 0; i < 2; i++) {
            float f = (age - i * 70) / (RING_MS - 90f);
            if (f <= 0 || f >= 1) continue;
            float r = w * (5 + (i == 0 ? 34 : 22) * (float) Math.sqrt(f));
            ink.put(APPROACH, p[0], p[1], r * 1.06f, INK, .5f * (1 - f));
            ink.put(APPROACH, p[0], p[1], r, i == 0 ? WHITE : rgb(0xFFB060), 1 - f * f);
        }
        float f = age / (float) RING_MS;
        for (int n = 0; n < 14; n++) {
            float ang = n * Mth.TWO_PI / 14 + rnd(n, 3, 1) * .4f, d = w * (4 + (11 + 7 * rnd(n, 3, 2)) * (float) Math.sqrt(f)), sz = Math.max(1, w * (1.1f - .6f * f));
            ink.put(SHARD, p[0] + Mth.cos(ang) * d, p[1] + Mth.sin(ang) * d, sz * 4 * (1 - f) + sz, sz, ang, WHITE, .8f * (1 - f));
        }
    }

    /** Толчок камеры от своего удара, пиксели интерфейса {x, y}: по ходу руки и назад. */
    static float[] kick(float[] dir, boolean strong, long age) {
        if (age < 0 || age > KICK_MS) return new float[2];
        float f = 1 - age / (float) KICK_MS, a = (strong ? 4.5f : 1.8f) * f * f * Mth.cos(age * .045f);
        return new float[]{dir[0] * a, dir[1] * a};
    }

    private static float grid(float v, float s) {
        return Math.round(v / s) * s;
    }

    private static float rnd(int a, int b, int c) {
        float v = Mth.sin(a * 127.1f + b * 311.7f + c * 74.7f + 1.3f) * 43758.547f;
        return v - (float) Math.floor(v);
    }
}
