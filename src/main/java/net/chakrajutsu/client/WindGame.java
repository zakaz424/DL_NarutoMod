package net.chakrajutsu.client;

import java.util.Random;

import net.chakrajutsu.chakra.ServerConfig;
import net.minecraft.util.Mth;

/**
 * Ветер на листе бумаги (0.9.1.10, автор 01.01: «навестись в точку между двумя потоками, они сходятся и точат друг друга; удача — лист разрезан»).
 * От рук (нижние углы листа) раз в такт идут два потока и сходятся в гуляющей точке. Держи курсор (чакру) на ней и жми клавишу чакры в миг встречи:
 * попадание — разрез сверху вниз растёт; нажал мимо точки или не в миг — промах, край листа надрывается. paperWindHits попаданий — лист разрезан
 * пополам (удача), paperWindMisses промахов — лист вырвало. Такт нажатием пропустить можно — не в счёт. Чем ближе к открытию (k), тем быстрее
 * такт и точка и тем уже окно и круг попадания. Шелест слева и справа сходится к середине (PaperTrain).
 */
final class WindGame implements PaperGame {
    final float k;
    final long start;
    final long beat, meet, window;
    final float radius, w1, w2, p1, p2;
    final int needHits, maxMisses;
    int hits, misses, state = RUNNING;
    long endAt = -1;
    int lastScored = -1;
    final float[] tearV = new float[8];
    final boolean[] tearLeft = new boolean[8];
    long flashAt = -1;
    boolean flashHit;

    WindGame(long seed, float k, long now) {
        Random r = new Random(seed);
        this.k = Mth.clamp(k, 0f, 1f);
        start = now + 1200; // первый такт — через миг, чтобы успеть взглянуть
        beat = (long) Mth.lerp(this.k, 3400f, 2500f);
        meet = beat * 3 / 4;
        window = (long) Mth.lerp(this.k, 260f, 130f);
        radius = Mth.lerp(this.k, 0.22f, 0.12f);
        w1 = Mth.lerp(this.k, 0.35f, 0.7f) + r.nextFloat() * 0.1f;
        w2 = Mth.lerp(this.k, 0.27f, 0.55f) + r.nextFloat() * 0.1f;
        p1 = r.nextFloat() * Mth.TWO_PI;
        p2 = r.nextFloat() * Mth.TWO_PI;
        needHits = ServerConfig.paperWindHits();
        maxMisses = ServerConfig.paperWindMisses();
        for (int i = 0; i < tearV.length; i++) {
            tearV[i] = -0.8f + r.nextFloat() * 1.3f;
            tearLeft[i] = r.nextBoolean();
        }
    }

    /** Где точка встречи в момент t. */
    float pu(long t) {
        float s = (t - start) / 1000f;
        return 0.55f * Mth.sin(w1 * s + p1);
    }

    float pv(long t) {
        float s = (t - start) / 1000f;
        return -0.2f + 0.42f * Mth.sin(w2 * s + p2);
    }

    int cycle(long t) {
        return t < start ? -1 : (int) ((t - start) / beat);
    }

    long meetOf(int c) {
        return start + c * beat + meet;
    }

    @Override
    public void frame(long now, float cu, float cv) {}

    @Override
    public void press(long at, float cu, float cv) {
        if (state != RUNNING || at < start - 200) return;
        int c = Math.max(0, cycle(at));
        // ближайшая встреча: этого такта или следующего (нажал чуть раньше)
        long m = meetOf(c);
        if (at - m > beat / 2) m = meetOf(++c);
        else if (m - at > beat / 2 && c > 0) m = meetOf(--c);
        float du = cu - pu(m), dv = cv - pv(m);
        boolean good = Math.abs(at - m) <= window && du * du + dv * dv <= radius * radius && c != lastScored;
        flashAt = at;
        flashHit = good;
        if (good) {
            lastScored = c;
            if (++hits >= needHits) { state = WON; endAt = at; }
        } else if (++misses >= maxMisses) { state = LOST; endAt = at; }
        PaperTrain.sound(good ? PaperTrain.Cue.HIT : PaperTrain.Cue.MISS);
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
        return "hud.chakrajutsu.paper_wind_hint";
    }

