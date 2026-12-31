package net.chakrajutsu.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Бросок Итачи в прыжке: переворот вниз головой со скрещёнными у лица руками, волны, обратный переворот и приземление на одну руку.
 * Тело ни на миг не застывает: каждый бросок закручивает его, а эта скрутка и есть замах следующего. Поставлен по кадрам гифки, числа — в
 * пикселях и радианах, x влево, y вверх, z вперёд. Только математика; кто и когда бросает, знает ItachiThrow.
 */
final class ItachiPose {
    /** Куда летит волна: вперёд бросает правая рука, вправо — левая, влево — правая (вниз головой стороны меняются местами), назад — обе. */
    static final int FRONT = 0, RIGHT = 1, LEFT = 2, BACK = 3;

    /** Части тела и то, что с ними делается целиком (центр, сдвиг, нижняя точка). */
    final NinjaLeap parts = new NinjaLeap();

    /** Каналы позы: таз, наклоны таза, корпуса и головы, руки, ступни, куда смотрят локти и колени. */
    private static final int HIP = 0, PEL = 3, TORSO = 6, HEAD = 9, HL = 12, HR = 15, FL = 18, FR = 21, EL = 24, ER = 27, KL = 30, KR = 33, SIZE = 36;
    /** Пружина: частота, затухание, отклик — для таза, его наклона, корпуса, головы, рук. Ступни, локти и колени без пружин. */
    private static final float[][] SPRING = {{7f, .7f, 1f}, {6.5f, .7f, 1f}, {5f, .55f, .8f}, {4f, .48f, .3f}, {6f, .55f, .9f}, {6f, .55f, .9f}};
    private static final float STEP = 1f / 120f, PI = (float) Math.PI, PI2 = PI * 2f;

