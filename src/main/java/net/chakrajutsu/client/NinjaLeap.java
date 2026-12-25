package net.chakrajutsu.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Прыжок на чакре, приземление пружиной и перекат. Чистая математика без игры, счёт как в BijuGait: x влево, y вверх от земли,
 * z вперёд, пиксели; наружу отдаются готовые части модели. Таз ведёт, корпус и руки догоняют его на пружинах.
 */
final class NinjaLeap {
    static final int AIR = 1, LAND = 2, ROLL = 3;

    final BijuGait.Part body = new BijuGait.Part(), head = new BijuGait.Part();
    final BijuGait.Part[] arms = {new BijuGait.Part(), new BijuGait.Part()}, legs = {new BijuGait.Part(), new BijuGait.Part()};
    /** Насколько голова кувыркается вместе с телом (0…1); иначе она смотрит, куда смотрит игрок. */
    float tuck;

    /** Каналы позы: таз, наклоны таза и корпуса, левая и правая рука, левая и правая ступня, кисти, голова (в перекате), наклон всего тела, куда смотрят локти. */
    private static final int HIP = 0, PEL = 3, TORSO = 6, HL = 9, HR = 12, FL = 15, FR = 18, WL = 21, WR = 22, HEAD = 23, TIP = 24, ELBOW = 25, SIZE = 28;
    /** Пружина: частота, затухание, отклик — для таза, его наклона, корпуса, рук. Ступни без пружин. */
    private static final float[][] SPRING = {{7f, .7f, 1f}, {6.5f, .7f, 1f}, {5f, .55f, .8f}, {6f, .55f, .9f}, {6f, .55f, .9f}};
    private static final float[] SPRING_WRIST = {4.5f, .42f, 0f}, SPRING_HEAD = {4f, .48f, .3f};
    private static final float STEP = 1f / 120f, PI2 = (float) (Math.PI * 2);

    /** Толчок одной ногой, колено вверх. */
    private static final float[] UP = {0, 12.3f, .5f, .36f, -.05f, 0, .4f, .04f, 0, 8, 13.5f, -4.5f, -8, 13.5f, -4.5f, 2, .6f, -5.5f, -2.2f, 8.5f, 6, .3f, .3f, 0, -.1f, .5f, -.5f, -.7f};
    /** Верхняя точка: летит на прямой спине, ноги подобраны. */
    private static final float[] TOP = {0, 12, 0, .46f, .03f, .02f, .52f, -.03f, .02f, 12.5f, 19.5f, -3.5f, -12.5f, 18.5f, -4, 2.6f, 5.5f, -6, -2.6f, 7.2f, 3, .2f, .2f, 0, 0, .3f, -.6f, -.6f};
    /** Падает: руки разошлись, ступни ищут землю. */
    private static final float[] DOWN = {0, 12, 0, .22f, .05f, 0, .3f, -.05f, 0, 12, 25, -1.5f, -11.5f, 24.5f, -2.5f, 3, 2.5f, -4.5f, -2.8f, .6f, 4.5f, .5f, .5f, 0, .05f, .6f, -.7f, -.2f};
    /** Приземлился: глубокий присед, рука на земле; потом чуть приподнялся и ждёт. */
    private static final float[] HIT = {0, 5.4f, -2, .85f, -.25f, -.05f, 1.25f, .12f, -.08f, 10, 15, -3.5f, -5.5f, .4f, 8.5f, 4.4f, 0, -6.5f, -3.8f, 0, 4, -.3f, -1.2f, 0, 0, .8f, .4f, -.3f};
    private static final float[] WAIT = {0, 6.3f, -1.8f, .85f, -.25f, -.05f, 1.12f, .12f, -.06f, 10, 14, -3, -5.5f, .4f, 8.5f, 4.4f, 0, -6.5f, -3.8f, 0, 4, -.3f, -1.2f, 0, 0, .8f, .4f, -.3f};
    /** Перекат: нырнул на руки, свернулся, выходит на одно колено. Наклон всего тела считается отдельно. */
    private static final float[] TUCK = {0, 8, -1.5f, 1.15f, 0, .1f, 1.75f, .1f, .12f, 4, 1, 11, -5, 2, 9, 3, 0, -1, -3, 0, -5, -.8f, -.8f, 1.7f, 0, .7f, -.2f, -.5f};
    private static final float[] BALL = {0, 7, -4.5f, 1.75f, 0, .1f, 2.35f, .1f, .1f, 5.4f, 4.4f, 4.5f, -5.4f, 4.4f, 4.5f, 2.6f, 2.2f, -1.5f, -2.6f, 2.2f, -2.5f, .8f, .8f, 2.75f, 0, 1, .2f, 0};
    private static final float[] OUT = {0, 6.6f, -3, .95f, -.1f, 0, 1.3f, .05f, 0, 8, 10, -6, -8, 10, -6, 2.4f, 0, 3.5f, -2.4f, 1.5f, -6.5f, .3f, .3f, .1f, 0, .5f, -.5f, -.7f};
    /** Перекат по секундам: свернулся, начал раскрываться, раскрылся, встал. */
    private static final float ROUND = .14f, OPEN = .22f, RISE = .37f, STAND = .49f, DONE = .57f;
    /** Тело ещё не докрутило столько (радианы), когда начинает раскрываться. */
    private static final float LEFT_OVER = 1.15f;

