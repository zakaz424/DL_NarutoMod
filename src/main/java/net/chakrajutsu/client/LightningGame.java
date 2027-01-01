package net.chakrajutsu.client;

import java.util.Random;

import net.chakrajutsu.chakra.ServerConfig;
import net.minecraft.util.Mth;

/**
 * Молния на листе бумаги (0.9.1.10, автор 01.01: «на реакцию; не поймал — сгорел; удача — смялся»). Зажав клавишу чакры, ждёшь: в случайном месте
 * вспыхивает искра. Рывком наведи на неё чакру и отпусти клавишу, пока искра горит (окно ~0,7 с, к концу листа ~0,45 с, ближе к открытию — меньше).
 * Поймал — лист мнётся складкой; paperLightningSparks искр — смялся (удача). Пропустил paperLightningMisses искр — лист чернеет и сгорает (провал).
 * Отпустил мимо искры — не в счёт, но искра не ждёт.
 */
final class LightningGame implements PaperGame {
    final float k;
    final int needSparks, maxMisses;
    final Random r;
    int hits, misses, state = RUNNING;
    long endAt = -1, sparkAt, window;
    float su, sv, radius;
    boolean down;
    long flashAt = -1;
    boolean flashHit;
    final float[][] creases = new float[16][4];

    LightningGame(long seed, float k, long now) {
        r = new Random(seed);
        this.k = Mth.clamp(k, 0f, 1f);
        needSparks = ServerConfig.paperLightningSparks();
        maxMisses = ServerConfig.paperLightningMisses();
        radius = Mth.lerp(this.k, 0.2f, 0.14f);
        next(now + 1500);
    }

    private void next(long from) {
        sparkAt = from + 1800 + r.nextInt(1800);
        float f = hits / (float) Math.max(1, needSparks - 1);
        window = (long) (Mth.lerp(f, 700f, 450f) * Mth.lerp(k, 1f, 0.8f));
        su = (r.nextFloat() * 2f - 1f) * 0.75f;
        sv = (r.nextFloat() * 2f - 1f) * 0.75f;
    }

    @Override
    public void hold(long now, boolean down) {
        this.down = down;
    }

    @Override
    public void frame(long now, float cu, float cv) {
        if (state == RUNNING && now > sparkAt + window) {
            misses++;
            flashAt = now;
            flashHit = false;
            PaperTrain.sound(PaperTrain.Cue.MISS);
            if (misses >= maxMisses) { state = LOST; endAt = now; return; }
            next(now);
        }
    }

    @Override
    public void press(long at, float cu, float cv) {}

    @Override
    public boolean release(long at, float cu, float cv) {
        if (state != RUNNING || at < sparkAt) return false; // отпустил раньше искры: искра не поймана (чакру сервер берёт за нажатие)
        float du = (cu - su), dv = (cv - sv);
        if (du * du + dv * dv > radius * radius) return false;
        float[] c = creases[Math.min(hits, creases.length - 1)];
        float a = r.nextFloat() * Mth.PI;
        c[0] = su - Mth.cos(a) * 0.6f; c[1] = sv - Mth.sin(a) * 0.6f; c[2] = su + Mth.cos(a) * 0.6f; c[3] = sv + Mth.sin(a) * 0.6f;
        hits++;
        flashAt = at;
        flashHit = true;
        PaperTrain.sound(PaperTrain.Cue.SPARK);
        if (hits >= needSparks) { state = WON; endAt = at; } else next(at);
        return false;
    }

    @Override
    public int state() {
        return state;
    }

    @Override
    public int hits() {
        return hits;
    }

    @Override
    public String hintKey() {
        return "hud.chakrajutsu.paper_lightning_hint";
    }

    @Override
    public void paint(int[] px, long now, float cu, float cv) {
        float since = state == RUNNING ? 0f : Math.min(1f, (now - endAt) / 700f);
        PaperTrain.sheet(px, 0, 0f);
        // складки
        for (int i = 0; i < Math.min(hits, creases.length); i++) {
            float[] c = creases[i];
            for (int s = 0; s <= 30; s++) {
                float f = s / 30f;
                PaperTrain.blend(px, Mth.lerp(f, c[0], c[2]), Mth.lerp(f, c[1], c[3]), 0x70605848);
            }
        }
        if (state == WON) {
            // смялся: лист сжимается к середине комком
            int shrink = (int) (since * 14);
            for (int y = 0; y < PaperTrain.SIZE; y++) for (int x = 0; x < PaperTrain.SIZE; x++) {
                if (x < PaperTrain.LEFT + shrink || x > PaperTrain.RIGHT - shrink || y < PaperTrain.TOP + shrink || y > PaperTrain.BOTTOM - shrink * 1.3f) PaperTrain.put(px, x, y, 0);
                else if (((x * 5 + y * 3) % 7) == 0) PaperTrain.blend(px, (x - 31.5f) / 21.5f, (y - 31.5f) / 28.5f, 0x80504838);
            }
            return;
        }
        if (state == LOST) {
            // почернел и сгорел от места искры
            float rr = 0.1f + since * 1.4f;
            for (int y = PaperTrain.TOP; y <= PaperTrain.BOTTOM; y++) for (int x = PaperTrain.LEFT; x <= PaperTrain.RIGHT; x++) {
                float u = (x - 31.5f) / 21.5f - su, v = (y - 31.5f) / 28.5f - sv, d = Mth.sqrt(u * u + v * v) + ((x * 11 + y * 7) % 5) * 0.02f;
                if (d < rr - 0.2f) PaperTrain.put(px, x, y, 0);
                else if (d < rr) PaperTrain.put(px, x, y, 0xFF1C1A18);
            }
            return;
        }
        // искра: белое-голубое мерцание с зубцами
        if (now >= sparkAt && now <= sparkAt + window) {
            float left = 1f - (now - sparkAt) / (float) window;
            for (int i = 0; i < 6; i++) {
                float a = i * Mth.TWO_PI / 6 + now / 60f;
                float len = (0.05f + 0.07f * ((now / 50 + i) % 2)) * (0.6f + left * 0.4f);
                for (int s = 0; s < 4; s++) PaperTrain.blend(px, su + Mth.cos(a) * len * s / 3f, sv + Mth.sin(a) * len * s / 3f * 1.3f, 0xF0DCF0FF);
            }
            PaperTrain.dot(px, su, sv, 0xFFFFFFFF);
            PaperTrain.ring(px, su, sv, radius * (0.5f + left * 0.5f), 0x80A8D8FF);
        }
        if (flashAt >= 0 && now - flashAt < 300) PaperTrain.ring(px, flashHit ? cu : su, flashHit ? cv : sv, 0.08f + (now - flashAt) / 2500f, flashHit ? 0xC04CC864 : 0xC0DC3C3C);
        // чакра: пока клавиша зажата — ярче
        PaperTrain.dot(px, cu, cv, down ? 0xFF4FA8FF : 0x904FA8FF);
    }
}