    /** Стойка с кунаем, с которой всё начинается. */
    private static final float[] READY = {0, 12, 0, 0, -.1f, 0, 0, -.35f, 0, 0, 0, 0, 8, 12, -3, -1.5f, 17, 6.5f, 2.2f, 0, 1.5f, -2.2f, 0, -1.5f, .7f, 0, -.7f, -.9f, -.2f, 0, .25f, 0, 1, -.25f, 0, 1};
    private static final float[] TUCK = {0, 10, -1.5f, .55f, 0, 0, .95f, 0, 0, .6f, 0, 0, 6, 11, -2, -6, 11, -2, 2.4f, 4.5f, -1.5f, -2.4f, 5.5f, 0, .9f, .1f, -.4f, -.9f, .1f, -.4f, .25f, 0, 1, -.25f, 0, 1};
    private static final float[] CROSS = {0, 12, 0, .02f, 0, 0, .06f, 0, 0, .08f, 0, 0, -3.4f, 24.6f, 5.8f, 3.4f, 23.4f, 7, 1.7f, -.3f, -.2f, -2.4f, 1.4f, -1, .9f, -.45f, .1f, -.9f, -.45f, .1f, .1f, 0, 1, -.9f, 0, .5f};
    private static final float[] PART = {0, 12, 0, 0, .18f, .03f, .04f, -.55f, .03f, .1f, .12f, .06f, -3, 18.5f, 6.2f, -12.6f, 22.5f, 3.4f, 1.7f, -.3f, -.3f, -1.7f, 1, -.8f, .9f, -.2f, .3f, -.5f, -.5f, -.6f, .1f, 0, 1, -.9f, 0, .5f};
    private static final float[] RAISE = {0, 12, 0, 0, .1f, -.04f, -.06f, -.75f, .12f, .08f, .1f, .1f, 8.5f, 20.5f, 6, -9.5f, 28, -4.5f, 3, 2.2f, -2.4f, -2.2f, -.2f, -.2f, .9f, -.2f, .2f, -1, -.1f, -.2f, .8f, 0, .6f, -.1f, 0, 1};
    private static final float[] WHIP = {0, 12, 0, -.05f, -.2f, .12f, .12f, .5f, -.1f, .1f, .3f, -.24f, 9.4f, 27, 2, -7.4f, 33.8f, 3.4f, 1, 3.6f, -3.4f, -3.4f, -.4f, .4f, 1, -.1f, -.2f, -.7f, 0, -.5f, 1, 0, .25f, -.1f, 0, 1};
    private static final float[] WHIPPED = {0, 12, 0, -.05f, -.25f, .14f, .18f, .8f, -.16f, .08f, .4f, -.24f, 8.8f, 29.5f, -2.5f, -2.5f, 32.4f, 7.6f, .6f, 3.9f, -3.6f, -3.6f, -.2f, .2f, 1, .1f, -.2f, -.9f, .2f, -.1f, 1, 0, .25f, -.1f, 0, 1};
    private static final float[] LEFT_SWING = {0, 12, 0, 0, .05f, .1f, .12f, -.25f, -.12f, .1f, .65f, -.28f, 13.4f, 30, 5, -4.5f, 31.5f, 3.5f, 1.2f, 3.2f, -3.2f, -3.4f, .8f, -1.4f, .5f, .3f, -.8f, -1, .25f, -.1f, 1, 0, .4f, .2f, 0, 1};
    private static final float[] LEFT_OUT = {0, 12, 0, .02f, .22f, .14f, .02f, -.6f, -.24f, .06f, .55f, -.3f, 16, 22.4f, 3, -6.4f, 32, 1.5f, -.6f, 2.6f, -3.4f, -3.8f, 1.8f, -2.6f, .4f, .3f, -.8f, -1, .2f, 0, 1, 0, .5f, .7f, 0, .7f};
    private static final float[] LEFT_END = {0, 12, 0, .04f, .3f, .18f, -.08f, -.72f, -.3f, .02f, .4f, -.32f, 14.4f, 14.6f, -1.5f, -7, 33, -2, -1.4f, 3, -3.2f, -4.6f, 2.6f, -2.6f, .5f, .4f, -.7f, -1, 0, 0, 1, 0, .4f, 1, 0, .5f};
    private static final float[] RIGHT_SWING = {0, 12, 0, 0, .05f, -.02f, .12f, .2f, .06f, .08f, -.3f, .1f, 10.5f, 29.5f, 4, -12.6f, 30.4f, 5, -2.4f, 4.2f, -2.6f, -6, 3.6f, -2, .9f, .2f, -.3f, -.5f, .3f, -.8f, 1, 0, .4f, 1, 0, .4f};
    private static final float[] RIGHT_OUT = {0, 12, 0, 0, -.12f, -.08f, .05f, .5f, .2f, .05f, -.4f, .22f, 7.4f, 32, 1, -16, 23.5f, 3, -4, 5.6f, -2, -7.4f, 5.2f, -1.4f, 1, .2f, 0, -.4f, .3f, -.8f, 1, 0, .3f, 1, 0, .3f};
    private static final float[] RIGHT_END = {0, 12, 0, .05f, -.18f, -.12f, 0, .68f, .27f, .05f, -.3f, .26f, 5.5f, 33, 0, -15, 17, .5f, -4.6f, 6, -1.8f, -7.6f, 5.8f, -1, 1, .2f, 0, -.5f, .4f, -.7f, 1, 0, .3f, 1, 0, .3f};
    private static final float[] CURL = {0, 11.4f, -1, .35f, -.2f, 0, .72f, -.5f, 0, .75f, -.2f, 0, -1, 20.5f, 9.5f, 2.5f, 24, 9, -1, 7, -3.2f, -4.6f, 6.6f, -2.6f, .9f, -.2f, .2f, -.9f, -.2f, .2f, .1f, 0, 1, -.1f, 0, 1};
    private static final float[] COCK = {0, 11.4f, .6f, -.18f, 0, 0, -.38f, 0, 0, -.1f, 0, 0, 5.5f, 29.5f, -7, -5.5f, 29.5f, -7, 2.6f, 7.4f, .5f, -2.4f, 6.2f, -3.6f, .8f, .7f, .3f, -.8f, .7f, .3f, .1f, 0, 1, -.1f, 0, 1};
    private static final float[] BOTH = {0, 12, 0, .1f, -.12f, 0, .38f, .12f, 0, -.22f, 0, 0, 6.4f, 32, 9, -6.4f, 31.4f, 9.4f, 3, 4.2f, 4.8f, -3.2f, -.3f, -4.4f, .7f, 0, -.7f, -.7f, 0, -.7f, .1f, 0, 1, -.1f, 0, 1};
    private static final float[] BOTH_END = {0, 12, 0, .1f, -.12f, 0, .5f, .18f, 0, -.22f, 0, 0, 6.6f, 31, 10.5f, -6.6f, 30, 11, 3, 4.2f, 4.8f, -3.2f, -.3f, -4.4f, .7f, 0, -.7f, -.7f, 0, -.7f, .1f, 0, 1, -.1f, 0, 1};
    private static final float[] SPREAD = {0, 12, 0, .2f, 0, .05f, .35f, .1f, .1f, .35f, 0, 0, 14.5f, 25, 4, -14.5f, 19.5f, 4, 2.8f, 5.5f, -1, -2.8f, 3, -4, .3f, .8f, -.4f, -.3f, .8f, -.4f, .1f, 0, 1, -.1f, 0, 1};
    private static final float[] FALL = {0, 10, -1.5f, .6f, 0, 0, .85f, 0, 0, .45f, 0, 0, 15, 17.5f, 3, -15, 15.5f, 5, 2.4f, -1, 1, -2.8f, 5, -3, .3f, .8f, -.4f, -.3f, .8f, -.4f, .1f, 0, 1, -.1f, 0, 1};
    private static final float[] LAND = {0, 4.4f, -3, .95f, -.12f, 0, 1.25f, -.14f, -.06f, 1.1f, 0, 0, 14, 3.2f, 5.5f, -7, .6f, 14, 4.2f, 0, 2.5f, -3.2f, .4f, -8.5f, .7f, .7f, -.3f, -.7f, .6f, -.3f, .45f, .2f, 1, -.35f, -.3f, 1};
    private static final float[] LANDED = {0, 5, -3, .95f, -.12f, 0, 1.15f, -.14f, -.06f, 1, 0, 0, 14, 3.2f, 5.5f, -7, .6f, 14, 4.2f, 0, 2.5f, -3.2f, .4f, -8.5f, .7f, .7f, -.3f, -.7f, .6f, -.3f, .45f, .2f, 1, -.35f, -.3f, 1};
    private static final float[] LOOK = {0, 5, -3, .95f, -.12f, 0, 1.05f, -.12f, -.05f, -.1f, .05f, 0, 14, 3.2f, 5.5f, -7, .6f, 14, 4.2f, 0, 2.5f, -3.2f, .4f, -8.5f, .7f, .7f, -.3f, -.7f, .6f, -.3f, .45f, .2f, 1, -.35f, -.3f, 1};