    private final float[] x = new float[SIZE], y = new float[SIZE], v = new float[SIZE], goal = new float[SIZE];
    private float tilt = 1f, twist, over, ground, from, plant;
    private int kind;
    private boolean fresh = true;

    void reset() {
        fresh = true;
    }

    /**
     * kind — что за движение (0 — закончилось, поза держится, пока её сменяет другая), t — секунды с его начала, rise — вертикальная скорость
     * (пиксели в секунду), ahead — насколько летит лицом вперёд (0…1: прыжок на месте или спиной — тело прямее), side — куда катится
     * относительно взгляда тела (радианы, влево), other — ведёт другая нога.
     */
    void step(float dt, int kind, float t, float rise, float ahead, float side, boolean other) {
        if (kind != 0 && kind != this.kind || kind == ROLL && t < dt) {
            if (kind == ROLL) from = fresh ? .3f : tip();
            else if (this.kind == ROLL) y[TIP] = over = wrap(over);
            this.kind = kind;
        }
        boolean ended = kind == 0;
        if (!ended || this.kind == ROLL) aim(t, rise, other);
        float turned = this.kind == ROLL ? side : 0f, straight = this.kind == AIR ? ahead : 1f;
        if (fresh) {
            System.arraycopy(goal, 0, x, 0, SIZE);
            System.arraycopy(goal, 0, y, 0, SIZE);
            java.util.Arrays.fill(v, 0f);
            tilt = straight;
            twist = turned;
            ground = 0f;
            fresh = false;
        }
        int n = Math.max(1, (int) Math.ceil(Math.min(dt, .1f) / STEP));
        float h = Math.min(dt, .1f) / n;
        for (int i = 0; i < n && h > 0f; i++) spring(h);
        tilt += (straight - tilt) * (1f - (float) Math.exp(-dt * 10f));
        twist += wrap(turned - twist) * (1f - (float) Math.exp(-dt * 14f));
        ground = clamp(ground + (this.kind == ROLL && t < DONE ? dt : -dt) / .07f, 0f, 1f);
        if (this.kind == ROLL) {
            over = lerp(from, PI2 - LEFT_OVER, clamp(t / RISE, 0f, 1f)) + LEFT_OVER * part(t, RISE, DONE);
            tuck = part(t, 0f, .08f) * (1f - part(t, RISE, STAND));
        } else {
            over = y[TIP];
            tuck = 0f;
        }
        solve();
    }

