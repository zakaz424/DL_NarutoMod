package net.chakrajutsu.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Обычный бег ниндзя: верх тела — прямая неподвижная линия, чем быстрее, тем сильнее наклонена; руки прямые позади; работают только ноги,
 * длинным стелющимся шагом. Чистая математика без игры. Свой счёт — как в BijuGait: x влево, y вверх от земли, z вперёд, пиксели;
 * наружу отдаются готовые части модели. Опорная ступня стоит на земле: фаза идёт от пройденного пути.
 */
final class NinjaGait {
    static final int RIGHT = BijuGait.RIGHT, LEFT = BijuGait.LEFT;

    final BijuGait.Part body = new BijuGait.Part();
    final BijuGait.Part[] arms = {new BijuGait.Part(), new BijuGait.Part()}, legs = {new BijuGait.Part(), new BijuGait.Part()};

    /** Длина цикла (два шага) на скорости FULL; какая его доля — опора; где под телом стоит опорная ступня; на сколько поднята пятка в конце толчка. */
    private static final float STRIDE = 84f, DOWN = .185f, UNDER = -2.6f, HEEL = 3f, FULL = 150f;
    /** Шаг короче на медленном беге и не длиннее этого на быстром: дальше ноги просто чаще. */
    private static final float SHORT = .6f, LONG = 1.05f;
    /** Путь ступни в воздухе от таза: доля переноса, вперёд, вверх. Толкнулась — вытянулась назад, потом стелется вперёд. */
    private static final float[][] SWING = {{.2f, -10.8f, 5.6f}, {.45f, -5.5f, 6.3f}, {.68f, 3.5f, 5.2f}, {.87f, 8.6f, 2.4f}};
    /**
     * Наклон (радианы): на лёгком беге (SLOW пикселей в секунду), прибавка на каждый пиксель сверх него, предел. Ниже всего тело ложится только на
     * настоящем пределе бега — 1,6 блока за тик, 512 пикселей в секунду (Бог шиноби, Лошадь с Тигром, ползунок на максимуме, Limbs.runSwift).
     */
    private static final float SLOW = 70f, LEAN = .28f, LEAN_MAX = .68f, LEAN_MORE = (LEAN_MAX - LEAN) / (512f - SLOW);
    private static final float PI2 = (float) (Math.PI * 2);

    /** Пружина приземления: частота и затухание; во что переходит скорость падения (пиксели в секунду) и её предел; ниже этого таз не проседает. */
    private static final float SOFT = 19f, CALM = .72f, SINK = .55f, SINK_MOST = 340f, DEEP = 3.6f;

    private float phase, speed, roll, dip, dipV;
    private boolean fresh = true;

    void reset() {
        fresh = true;
    }

    /** Приземлился на бегу, падая с этой скоростью (пиксели в секунду): ноги пружинят, таз проседает и сразу поднимается, шаг не прерывается. */
    void land(float fall) {
        dipV = Math.max(dipV, SINK * Math.min(fall, SINK_MOST));
    }

    /** Наклон корпуса на скорости v (пиксели в секунду). */
    static float lean(float v) {
        return Math.min(LEAN_MAX, v < SLOW ? LEAN * Math.max(v, 0f) / SLOW : LEAN + (v - SLOW) * LEAN_MORE);
    }

    /** dt — секунды с прошлого кадра, forward — скорость (пиксели в секунду), side — ускорение влево в повороте, tilt — доля наклона (на стене 0), ground — есть опора. */
    void step(float dt, float forward, float side, float tilt, boolean ground) {
        if (fresh) {
            speed = forward;
            roll = phase = 0f;
        }
        fresh = false;
        speed += (forward - speed) * (1f - (float) Math.exp(-dt * 8f));
        roll += (clamp(-side * .0008f, -.25f, .25f) - roll) * (1f - (float) Math.exp(-dt * 6f));
        phase += speed * dt / (STRIDE * size()) * (ground ? 1f : .4f);
        phase -= (float) Math.floor(phase);
        for (float left = dt; left > 0f; left -= .008f) {
            float h = Math.min(left, .008f);
            dipV += (-SOFT * SOFT * dip - 2f * CALM * SOFT * dipV) * h;
            dip = clamp(dip + dipV * h, -1f, DEEP);
        }
        solve(lean(speed) * tilt);
    }