    /** Сколько секунд от начала переворота до скрещённых рук; за сколько до вылета волны начинается её замах. */
    private static final float CROSSED = .26f, WIND_UP = .16f;
    /** После последней волны: руки в стороны, переворот на ноги. */
    private static final float OPENS = .2f, FALLS = .42f, UPRIGHT = .59f;
    /** Приземление: ложится на руку, приподнимается, поднимает голову, конец. */
    private static final float HIT = .04f, STAYS = .22f, RISES = .45f, LOOKS = .6f, ENDS = .78f;

    /** Кривая: время и значение; ключи идут по порядку, лишние отбрасываются. */
    private static final class Curve {
        final java.util.List<float[]> keys = new java.util.ArrayList<>();
        final java.util.List<Float> at = new java.util.ArrayList<>();

        /** Ключ позже времени t уже не нужен: новое движение начинается раньше, чем кончилось прежнее. */
        Curve key(float t, float... v) {
            while (!at.isEmpty() && at.get(at.size() - 1) > t - .015f) {
                at.remove(at.size() - 1);
                keys.remove(keys.size() - 1);
            }
            at.add(t);
            keys.add(v);
            return this;
        }

        float get(float t) {
            float[] o = new float[1];
            get(t, o);
            return o[0];
        }

        /** Гладко проходит через ключи без остановок в них. */
        void get(float t, float[] out) {
            int n = keys.size(), i = 0;
            if (n == 1 || t <= at.get(0)) {
                System.arraycopy(keys.get(0), 0, out, 0, out.length);
                return;
            }
            while (i < n - 2 && t >= at.get(i + 1)) i++;
            float t0 = at.get(i), t1 = at.get(i + 1), h = t1 - t0, s = NinjaLeap.clamp((t - t0) / h, 0f, 1f), s2 = s * s, s3 = s2 * s;
            float[] a = keys.get(i), b = keys.get(i + 1), p = keys.get(Math.max(0, i - 1)), q = keys.get(Math.min(n - 1, i + 2));
            for (int c = 0; c < out.length; c++) {
                float most = 3f * Math.abs(b[c] - a[c]) + (out.length > 1 ? .6f : 0f);
                float in = i == 0 ? 0f : NinjaLeap.clamp((b[c] - p[c]) / (t1 - at.get(i - 1)) * h, -most, most);
                float go = i >= n - 2 ? 0f : NinjaLeap.clamp((q[c] - a[c]) / (at.get(i + 2) - t0) * h, -most, most);
                out[c] = (2f * s3 - 3f * s2 + 1f) * a[c] + (s3 - 2f * s2 + s) * in + (3f * s2 - 2f * s3) * b[c] + (s3 - s2) * go;
            }
        }
    }