    private float tip() {
        return wrap(kind == ROLL ? over : y[TIP]);
    }

    /** К какой позе тянется тело. */
    private void aim(float t, float rise, boolean other) {
        plant = 0f;
        switch (kind) {
            case AIR -> {
                // Первые мгновения виден толчок, дальше поза идёт от скорости: вверх — вытянут, в верхней точке подобран, вниз — тянется к земле.
                float up = Math.max(part(rise, -15f, 95f), 1f - part(t, .12f, .3f)), down = part(-rise, 85f, 185f) * (1f - up);
                for (int i = 0; i < SIZE; i++) goal[i] = lerp(lerp(TOP[i], DOWN[i], down), UP[i], up);
            }
            case LAND -> {
                mix(HIT, WAIT, part(t, .16f, .4f));
                float breath = part(t, .35f, .5f);
                goal[TORSO] += .03f * breath * (float) Math.sin(t * 9f);
                goal[HIP + 1] += .25f * breath * (float) Math.sin(t * 9f - .6f);
                plant = part(t, .02f, .08f);
            }
            default -> {
                if (t < OPEN) mix(TUCK, BALL, part(t, .06f, ROUND));
                else {
                    mix(BALL, OUT, part(t, RISE, STAND));
                    if (t < RISE) goal[HEAD] = lerp(BALL[HEAD], 1.45f, part(t, OPEN, RISE));
                }
            }
        }
        if (other) mirror();
        if (plant > 0f) goal[(other ? HL : HR) + 1] -= .9f * plant;
        leftHand = other;
    }

    private boolean leftHand;

    private void mix(float[] a, float[] b, float k) {
        for (int i = 0; i < SIZE; i++) goal[i] = lerp(a[i], b[i], k);
    }

    /** Та же поза, но левая сторона меняется с правой. */
    private void mirror() {
        goal[HIP] = -goal[HIP];
        for (int i : new int[]{PEL + 1, PEL + 2, TORSO + 1, TORSO + 2}) goal[i] = -goal[i];
        for (int from : new int[]{HL, FL}) for (int i = 0; i < 3; i++) {
            float left = goal[from + i], sign = i == 0 ? -1f : 1f;
            goal[from + i] = sign * goal[from + 3 + i];
            goal[from + 3 + i] = sign * left;
        }
        float left = goal[WL];
        goal[WL] = goal[WR];
        goal[WR] = left;
    }

    private void spring(float h) {
        for (int i = 0; i < SIZE; i++) {
            float to = goal[i];
            // Ступни и локти без пружин, но и не прыжком: новая поза встаёт за сотую долю секунды.
            if (i >= FL && i < WL || i >= ELBOW) {
                x[i] = to;
                y[i] += (to - y[i]) * (1f - (float) Math.exp(-h * 30f));
                v[i] = 0f;
                continue;
            }
            float[] s = i < FL ? SPRING[i / 3] : i == HEAD ? SPRING_HEAD : i == TIP ? SPRING[1] : SPRING_WRIST;
            float k1 = (float) (s[1] / (Math.PI * s[0])), w = PI2 * s[0], k3 = s[2] * s[1] / w;
            float k2 = Math.max(1f / (w * w), Math.max(h * h / 2f + h * k1 / 2f, h * k1));
            float dx = (to - x[i]) / h;
            x[i] = to;
            y[i] += h * v[i];
            v[i] += h * (to + k3 * dx - y[i] - k1 * v[i]) / k2;
        }
    }

    private Vector3f vec(int ch) {
        return new Vector3f(y[ch], y[ch + 1], y[ch + 2]);
    }

