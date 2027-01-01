package net.chakrajutsu.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Силуэты печатей (автор, 29–30.12): у каждой печати своя высота рук и свои локти. Чистая математика без игры, счёт как в BijuGait:
 * x влево, y вверх от земли, z вперёд, пиксели; плечи в (±5, 22, 0). Кисть — один кубик, как у модели: пальцев и новых костей нет.
 * Между печатями — рывок в три кадра и удар ладоней, без плавных дуг.
 */
final class SealPose {
    static final int RIGHT = 0, LEFT = 1;
    /** Номер позы «руки висят»; остальные — как у HandAnimation.POSES. */
    static final int DOWN = 18;
    /** Правая рука у рта: выдувает огонь; левая отведена вниз и назад. */
    static final int MOUTH = 19;
    /** Плечо и предплечье до запястья; кисть дальше запястья. */
    private static final float UPPER = 4f, FORE = 3f, PALM = 3f;
    /** Секунд: рывок из печати в печать, из стойки в первую печать, обратно. */
    static final float MOVE = .055f, FIRST = .11f, BACK = .12f, LIPS = .09f;

    /** Запястье, поворот кисти (x, y, z, w; y — к пальцам), куда смотрит локоть: правая рука, потом левая. */
    private static final float[][] POSE = {
            {-1.029f, 16.212f, 4.794f, .541f, .596f, -.08f, .588f, -.874f, -.259f, .411f,
                    3.18f, 21.984f, 5.2f, .5f, -.5f, .5f, .5f, .68f, .693f, .24f}, // rat
            {-3.474f, 21.937f, 5.2f, .707f, .707f, 0, 0, -.689f, .694f, .21f,
                    1.13f, 16.436f, 5.13f, -.398f, .863f, .31f, 0, .877f, -.447f, .176f}, // ox
            {-2.564f, 20.502f, 5.581f, .175f, .698f, .037f, .693f, -.377f, -.922f, -.083f,
                    2.564f, 20.698f, 5.619f, .175f, -.698f, -.037f, .693f, .427f, -.904f, -.024f}, // tiger
            {-1.4f, 21.6f, 5, .512f, .487f, -.487f, .512f, -.646f, .567f, .511f,
                    1.4f, 16.5f, 5, -.487f, .512f, .512f, .487f, .899f, -.298f, .32f}, // hare
            {-3.1f, 18, 5, .707f, .707f, 0, 0, -.959f, -.171f, .227f,
                    3.1f, 18, 5, -.707f, .707f, 0, 0, .959f, -.171f, .227f}, // dragon
            {-2.381f, 16.214f, 4.635f, .455f, .593f, .378f, .546f, -.767f, -.575f, -.285f,
                    2.381f, 16.186f, 4.565f, .455f, -.593f, -.378f, .546f, .768f, -.572f, -.288f}, // snake
            {-3.523f, 19.505f, 4.9f, .44f, .898f, 0, 0, -.836f, -.549f, -.027f,
                    3.523f, 19.695f, 4.9f, -.44f, .898f, 0, 0, .87f, -.491f, .031f}, // horse
            {-2.217f, 17.024f, 5.324f, .48f, .623f, .083f, .612f, -.845f, -.532f, -.056f,
                    2.217f, 20.226f, 5.276f, .158f, -.7f, -.016f, .697f, .499f, -.866f, -.028f}, // ram
            {-2.4f, 21.975f, 5, -.5f, -.5f, .5f, -.5f, -.622f, .711f, .327f,
                    2.4f, 17.975f, 5, -.5f, .5f, .5f, .5f, .922f, -.315f, .226f}, // monkey
            {-3.9f, 18.4f, 5.2f, .399f, .601f, -.144f, .678f, -.676f, -.665f, -.317f,
                    3.9f, 18.4f, 5.2f, .399f, -.601f, .144f, .678f, .676f, -.665f, -.317f}, // bird
            {-2.6f, 16.3f, 4.9f, .707f, .707f, 0, 0, -.952f, -.244f, .183f,
                    2.6f, 20.4f, 4.9f, .5f, -.5f, .5f, .5f, .614f, .61f, .5f}, // dog
            {-2.05f, 20.6f, 4.7f, 1, 0, 0, .025f, -.436f, .75f, .497f,
                    2.05f, 20.6f, 4.7f, 1, 0, 0, .025f, .436f, .75f, .497f}, // boar
            {-3.6f, 18.4f, 5.6f, .387f, .637f, .115f, .657f, -.308f, -.834f, -.459f,
                    3.6f, 18.4f, 5.6f, .387f, -.637f, -.115f, .657f, .308f, -.834f, -.459f}, // raised
            {-3.005f, 19.377f, 5.531f, .351f, .664f, .073f, .657f, -.587f, -.793f, -.164f,
                    3.005f, 18.623f, 5.269f, .351f, -.664f, -.073f, .657f, .315f, -.849f, -.425f}, // conc
            {-3.6f, 18.4f, 5.6f, .387f, .637f, .115f, .657f, -.308f, -.834f, -.459f,
                    3.6f, 18.4f, 5.6f, .387f, -.637f, -.115f, .657f, .308f, -.834f, -.459f}, // raised
            {-3.6f, 18.4f, 5.6f, .387f, .637f, .115f, .657f, -.308f, -.834f, -.459f,
                    3.6f, 18.4f, 5.6f, .387f, -.637f, -.115f, .657f, .308f, -.834f, -.459f}, // raised
            {-2.9f, 19.6f, 5.2f, .163f, .696f, .045f, .698f, -.255f, -.913f, -.318f,
                    2.9f, 19.6f, 5.2f, .163f, -.696f, -.045f, .698f, .255f, -.913f, -.318f}, // confront
            {-3.214f, 19.943f, 8.052f, .284f, .942f, .173f, .041f, -.484f, -.868f, -.114f,
                    1.7f, 18.2f, 4.174f, -.393f, .911f, .122f, -.029f, .795f, -.602f, .081f}, // cross
            {-6, 14.9f, 0, .707f, 0, .707f, 0, -.2f, 0, -1,
                    6, 14.9f, 0, -.707f, 0, .707f, 0, .2f, 0, -1}, // down
            {-4.6f, 24.4f, 6.3f, .441f, .859f, -.108f, .234f, -.85f, -.8f, .1f,
                    6.1f, 14.3f, -1.6f, -.669f, -.146f, .725f, .066f, .5f, -.1f, -1}, // mouth
    };
    private static final float[][] EYE = {
            {-.569f, 16.873f, 5.132f, .035f, .707f, 0, .706f, -.822f, -.544f, .167f,
                    3.01f, 21.944f, 5.2f, .5f, -.5f, .5f, .5f, .671f, .692f, .264f}, // rat
            {-3, 21.903f, 5.2f, .707f, .707f, 0, 0, -.67f, .691f, .27f,
                    .606f, 16.904f, 5.193f, 0, 1, 0, 0, .805f, -.584f, .108f}, // ox
            {-2.059f, 20.6f, 5.6f, .042f, .707f, .028f, .706f, -.532f, -.844f, .068f,
                    2.059f, 20.6f, 5.6f, .042f, -.707f, -.028f, .706f, .532f, -.844f, .068f}, // tiger
            {-1.4f, 21.6f, 5, .512f, .487f, -.487f, .512f, -.646f, .567f, .511f,
                    1.4f, 16.5f, 5, -.487f, .512f, .512f, .487f, .899f, -.298f, .32f}, // hare
            {-3.1f, 18, 5, .707f, .707f, 0, 0, -.959f, -.171f, .227f,
                    3.1f, 18, 5, -.707f, .707f, 0, 0, .959f, -.171f, .227f}, // dragon
            {-2.134f, 16.203f, 4.606f, .397f, .602f, .37f, .585f, -.759f, -.591f, -.272f,
                    2.134f, 16.197f, 4.594f, .397f, -.602f, -.37f, .585f, .759f, -.591f, -.273f}, // snake
            {-3.523f, 19.505f, 4.9f, .44f, .898f, 0, 0, -.941f, -.315f, .123f,
                    3.523f, 19.695f, 4.9f, -.44f, .898f, 0, 0, .941f, -.309f, .139f}, // horse
            {-2, 17.4f, 5.4f, .018f, .707f, .018f, .707f, -.669f, -.707f, -.23f,
                    2, 20.6f, 5.2f, .018f, -.707f, -.018f, .707f, .52f, -.851f, .071f}, // ram
            {-2.4f, 21.975f, 5, -.5f, -.5f, .5f, -.5f, -.622f, .711f, .327f,
                    2.4f, 17.975f, 5, -.5f, .5f, .5f, .5f, .877f, -.474f, .075f}, // monkey
            {-3.9f, 18.4f, 5.2f, .204f, .677f, -.204f, .677f, -.676f, -.665f, -.317f,
                    3.9f, 18.4f, 5.2f, .204f, -.677f, .204f, .677f, .676f, -.665f, -.317f}, // bird
            {-2.6f, 16.3f, 4.9f, .707f, .707f, 0, 0, -.924f, -.382f, .009f,
                    2.6f, 20.4f, 4.9f, .5f, -.5f, .5f, .5f, .614f, .61f, .5f}, // dog
            {-3.4f, 20.6f, 4.7f, .948f, .317f, 0, 0, -.436f, .75f, .497f,
                    3.4f, 20.6f, 4.7f, .948f, -.317f, 0, 0, .436f, .75f, .497f}, // boar
            {-3.6f, 18.4f, 5.6f, .121f, .707f, -.016f, .697f, -.376f, -.819f, -.433f,
                    3.6f, 18.4f, 5.6f, .121f, -.707f, .016f, .697f, .376f, -.819f, -.433f}, // raised
            {-2.05f, 19, 5.4f, .018f, .707f, .018f, .707f, -.575f, -.807f, -.134f,
                    2.05f, 19, 5.4f, .018f, -.707f, -.018f, .707f, .575f, -.807f, -.134f}, // conc
            {-3.6f, 18.4f, 5.6f, .121f, .707f, -.016f, .697f, -.376f, -.819f, -.433f,
                    3.6f, 18.4f, 5.6f, .121f, -.707f, .016f, .697f, .376f, -.819f, -.433f}, // raised
            {-3.6f, 18.4f, 5.6f, .121f, .707f, -.016f, .697f, -.376f, -.819f, -.433f,
                    3.6f, 18.4f, 5.6f, .121f, -.707f, .016f, .697f, .376f, -.819f, -.433f}, // raised
            {-2.9f, 19.6f, 5.2f, .035f, .707f, 0, .706f, -.255f, -.913f, -.318f,
                    2.9f, 19.6f, 5.2f, .035f, -.707f, 0, .706f, .255f, -.913f, -.318f}, // confront
            {-3.204f, 19.931f, 8.098f, .23f, .973f, 0, 0, -.546f, -.833f, -.092f,
                    1.7f, 18.2f, 4.098f, -.23f, .973f, 0, 0, .736f, -.676f, -.034f}, // cross
            {-6, 12, 2, .07f, .704f, .07f, .704f, -.5f, -1, 0,
                    6, 12, 2, .07f, -.704f, -.07f, .704f, .5f, -1, 0}, // down
            {-4.5f, 12.6f, 5.2f, .49f, .84f, -.094f, .212f, -.7f, -1, 0,
                    7, 7, 2, .07f, -.704f, -.07f, .704f, .5f, -1, 0}, // mouth
    };