    private Curve pose, tip, spin, roll, aim;
    private final float[] goal = new float[SIZE], x = new float[SIZE], y = new float[SIZE], v = new float[SIZE];
    private float time, landed, left, inverted, ground, turned, whirled, leaned, faced;
    private final Vector3f center = new Vector3f();
    private boolean fresh;
    private float[] due = {};
    private int[] kinds = {}, yaws = {};

    /** Начался переворот; upside — насколько он уже перевёрнут прежней стойкой (0…1). */
    void start(float upside) {
        inverted = upside;
        time = 0f;
        landed = left = -1f;
        due = new float[0];
        fresh = true;
        build();
    }

    /** План волн: через сколько секунд от начала переворота вылетает каждая и куда (градусы от взгляда тела, вправо — плюс). */
    void plan(float[] due, int[] yaws) {
        this.due = due;
        this.yaws = yaws;
        kinds = new int[yaws.length];
        for (int i = 0; i < kinds.length; i++) kinds[i] = Math.abs(yaws[i]) <= 45 ? FRONT : Math.abs(yaws[i]) > 135 ? BACK : yaws[i] > 0 ? RIGHT : LEFT;
        if (landed < 0f && left < 0f) build();
    }

    /** Цель сдвинулась: тот же взмах доворачивается за ней. */
    void aimAt(int wave, int yaw) {
        if (wave >= yaws.length || yaws[wave] == yaw) return;
        yaws[wave] = yaw;
        if (landed < 0f && left < 0f) build();
    }

    int kind(int wave) {
        return kinds[wave];
    }

    /** Приземлился: переворачивается на ноги, если ещё не успел, и ложится на руку. */
    void land() {
        if (landed >= 0f) return;
        landed = time;
        float t = time;
        pose = new Curve().key(t - .02f, y.clone()).key(t + HIT, LAND).key(t + STAYS, LAND).key(t + RISES, LANDED).key(t + LOOKS, LANDED).key(t + ENDS, LOOK).key(t + 9f, LOOK);
        stand(t, .1f);
    }

    /** Бросок оборван или так и не начался: выпрямляется и падает как обычно. */
    void leave() {
        if (landed >= 0f || left >= 0f) return;
        left = time;
        float t = time;
        pose = new Curve().key(t - .02f, y.clone()).key(t + .12f, SPREAD).key(t + .28f, FALL).key(t + 9f, FALL);
        stand(t, .28f);
    }

    /** Больше показывать нечего: дальше тело ведут обычные позы. */
    boolean done() {
        return landed >= 0f ? time > landed + ENDS : left >= 0f && time > left + .3f;
    }

    /** Секунд после приземления, −1 — ещё летит. */
    float sinceLand() {
        return landed < 0f ? -1f : time - landed;
    }

    /** Все волны ушли или бросок кончился. */
    boolean spent() {
        return landed >= 0f || left >= 0f || due.length > 0 && time > due[due.length - 1];
    }

