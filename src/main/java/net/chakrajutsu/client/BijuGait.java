package net.chakrajutsu.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Движение под покровом хвостатого: галоп с двумя полётами (1–4 хвоста), крадущаяся ходьба на четвереньках (4 хвоста) и бег скелета (6 хвостов),
 * который несут костяные лапы и ноги, а свои руки просто висят. Где в этот миг таз, корпус, ладони и ступни и под какими углами встают части модели.
 * Чистая математика без игры. Свой счёт в пикселях: x — влево, y — вверх от земли, z — вперёд; наружу отдаётся уже в осях модели.
 * Таз ведёт, корпус и кисти догоняют его на пружинах. Опорные ладони и ступни стоят на земле: фаза идёт от пройденного пути.
 */
final class BijuGait {
    static final int RIGHT = 0, LEFT = 1;
    /** Кто бежит: покров (1–3 хвоста), вторая стадия (4 хвоста: ниже и шире), скелет. */
    static final int GALLOP = 0, TROT = 1, BONES = 2;
    /** Сустав от шарнира части: локоть, колено, пояс, запястье. */
    static final float ELBOW = 4f, KNEE = 6f, WAIST = 7f, WRIST = 7f;

    /** Часть модели: шарнир, поворот, сгиб в суставе и в запястье. */
    static final class Part {
        final Vector3f at = new Vector3f();
        final Quaternionf turn = new Quaternionf();
        float bend, wrist;
    }

    final Part body = new Part();
    /**
     * Скелет: куда упираются костяные лапы, правая и левая — x (влево), y (вверх), z (вперёд) от ступней игрока в пикселях и насколько лапа
     * в воздухе (0…1); последнее — насколько открыта пасть (0…1).
     */
    final float[] bones = new float[9];
    final Part[] arms = {new Part(), new Part()}, legs = {new Part(), new Part()};