    /** От первого лица: насколько опустить кисти печати, чтобы прицел был над ними. Медитация, руки у открытого колеса и Крест стоят ещё ниже: их держат долго. */
    private static final float[] DROP = {5.8f, 5.7f, 5.4f, 5.4f, 1.7f, 0.9f, 4.8f, 5.3f, 5.8f, 3.7f, 4.1f, 5f,
            6.8f, 7.2f, 6.8f, 6.8f, 7.6f, 6.8f}; // подняты, концентрация, подняты, подняты, Конфронтация, Крест

    private static final int BOAR = 11;

    /** Рисунок печати вместо кистей (настройка): куда приходят предплечья от середины рисунка — правое (x, y), левое (x, y). */
    private static final float[][] PLATE = {{-4.9f, -.5f, 4.9f, -4.3f}, {-4.9f, .5f, 4.6f, -3.8f}, {-3.7f, -3.6f, 3.7f, -3.6f}, {-4.9f, 1.9f, 4.9f, -2.6f},
            {-4.9f, .2f, 4.9f, .2f}, {-3.6f, -3.2f, 3.6f, -3.2f}, {-5, -.9f, 5, -.9f}, {-3.4f, -3.9f, 3.6f, -2.6f}, {-4.9f, .1f, 4.9f, -.1f},
            {-4.7f, -3.1f, 4.7f, -3.1f}, {-4.7f, -2.1f, 4.9f, 2.1f}, {-4.6f, 3.6f, 4.6f, 3.6f}};
    /** Середина рисунка: высота и вынос вперёд. */
    static final float PLATE_UP = 18.6f, PLATE_AHEAD = 6.2f;