    private int lastCue = -1;

    @Override
    public void paint(int[] px, long now, float cu, float cv) {
        long t = state == RUNNING ? now : endAt;
        int c = cycle(now);
        if (state == RUNNING && c >= 0 && c != lastCue) { lastCue = c; PaperTrain.sound(PaperTrain.Cue.RUSTLE); }
        float since = state == RUNNING ? 0f : Math.min(1f, (now - endAt) / 600f);
        // Разрезанный лист расходится на две половины, вырванный — теряет верхний угол.
        int gap = state == WON ? Math.round(since * 4) : 0;
        PaperTrain.sheet(px, gap, state == LOST ? since : 0f);
        // Разрез сверху вниз.
        float cut = Math.min(1f, hits / (float) needHits);
        int x0 = PaperTrain.x(0f);
        for (int y = PaperTrain.TOP; y < PaperTrain.TOP + Math.round(cut * (PaperTrain.BOTTOM - PaperTrain.TOP)); y++) {
            int jag = ((y * 7) % 5 == 0) ? 1 : 0;
            PaperTrain.put(px, x0 + jag - gap, y, 0xFF5E5A52);
            PaperTrain.put(px, x0 + jag + 1 + gap, y, 0x00000000);
        }
        // Надрывы краёв — по промаху.
        for (int i = 0; i < Math.min(misses, tearV.length); i++) {
            int y = PaperTrain.y(tearV[i]);
            int xe = tearLeft[i] ? PaperTrain.LEFT : PaperTrain.RIGHT;
            for (int d = 0; d < 4; d++) {
                int xx = tearLeft[i] ? xe + d : xe - d;
                PaperTrain.put(px, xx, y + d / 2, 0x00000000);
                PaperTrain.put(px, xx, y + d / 2 + 1, 0xFF8A8474);
            }
        }
        if (state != RUNNING) return;
        // Точка встречи: бледный круг попадания.
        float qu = pu(t), qv = pv(t);
        PaperTrain.ring(px, qu, qv, radius, 0x55708090);
        // Потоки: от рук к точке, фронт доходит до неё к моменту встречи.
        if (c >= 0) {
            long in = (now - start) % beat;
            float s = Math.min(1f, in / (float) meet);
            for (int side = 0; side < 2; side++) {
                float su = side == 0 ? -1f : 1f, sv = 0.9f;
                for (int i = 0; i <= 40; i++) {
                    float f = i / 40f;
                    if (f > s) break;
                    float fade = in > meet ? Math.max(0f, 1f - (in - meet) / 300f) : 1f;
                    int a = (int) ((90 + 165 * (f / Math.max(0.01f, s))) * fade);
                    float wob = 0.04f * Mth.sin(f * 11f + now / 90f + side * 2f);
                    float uu = Mth.lerp(f, su, qu) + wob, vv = Mth.lerp(f, sv, qv) + wob;
                    PaperTrain.blend(px, uu, vv, (a << 24) | 0x3C8CE6);
                    PaperTrain.blend(px, uu + 0.047f, vv, (a / 2 << 24) | 0x6EB4FF); // поток в две точки, чакра голубая, как везде
                }
            }
            if (Math.abs(now - meetOf(c)) < 120) PaperTrain.ring(px, qu, qv, 0.08f, 0xE0FFFFFF);
        }
        // Вспышка нажатия: зелёная — попал, красная — мимо.
        if (flashAt >= 0 && now - flashAt < 250) PaperTrain.ring(px, cu, cv, 0.1f + (now - flashAt) / 2000f, flashHit ? 0xC04CC864 : 0xC0DC3C3C);
        // Курсор — чакра.
        PaperTrain.dot(px, cu, cv, 0xFF4FA8FF);
    }
}