    /** Скорость (пиксели в секунду) и длина цикла, для которых поставлены галоп и бег скелета. */
    private static final float[] SPEED = {200f, 200f, 156f}, STRIDE = {92f, 92f, 96.7f};
    /** Галоп начинается с этой скорости и кончается на этой (пиксели в секунду); крадётся и идёт обычным шагом. */
    private static final float RUNS = 80f, WALKS = 73f, CREEP = 20f, WALK = 69f;
    /** Часть цикла, что пара лап стоит на земле, и на сколько пикселей земля за это время уходит назад. */
    private static final float DOWN = .2f, PASS = 18.4f;
    /**
     * Галоп по фазам: 0 — задние встали, .2 — толчок, до .56 летит вытянувшись, .56–.76 — удар передними, дальше летит собравшись.
     * Таз (высота, вперёд), наклон таза и корпуса.
     */
    private static final float[][] BODY = {{0, 8.2f, -3.2f, .8f, 1.9f}, {.1f, 7, -3, 1.02f, 1.66f}, {.2f, 8.8f, -2.4f, 1.36f, 1.32f}, {.38f, 13.2f, -2.4f, 1.5f, 1.4f},
            {.52f, 11.2f, -2.8f, 1.76f, 1.72f}, {.6f, 9.6f, -3.2f, 1.8f, 1.9f}, {.7f, 9.4f, -4.4f, 1.45f, 1.92f}, {.8f, 10, -5.4f, 1, 1.96f}, {.9f, 10.2f, -4.4f, .76f, 2}};
    /** Путь передней и задней лапы от касания (высота, вперёд): опора, вынос, замах, удар в землю. */
    private static final float[][] HAND = {{0, 0, 15.5f}, {.1f, 0, 6.3f}, {.2f, 0, -2.9f}, {.27f, 2.6f, -3.5f}, {.38f, 5, 3}, {.5f, 6.5f, 9.5f}, {.63f, 10.5f, 17}, {.8f, 11.5f, 20.5f}, {.93f, 6, 19}};
    private static final float[][] FOOT = {{0, 0, 6.5f}, {.1f, 0, -2.7f}, {.2f, 0, -11.9f}, {.28f, 3.6f, -15.5f}, {.42f, 6.5f, -14}, {.58f, 6.5f, -7}, {.74f, 5, 1}, {.9f, 3.2f, 7.5f}};
    /** Дальше этого от плеча и бедра опорная лапа не достаёт: таз подаётся к ней. */
    private static final float ARM = 10.7f, LEG = 12.8f;
    private static final float STEP = 1f / 120f, PI2 = (float) (Math.PI * 2);
    /** Каналы позы: таз, наклоны таза и корпуса, левая и правая ладонь, ступни, кисти, опора ладоней. */
    private static final int HIP = 0, PEL = 3, TORSO = 6, HL = 9, HR = 12, FL = 15, FR = 18, WL = 21, WR = 22, FLAT_L = 23, FLAT_R = 24, SIZE = 25;
    /** Пружина канала: частота, затухание, отклик; ступни и опора идут без пружин. */
    private static final float[][] SPRING = {{7f, .7f, 1f}, {6.5f, .7f, 1f}, {5f, .55f, .8f}, {6f, .55f, .9f}, {6f, .55f, .9f}};
    private static final float[] SPRING_WRIST = {4.5f, .42f, 0f};
    /** Прыжок: толчок, верхняя точка, падение на лапы. Порядок как у каналов, до ступней включительно. */
    private static final float[][] LEAP = {
            {0, 10.5f, -4, .95f, 0, 0, .95f, 0, 0, 5, 17, 14, -5, 14, 16, 2.6f, 0, -14, -2.6f, 0, -13},
            {0, 11, -2, 1f, .1f, 0, 1.55f, 0, 0, 5, 9, 15, -5, 7, 13, 4.5f, 5.5f, 4, -4.5f, 4, 1},
            {0, 13, -5, 1.75f, 0, 0, 1.85f, 0, 0, 5, -.5f, 13, -5, .5f, 11, 3.5f, 8, -8, -3.5f, 8.5f, -10}};
    private static final float[][] TROT_LEAP = {
            {0, 9, -3, 1f, 0, 0, 1.05f, 0, 0, 9, 19, 9, -9, 19, 9, 3, 0, -14, -3, 0, -13},
            {0, 12, -4, 1f, 0, 0, .8f, 0, 0, 9.5f, 27, 2, -9.5f, 27, 1, 4, 7, 0, -4, 6, -4},
            {0, 12, -6, 1.7f, 0, 0, 1.9f, 0, 0, 6.5f, 1, 13, -6.5f, 1, 12, 4, 9, -6, -4, 9, -9}};
    /** Скелет в прыжке: руки не ставятся, они висят. */
    private static final float[][] BONES_LEAP = {
            {0, 11, -4, .9f, 0, 0, 1f, 0, 0, 0, 0, 0, 0, 0, 0, 4, 0, -13, -4, 1, -14},
            {0, 12, -5, .9f, 0, 0, 1.1f, 0, 0, 0, 0, 0, 0, 0, 0, 4, 2, -9, -4, 1.5f, -11},
            {0, 12, -6, .8f, 0, 0, 1f, 0, 0, 0, 0, 0, 0, 0, 0, 4.4f, .5f, -3, -4.4f, .5f, -6}};
    private static final float[][][] LEAPS = {LEAP, TROT_LEAP, BONES_LEAP};
    /** Висящая рука: длина, тяжесть, как быстро успокаивается, встречный воздух, чуть в сторону от тела. */
    private static final float HANG = 9.8f, PULL = 560f, CALM = 7f, WIND = .25f, ASIDE = 70f;

    private final float[] x = new float[SIZE], y = new float[SIZE], v = new float[SIZE], old = new float[SIZE], goal = new float[SIZE];
    private float phase, pace, paced, run, speed, air, rise, lean, spare, plantL, plantR, stride, going, time, rush, climb;
    private int kind;
    private boolean fresh = true, runs;
    /** Насколько таз подался к опорным лапам: сейчас и шагом счёта раньше. */
    private final Vector3f pull = new Vector3f(), pulled = new Vector3f();
    /** Рывок головы набок (радианы): стоит или крадётся, замер и склонил голову. Только с четырёх хвостов. */
    float tilt;
    private final Vector3f[] tip = {new Vector3f(), new Vector3f()}, swing = {new Vector3f(), new Vector3f()}, root = {new Vector3f(), new Vector3f()};

    void reset() {
        fresh = true;
    }