    static final class Hand {
        final Vector3f at = new Vector3f(), elbow = new Vector3f();
        final Quaternionf turn = new Quaternionf();

        Hand set(Hand h) {
            at.set(h.at);
            elbow.set(h.elbow);
            turn.set(h.turn);
            return this;
        }

        Hand set(float[] v, int i) {
            at.set(v[i], v[i + 1], v[i + 2]);
            turn.set(v[i + 3], v[i + 4], v[i + 5], v[i + 6]).normalize();
            elbow.set(v[i + 7], v[i + 8], v[i + 9]);
            return this;
        }

        void mix(Hand a, Hand b, float k) {
            a.at.lerp(b.at, k, at);
            a.elbow.lerp(b.elbow, k, elbow);
            a.turn.slerp(b.turn, k, turn);
        }
    }

    static Hand[] pair() {
        return new Hand[]{new Hand(), new Hand()};
    }

    /** eyes — от первого лица: плеч не видно, кисти стоят точно как в печати. */
    static Hand[] of(int pose, boolean eyes, boolean plate) {
        if (plate && pose < PLATE.length) {
            Hand[] h = pair();
            for (int i = 0; i < 2; i++) {
                float s = i == RIGHT ? -1f : 1f;
                h[i].at.set(PLATE[pose][i * 2], PLATE_UP + PLATE[pose][i * 2 + 1], 5f);
                h[i].turn.setFromNormalized(new org.joml.Matrix3f(new Vector3f(0f, 0f, -1f), new Vector3f(-s, 0f, 0f), new Vector3f(0f, s, 0f)));
                h[i].elbow.set(s, PLATE[pose][i * 2 + 1] > 1f && !(eyes && pose == BOAR) ? .9f : -.4f, -.2f); // Кабан своими глазами: локти вниз, рукава не поперёк кадра
            }
            return h;
        }
        float[] v = (eyes ? EYE : POSE)[pose];
        Hand[] h = {new Hand().set(v, 0), new Hand().set(v, 10)};
        if (eyes && pose < DROP.length) for (Hand q : h) q.at.add(0f, -.949f * DROP[pose], -.316f * DROP[pose]);
        // Рисунок печати смотрится другим глазом (SealHands.VIEW_PICTURE), а рука у рта рисунка не имеет: возвращаем её на место в кадре.
        if (eyes && plate && pose == MOUTH) for (Hand q : h) q.at.add(0f, 6.93f, -1.07f);
        return h;
    }

