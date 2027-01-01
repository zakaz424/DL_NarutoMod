package net.chakrajutsu.client;

import java.util.Random;

import net.chakrajutsu.chakra.ServerConfig;
import net.minecraft.util.Mth;

/**
 * Огонь на листе бумаги (0.9.1.10, автор 01.01: «питать лист чакрой, перестарался — потушил, цель зажечь»). Посреди листа уголёк дышит: разгорается
 * и гаснет в своём ритме. Зажав клавишу чакры, толкаешь мышь от себя, пока он разгорается, — подкинуть чакры; на себя — дать остыть; как раскачивать
 * качели. Каждый удачный толчок уголёк просит всё больший размах. Перестарался или толкнул не в такт — темнеет и дымит; мало — тускнеет; задохнулся
 * или погас — провал. paperFireSwings удачных толчков — лист загорается (удача).
 */
final class FireGame implements PaperGame {
    final float k;
    final long start, period;
    final float needSwings;
    int swings, state = RUNNING, cycle = -1;
    long endAt = -1;
    float in, out, over, dim, lastCv = Float.NaN;
    boolean down;
    long flashAt = -1;
    int flash; // 1 хорошо, -1 перебор, -2 мало
    final long[] wisp = new long[6];

    FireGame(long seed, float k, long now) {
        Random r = new Random(seed);
        this.k = Mth.clamp(k, 0f, 1f);
        start = now + 1500;
        period = (long) Mth.lerp(this.k, 1900f, 1500f) + r.nextInt(120);
        needSwings = ServerConfig.paperFireSwings();
    }

    /** Какой размах (сумма толчков от себя за разгорание) просит уголёк сейчас. */
    float asks() {
        return 0.14f + 0.9f * swings / needSwings;
    }

    float phase(long now) {
        return now < start ? 0f : ((now - start) % period) / (float) period;
    }

    @Override
    public void hold(long now, boolean down) {
        this.down = down;
    }

    @Override
    public void frame(long now, float cu, float cv) {
        if (state != RUNNING) return;
        float dv = Float.isNaN(lastCv) ? 0f : cv - lastCv;
        lastCv = cv;
        if (now < start) return;
        int c = (int) ((now - start) / period);
        if (c != cycle) { if (cycle >= 0) judge(now); cycle = c; in = out = 0f; }
        float ph = phase(now);
        if (down && dv < 0f) { if (ph < 0.5f) in += -dv; else out += -dv; }
        if (dv > 0f) over = Math.max(0f, over - dv * 0.25f); // на себя — остыть
    }

    private void judge(long now) {
        float s = asks();
        flashAt = now;
        if (in > s * 2.3f || out > s * 0.7f) { over += 0.34f; flash = -1; PaperTrain.sound(PaperTrain.Cue.SMOKE); }
        else if (in < s * 0.6f) { dim += 0.3f; flash = -2; }
        else {
            swings++;
            dim = Math.max(0f, dim - 0.2f);
            flash = 1;
            PaperTrain.sound(PaperTrain.Cue.SIZZLE);
            if (swings >= needSwings) { state = WON; endAt = now; PaperTrain.sound(PaperTrain.Cue.IGNITE); return; }
        }
        if (over >= 1f || dim >= 1f) { state = LOST; endAt = now; PaperTrain.sound(PaperTrain.Cue.SMOKE); }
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
        return "hud.chakrajutsu.paper_fire_hint";
    }

    @Override
    public void paint(int[] px, long now, float cu, float cv) {
        float since = state == RUNNING ? 0f : Math.min(1f, (now - endAt) / 900f);
        PaperTrain.sheet(px, 0, 0f);
        float amp = swings / needSwings;
        float ph = phase(now), breath = state == RUNNING && now >= start ? (ph < 0.5f ? ph * 2f : (1f - ph) * 2f) : 0f;
        if (state == WON) {
            // загорелся: огонь съедает лист от середины, край тлеет
            float r = 0.15f + since * 1.2f;
            for (int y = PaperTrain.TOP; y <= PaperTrain.BOTTOM; y++) for (int x = PaperTrain.LEFT; x <= PaperTrain.RIGHT; x++) {
                float u = (x - 31.5f) / 21.5f, v = (y - 31.5f) / 28.5f, d = Mth.sqrt(u * u + v * v * 0.6f) + ((x * 7 + y * 13) % 5) * 0.02f;
                if (d < r - 0.12f) PaperTrain.put(px, x, y, 0);
                else if (d < r - 0.05f) PaperTrain.put(px, x, y, 0xFFFF9A2E);
                else if (d < r) PaperTrain.put(px, x, y, 0xFF3A2A1E);
            }
            return;
        }
        float cuR = 0.07f + 0.12f * amp;
        int core = state == LOST ? 0xFF6E6A64 : lerpColor(0xFF7A2A14, 0xFFFFB040, Mth.clamp(breath * (1f - dim * 0.7f) + amp * 0.3f, 0f, 1f));
        // тёмный ореол перебора
        if (over > 0.2f || state == LOST) PaperTrain.ring(px, 0f, 0f, cuR + 0.06f, ((int) (120 * Math.min(1f, over + (state == LOST ? 1 : 0))) << 24) | 0x2A2622);
        for (int dy = -8; dy <= 8; dy++) for (int dx = -8; dx <= 8; dx++) {
            float u = dx / 21.5f, v = dy / 28.5f;
            float d = Mth.sqrt(u * u + v * v) / cuR;
            if (d <= 1f) PaperTrain.blend(px, u, v, ((int) (255 * (1f - d * 0.5f)) << 24) | (core & 0xFFFFFF));
        }
        // дым: перебор — серые струйки вверх
        if (over > 0.3f || state == LOST) for (int i = 0; i < 3; i++) {
            float t = ((now / 40 + i * 17) % 30) / 30f;
            PaperTrain.blend(px, (i - 1) * 0.05f + 0.03f * Mth.sin(t * 9f + i), -cuR - t * 0.5f, ((int) (150 * (1f - t)) << 24) | 0x8A8680);
        }
        // отклик толчка
        if (flashAt >= 0 && now - flashAt < 300) PaperTrain.ring(px, 0f, 0f, cuR + 0.03f + (now - flashAt) / 3000f, flash == 1 ? 0xC0FFD24A : flash == -1 ? 0xC0DC3C3C : 0x80707070);
        // шкалы нет: сколько толкнуть, подсказывает отклик — золото «в самый раз», красный и дым «перебор», серый «мало»
        if (state == RUNNING) PaperTrain.dot(px, cu, cv, 0xFF4FA8FF);
    }

    static int lerpColor(int a, int b, float f) {
        int r = (int) Mth.lerp(f, (a >> 16) & 255, (b >> 16) & 255), g = (int) Mth.lerp(f, (a >> 8) & 255, (b >> 8) & 255), bl = (int) Mth.lerp(f, a & 255, b & 255);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }
}
