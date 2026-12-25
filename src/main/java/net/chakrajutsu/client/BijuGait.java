package net.chakrajutsu.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Бег под покровом хвостатого: галоп (1–3 хвоста) и низкая дикая рысь (4 хвоста). Где в этот миг таз, корпус, ладони и ступни и под какими углами встают части модели.
 * Чистая математика без игры. Свой счёт в пикселях: x — влево, y — вверх от земли, z — вперёд; наружу отдаётся уже в осях модели.
 * Таз ведёт, корпус и кисти догоняют его на пружинах. Опорные ладони и ступни стоят на земле: фаза идёт от пройденного пути.
 */
final class BijuGait {
    static final int RIGHT = 0, LEFT = 1;
    /** Сустав от шарнира части: локоть, колено, пояс, запястье. */
    static final float ELBOW = 4f, KNEE = 6f, WAIST = 7f, WRIST = 7f;

    /** Часть модели: шарнир, поворот, сгиб в суставе и в запястье. */
    static final class Part {
        final Vector3f at = new Vector3f();
        final Quaternionf turn = new Quaternionf();
        float bend, wrist;
    }

    final Part body = new Part();
    final Part[] arms = {new Part(), new Part()}, legs = {new Part(), new Part()};

    /** Скорость (пиксели в секунду) и длина цикла, для которых поставлены галоп и рысь. */
    private static final float SPEED = 178f, STRIDE = 67.6f, WILD_SPEED = 214f, WILD_STRIDE = 64.2f, STEP = 1f / 120f, PI2 = (float) (Math.PI * 2);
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
    private static final float[][] WILD_LEAP = {
            {0, 9, -3, 1f, 0, 0, 1.05f, 0, 0, 9, 19, 9, -9, 19, 9, 3, 0, -14, -3, 0, -13},
            {0, 12, -4, 1f, 0, 0, .8f, 0, 0, 9.5f, 27, 2, -9.5f, 27, 1, 4, 7, 0, -4, 6, -4},
            {0, 12, -6, 1.7f, 0, 0, 1.9f, 0, 0, 6.5f, 1, 13, -6.5f, 1, 12, 4, 9, -6, -4, 9, -9}};

    private final float[] x = new float[SIZE], y = new float[SIZE], v = new float[SIZE], old = new float[SIZE], goal = new float[SIZE];
    private float phase, speed, air, rise, lean, spare, plantL, plantR;
    private boolean fresh = true, wild;

    void reset() {
        fresh = true;
    }

    /** wild — рысь четырёх хвостов вместо галопа; dt — секунды с прошлого кадра, forward — скорость (пиксели в секунду), side — ускорение влево в повороте, up — вертикальная скорость. */
    void step(boolean wild, float dt, float forward, float side, float up, boolean ground) {
        this.wild = wild;
        if (fresh) {
            speed = forward;
            air = ground ? 0f : 1f;
            rise = up;
            lean = phase = spare = 0f;
        }
        spare += Math.min(dt, .1f);
        while (spare >= STEP || fresh) {
            if (!fresh) spare -= STEP;
            speed += (forward - speed) * STEP * 8f;
            rise += (up - rise) * STEP * 14f;
            lean += (side - lean) * STEP * 6f;
            float was = air;
            air = clamp(air + (ground ? STEP : -STEP) * -9f, 0f, 1f);
            // Приземлился: шаг продолжается с касания ладоней.
            if (was > .5f && air <= .5f) phase = (float) Math.floor(phase) + .45f;
            phase += speed * STEP / ((wild ? WILD_STRIDE : STRIDE) * reach());
            if (phase > 1000f) phase -= 1000f;
            target();
            System.arraycopy(y, 0, old, 0, SIZE);
            spring();
            if (fresh) System.arraycopy(y, 0, old, 0, SIZE);
            fresh = false;
        }
        solve(spare / STEP);
    }

    /** Медленнее бежит — короче прыжок галопа, а не только реже. */
    private float reach() {
        return clamp((float) Math.sqrt(Math.max(speed, 0f) / (wild ? WILD_SPEED : SPEED)), .55f, 1.25f);
    }

    /** Галоп: задние лапы вместе, передние вместе, тело сжимается и вытягивается. */
    private void gallop() {
        float ph = phase, c = PI2 * ph, r = reach(), h = Math.min(1f, r + .1f);
        // Ведущая сторона меняется через шаг: у ног на вытяжении, у рук только в воздухе.
        float sd = (Math.floorMod((int) Math.floor(ph + .5f), 2) == 1) ? 1f : -1f, sh = (Math.floorMod((int) Math.floor(ph - .1f), 2) == 1) ? 1f : -1f;
        float g = .5f + .5f * cos(c - PI2 * .93f), ex = 1f - g, up = Math.abs(sin(c + .35f)), sin = sin(c);
        set(HIP, 0f, 8.3f + (2.6f * up + 1.1f * g) * h, -5f + 2.2f * ex * r);
        set(PEL, lerp(1.52f, .72f, g), .12f * sd * sin, .1f * sd);
        set(TORSO, lerp(1.34f, 1.98f, g), -.1f * sd * sin, .06f * sd);
        foot(FL, 3.8f, ph + .03f * sd, .26f, -4.5f, 9f * r, 5f);
        foot(FR, -3.8f, ph - .05f * sd, .26f, -4.5f, 9f * r, 5f);
        plantL = foot(HL, 4.6f, ph - .45f - .05f * sh, .25f, 10.5f, 8.5f * r, 6f);
        plantR = foot(HR, -4.6f, ph - .45f + .05f * sh, .25f, 10.5f, 8.5f * r, 6f);
        goal[FLAT_L] = flat(ph - .45f - .05f * sh, .25f);
        goal[FLAT_R] = flat(ph - .45f + .05f * sh, .25f);
        goal[WL] = goal[WR] = -.85f;
    }