    // ---- переходы

    private final boolean eyes;
    /** Вместо кистей — рисунок печати. */
    boolean plate;
    private final Hand[] from = pair(), shown = pair(), live;
    private int pose = DOWN, before = DOWN;
    private float moved = 9f;
    /** Печать началась из стойки: руки идут оттуда, где они у идущего сейчас, а не где были. */
    private boolean rested = true;

    SealPose(boolean eyes) {
        this.eyes = eyes;
        live = of(DOWN, eyes, false);
    }

    int pose() {
        return pose;
    }

    /** Руки ещё не вернулись в обычное положение. */
    boolean busy() {
        return pose != DOWN || moved < BACK;
    }

    /** Чей рисунок сейчас в руках (−1 — видны кисти): прежний держится до самого удара ладоней. */
    int card() {
        int to = since() > -.02f ? pose : before;
        return plate && pose != DOWN && to < PLATE.length ? to : -1;
    }

    /** Насколько рука уже пришла в печать (0…1); 1 секунда после прихода и дальше — тоже 1. */
    float arrived() {
        return clamp(moved / time(), 0f, 1f);
    }

    /** Насколько правая рука у рта (0…1). */
    float mouth() {
        return pose == MOUTH ? ease(arrived()) : before == MOUTH ? 1f - ease(arrived()) : 0f;
    }

