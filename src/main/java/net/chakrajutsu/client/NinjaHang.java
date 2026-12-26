package net.chakrajutsu.client;

/**
 * Зацеп: повис на краю стены, на одной руке, взбирается, висит под блоком. Чистая математика, счёт как в NinjaLeap: x влево, y вверх от ступней,
 * z вперёд, пиксели. Кисти держатся за точку хвата, тело подстраивается под них.
 */
final class NinjaHang extends NinjaLeap {
    /** Схватился: ноги упёрлись в стену и погасили удар; потом повис, одна нога в стене. */
    private static final float[] CATCH = {0, 12.5f, -5.5f, .25f, 0, 0, .12f, 0, 0, 4.8f, 33, 5, -4.8f, 33, 5, 3, 8.5f, 4.6f, -3, 6, 4.6f, 0, 0, 0, 0, .7f, -.6f, -.35f};
    private static final float[] HOLD = {0, 10.6f, -1.6f, .02f, 0, 0, -.02f, .03f, 0, 4.8f, 33, 5, -4.8f, 33, 5, 2.6f, 3.4f, 4.4f, -2.4f, -.6f, 1.2f, 0, 0, 0, 0, .7f, -.6f, -.35f};
    /** На одной руке (держит правая): тело прямое, как считает HangPose, свободная рука наготове. */
    private static final float[] ONE = {0, 12, 0, 0, 0, 0, 0, 0, 0, 9.5f, 11.5f, 2.5f, -5, 33, 0, 2.2f, -.3f, .8f, -4.2f, 4.5f, -1.5f, .1f, 0, 0, 0, .7f, -.2f, -.6f};
    /** Взбирается: подтянулся, выжался на руках, занёс ногу и сел на краю. */
    private static final float[] PULL = {0, 11, -1.5f, .2f, 0, 0, .3f, 0, 0, 5.5f, 24, 5, -5.5f, 24, 5, 2.6f, 7.5f, 4, -2.4f, 1, 1, 0, 0, 0, 0, .8f, .1f, -.7f};
    private static final float[] PRESS_UP = {0, 11.5f, -3, .75f, 0, 0, 1.05f, 0, 0, 6.5f, 10, 6, -6.5f, 10, 6, 3.4f, 12, 3, -2.2f, 2, -3, 0, 0, 0, 0, .8f, .7f, -.5f};
    private static final float[] MOUNT = {0, 6.2f, -2.5f, .95f, .1f, 0, 1.2f, 0, 0, 7.5f, 6, 5, -6.5f, .6f, 8, 3.4f, 0, 3.5f, -3, 0, -4.5f, 0, -.8f, 0, 0, .8f, .35f, -.4f};
    /** Под блоком: вытянулся на прямых руках. */
    private static final float[] UNDER = {0, 12, 0, .05f, 0, 0, 0, 0, 0, 5, 33.3f, 0, -5, 33.3f, 0, 2, .4f, -1.2f, -2, .9f, .6f, 0, 0, 0, 0, .8f, -.3f, -.4f};
    /** На сколько тело отодвинуто от стены, чтобы между ними поместились колени; как далеко нога достаёт до стены в висе на одной руке. */
    private static final float BACK = 3.4f, BRACE = 6f;
    /** Раскачка под блоком: размах (радианы), как быстро качается и затихает. */
    private static final float SWING = .62f, BEAT = 5.6f, FADE = 1.5f;

    private float back;