    /** kind — какой бег; dt — секунды с прошлого кадра, forward — скорость (пиксели в секунду), side — ускорение влево в повороте, up — вертикальная скорость. */
    void step(int kind, float dt, float forward, float side, float up, boolean ground) {
        if (kind != this.kind) fresh = true;
        this.kind = kind;
        if (fresh) {
            speed = forward;
            air = ground ? 0f : 1f;
            rise = up;
            lean = phase = pace = spare = time = 0f;
            runs = forward > RUNS;
            run = runs ? 1f : 0f;
            pull.zero();
            going = 0f;
        }
        spare += Math.min(dt, .1f);
        while (spare >= STEP || fresh) {
            if (!fresh) spare -= STEP;
            float ran = speed, rose = rise;
            speed += (forward - speed) * STEP * 8f;
            rise += (up - rise) * STEP * 14f;
            rush = fresh ? 0f : (speed - ran) / STEP;
            climb = fresh ? 0f : (rise - rose) / STEP;
            time = (time + STEP) % 1000f;
            going = clamp(going + (speed > (kind == BONES ? 12f : 6f) ? STEP : -STEP) * 5f, 0f, 1f);
            runs = speed > (runs ? WALKS : RUNS);
            run = clamp(run + (runs ? STEP : -STEP) * 6f, 0f, 1f);
            lean += (side - lean) * STEP * 6f;
            float was = air;
            air = clamp(air + (ground ? STEP : -STEP) * -9f, 0f, 1f);
            // Приземлился: шаг продолжается с касания ладоней.
            if (was > .5f && air <= .5f) phase = (float) Math.floor(phase) + (kind == BONES ? .45f : .56f);
            stride = speed * STEP / (STRIDE[kind] * reach());
            phase += stride;
            if (phase > 1000f) phase -= 1000f;
            paced = speed * STEP / (kind == BONES ? stroll() : lerp(29f, 38f, clamp((speed - CREEP) / (WALK - CREEP), 0f, 1f)));
            pace += paced;
            if (pace > 1000f) pace -= 1000f;
            target();
            System.arraycopy(y, 0, old, 0, SIZE);
            spring();
            if (kind == BONES) hang();
            else reachDown();
            if (fresh) System.arraycopy(y, 0, old, 0, SIZE);
            fresh = false;
        }
        solve(spare / STEP);
    }

    /** Медленнее бежит — короче прыжок галопа, а не только реже. */
    private float reach() {
        return clamp((float) Math.sqrt(Math.max(speed, 0f) / SPEED[kind]), .55f, 1.25f);
    }

    /** Шаг скелета: сколько пикселей проходит за цикл, какую его часть лапа стоит и куда смотрит цикл своих ног. */
    private float stroll() {
        return lerp(40f, 58f, clamp((speed - CREEP) / (WALK - CREEP), 0f, 1f));
    }

    private float stands() {
        return lerp(.68f, .58f, clamp((speed - CREEP) / (WALK - CREEP), 0f, 1f));
    }

    /** На четвереньках: стоит, крадётся или скачет. */
    private void fox() {
        boolean low = kind == TROT;
        float x = low ? 6.6f : 4.8f, xf = low ? 5f : 3.9f, drop = low ? .8f : 0f, breath = sin(time * 7f), calm = 1f - ease(going);
        set(HIP, 0f, 7.4f - drop + .3f * sin(time * 7f - .7f) * calm, -5f);
        set(PEL, 1.3f, 0f, 0f);
        set(TORSO, 1.52f + .035f * breath * calm, 0f, 0f);
        set(HL, x + 1.2f, 0f, 8f);
        set(HR, -x - 1.2f, 0f, 7f);
        set(FL, xf + .6f, 0f, -2f);
        set(FR, -xf - .6f, 0f, -6f);
        goal[WL] = goal[WR] = -.85f;
        goal[FLAT_L] = goal[FLAT_R] = plantL = plantR = 1f;
        float w = ease(going), q = ease(run);
        if (w > 0f && q < 1f) walk(w, x, xf, drop);
        if (q > 0f) gallop(q, x, xf, drop);
        tilt = low ? tilt() * (1f - q) * (1f - ease(air)) : 0f;
    }

    /** Лапы идут по очереди: передняя поднимается, зависает со свисшей кистью и мягко ложится; плечо уходит за ней, голова висит на месте. */
    private void walk(float w, float x, float xf, float drop) {
        float ph = pace, creep = 1f - clamp((speed - CREEP) / (WALK - CREEP), 0f, 1f), d = lerp(.5f, .62f, creep), half = lerp(9.5f, 9f, creep), high = lerp(6f, 8.5f, creep);
        float s = sin(PI2 * (ph - .37f - d)), s2 = sin(PI2 * (ph - d - .1f)), twice = cos(2f * PI2 * ph);
        blend(HIP, w, -1.3f * s2, 6.4f - drop + .5f * twice, -5f);
        blend(PEL, w, 1.32f, -.2f * s2, -.12f * s2);
        blend(TORSO, w, 1.55f + .05f * twice, -.42f * s, -.2f * s);
        for (int i = 0; i < 2; i++) {
            float side = i == LEFT ? 1f : -1f, at = ph - (i == LEFT ? 0f : .5f), up = pawUp(at - .25f, d, high, creep), flat = flat(at - .25f, d, .1f, .09f);
            int hand = i == LEFT ? HL : HR;
            blend(i == LEFT ? FL : FR, w, side * xf, pawUp(at, d, 3.4f, 0f), pawAhead(at, d, half, -3.5f));
            blend(hand, w, side * (x + 1f + 1.6f * up / high), up, pawAhead(at - .25f, d, half, 5.6f));
            plant(i, w, flat);
        }
    }