    /** На ноги ближайшим путём за take секунд. */
    private void stand(float t, float take) {
        tip = new Curve().key(t - .02f, turned).key(t + take, turned < 1.2f ? 0f : PI2 * Math.max(1, Math.round((turned + .3f) / PI2)));
        spin = new Curve().key(t - .02f, whirled).key(t + take, turned < 1.2f ? 0f : PI2 * Math.round((whirled + .3f) / PI2));
        roll = new Curve().key(t - .02f, leaned).key(t + take, 0f);
        aim = new Curve().key(t - .02f, faced).key(t + take, 0f);
    }

    private void build() {
        pose = new Curve().key(0f, READY).key(.11f, TUCK).key(CROSSED, CROSS);
        tip = new Curve().key(0f, 0f).key(.12f, .42f * PI).key(.32f, PI);
        spin = new Curve().key(0f, 0f).key(.17f, .5f * PI).key(.32f, PI);
        roll = new Curve().key(0f, 0f).key(.3f, 0f);
        aim = new Curve().key(0f, 0f);
        float base = PI;
        int before = -1;
        for (int i = 0; i < due.length; i++) {
            float t = due[i];
            int kind = kinds[i];
            if (i == 0) {
                float still = Math.max(CROSSED + .03f, t - WIND_UP);
                pose.key(still, CROSS);
                tip.key(still, PI);
                spin.key(still, PI);
                roll.key(still, 0f);
            }
            if (kind != BACK && before == BACK) {
                // Лежал после броска назад: снова падает головой вниз и докручивается лицом вперёд.
                tip.key(t - .04f, PI);
                base += PI;
            }
            switch (kind) {
                case FRONT -> {
                    if (before < 0) pose.key(t - .09f, PART);
                    pose.key(t - .035f, RAISE).key(t + .02f, WHIP).key(t + .09f, WHIPPED);
                    spin.key(t - .05f, base - .07f * PI).key(t + .06f, base + .08f * PI);
                    roll.key(t + .04f, -.2f);
                }
                case RIGHT -> {
                    if (before != FRONT && before != LEFT) pose.key(t - .07f, WHIPPED);
                    pose.key(t + .01f, LEFT_SWING).key(t + .06f, LEFT_OUT).key(t + .14f, LEFT_END);
                    spin.key(t + .12f, base - .1f * PI);
                    roll.key(t + .02f, -.08f).key(t + .13f, -.16f);
                }
                case LEFT -> {
                    if (before != RIGHT) pose.key(t - .07f, LEFT_END);
                    pose.key(t + .01f, RIGHT_SWING).key(t + .06f, RIGHT_OUT).key(t + .12f, RIGHT_END);
                    spin.key(t + .1f, base + .1f * PI);
                    roll.key(t + .02f, .04f).key(t + .12f, .14f);
                }
                default -> {
                    pose.key(t - .09f, CURL).key(t - .035f, COCK).key(t + .015f, BOTH).key(t + .09f, BOTH_END);
                    if (before != BACK) base += PI;
                    tip.key(t - .13f, 1.02f * PI).key(t - .03f, 1.3f * PI).key(t + .03f, 1.46f * PI).key(t + .1f, 1.5f * PI);
                    spin.key(t - .04f, base).key(t + .1f, base);
                    roll.key(t - .05f, 0f);
                }
            }
            aim.key(t - .02f, off(kind, yaws[i])).key(t + .05f, off(kind, yaws[i]));
            before = kind;
        }
        if (due.length > 0) {
            float t = due[due.length - 1];
            pose.key(t + OPENS, SPREAD).key(t + FALLS, FALL).key(t + 99f, FALL);
            tip.key(t + FALLS + .03f, 1.96f * PI).key(t + UPRIGHT, PI2).key(t + 99f, PI2);
            float end = before == BACK ? base : base + PI;
            spin.key(t + FALLS, end).key(t + 99f, end);
            roll.key(t + FALLS, 0f).key(t + 99f, 0f);
            aim.key(t + FALLS, 0f).key(t + 99f, 0f);
        }
    }