    private void solve() {
        Vector3f hip = vec(HIP);
        Quaternionf pq = BijuGait.euler(y[PEL], y[PEL + 1], y[PEL + 2]), tq = BijuGait.euler(y[TORSO], y[TORSO + 1], y[TORSO + 2]), hips = BijuGait.euler(0f, y[PEL + 1], y[PEL + 2]);
        Quaternionf all = new Quaternionf().rotationY(twist).rotateX(over - (1f - tilt) * y[TORSO] * .9f);
        Vector3f waist = pq.transform(new Vector3f(0f, 5f, 0f)).add(hip);
        body.bend = y[PEL] - y[TORSO];
        body.wrist = head.bend = head.wrist = 0f;
        Vector3f neck = tq.transform(new Vector3f(0f, 7f, 0f)).add(waist);
        BijuGait.put(head, all, new Vector3f(neck), new Quaternionf().rotationX(y[HEAD]));
        BijuGait.put(body, all, neck, new Quaternionf(tq));
        for (int i = 0; i < 2; i++) {
            boolean left = i == BijuGait.LEFT;
            float s = left ? 1f : -1f, flat = left == leftHand ? plant : 0f;
            int hand = left ? HL : HR;
            Vector3f to = vec(hand);
            // Опорная ладонь стоит на земле, а не плавает на пружине.
            to.lerp(new Vector3f(goal[hand], goal[hand + 1], goal[hand + 2]), flat);
            Vector3f shoulder = tq.transform(new Vector3f(5f * s, 5f, 0f)).add(waist), thigh = hips.transform(new Vector3f(1.9f * s, 0f, 0f)).add(hip);
            BijuGait.limb(arms[i], all, shoulder, to, new Vector3f(y[ELBOW] * s, y[ELBOW + 1], y[ELBOW + 2]), true, y[left ? WL : WR], flat);
            BijuGait.limb(legs[i], all, thigh, vec(left ? FL : FR), new Vector3f(.3f * s, 0f, 1f), false, 0f, 0f);
        }
        if (ground <= 0f) return;
        // В перекате тело всё время касается земли самой нижней точкой, какой бы стороной ни повернулось.
        float low = Math.min(Math.min(lowest(body, -4f, 4f, 0f, 12f, 2f, BijuGait.WAIST), lowest(head, -4f, 4f, -8f, 0f, 4f, 99f)),
                Math.min(lowest(arms[0], -3f, 1f, -2f, 10f, 2f, BijuGait.ELBOW), lowest(arms[1], -1f, 3f, -2f, 10f, 2f, BijuGait.ELBOW)));
        for (BijuGait.Part leg : legs) low = Math.min(low, lowest(leg, -2f, 2f, 0f, 12f, 2f, BijuGait.KNEE));
        float down = low * ground;
        body.at.y += down;
        head.at.y += down;
        for (int i = 0; i < 2; i++) {
            arms[i].at.y += down;
            legs[i].at.y += down;
        }
    }

    /** На какой высоте над землёй нижний угол части: коробка x0…x1, y0…y1, ±z, согнутая в суставе joint. */
    static float lowest(BijuGait.Part p, float x0, float x1, float y0, float y1, float z, float joint) {
        float low = 99f;
        Vector3f c = new Vector3f();
        for (int i = 0; i < 8; i++) {
            float at = (i & 2) == 0 ? y0 : y1;
            c.set((i & 1) == 0 ? x0 : x1, at, (i & 4) == 0 ? -z : z);
            if (at > joint) c.sub(0f, joint, 0f).rotateX(p.bend).add(0f, joint, 0f);
            low = Math.min(low, 24f - p.at.y - p.turn.transform(c).y);
        }
        return low;
    }

    /** Плавный ход от 0 до 1, пока t идёт от a до b. */
    private static float part(float t, float a, float b) {
        float k = clamp((t - a) / (b - a), 0f, 1f);
        return k * k * (3f - 2f * k);
    }

    private static float wrap(float a) {
        return a - PI2 * Math.round(a / PI2);
    }

    private static float lerp(float a, float b, float k) {
        return a + (b - a) * k;
    }

    private static float clamp(float x, float a, float b) {
        return Math.max(a, Math.min(b, x));
    }
}