    private static float pawUp(float u, float d, float high, float creep) {
        u -= (float) Math.floor(u);
        if (u < d) return 0f;
        float k = (u - d) / (1f - d), hang = .4f + .25f * creep, up = 1f - k / .4f, down = (k - hang) / (1f - hang);
        return high * (k < .4f ? 1f - up * up * up : k < hang ? 1f : 1f - down * down * down);
    }

    private static float pawAhead(float u, float d, float half, float mid) {
        u -= (float) Math.floor(u);
        return mid + half * (u < d ? 1f - 2f * u / d : 2f * ease((u - d) / (1f - d) * 1.12f) - 1f);
    }

    /** Галоп: толчок задними, полёт вытянувшись, удар передними, полёт собравшись. */
    private void gallop(float q, float x, float xf, float drop) {
        float ph = phase, u = ph - (float) Math.floor(ph), c = PI2 * ph, r = reach(), h = Math.min(1f, r + .1f);
        // Ведущая сторона меняется через шаг: у ног, пока они в воздухе, у рук тоже.
        float sd = odd(ph + .5f), sh = odd(ph - .05f), lead = Math.min(1f, r) * .03f;
        blend(HIP, q, 0f, 8.4f + (loop(BODY, u, 1) - 8.4f) * h - drop, loop(BODY, u, 2));
        blend(PEL, q, loop(BODY, u, 3), .1f * sd * sin(c), .08f * sd);
        blend(TORSO, q, loop(BODY, u, 4), .14f * sh * sin(c - .6f), .1f * sh * sin(c));
        for (int i = 0; i < 2; i++) {
            float side = i == LEFT ? 1f : -1f, at = ph - .56f - lead * (1f + side * sh), foot = ph - .02f * side * sd;
            int hand = i == LEFT ? HL : HR;
            float up = Math.max(0f, along(HAND, at, 1)) * h, flat = flat(at, DOWN, .14f, .18f);
            // Быстрее или медленнее бежит — длиннее или короче вынос, опора остаётся под плечом.
            blend(hand, q, side * x * (1f + Math.min(1f, up / 11f) * .35f), up, 6.3f + (along(HAND, at, 2) - 6.3f) * r);
            blend(i == LEFT ? FL : FR, q, side * xf, Math.max(0f, along(FOOT, foot, 1)) * h, -2.7f + (along(FOOT, foot, 2) + 2.7f) * r);
            // Ладонь ложится заранее и отрывается не сразу, в воздухе кисть свисает; опорой лапа становится только у самой земли.
            plant(i, q, flat);
            float down = flat(at, DOWN, .1f, .07f);
            if (i == LEFT) plantL = lerp(plantL, down, q);
            else plantR = lerp(plantR, down, q);
        }
    }

    private void plant(int i, float k, float flat) {
        int ch = i == LEFT ? FLAT_L : FLAT_R;
        goal[ch] = lerp(goal[ch], flat, k);
        if (i == LEFT) plantL = goal[ch];
        else plantR = goal[ch];
    }

    /** Через шаг меняет знак. */
    private static float odd(float ph) {
        return Math.floorMod((int) Math.floor(ph), 2) == 1 ? 1f : -1f;
    }

    /** Раз в несколько секунд голова резко падает набок и так же резко встаёт. */
    private float tilt() {
        float t = time % 7.3f;
        return .42f * (ease((t - 1.6f) / .07f) - ease((t - 2.2f) / .12f)) - .38f * (ease((t - 5.1f) / .07f) - ease((t - 5.8f) / .12f));
    }

    private void blend(int ch, float k, float a, float b, float c) {
        goal[ch] = lerp(goal[ch], a, k);
        goal[ch + 1] = lerp(goal[ch + 1], b, k);
        goal[ch + 2] = lerp(goal[ch + 2], c, k);
    }

    /** Путь лапы: на опоре ровно назад вместе с землёй, дальше плавно через точки. */
    private static float along(float[][] keys, float u, int i) {
        u -= (float) Math.floor(u);
        return u < DOWN ? i == 1 ? 0f : keys[0][2] - PASS * u / DOWN : loop(keys, u, i);
    }