    private static float ease(float k) {
        return k * k * (3f - 2f * k);
    }

    /** Та же рука, но другая: для виса, где свободна только левая. */
    static Hand mirror(Hand h) {
        Hand m = new Hand().set(h);
        m.at.x = -h.at.x;
        m.elbow.x = -h.elbow.x;
        m.turn.set(h.turn.x, -h.turn.y, -h.turn.z, h.turn.w);
        return m;
    }

    /** Секунд после удара ладоней, меньше нуля — ещё не сошлись. */
    float since() {
        return moved - time();
    }

    private float time() {
        return pose == DOWN ? BACK : pose == MOUTH ? LIPS : before == DOWN ? FIRST : MOVE;
    }

    /** Где руки были бы без печати (идёт, стоит): оттуда печать начинается и туда возвращается. */
    void live(int side, Vector3f at, Quaternionf turn) {
        live[side].at.set(at);
        live[side].turn.set(turn);
    }

    /** Давно не показывали: следующая печать начнётся из обычного положения рук. */
    void reset() {
        pose = before = DOWN;
        moved = 9f;
    }

    /** Печать to через dt секунд после прошлого кадра. */
    Hand[] step(float dt, int to) {
        moved = Math.min(moved + dt, 9f);
        if (to != pose) {
            show();
            for (int i = 0; i < 2; i++) from[i].set(shown[i]);
            rested = !busy();
            before = pose;
            pose = to;
            moved = 0f;
        }
        return show();
    }

    private Hand[] show() {
        Hand[] to = pose == DOWN ? live : of(pose, eyes, plate);
        boolean lips = pose == MOUTH || before == MOUTH;
        float k = lips ? ease(arrived()) : arrived(), apart = !lips && pose != DOWN && before != DOWN ? 1.3f * (float) Math.sin(Math.PI * k) : 0f;
        float clap = !lips && pose != DOWN && since() >= 0f ? .7f * (float) Math.exp(-30f * since()) : 0f;
        for (int i = 0; i < 2; i++) {
            shown[i].mix(rested ? live[i] : from[i], to[i], k);
            shown[i].at.add(i == RIGHT ? -apart : apart, -clap, 0f);
        }
        return shown;
    }

    // ---- рука из кубиков

