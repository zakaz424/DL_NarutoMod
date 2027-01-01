package net.chakrajutsu.client;

import java.util.Random;

import net.chakrajutsu.chakra.ServerConfig;
import net.minecraft.util.Mth;

/**
 * Земля на листе бумаги (0.9.1.10, автор 01.01: «удача — сгнил»). На листе тёмное пятно; зажав клавишу чакры, давишь в него ладонью (чакрой). Лист
 * дрожит толчками и сталкивает мышь — держись. Пока держишь чакру в пятне, гниль растёт; сорвался надолго (дольше ~1,5 с) — подсохло, провал.
 * paperEarthSeconds секунд в пятне — лист сгнил и рассыпался (удача). Пятно медленно ползёт; чем ближе к открытию, тем сильнее толчки.
 */
final class EarthGame implements PaperGame {
    final float k, needSec;
    final Random r;
    int state = RUNNING;
    long endAt = -1, last = -1, start, nextJolt, outSince = -1;
    float rot, pu, pv, ju, jv, spotR;
    boolean down, inside;
    final float w1, w2, p1, p2;

    EarthGame(long seed, float k, long now) {
        r = new Random(seed);
        this.k = Mth.clamp(k, 0f, 1f);
        needSec = ServerConfig.paperEarthSeconds();
        start = now + 1500;
        nextJolt = start + 800;
        spotR = Mth.lerp(this.k, 0.2f, 0.15f);
        w1 = 0.12f + r.nextFloat() * 0.06f;
        w2 = 0.09f + r.nextFloat() * 0.05f;
        p1 = r.nextFloat() * Mth.TWO_PI;
        p2 = r.nextFloat() * Mth.TWO_PI;
    }

    float su(long t) { return 0.45f * Mth.sin(w1 * (t - start) / 1000f + p1); }
    float sv(long t) { return 0.1f + 0.4f * Mth.sin(w2 * (t - start) / 1000f + p2); }

    @Override
    public void hold(long now, boolean down) {
        this.down = down;
    }

    @Override
    public float[] push(long now) {
        if (state != RUNNING || now < nextJolt) return null;
        float s = Mth.lerp(k, 0.1f, 0.17f);
        nextJolt = now + 700 + r.nextInt(900);
        PaperTrain.sound(PaperTrain.Cue.THUMP);
        return new float[]{(r.nextFloat() * 2f - 1f) * s, (r.nextFloat() * 2f - 1f) * s};
    }

    @Override
    public void frame(long now, float cu, float cv) {
        if (state != RUNNING || now < start) { last = now; return; }
        float dt = last < 0 ? 0f : Math.min(0.1f, (now - last) / 1000f);
        last = now;
        float du = cu - su(now), dv = cv - sv(now);
        inside = down && du * du + dv * dv <= spotR * spotR;
        if (inside) { rot += dt / needSec; outSince = -1; }
        else if (rot > 0.02f) { if (outSince < 0) outSince = now; else if (now - outSince > 1500) { state = LOST; endAt = now; PaperTrain.sound(PaperTrain.Cue.MISS); } }
        if (rot >= 1f) { state = WON; endAt = now; PaperTrain.sound(PaperTrain.Cue.CRUMBLE); }
    }

    @Override
    public void press(long at, float cu, float cv) {}

    @Override
    public int state() {
        return state;
    }

    @Override
    public int hits() {
        return state == WON ? 1 : 0;
    }

    @Override
    public String hintKey() {
        return "hud.chakrajutsu.paper_earth_hint";
    }

    @Override
    public void paint(int[] px, long now, float cu, float cv) {
        float since = state == RUNNING ? 0f : Math.min(1f, (now - endAt) / 900f);
        long t = state == RUNNING ? now : endAt;
        // дрожь листа после толчка
        int shake = state == RUNNING && nextJolt - now > 600 ? 1 : 0;
        PaperTrain.sheet(px, 0, 0f);
        float cx = su(t), cy = sv(t);
        // гниль: бурые пятна расползаются от пятна по мере rot
        float spread = spotR + rot * 0.9f;
        for (int y = PaperTrain.TOP; y <= PaperTrain.BOTTOM; y++) for (int x = PaperTrain.LEFT; x <= PaperTrain.RIGHT; x++) {
            float u = (x - 31.5f) / 21.5f - cx, v = (y - 31.5f) / 28.5f - cy, d = Mth.sqrt(u * u + v * v) + ((x * 13 + y * 7) % 6) * 0.025f;
            if (state == WON && d < since * 1.6f && ((x + y * 3) % 4 != 0 || since > 0.6f)) { PaperTrain.put(px, x + shake, y + (int) (since * 6 * ((x % 3) + 1)), 0); continue; }
            if (d < spread) PaperTrain.blend(px, u + cx, v + cy, ((int) (150 * (1f - d / spread * 0.6f))) << 24 | 0x4A3A22);
        }
        if (state == LOST) {
            // подсохло: светлые трещины в пятне
            for (int i = 0; i < 5; i++) for (int s = 0; s < 8; s++) PaperTrain.blend(px, cx + (s - 4) * 0.03f, cy + (i - 2) * 0.05f + ((s * 3 + i) % 3 - 1) * 0.02f, 0xB0E8DCC0);
            return;
        }
        if (state == WON) return;
        // само пятно, куда давить
        PaperTrain.ring(px, cx, cy, spotR, inside ? 0xC0684A2A : 0x90503A22);
        if (outSince >= 0) PaperTrain.ring(px, cx, cy, spotR + 0.04f, 0x80DC3C3C);
        PaperTrain.dot(px, cu, cv, down ? 0xFF4FA8FF : 0x904FA8FF);
    }
}