    /** Плавная замкнутая кривая через точки {фаза, значения…}. */
    private static float loop(float[][] keys, float u, int i) {
        int n = keys.length, k = n - 1;
        while (k > 0 && u < keys[k][0]) k--;
        float[] p = keys[(k + n - 1) % n], a = keys[k], b = keys[(k + 1) % n], q = keys[(k + 2) % n];
        float at = a[0], before = p[0] - (k == 0 ? 1f : 0f), next = b[0] + (k + 1 >= n ? 1f : 0f), after = q[0] + (k + 2 >= n ? 1f : 0f);
        float h = next - at, s = (u - at) / h, s2 = s * s, s3 = s2 * s, in = (b[i] - p[i]) / (next - before) * h, out = (q[i] - a[i]) / (after - at) * h;
        return (2f * s3 - 3f * s2 + 1f) * a[i] + (s3 - 2f * s2 + s) * in + (3f * s2 - 2f * s3) * b[i] + (s3 - s2) * out;
    }

    /** Таз подаётся к опорным лапам, чтобы они доставали до земли, а не растягивались. Плавно, иначе тело дёргается в миг касания. */
    private void reachDown() {
        pulled.set(pull);
        float ground = 1f - ease(air);
        Vector3f hip = new Vector3f(y[HIP], y[HIP + 1], y[HIP + 2]), by = new Vector3f();
        Quaternionf pq = euler(y[PEL], y[PEL + 1], y[PEL + 2]), tq = euler(y[TORSO], y[TORSO + 1], y[TORSO + 2]), legs = euler(0f, y[PEL + 1], y[PEL + 2]);
        for (int n = 0; n < 3; n++) {
            Vector3f at = new Vector3f(hip).add(by), waist = pq.transform(new Vector3f(0f, 5f, 0f)).add(at), sum = new Vector3f();
            for (int i = 0; i < 2; i++) {
                float s = i == LEFT ? 1f : -1f;
                int foot = i == LEFT ? FL : FR;
                toward(sum, tq.transform(new Vector3f(5f * s, 5f, 0f)).add(waist), vec(i == LEFT ? HL : HR, 1f), ARM, ground * (i == LEFT ? plantL : plantR));
                toward(sum, legs.transform(new Vector3f(1.9f * s, 0f, 0f)).add(at), vec(foot, 1f), LEG, ground * (1f - ease(y[foot + 1] / 2f)));
            }
            by.add(sum);
        }
        pull.lerp(by, fresh ? 1f : 1f - (float) Math.exp(-STEP * 40f));
        if (fresh) pulled.set(pull);
    }

    private static void toward(Vector3f sum, Vector3f from, Vector3f to, float max, float weight) {
        Vector3f d = to.sub(from);
        float len = d.length();
        if (len > max) sum.fma(.6f * weight * (len - max) / len, d);
    }

    /** Скелет: несут костяные лапы, ноги толкаются вместе; стоит — дышит. */
    private void carried() {
        float ph = phase, c = PI2 * ph, r = reach(), w = ease(going), g = .5f + .5f * cos(c - .35f), sin = sin(c), breath = sin(time * 4.5f);
        float sd = Math.floorMod((int) Math.floor(ph - .1f), 2) == 1 ? 1f : -1f;
        foot(FL, 4.4f, ph + .03f, .21f, -5f, 10f * r, 4.5f);
        foot(FR, -4.4f, ph - .05f, .21f, -5f, 10f * r, 4.5f);
        float[] stand = {4.5f, 0f, -1f, -4.5f, 0f, -6f};
        for (int i = 0; i < 6; i++) goal[FL + i] = lerp(stand[i], goal[FL + i], w);
        set(HIP, 0f, lerp(10f + .35f * sin(time * 4.5f - .7f), 9.6f + 2.4f * sin(c - .9f) * Math.min(1f, r + .1f), w), -5f + 1.6f * (1f - g) * w);
        set(PEL, lerp(.95f, lerp(1.18f, .62f, g), w), .06f * sd * sin * w, .06f * sd * sin * w);
        set(TORSO, lerp(1.12f + .04f * breath, lerp(1.12f, 1.42f, g), w), 0f, .05f * sd * sin * w);
        // Шагом: костяные лапы переступают по очереди, тело переваливается к той, что стоит, свои ноги семенят следом.
        float q = w * (1f - ease(run));
        if (q > 0f) {
            float s = sin(PI2 * (pace - stands() - .08f)), twice = cos(2f * PI2 * (pace - .05f)), half = stroll() * .1922f;
            blend(HIP, q, -2.2f * s, 9.7f + .9f * twice, -5f);
            blend(PEL, q, .98f + .05f * twice, .13f * s, -.12f * s);
            blend(TORSO, q, 1.18f + .07f * twice, -.2f * s, -.17f * s);
            blend(FL, q, 4.5f, pawUp(pace - .3f, .62f, 3.6f, 0f), pawAhead(pace - .3f, .62f, half, -5f));
            blend(FR, q, -4.5f, pawUp(pace - .8f, .62f, 3.6f, 0f), pawAhead(pace - .8f, .62f, half, -5f));
        }
        goal[WL] = goal[WR] = -.12f;
        goal[FLAT_L] = goal[FLAT_R] = plantL = plantR = 0f;
    }