    /** Рысь: ниже и шире, лапы по диагонали, спина виляет. */
    private void trot() {
        float ph = phase, c = PI2 * ph, r = reach(), s = sin(c + .5f), twice = cos(2f * c);
        set(HIP, -1.5f * s, 6.7f + 1.5f * Math.abs(sin(c + .3f)) * Math.min(1f, r + .1f), -4.5f);
        set(PEL, 1.38f + .08f * twice, .34f * s, .16f * s);
        set(TORSO, 1.58f - .1f * twice, -.38f * s, -.2f * s);
        foot(FL, 5f, ph, .28f, -3.5f, 9f * r, 5f);
        foot(FR, -5f, ph + .5f, .28f, -3.5f, 9f * r, 5f);
        plantL = foot(HL, 7f, ph + .53f, .28f, 9f, 9f * r, 6.5f);
        plantR = foot(HR, -7f, ph + .03f, .28f, 9f, 9f * r, 6.5f);
        goal[FLAT_L] = flat(ph + .53f, .28f);
        goal[FLAT_R] = flat(ph + .03f, .28f);
        goal[WL] = goal[WR] = -.8f;
    }

    private void target() {
        if (wild) trot();
        else gallop();
        float a = ease(air);
        if (a > 0f) {
            // Вверх — вытянулся в толчке, в верхней точке подобрался, вниз — лапами вперёд.
            float k = clamp(rise / 110f, -1f, 1f);
            float[][] leap = wild ? WILD_LEAP : LEAP;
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
    private static float flat(float ph, float dur) {
        ph -= (float) Math.floor(ph);
        return ph < dur ? 1f : ph < dur + .15f ? 1f - ease((ph - dur) / .15f) : ease((ph - .82f) / .18f);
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
        Vector3f hip = vec(HIP, k), pel = vec(PEL, k), tor = vec(TORSO, k);
        Vector3f[] hands = {vec(HR, k), vec(HL, k)}, feet = {vec(FR, k), vec(FL, k)};
        Quaternionf pq = euler(pel.x, pel.y, pel.z), tq = euler(tor.x, tor.y, tor.z), legs = euler(0f, pel.y, pel.z);
        Vector3f waist = pq.transform(new Vector3f(0f, 5f, 0f)).add(hip);
        for (int i = 0; i < 2; i++) limit(hands[i], i == LEFT ? 1f : -1f, waist, tq, 1f - ease(air));
        // В прыжке всё тело клонится вокруг середины: вверх грудью, вниз лапами.
        float tip = wild ? 0f : -.42f * clamp(rise / 110f, -1f, 1f) * ease(air);
        Quaternionf all = new Quaternionf().rotationX(tip);
        body.bend = pel.x - tor.x;
        body.wrist = 0f;
        put(body, all, tq.transform(new Vector3f(0f, 7f, 0f)).add(waist), new Quaternionf(tq));
        for (int i = 0; i < 2; i++) {
            float s = i == LEFT ? 1f : -1f;
            Vector3f shoulder = tq.transform(new Vector3f(5f * s, 5f, 0f)).add(waist), thigh = legs.transform(new Vector3f(1.9f * s, 0f, 0f)).add(hip);
            limb(arms[i], all, shoulder, hands[i], wild ? new Vector3f(.9f * s, .35f, -.4f) : new Vector3f(.8f * s, .25f, -.6f), true, now(i == LEFT ? WL : WR, k), now(i == LEFT ? FLAT_L : FLAT_R, k));
            limb(this.legs[i], all, thigh, feet[i], wild ? new Vector3f(.9f * s, .1f, .8f) : new Vector3f(.6f * s, .1f, 1f), false, 0f, 0f);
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
    private static void limb(Part part, Quaternionf all, Vector3f from, Vector3f to, Vector3f pole, boolean arm, float wrist, float flat) {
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
    private static void put(Part part, Quaternionf all, Vector3f at, Quaternionf q) {
        all.transform(at.sub(0f, 8f, 0f)).add(0f, 8f, 0f);
        q.premul(all);
        part.at.set(at.x, 24f - at.y, -at.z);
        part.turn.set(q.x, -q.y, -q.z, q.w);
    }

    private static Quaternionf euler(float x, float y, float z) {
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