    /** На сколько довернуться к цели от направления, для которого поставлен взмах (радианы, влево). */
    private static float off(int kind, int yaw) {
        int from = kind == FRONT ? 0 : kind == RIGHT ? 90 : kind == LEFT ? -90 : yaw > 0 ? 180 : -180;
        return -(yaw - from) * PI / 180f * .8f;
    }

    /** t — секунды от начала переворота. */
    void step(float t) {
        float dt = NinjaLeap.clamp(t - time, 0f, .1f);
        time = Math.max(time, t);
        pose.get(time, goal);
        if (fresh) {
            System.arraycopy(goal, 0, x, 0, SIZE);
            System.arraycopy(goal, 0, y, 0, SIZE);
            java.util.Arrays.fill(v, 0f);
            ground = 0f;
        }
        int n = Math.max(1, (int) Math.ceil(dt / STEP));
        for (int i = 0; i < n && dt > 0f; i++) spring(dt / n);
        turned = tip.get(time);
        whirled = spin.get(time);
        leaned = roll.get(time);
        faced = aim.get(time);
        // Стойка с кунаем переворачивает набок через плечо: перевернулся ею раньше — отсюда и продолжает.
        Quaternionf all = new Quaternionf().rotationY(faced).rotateX(turned).rotateY(whirled).rotateZ(leaned);
        float mine = inverted <= 0f ? 1f : NinjaLeap.part(time, 0f, .3f);
        if (mine < 1f) all = new Quaternionf().rotationZ(PI * inverted).slerp(all, mine);
        solve(all);
        if (fresh) {
            solve(new Quaternionf());
            center.set(parts.middle());
            solve(all);
        }
        fresh = false;
        // В полёте центр тела остаётся на месте, на земле тело лежит нижней точкой.
        ground = landed < 0f ? 0f : NinjaLeap.clamp(ground + dt / .07f, 0f, 1f);
        Vector3f by = new Vector3f(center).sub(parts.middle()).mul(1f - ground);
        by.y += -parts.low() * ground;
        parts.shift(by);
    }

    private void solve(Quaternionf all) {
        Vector3f hip = vec(HIP);
        Quaternionf pq = turn(PEL), tq = turn(TORSO), hips = BijuGait.euler(0f, y[PEL + 1], y[PEL + 2]);
        Vector3f waist = pq.transform(new Vector3f(0f, 5f, 0f)).add(hip), neck = tq.transform(new Vector3f(0f, 7f, 0f)).add(waist);
        parts.body.bend = y[PEL] - y[TORSO];
        BijuGait.put(parts.head, all, new Vector3f(neck), turn(HEAD));
        BijuGait.put(parts.body, all, neck, new Quaternionf(tq));
        // Руки бьют по точке, а не плавают за ней: пружина видна только наполовину.
        float hold = NinjaLeap.part(time, 0f, .2f) * .6f;
        for (int i = 0; i < 2; i++) {
            boolean left = i == BijuGait.LEFT;
            float s = left ? 1f : -1f;
            int hand = left ? HL : HR;
            Vector3f to = vec(hand).lerp(new Vector3f(goal[hand], goal[hand + 1], goal[hand + 2]), hold);
            Vector3f shoulder = tq.transform(new Vector3f(5f * s, 5f, 0f)).add(waist), thigh = hips.transform(new Vector3f(1.9f * s, 0f, 0f)).add(hip);
            BijuGait.limb(parts.arms[i], all, shoulder, to, vec(left ? EL : ER), true, 0f, 0f);
            BijuGait.limb(parts.legs[i], all, thigh, vec(left ? FL : FR), vec(left ? KL : KR), false, 0f, 0f);
        }
    }

    private void spring(float h) {
        for (int i = 0; i < SIZE; i++) {
            float to = goal[i];
            if (i >= FL) {
                x[i] = y[i] = to;
                continue;
            }
            float[] s = SPRING[i / 3];
            float k1 = s[1] / (PI * s[0]), w = PI2 * s[0], k3 = s[2] * s[1] / w;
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

    private Quaternionf turn(int ch) {
        return BijuGait.euler(y[ch], y[ch + 1], y[ch + 2]);
    }
}