    /** Свои руки скелета: груз на верёвке от плеча, качается слабо и быстро успокаивается. */
    private void hang() {
        Quaternionf pq = euler(y[PEL], y[PEL + 1], y[PEL + 2]), tq = euler(y[TORSO], y[TORSO + 1], y[TORSO + 2]);
        Vector3f waist = pq.transform(new Vector3f(0f, 5f, 0f)).add(y[HIP], y[HIP + 1], y[HIP + 2]);
        for (int i = 0; i < 2; i++) {
            float s = i == LEFT ? 1f : -1f;
            Vector3f from = tq.transform(new Vector3f(5f * s, 5f, 0f)).add(waist), q = tip[i], v = swing[i];
            if (fresh) {
                q.set(from).add(1.2f * s, -HANG * .98f, 0f);
                v.zero();
                root[i].set(from);
            }
            Vector3f moved = new Vector3f(from).sub(root[i]).div(STEP), was = new Vector3f(q);
            root[i].set(from);
            // Тело разгоняется — руки отстают, тормозит — уходят вперёд.
            v.add((ASIDE * s - CALM * (v.x - moved.x)) * STEP, (-PULL - climb - CALM * (v.y - moved.y) - WIND * rise) * STEP, (-rush - CALM * (v.z - moved.z) - WIND * speed) * STEP);
            q.fma(STEP, v);
            Vector3f d = new Vector3f(q).sub(from);
            float len = Math.max(d.length(), .001f);
            q.set(from).fma(clamp(len, HANG * .96f, HANG) / len, d);
            q.y = Math.max(q.y, .4f);
            v.set(q).sub(was).div(STEP);
            int ch = i == LEFT ? HL : HR;
            x[ch] = y[ch] = goal[ch] = q.x;
            x[ch + 1] = y[ch + 1] = goal[ch + 1] = q.y;
            x[ch + 2] = y[ch + 2] = goal[ch + 2] = q.z;
        }
    }

    /** Костяные лапы: на опоре стоят на месте, потом далеко выносятся; k — доля шага счёта. */
    private void reachOut(float k) {
        float r = reach(), w = ease(going), a = ease(air), hip = now(HIP + 2, k), walks = 1f - ease(run), d = stands(), creep = 1f - clamp((speed - CREEP) / (WALK - CREEP), 0f, 1f), high = lerp(9f, 14f, creep);
        for (int i = 0; i < 2; i++) {
            float s = i == LEFT ? 1f : -1f, ph = phase - stride * (1f - k) - .46f - (i == LEFT ? .1f : 0f);
            ph -= (float) Math.floor(ph);
            float up = ph < .3f ? 0f : sin((float) (Math.PI * Math.pow((ph - .3f) / .7f, .8)));
            float z = 11f + 14f * r * (ph < .3f ? 1f - 2f * ph / .3f : 2f * ease((ph - .3f) / .7f) - 1f);
            float wide = 15.5f + 2.5f * up, over = 9.5f * up;
            if (walks > 0f) {
                float at = pace - paced * (1f - k) + (i == LEFT ? 0f : .5f), rise = pawUp(at, d, high, creep);
                up = lerp(up, rise / high, walks);
                over = lerp(over, rise, walks);
                wide = lerp(wide, 16.5f + 4f * rise / high, walks);
                z = lerp(z, pawAhead(at, d, stroll() * d / 2f, 13f), walks);
            }
            bones[i * 4] = s * lerp(lerp(17f, wide, w), 15f, a);
            bones[i * 4 + 1] = lerp(.6f + over * w, 4f, a);
            bones[i * 4 + 2] = lerp(lerp(hip + 16f + 2.5f * s, z, w), 9f, a);
            bones[i * 4 + 3] = lerp(up * w, 1f, a);
        }
        bones[8] = clamp(.12f + .35f * w * Math.max(0f, sin(PI2 * phase + .4f)), 0f, 1f);
    }