    private float size() {
        return Math.min(LONG, lerp(SHORT, 1f, clamp(speed / FULL, 0f, 1.5f)));
    }

    private void solve(float lean) {
        float c = PI2 * (phase - DOWN / 2f);
        Vector3f hip = new Vector3f(-roll * 3f, 10.4f - .9f * lean - .4f * (float) Math.cos(2f * c) - dip, .6f - 1.6f * lean);
        lean += .035f * Math.max(0f, dip); // корпус чуть подаётся вперёд, руки отстают вверх
        Quaternionf q = BijuGait.euler(lean, 0f, roll * .7f), none = new Quaternionf();
        Vector3f waist = q.transform(new Vector3f(0f, 5f, 0f)).add(hip);
        body.bend = body.wrist = 0f;
        BijuGait.put(body, none, q.transform(new Vector3f(0f, 7f, 0f)).add(waist), new Quaternionf(q));
        // Руки прямые назад на высоте плеч: на лёгком беге чуть ниже, на быстром чуть выше.
        float down = (float) Math.tan(clamp(.2f - .55f * lean - .06f * dip, -.3f, .2f));
        for (int i = 0; i < 2; i++) {
            float s = i == LEFT ? 1f : -1f;
            Vector3f shoulder = q.transform(new Vector3f(5f * s, 5f, 0f)).add(waist);
            Vector3f hand = new Vector3f(s * .2f, -down, -1f).normalize(10.5f).add(shoulder);
            BijuGait.limb(arms[i], none, shoulder, hand, new Vector3f(.7f * s, .7f, .1f), true, .06f, 0f);
            Vector3f thigh = new Vector3f(1.9f * s, 0f, 0f).rotateZ(roll * .7f).add(hip);
            BijuGait.limb(legs[i], none, thigh, foot(i == LEFT ? phase : phase + .5f, 1.9f * s, hip.z), new Vector3f(.08f * s, 0f, 1f), false, 0f, 0f);
        }
    }

    /** Где ступня в доле f цикла. */
    private Vector3f foot(float f, float side, float hip) {
        f -= (float) Math.floor(f);
        float size = size(), half = STRIDE * size * DOWN / 2f;
        if (f < DOWN) {
            float up = clamp((f / DOWN - .5f) * 2f, 0f, 1f);
            up *= up * (3f - 2f * up);
            return new Vector3f(side, HEEL * up * up, UNDER + half - 2f * half * f / DOWN);
        }
        // На краях ступня едет вместе с землёй, между ними плавная кривая через точки SWING.
        float u = (f - DOWN) / (1f - DOWN), far = lerp(.75f, 1f, clamp((size - SHORT) / .4f + .2f, 0f, 1f)), high = lerp(.7f, 1f, clamp(speed / FULL, 0f, 1f));
        int n = SWING.length + 2, i = 0;
        float[][] at = new float[n][];
        at[0] = new float[]{0f, UNDER - half, HEEL};
        at[n - 1] = new float[]{1f, UNDER + half, 0f};
        for (int j = 0; j < SWING.length; j++) at[j + 1] = new float[]{SWING[j][0], hip + SWING[j][1] * far, SWING[j][2] * high};
        while (i < n - 2 && u > at[i + 1][0]) i++;
        float d = at[i + 1][0] - at[i][0], w = (u - at[i][0]) / d, ground = -2f * half / DOWN * (1f - DOWN);
        float[] out = new float[3];
        for (int j = 1; j < 3; j++) {
            float from = i == 0 ? j == 1 ? ground * .6f : HEEL * 3f : slope(at, i, j), to = i == n - 2 ? j == 1 ? ground * .55f : -3f : slope(at, i + 1, j);
            float w2 = w * w, w3 = w2 * w;
            out[j] = (2f * w3 - 3f * w2 + 1f) * at[i][j] + (w3 - 2f * w2 + w) * from * d + (3f * w2 - 2f * w3) * at[i + 1][j] + (w3 - w2) * to * d;
        }
        return new Vector3f(side, Math.max(0f, out[2]), out[1]);
    }

    private static float slope(float[][] at, int i, int j) {
        return (at[i + 1][j] - at[i - 1][j]) / (at[i + 1][0] - at[i - 1][0]);
    }

    private static float lerp(float a, float b, float k) {
        return a + (b - a) * k;
    }

    private static float clamp(float x, float a, float b) {
        return Math.max(a, Math.min(b, x));
    }
}