    /** Четыре угла по порядку, развёртка скина в пикселях, нормаль наружу. */
    interface Quads {
        void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float v0, float u1, float v1, Vector3f normal);
    }

    /** Плечо (сдвинутое, если рука не достаёт) и локоть по запястью. */
    static Vector3f[] elbow(Vector3f shoulder, Vector3f wrist, Vector3f pole) {
        Vector3f d = new Vector3f(wrist).sub(shoulder);
        float len = Math.max(d.length(), .001f);
        d.div(len);
        Vector3f from = new Vector3f(shoulder).fma(clamp(len - 6.8f, 0f, 1.9f), d);
        len = clamp(from.distance(wrist), 1.2f, 6.99f);
        Vector3f p = new Vector3f(pole).fma(-pole.dot(d), d);
        if (p.lengthSquared() < 1e-6f) p.set(0f, -1f, 0f).fma(d.y, d);
        p.normalize();
        float c = clamp((UPPER * UPPER + len * len - FORE * FORE) / (2f * UPPER * len), -1f, 1f);
        return new Vector3f[]{from, new Vector3f(from).fma(c * UPPER, d).fma((float) Math.sqrt(1f - c * c) * UPPER, p)};
    }

    /**
     * Рука одной цепочкой: кисть и предплечье сходятся по общей косой плоскости, вершины у них общие — кисть не проваливается в руку.
     * from — плечо (null — от первого лица, видно только предплечье), joint — локоть. sleeve — второй слой скина: шире на четверть пикселя и без кисти.
     */
    static void limb(Quads out, boolean right, boolean slim, Vector3f from, Vector3f joint, Vector3f wrist, Quaternionf turn, boolean sleeve, boolean palm) {
        int u = right ? 40 : 32, v = right ? 16 : 48;
        if (sleeve) {
            u = right ? 40 : 48;
            v = right ? 32 : 48;
        }
        float w = slim ? 3f : 4f, g = sleeve ? .25f : 0f;
        Vector3f x = turn.transform(new Vector3f(1f, 0f, 0f)), y = turn.transform(new Vector3f(0f, 1f, 0f)), z = turn.transform(new Vector3f(0f, 0f, 1f));
        Vector3f d = new Vector3f(wrist).sub(joint).normalize(), n = new Vector3f(d).add(y).normalize();
        Quaternionf r = new Quaternionf().rotationTo(y, d);
        Vector3f xf = r.transform(new Vector3f(x)), zf = r.transform(new Vector3f(z));
        if (!sleeve && palm) {
            prism(out, cut(wrist, x, z, y, n, w, 0f), ring(new Vector3f(wrist).fma(PALM, y), x, z, w, 0f, 1f), u, v, w, 9f, 12f, true, true);
        }
        // Предплечье от первого лица длиннее: уходит за край кадра.
        prism(out, ring(new Vector3f(joint).fma(from == null ? 0f : -1.2f, d), xf, zf, w, g, .985f), cut(wrist, xf, zf, d, n, w, g), u, v, w, from == null ? 0f : 4.8f, 9f, true, true);
        if (from == null) return;
        Vector3f up = new Vector3f(joint).sub(from);
        float k = up.length() / UPPER;
        up.normalize();
        Quaternionf r2 = new Quaternionf().rotationTo(d, up);
        Vector3f xu = r2.transform(xf), zu = r2.transform(zf);
        prism(out, ring(new Vector3f(from).fma(-(2f + g) * k, up), xu, zu, w, g, 1f), ring(new Vector3f(from).fma(5.2f * k, up), xu, zu, w, g, 1f), u, v, w, 0f, 7.2f, true, true);
    }

    private static final float[][] CORNERS = {{-1, 1}, {1, 1}, {1, -1}, {-1, -1}}; // перед слева направо, потом зад

    private static Vector3f[] ring(Vector3f at, Vector3f x, Vector3f z, float w, float grow, float k) {
        Vector3f[] q = new Vector3f[4];
        for (int i = 0; i < 4; i++) q[i] = new Vector3f(at).fma(CORNERS[i][0] * (w / 2f + grow) * k, x).fma(CORNERS[i][1] * (2f + grow) * k, z);
        return q;
    }

    /** Те же углы, сдвинутые вдоль along до косой плоскости запястья с нормалью n. */
    private static Vector3f[] cut(Vector3f at, Vector3f x, Vector3f z, Vector3f along, Vector3f n, float w, float grow) {
        Vector3f[] q = ring(at, x, z, w, grow, 1f);
        for (Vector3f c : q) c.fma(-n.dot(new Vector3f(c).sub(at)) / Math.max(.45f, n.dot(along)), along);
        return q;
    }

    /** Кубик между кольцами a (ближе к плечу) и b; r0, r1 — ряды развёртки от верха руки. */
    private static void prism(Quads out, Vector3f[] a, Vector3f[] b, int u, int v, float w, float r0, float r1, boolean top, boolean bottom) {
        float v0 = v + 4f + r0, v1 = v + 4f + r1;
        float[][] side = {{u + 4f, w}, {u + 4f + w, 4f}, {u + 8f + w, w}, {u, 4f}};
        Vector3f mid = new Vector3f();
        for (int i = 0; i < 4; i++) mid.add(a[i]).add(b[i]);
        mid.div(8f);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            quad(out, a[i], a[j], b[j], b[i], side[i][0], v0, side[i][0] + side[i][1], v1, mid);
        }
        if (top) quad(out, a[3], a[2], a[1], a[0], u + 4f, r0 <= 0f ? v : v0, u + 4f + w, r0 <= 0f ? v + 4f : v0 + 1f, mid);
        if (bottom) quad(out, b[0], b[1], b[2], b[3], r1 >= 12f ? u + 4f + w : u + 4f, r1 >= 12f ? v : v1 - 1f, r1 >= 12f ? u + 4f + 2f * w : u + 4f + w, r1 >= 12f ? v + 4f : v1, mid);
    }

    private static void quad(Quads out, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float v0, float u1, float v1, Vector3f mid) {
        Vector3f n = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(b));
        if (n.lengthSquared() < 1e-8f) return;
        n.normalize();
        if (n.dot(new Vector3f(a).add(c).mul(.5f).sub(mid)) < 0f) n.negate();
        out.quad(a, b, c, d, u0, v0, u1, v1, n);
    }

    /** От первого лица: откуда приходит предплечье — от края кадра, запястье гнётся не больше чем на 50 градусов. */
    static Vector3f behind(Hand h, int side) {
        Vector3f y = h.turn.transform(new Vector3f(0f, 1f, 0f));
        Vector3f d = new Vector3f((side == RIGHT ? -7f : 7f) + h.at.x * .2f, h.elbow.y > .25f ? 1.5f : -6.5f, -4.5f).normalize().negate();
        float a = (float) Math.acos(clamp(d.dot(y), -1f, 1f));
        if (a > .87f) d = new Quaternionf().slerp(new Quaternionf().rotationTo(y, d), .87f / a).transform(y);
        return new Vector3f(h.at).fma(-9f, d);
    }

    /** Пространство кисти для перчатки (HandGlow): как у прямой руки модели, чья кисть начинается на 6-м пикселе от плеча; пиксели. */
    static Matrix4f glove(Hand h, boolean right, boolean slim) {
        Vector3f x = h.turn.transform(new Vector3f(1f, 0f, 0f)), y = h.turn.transform(new Vector3f(0f, 1f, 0f)), z = h.turn.transform(new Vector3f(0f, 0f, -1f));
        Vector3f o = new Vector3f(h.at).fma(-6f, y).fma((right ? -1f : 1f) * (slim ? .5f : 1f), x);
        x.negate();
        return new Matrix4f(x.x, x.y, x.z, 0f, y.x, y.y, y.z, 0f, z.x, z.y, z.z, 0f, o.x, o.y, o.z, 1f);
    }

    static float clamp(float x, float a, float b) {
        return Math.max(a, Math.min(b, x));
    }
}