    private void target() {
        if (kind == BONES) carried();
        else fox();
        float a = ease(air);
        if (a > 0f) {
            // Вверх — вытянулся в толчке, в верхней точке подобрался, вниз — лапами вперёд.
            float k = clamp(rise / 110f, -1f, 1f);
            float[][] leap = LEAPS[kind];
            float[] to = k > 0f ? leap[0] : leap[2];
            k = ease(Math.abs(k));
            for (int i = 0; i < WL; i++) goal[i] = lerp(goal[i], lerp(leap[1][i], to[i], k), a);
            plantL *= 1f - a;
            plantR *= 1f - a;
            goal[FLAT_L] *= 1f - a;
            goal[FLAT_R] *= 1f - a;
        }
        goal[HL + 1] -= .9f * goal[FLAT_L];
        goal[HR + 1] -= .9f * goal[FLAT_R];
        float roll = clamp(-lean * .0011f, -.35f, .35f);
        goal[PEL + 2] += roll;
        goal[TORSO + 2] += roll;
    }

    /** Лапа: часть цикла dur стоит на земле и уходит назад вместе с ней, потом переносится вперёд. Возвращает 1 на опоре. */
    private float foot(int ch, float side, float ph, float dur, float mid, float half, float lift) {
        ph -= (float) Math.floor(ph);
        boolean down = ph < dur;
        float k = down ? ph / dur : (ph - dur) / (1f - dur);
        set(ch, side, down ? 0f : lift * sin((float) (Math.PI * Math.pow(k, .75))), mid + half * (down ? 1f - 2f * k : 2f * ease(k) - 1f));
        return down ? 1f : 0f;
    }

    /** Ладонь лежит на опоре, после толчка перекатывается, к касанию раскрывается снова. */
    private static float flat(float ph, float dur, float off, float on) {
        ph -= (float) Math.floor(ph);
        return ph < dur ? 1f : ph < dur + off ? 1f - ease((ph - dur) / off) : ease((ph - 1f + on) / on);
    }

    private void set(int ch, float a, float b, float c) {
        goal[ch] = a;
        goal[ch + 1] = b;
        goal[ch + 2] = c;
    }

    private void spring() {
        for (int i = 0; i < SIZE; i++) {
            float to = goal[i];
            if (fresh || i >= FL && i < WL || i >= FLAT_L) {
                x[i] = y[i] = to;
                v[i] = 0f;
                continue;
            }
            float[] s = i < FL ? SPRING[i / 3] : SPRING_WRIST;
            float k1 = (float) (s[1] / (Math.PI * s[0])), w = PI2 * s[0], k3 = s[2] * s[1] / w;
            float k2 = Math.max(1f / (w * w), Math.max(STEP * STEP / 2f + STEP * k1 / 2f, STEP * k1));
            float dx = (to - x[i]) / STEP;
            x[i] = to;
            y[i] += STEP * v[i];
            v[i] += STEP * (to + k3 * dx - y[i] - k1 * v[i]) / k2;
        }
    }

    /** Опорная ладонь не плавает на пружине: берётся сама точка опоры. */
    private float now(int i, float k) {
        float plant = i >= HL && i < HL + 3 || i == WL ? plantL : i >= HR && i < HR + 3 || i == WR ? plantR : 0f;
        return lerp(lerp(old[i], y[i], k), goal[i], plant);
    }

    private Vector3f vec(int ch, float k) {
        return new Vector3f(now(ch, k), now(ch + 1, k), now(ch + 2, k));
    }

    private void solve(float k) {
        if (kind == BONES) reachOut(k);
        Vector3f hip = vec(HIP, k).add(new Vector3f(pulled).lerp(pull, k)), pel = vec(PEL, k), tor = vec(TORSO, k);
        Vector3f[] hands = {vec(HR, k), vec(HL, k)}, feet = {vec(FR, k), vec(FL, k)};
        Quaternionf pq = euler(pel.x, pel.y, pel.z), tq = euler(tor.x, tor.y, tor.z), legs = euler(0f, pel.y, pel.z);
        Vector3f waist = pq.transform(new Vector3f(0f, 5f, 0f)).add(hip);
        for (int i = 0; i < 2; i++) limit(hands[i], i == LEFT ? 1f : -1f, waist, tq, kind == BONES ? 0f : (1f - ease(air)) * (1f - .75f * ease(run)));
        // В прыжке всё тело клонится вокруг середины: вверх грудью, вниз лапами.
        float tip = kind != GALLOP ? 0f : -.42f * clamp(rise / 110f, -1f, 1f) * ease(air);
        Quaternionf all = new Quaternionf().rotationX(tip);
        body.bend = pel.x - tor.x;
        body.wrist = 0f;
        put(body, all, tq.transform(new Vector3f(0f, 7f, 0f)).add(waist), new Quaternionf(tq));
        for (int i = 0; i < 2; i++) {
            float s = i == LEFT ? 1f : -1f;
            Vector3f shoulder = tq.transform(new Vector3f(5f * s, 5f, 0f)).add(waist), thigh = legs.transform(new Vector3f(1.9f * s, 0f, 0f)).add(hip);
            limb(arms[i], all, shoulder, hands[i], kind != GALLOP ? new Vector3f(.9f * s, .35f, -.4f) : new Vector3f(.8f * s, .25f, -.6f), true, now(i == LEFT ? WL : WR, k), now(i == LEFT ? FLAT_L : FLAT_R, k));
            limb(this.legs[i], all, thigh, feet[i], kind != GALLOP ? new Vector3f(.9f * s, .1f, .8f) : new Vector3f(.6f * s, .1f, 1f), false, 0f, 0f);
        }
    }