    /**
     * under — висит под блоком, t — секунды с хвата, climb — взбирается (0…1; меньше 0 — нет), one — насколько на одной руке (0…1), turn — поворот
     * тела от стены (радианы, вправо — плюс), left — держит левая, grip — высота хвата над ступнями.
     */
    void hang(float dt, boolean under, float t, float climb, float one, float turn, boolean left, float grip) {
        float swing = 0f;
        pin[BijuGait.RIGHT] = pin[BijuGait.LEFT] = 1f;
        if (under) {
            fill(UNDER);
            float calm = (float) Math.exp(-t * FADE);
            swing = -SWING * calm * (float) Math.sin(t * BEAT);
            // Ноги запаздывают за телом.
            float late = -.16f * (float) (Math.exp(-t * 1.1f) * Math.cos(t * BEAT));
            goal[FL + 2] += 13f * late;
            goal[FR + 2] += 10f * late;
            goal[PEL] += .9f * late;
        } else if (climb >= 0f) {
            fill(PULL);
            to(PRESS_UP, part(climb, .3f, .65f));
            to(MOUNT, part(climb, .65f, .97f));
            // Край остаётся на месте, а тело поднимается над ним.
            float up = clamp(climb / .6f, 0f, 1f), free = part(climb, .72f, .9f);
            for (int hand : new int[]{HL, HR}) goal[hand + 1] = lerp(lerp(grip + .8f, .8f, up), goal[hand + 1], free);
            pin[BijuGait.RIGHT] = pin[BijuGait.LEFT] = 1f - free;
        } else {
            fill(CATCH);
            to(HOLD, part(t, .12f, .5f));
            float breath = (float) Math.sin(t * 3.2f);
            goal[HIP + 1] += .22f * breath;
            goal[TORSO] += .02f * breath;
            goal[HL + 1] = goal[HR + 1] = grip + .8f;
            if (one > 0f) {
                float[] pose = left ? mirrored(ONE) : ONE;
                to(pose, one);
                // Нога со стороны держащей руки упёрта в стену, где бы та ни была.
                int foot = left ? FL : FR;
                goal[foot] = lerp(goal[foot], (left ? 1.9f : -1.9f) + BRACE * .7f * (float) Math.sin(turn), one);
                goal[foot + 2] = lerp(goal[foot + 2], BRACE * (float) Math.cos(turn), one);
                pin[left ? BijuGait.RIGHT : BijuGait.LEFT] = 1f - one;
            }
        }
        if (fresh) {
            System.arraycopy(goal, 0, x, 0, SIZE);
            System.arraycopy(goal, 0, y, 0, SIZE);
            java.util.Arrays.fill(v, 0f);
            back = under ? 0f : BACK;
            fresh = false;
        }
        dt = Math.min(dt, .1f);
        int n = Math.max(1, (int) Math.ceil(dt / STEP));
        for (int i = 0; i < n && dt > 0f; i++) spring(dt / n);
        back += ((under ? 0f : BACK * (1f - one)) - back) * (1f - (float) Math.exp(-dt * 14f));
        over = swing;
        solve();
        // Под блоком качается вокруг кистей, а не вокруг середины тела (solve крутит вокруг 12).
        float arm = under ? UNDER[HL + 1] - 12f : 0f;
        org.joml.Vector3f by = new org.joml.Vector3f(0f, arm - arm * (float) Math.cos(swing), -arm * (float) Math.sin(swing) - back);
        move(body, by);
        move(head, by);
        for (int i = 0; i < 2; i++) {
            move(arms[i], by);
            move(legs[i], by);
        }
    }

    private void fill(float[] pose) {
        System.arraycopy(pose, 0, goal, 0, SIZE);
    }

    private void to(float[] pose, float k) {
        for (int i = 0; i < SIZE; i++) goal[i] = lerp(goal[i], pose[i], k);
    }

    /** Та же поза, но держит другая рука. */
    private static float[] mirrored(float[] a) {
        float[] o = a.clone();
        for (int from : new int[]{HL, FL}) for (int i = 0; i < 3; i++) {
            float sign = i == 0 ? -1f : 1f;
            o[from + i] = sign * a[from + 3 + i];
            o[from + 3 + i] = sign * a[from + i];
        }
        o[WL] = a[WR];
        o[WR] = a[WL];
        return o;
    }
}
