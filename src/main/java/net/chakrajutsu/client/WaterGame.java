package net.chakrajutsu.client;

import java.util.Random;

import net.chakrajutsu.chakra.ServerConfig;
import net.minecraft.util.Mth;

/**
 * Вода на листе бумаги (0.9.1.10, автор 01.01: «мокрое пятно из руки в руку; быстро — высохло, медленно — порвался»). Зажав клавишу чакры, ведёшь
 * мокрое пятно мышью от одной руки (край листа) к другой и обратно; paperWaterPasses проходов — лист промок весь (удача). Слишком быстро — пятно
 * светлеет и сохнет; отпустил клавишу — тоже сохнет; высохло совсем — провал. Слишком медленно или стоишь на месте — бумага раскисает и рвётся по
 * краям; порвалась — провал. Чем ближе к открытию (k), тем уже полоса «в самый раз».
 */
final class WaterGame implements PaperGame {
    final float k, vMin, vMax;
    final int needPasses;
    int passes, state = RUNNING;
    long endAt = -1, last = -1;
    float su, sv, dry, soak; // пятно, насколько высохло и насколько раскисло (0…1)
    int goal = 1; // к какому краю сейчас (1 — правый, −1 — левый)
    boolean down;
    float lastCu = Float.NaN, lastCv, spd;
    final float[] trail = new float[40];
    int trailN;

    WaterGame(long seed, float k, long now) {
        Random r = new Random(seed);
        this.k = Mth.clamp(k, 0f, 1f);
        vMin = Mth.lerp(this.k, 0.08f, 0.14f) + r.nextFloat() * 0.01f; // край за ~5…12 с: лист ~40 с
        vMax = Mth.lerp(this.k, 0.42f, 0.28f);
        needPasses = ServerConfig.paperWaterPasses();
        su = -0.8f;
        sv = 0.1f;
    }

    @Override
    public void hold(long now, boolean down) {
        this.down = down;
    }

    @Override
    public void frame(long now, float cu, float cv) {
        if (state != RUNNING) { last = now; return; }
        float dt = last < 0 ? 0f : Math.min(0.1f, (now - last) / 1000f);
        last = now;
        if (dt <= 0f) { lastCu = cu; lastCv = cv; return; }
        float inst = Float.isNaN(lastCu) ? 0f : Mth.sqrt((cu - lastCu) * (cu - lastCu) + (cv - lastCv) * (cv - lastCv)) / dt;
        spd += (inst - spd) * Math.min(1f, dt * 3f); // скорость за ~0,3 с: мышь шлёт движение не каждый кадр
        float speed = spd;
        lastCu = cu;
        lastCv = cv;
        if (!down) { dry += dt * 0.25f; soak = Math.max(0f, soak - dt * 0.1f); }
        else {
            // пятно тянется за мышью, но с вязкостью воды
            su += (cu - su) * Math.min(1f, dt * 10f);
            sv += (cv - sv) * Math.min(1f, dt * 10f);
            if (speed > vMax) dry += dt * (speed - vMax) * 0.9f;
            else dry = Math.max(0f, dry - dt * 0.35f);
            if (speed < vMin) soak += dt * (vMin - speed) / vMin * 0.22f;
            else soak = Math.max(0f, soak - dt * 0.08f);
            if (goal > 0 ? su > 0.78f : su < -0.78f) {
                passes++;
                goal = -goal;
                PaperTrain.sound(PaperTrain.Cue.SLOSH);
                if (passes >= needPasses) { state = WON; endAt = now; }
            }
            if (trailN < trail.length) trail[trailN++] = su; else { System.arraycopy(trail, 1, trail, 0, trail.length - 1); trail[trail.length - 1] = su; }
        }
        if (dry >= 1f || soak >= 1f) { state = LOST; endAt = now; PaperTrain.sound(PaperTrain.Cue.MISS); }
    }

    @Override
    public void press(long at, float cu, float cv) {}

    @Override
    public int state() {
        return state;
    }

    @Override
    public int hits() {
        return passes;
    }

    @Override
    public String hintKey() {
        return "hud.chakrajutsu.paper_water_hint";
    }

    @Override
    public void paint(int[] px, long now, float cu, float cv) {
        float since = state == RUNNING ? 0f : Math.min(1f, (now - endAt) / 700f);
        boolean torn = state == LOST && soak >= 1f;
        PaperTrain.sheet(px, 0, 0f);
        // сколько проходов — лист темнеет полосой снизу вверх; удача — промок весь
        float wet = state == WON ? 1f : passes / (float) needPasses;
        for (int y = PaperTrain.TOP; y <= PaperTrain.BOTTOM; y++) {
            float fy = (PaperTrain.BOTTOM - y) / (float) (PaperTrain.BOTTOM - PaperTrain.TOP);
            if (fy > wet) continue;
            for (int x = PaperTrain.LEFT; x <= PaperTrain.RIGHT; x++) PaperTrain.blend(px, (x - 31.5f) / 21.5f, (y - 31.5f) / 28.5f, 0x55607890);
        }
        // раскисшие края
        int bites = (int) (soak * 8) + (torn ? 6 : 0);
        for (int i = 0; i < bites; i++) {
            int y = PaperTrain.TOP + 4 + (i * 13) % (PaperTrain.BOTTOM - PaperTrain.TOP - 8);
            boolean left = i % 2 == 0;
            for (int d = 0; d < 2 + i % 3; d++) PaperTrain.put(px, left ? PaperTrain.LEFT + d : PaperTrain.RIGHT - d, y + d % 2, 0);
        }
        if (torn && since > 0f) for (int y = 30; y < 34; y++) for (int x = PaperTrain.LEFT; x < PaperTrain.LEFT + (int) (since * 40); x++) PaperTrain.put(px, x, y + ((x * 7) % 3) - 1, 0);
        if (state == RUNNING || !torn) {
            // пятно: синее, светлеет, когда сохнет
            float r = 0.16f;
            int a = (int) (200 * (1f - dry * 0.85f));
            for (int dy = -6; dy <= 6; dy++) for (int dx = -5; dx <= 5; dx++) {
                float u = su + dx / 21.5f, v = sv + dy / 28.5f;
                float dd = (dx * dx) / 25f + (dy * dy) / 36f;
                if (dd <= 1f && state != WON) PaperTrain.blend(px, u, v, (Math.max(0, (int) (a * (1f - dd * 0.6f))) << 24) | 0x3C78C8);
            }
            // края «руки»: куда вести
            int gx = goal > 0 ? PaperTrain.RIGHT - 1 : PaperTrain.LEFT + 1;
            if (state == RUNNING) for (int y = 24; y < 40; y += 2) PaperTrain.put(px, gx, y, 0xA04FA8FF);
        }
        if (state == RUNNING) PaperTrain.dot(px, cu, cv, 0xFF4FA8FF);
    }
}