    /** Рука не складывается в комок у плеча и не уходит за спину. */
    private static void limit(Vector3f hand, float s, Vector3f waist, Quaternionf tq, float weight) {
        if (weight <= 0f) return;
        Vector3f from = tq.transform(new Vector3f(5f * s, 5f, 0f)).add(waist), back = tq.transform(new Vector3f(0f, 0f, -1f)), d = new Vector3f(hand).sub(from);
        float b = d.dot(back), min = 7.5f;
        d.fma(soft(b, 1f) - b, back);
        float len = d.length();
        if (len < min + 2f) d.normalize(min + 2f * (float) Math.exp((len - min - 2f) / 2f));
        d.y = soft(d.y, -2.5f);
        if (d.length() < min) d.y = -(float) Math.sqrt(Math.max(6.25f, min * min - d.x * d.x - d.z * d.z));
        d.add(from);
        d.y = Math.max(d.y, -.9f);
        hand.lerp(d, weight);
    }

    /** Плечо и локоть (бедро и колено) по точке, куда достаёт конечность; pole — куда смотрит сустав. */
    static void limb(Part part, Quaternionf all, Vector3f from, Vector3f to, Vector3f pole, boolean arm, float wrist, float flat) {
        float l1 = arm ? ELBOW : KNEE, l2 = 6f;
        Vector3f d = new Vector3f(to).sub(from);
        float len = Math.max(d.length(), .001f);
        d.div(len);
        Vector3f at = new Vector3f(from);
        if (len > l1 + l2) at.fma(Math.min(1.5f, len - l1 - l2), d);
        len = clamp(len, Math.abs(l1 - l2) + 1.2f, l1 + l2 - .01f);
        float bend = (float) Math.acos(clamp((len * len - l1 * l1 - l2 * l2) / (2f * l1 * l2), -1f, 1f));
        float c = clamp((l1 * l1 + len * len - l2 * l2) / (2f * l1 * len), -1f, 1f), s = (float) Math.sqrt(1f - c * c);
        Vector3f side = new Vector3f(pole).fma(-pole.dot(d), d).normalize(), down = new Vector3f(d).mul(c).fma(s, side).normalize();
        Vector3f ahead = new Vector3f(side).mul(arm ? -1f : 1f);
        ahead.fma(-ahead.dot(down), down).normalize();
        Vector3f left = new Vector3f(down).negate().cross(ahead);
        Quaternionf q = new Quaternionf().setFromNormalized(new org.joml.Matrix3f(left, new Vector3f(down).negate(), ahead));
        part.bend = arm ? -bend : bend;
        part.wrist = 0f;
        if (arm) {
            // Предплечье: низ и перед после локтя. На опоре кисть ложится на землю при любом его наклоне.
            float cb = cos(bend), sb = sin(bend), dy = down.y * cb + ahead.y * sb, zy = ahead.y * cb - down.y * sb;
            float lie = clamp((float) Math.atan2(-dy, zy), -.4f, 2f);
            part.wrist = -lerp(wrist, lie, flat);
        }
        put(part, all, at, q);
    }

    /** Общий наклон тела и перевод в оси модели: y вниз от 24, z назад. */
    static void put(Part part, Quaternionf all, Vector3f at, Quaternionf q) {
        all.transform(at.sub(0f, 8f, 0f)).add(0f, 8f, 0f);
        q.premul(all);
        part.at.set(at.x, 24f - at.y, -at.z);
        part.turn.set(q.x, -q.y, -q.z, q.w);
    }

    static Quaternionf euler(float x, float y, float z) {
        return new Quaternionf().rotationYXZ(y, x, z);
    }

    private static float soft(float x, float max) {
        return x > max - 3f ? max - 3f + 3f * (float) Math.tanh((x - max + 3f) / 3f) : x;
    }

    private static float ease(float k) {
        k = clamp(k, 0f, 1f);
        return k * k * (3f - 2f * k);
    }

    private static float lerp(float a, float b, float k) {
        return a + (b - a) * k;
    }

    private static float clamp(float x, float a, float b) {
        return Math.max(a, Math.min(b, x));
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }
}
