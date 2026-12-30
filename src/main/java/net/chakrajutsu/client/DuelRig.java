package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Скелет и движения тайдзюцу. Только математика, без Minecraft: позы можно смотреть отдельно от игры.
 * <p>Поза задаётся не углами, а тем, где что находится: таз, наклон и поворот корпуса, куда пришли кулаки и где стоят ступни. Углы плеча,
 * локтя, бедра и колена считаются сами (двухзвенная обратная кинематика), поэтому ступни стоят на земле, а кулак приходит точно в цель.
 * <p>Единицы и оси — модели игрока: 16 на блок, y вниз (земля — 24), вперёд −z, влево +x.
 */
public final class DuelRig {
    /** Каналы позы: таз, корпус (x — наклон вперёд, y — левым плечом вперёд, z — вбок), поворот всего тела, голова (добавка к взгляду),
     *  кулаки, ступни, куда смотрят локти и колени, поворот таза. */
    static final int HIP = 0, TORSO = 3, ROOT = 6, HEAD = 7, HL = 10, HR = 13, FL = 16, FR = 19, EL = 22, ER = 25, KL = 28, KR = 31, PELVIS = 34, N = 35;
    static final float GROUND = 24f;
    /** Плечо до локтя и локоть до кулака; бедро и голень. */
    static final float ARM1 = 4f, ARM2 = 6f, LEG1 = 6f, LEG2 = 6f;

    /** Виды движений (те же числа, что DuelPayload.ANIM_*). */
    static final int PUNCH = 0, KICK = 1, SLASH = 2, BLOCK = 3, UPPERCUT = 4, RISING = 5, AIR = 6, SLAM = 7, STAGGER = 8, COUNTER = 9, HIT = 10, LAUNCHED = 11, BLOW = 12, STANCE = 13,
            THROW = 14, SWEEP = 15;

    // ------------------------------------------------------------------ поза

    static final class Pose {
        final float[] v = new float[N];

        Pose copy() {
            Pose p = new Pose();
            System.arraycopy(v, 0, p.v, 0, N);
            return p;
        }

        Pose set(int at, float x, float y, float z) {
            v[at] = x;
            v[at + 1] = y;
            v[at + 2] = z;
            return this;
        }

        Pose add(int at, float x, float y, float z) {
            return set(at, v[at] + x, v[at + 1] + y, v[at + 2] + z);
        }

        Pose one(int at, float x) {
            v[at] = x;
            return this;
        }

        Pose hip(float x, float y, float z) { return set(HIP, x, y, z); }
        Pose torso(float x, float y, float z) { return set(TORSO, x, y, z); }
        Pose head(float x, float y, float z) { return set(HEAD, x, y, z); }
        Pose left(float x, float y, float z) { return set(HL, x, y, z); }
        Pose right(float x, float y, float z) { return set(HR, x, y, z); }
        Pose footL(float x, float y, float z) { return set(FL, x, y, z); }
        Pose footR(float x, float y, float z) { return set(FR, x, y, z); }

        /** Всё тело вперёд на z (выпад): ступни, таз и кулаки; опорная ступня отстаёт. */
        Pose lunge(float z) {
            v[HIP + 2] -= z;
            v[HL + 2] -= z;
            v[HR + 2] -= z;
            v[FL + 2] -= z;
            v[FR + 2] -= z * 0.7f;
            return this;
        }
    }

    static Pose mix(Pose a, Pose b, float k) {
        Pose p = new Pose();
        for (int i = 0; i < N; i++) p.v[i] = a.v[i] + (b.v[i] - a.v[i]) * k;
        return p;
    }

    /** То же движение другой стороной. */
    static Pose mirror(Pose a) {
        Pose p = a.copy();
        for (int[] s : new int[][]{{HL, HR}, {FL, FR}, {EL, ER}, {KL, KR}}) {
            p.set(s[0], -a.v[s[1]], a.v[s[1] + 1], a.v[s[1] + 2]);
            p.set(s[1], -a.v[s[0]], a.v[s[0] + 1], a.v[s[0] + 2]);
        }
        for (int i : new int[]{HIP, TORSO + 1, TORSO + 2, ROOT, HEAD + 1, HEAD + 2, PELVIS}) p.v[i] = -a.v[i];
        return p;
    }

    /** Боевая стойка: левая нога и плечо впереди, колени согнуты, кулаки у подбородка. */
    static Pose stance() {
        return new Pose().hip(0f, 13.6f, 0f).torso(0.14f, 0.5f, 0f).head(0.06f, 0f, 0f)
                .left(2.6f, 1.2f, -9.5f).right(-2.6f, 2.0f, -6.2f).footL(3.0f, GROUND, -4.6f).footR(-3.4f, GROUND, 4.6f)
                .set(EL, 0.5f, 1f, 0.2f).set(ER, -0.6f, 1f, 0.3f).set(KL, 0.15f, 0f, -1f).set(KR, -0.35f, 0f, -1f).one(PELVIS, 0.35f);
    }

    /** Стойка дышит: пружинит в коленях, вес переходит с ноги на ногу, кулаки не застывают. air — висит в воздухе, ноги поджаты. */
    static Pose live(float seconds, float seed, boolean air) {
        Pose p = stance();
        float t = seconds + seed;
        float spring = (float) Math.sin(t * 6.2f), sway = (float) Math.sin(t * 2.3f);
        p.v[HIP + 1] += 0.45f * spring;
        p.add(HIP, 0.45f * sway, 0f, 0.35f * (float) Math.sin(t * 3.1f));
        p.add(HL, 0.3f * sway, 0.45f * (float) Math.sin(t * 6.2f + 0.8f), 0.5f * (float) Math.sin(t * 3.1f + 1f));
        p.add(HR, 0.3f * sway, 0.4f * (float) Math.sin(t * 6.2f + 1.6f), 0.35f * (float) Math.sin(t * 3.1f + 2f));
        p.v[TORSO + 1] += 0.05f * sway;
        p.v[TORSO + 2] += 0.025f * sway;
        if (air) {
            p.hip(0f, 12f + 0.5f * spring, 0f).torso(0.3f, 0.35f, 0f);
            p.footL(2.6f, 19.5f, -4.5f).footR(-2.8f, 21.5f, 4f);
        }
        return p;
    }

    /** Шаги в стойке: phase — фаза шага, (dx, dz) — куда идёт тело (доля обычного шага). */
    static void walk(Pose p, float phase, float dx, float dz) {
        float s = (float) Math.sin(phase), c = (float) Math.cos(phase), how = Math.min(1f, (float) Math.hypot(dx, dz));
        p.add(FL, dx * 3.2f * s, -2f * Math.max(0f, c) * how, dz * 3.2f * s);
        p.add(FR, -dx * 3.2f * s, -2f * Math.max(0f, -c) * how, -dz * 3.2f * s);
        p.v[HIP + 1] -= 0.4f * Math.abs(c) * how;
    }

    // ------------------------------------------------------------------ движение

    static final int LIN = 0, IN = 1, OUT = 2, SMOOTH = 3;

    static float ease(int e, float x) {
        x = Math.max(0f, Math.min(1f, x));
        return switch (e) {
            case IN -> x * x * (0.4f + 0.6f * x);
            case OUT -> 1f - (1f - x) * (1f - x) * (1f - x);
            case SMOOTH -> x * x * (3f - 2f * x);
            default -> x;
        };
    }

    /** Кадр: к моменту at (мс) тело приходит в pose; null — в живую стойку. */
    record Key(float at, Pose pose, int ease) {}

    static final class Clip {
        final List<Key> keys = new ArrayList<>();
        /** Дрожь напряжения, пока держит замах. */
        float tremble;

        Clip to(float at, Pose pose, int ease) {
            keys.add(new Key(at, pose, ease));
            return this;
        }

        float length() {
            return keys.isEmpty() ? 0f : keys.get(keys.size() - 1).at();
        }

        /** Поза в момент t: from — с чего начали, live — стойка сейчас. */
        Pose at(float t, Pose from, Pose live) {
            Pose a = from;
            float ta = 0f;
            for (Key k : keys) {
                Pose b = k.pose() == null ? round(live, a) : k.pose();
                if (t < k.at()) {
                    Pose p = mix(a, b, ease(k.ease(), k.at() <= ta ? 1f : (t - ta) / (k.at() - ta)));
                    if (tremble > 0f) p.add(HIP, tremble * (float) Math.sin(t * 0.09f), 0f, 0f);
                    return p;
                }
                a = b;
                ta = k.at();
            }
            return a;
        }
    }

    /** Стойка после разворота: полный круг не раскручивается обратно, а так и остаётся кругом. */
    private static Pose round(Pose live, Pose before) {
        float turn = (float) (Math.PI * 2 * Math.round(before.v[ROOT] / (Math.PI * 2)));
        return turn == 0f ? live : live.copy().one(ROOT, live.v[ROOT] + turn);
    }

    /**
     * Удар, который приходит в цель через contact мс: замах (если есть время), сам удар с разгоном, короткая задержка, проводка и возврат.
     * Уже стоит в замахе — начинает с него.
     */
    private static Clip strike(float contact, Pose wind, Pose mid, Pose hit, Pose follow, float back) {
        Clip c = new Clip();
        float go = Math.min(contact, 120f);
        if (contact > 170f) c.to(contact - go, wind, SMOOTH);
        if (mid != null && contact >= 90f) c.to(contact - go * 0.45f, mid, IN);
        c.to(contact, hit, mid == null ? IN : OUT);
        c.to(contact + 60f, hit, LIN);
        c.to(contact + 150f, follow, OUT);
        c.to(contact + 150f + back, null, SMOOTH);
        return c;
    }

    /** Где цель перед бьющим: u — вправо от самого противника (он стоит лицом, значит для бьющего это влево), v — высота от ступней. */
    static float tx(float u) {
        return u * 14f;
    }

    static float ty(float v) {
        return GROUND - v * 15.5f;
    }

    /** Насколько низко бьёт: 0 — в голову, 1 — в ноги. */
    private static float low(float v) {
        return Math.max(0f, Math.min(1f, (1.45f - v) / 1.1f));
    }

    /** Замах (последний = null) и удар. Порядок кадров: замах, середина (или null), попадание, проводка. */
    private static Pose[] attack(int kind, int turn, float u0, float v0, float u1, float v1, float lunge, boolean air) {
        Pose s = air ? live(0f, 0f, true) : stance();
        float x = tx(u0), y = ty(v0), lo = low(v0), z = -17f - lunge;
        Pose wind, mid = null, hit, follow;
        switch (kind) {
            case KICK -> {
                return kick(s, u0, v0, u1, v1, lunge, turn, air);
            }
            case UPPERCUT -> {
                wind = s.copy().hip(-0.6f, 16.6f, 0.5f).torso(0.42f, -0.35f, -0.12f).right(-5f, 11f, -2.5f).left(2f, 2.5f, -7.5f).set(ER, -0.5f, 0.2f, 1f).head(-0.1f, 0f, 0f);
                mid = s.copy().hip(0f, 14.4f, -2f - lunge * 0.6f).torso(0.2f, 0.1f, 0f).right(-3f, 6f, -10f - lunge * 0.6f).left(4f, 4f, -5f - lunge * 0.6f).set(ER, -0.3f, 1f, 0.4f);
                hit = s.copy().lunge(lunge).hip(0.4f, 11.9f, -2.5f - lunge).torso(-0.16f, -0.6f, 0.1f).right(0.5f, -5f, -9.5f - lunge).left(5f, 5.5f, -3f - lunge)
                        .set(ER, -0.5f, 1f, -0.4f).head(-0.25f, 0f, 0f).one(PELVIS, -0.2f);
                hit.add(FR, 0.6f, -1.2f, -1.5f);
                follow = hit.copy().right(1.5f, -8f, -5.5f - lunge).torso(-0.24f, -0.75f, 0.14f);
            }
            case RISING -> {
                wind = s.copy().hip(0.6f, 14.2f, 0.5f).torso(0.34f, 0.2f, 0f).footR(-2f, 20.5f, 5.5f).left(4.5f, 4f, -7f).right(-5f, 5.5f, -2f);
                mid = s.copy().hip(0.4f, 12.8f, -2f - lunge).torso(0.05f, 0f, 0f).footL(1.6f, GROUND, -2f - lunge).footR(-1.6f, 15f, -8.5f - lunge).left(7f, 5f, -4f - lunge).right(-7f, 6f, 0f - lunge).set(KR, -0.1f, -0.6f, -1f);
                hit = s.copy().hip(0.2f, 12.3f, -2.5f - lunge).torso(-0.62f, -0.1f, 0f).footL(1.4f, GROUND, -1f - lunge).footR(-1.2f, 0.8f, -8f - lunge)
                        .left(8.5f, 6f, 3f - lunge).right(-8.5f, 6.5f, 4f - lunge).set(KR, 0f, -0.3f, -1f).set(EL, 0.6f, 0.6f, 1f).set(ER, -0.6f, 0.6f, 1f).head(0.3f, 0f, 0f).one(PELVIS, 0f);
                hit.v[FL + 1] -= 0.8f;
                follow = hit.copy().footR(-1f, -1.5f, -4f - lunge).torso(-0.7f, -0.15f, 0f);
            }
            case SLASH -> {
                float du = u1 - u0, dv = v1 - v0;
                if (Math.abs(du) + Math.abs(dv) < 0.05f) { // точка — косой разрез сверху вниз
                    du = 0.45f;
                    dv = -0.45f;
                }
                float len = (float) Math.hypot(du, dv), cx = tx((u0 + u1) * 0.5f), cy = ty((v0 + v1) * 0.5f), ax = du / len, ay = -dv / len;
                // Замах сбоку от головы, а не перед лицом.
                float open = -ax; // откуда идёт клинок: −1 — справа от себя
                wind = s.copy().hip(0f, 13.8f, 0.8f).torso(0.12f, 0.35f - 0.6f * open, 0f).right(ax > 0f ? -10.5f : clamp(cx - ax * 10f, 2f, 7f), clamp(cy - ay * 10f, -4f, 15f), ax > 0f ? 2.5f : -7.5f).left(3.5f, 3f, -7f).set(ER, -1f, 0.2f, 0.4f);
                mid = s.copy().lunge(lunge * 0.8f).torso(0.2f, 0.1f, 0f).right(cx - ax * 5f, cy - ay * 5f, -13f - lunge * 0.8f).set(ER, -1f, 0.5f, 0.2f);
                hit = s.copy().lunge(lunge).torso(0.26f, -0.25f + 0.5f * open, 0f).right(cx + ax * 4f, cy + ay * 4f, -14f - lunge).left(5f, 5f, -2f - lunge).set(ER, -0.8f, 0.8f, 0.2f);
                follow = hit.copy().torso(0.3f, -0.35f + 0.9f * open, 0.1f * ax).right(clamp(cx + ax * 11f, -11f, 8f), clamp(cy + ay * 11f, -8f, 17f), -6f - lunge);
            }
            case THROW -> { // захват обеими руками за ворот и бросок через плечо: корпус доворачивается, руки уходят за спину
                wind = s.copy().hip(0f, 14.5f, 0.5f).torso(0.25f, 0f, 0f).right(-4f, 4f, -9f).left(4f, 4f, -9f).set(ER, -0.6f, 0.5f, 0.4f).set(EL, 0.6f, 0.5f, 0.4f);
                mid = s.copy().lunge(lunge).hip(0f, 15.5f, -2f - lunge).torso(0.35f, 0f, 0f).right(-3.5f, 2f, -14f - lunge).left(3.5f, 2f, -14f - lunge);
                hit = s.copy().lunge(lunge).hip(-0.5f, 16f, -1f - lunge).torso(0.55f, 1.3f, 0.15f).right(-2f, -2f, -6f - lunge).left(6f, -4f, -3f - lunge)
                        .head(0.2f, 0.4f, 0f).one(PELVIS, 0.9f);
                follow = hit.copy().torso(0.7f, 1.6f, 0.2f).right(2f, 3f, 2f - lunge).left(7f, 1f, 3f - lunge);
            }
            case SWEEP -> { // подсечка: присел, опора на руку, нога по полу полукругом
                wind = s.copy().hip(0.6f, 17.5f, 1f).torso(0.45f, 0.5f, 0f).left(5f, 12f, -5f).right(-5f, 10f, -1f).footR(-4f, GROUND, 4f).one(PELVIS, 0.5f);
                mid = s.copy().hip(1f, 19f, -0.5f - lunge * 0.5f).torso(0.5f, 0f, 0.1f).footL(2.5f, GROUND, 0.5f).footR(-10f, GROUND - 1f, -4f - lunge * 0.5f)
                        .left(6f, 20f, -2f).right(-6f, 14f, 0f).one(PELVIS, -0.3f);
                hit = s.copy().hip(1.2f, 19.5f, -1f - lunge * 0.5f).torso(0.5f, -0.6f, 0.2f).footL(2.5f, GROUND, 0.5f).footR(-6f, GROUND - 1f, -13f - lunge)
                        .set(KR, -0.2f, -0.2f, -0.2f).left(6f, 21f, -2f).right(-6f, 14f, 0f).one(PELVIS, -0.9f);
                follow = hit.copy().footR(3f, GROUND - 1f, -12f - lunge).torso(0.5f, -1.1f, 0.2f).one(PELVIS, -1.3f);
            }
            case COUNTER -> { // встречный: уход корпусом с линии и прямой через руку
                wind = s.copy().hip(1.4f, 14.6f, -1f).torso(0.3f, 0.7f, 0.2f).right(-5f, 3.5f, -2f);
                hit = s.copy().lunge(lunge).hip(1.6f, 14.2f, -4f - lunge).torso(0.34f, -0.75f, 0.22f).right(x, y, z).left(3f, 1.5f, -5f - lunge).one(PELVIS, -0.35f);
                hit.add(FR, 0.8f, -1f, -2f);
                follow = hit.copy().add(HR, 2f, 1.5f, 2f);
            }
            case AIR -> {
                if (turn % 3 == 2) return kick(s, -0.4f, 1.1f, 0.4f, 1.1f, lunge, turn, true);
                return attack(PUNCH, turn % 3, 0f, 1.2f, 0f, 1.2f, lunge, true);
            }
            case SLAM -> { // топор: пятка над головой и вниз
                wind = s.copy().hip(0f, 11.5f, 0f).torso(-0.35f, 0f, 0f).footR(-1.5f, 0f, -5f).footL(2.5f, 22f, 2.5f).left(7f, -5f, -2f).right(-7f, -5f, -2f).set(KR, 0f, -0.5f, -1f).set(EL, 1f, 0f, 0f).set(ER, -1f, 0f, 0f);
                mid = wind.copy().footR(-1.2f, 4f, -10f - lunge * 0.5f).torso(0.1f, 0f, 0f);
                hit = s.copy().hip(0f, 11.5f, -2f - lunge).torso(0.7f, 0f, 0f).footR(-1f, 17.5f, -11.5f - lunge).footL(2.6f, 20f, 6f - lunge).left(6f, 9f, -3f - lunge).right(-6f, 9f, -3f - lunge).head(0.2f, 0f, 0f);
                follow = hit.copy().footR(-1f, 22f, -7f - lunge).torso(0.85f, 0f, 0f);
            }
            default -> { // рука: джеб, прямой, хук, прямой в корпус — по очереди
                switch (turn % 4) {
                    case 0 -> { // джеб передней
                        wind = s.copy().hip(0f, 13.8f + 2f * lo, 0.8f).torso(0.16f, 0.2f, 0f).left(4.5f, 3f, -4.5f).right(-2.2f, 1.4f, -6.5f);
                        hit = s.copy().lunge(lunge).hip(0.3f, 13.6f + 3f * lo, -2.5f - lunge).torso(0.22f + 0.35f * lo, 0.95f, 0.04f).left(x, y, z).right(-1.6f, 1.2f + 2.5f * lo, -7f - lunge).one(PELVIS, 0.55f).set(EL, 0.8f, 0.7f, 0.2f);
                        follow = hit.copy().add(HL, 0.5f, 0.5f, 3f);
                    }
                    case 2 -> { // хук передней: локоть в сторону, кулак по дуге
                        wind = s.copy().hip(0.8f, 14f + 2f * lo, 0.5f).torso(0.18f, 0.05f, 0.08f).left(9f, 3.5f + 3f * lo, -2.5f).right(-2.2f, 1.4f, -6f).set(EL, 1f, 0.2f, 0.4f);
                        mid = s.copy().lunge(lunge * 0.7f).hip(0.4f, 13.8f + 3f * lo, -1.5f - lunge * 0.7f).torso(0.2f + 0.3f * lo, 0.6f, 0f).left(x + 8f, y, -10f - lunge * 0.7f).right(-2f, 1.4f + 2.5f * lo, -6.5f - lunge * 0.7f).set(EL, 1f, 0f, 0.3f);
                        hit = s.copy().lunge(lunge).hip(-0.6f, 13.8f + 3f * lo, -2.5f - lunge).torso(0.22f + 0.35f * lo, 1.25f, -0.08f).left(x - 0.5f, y, -13.5f - lunge).right(-1.8f, 1.4f + 2.5f * lo, -6.5f - lunge).set(EL, 1f, -0.1f, 0.2f).one(PELVIS, 0.8f);
                        follow = hit.copy().torso(0.22f + 0.35f * lo, 1.45f, -0.12f).left(x - 7f, y + 1f, -10f - lunge);
                    }
                    default -> { // прямой задней: таз и плечо доворачиваются, пятка отрывается
                        float dip = turn % 4 == 3 ? 1.6f : 0f;
                        wind = s.copy().hip(-0.6f, 13.9f + dip + 2f * lo, 1.4f).torso(0.12f, 0.85f, 0f).right(-5.8f, 3.5f, -0.5f).left(2.4f, 0.8f, -9f);
                        hit = s.copy().lunge(lunge).hip(0.5f, 13.6f + dip + 3f * lo, -3.2f - lunge).torso(0.28f + 0.35f * lo, -0.72f, 0.06f).right(x, y, z).left(3.2f, 1.4f + 2.5f * lo, -5f - lunge).one(PELVIS, -0.35f).set(ER, -0.8f, 0.7f, 0.2f);
                        hit.add(FR, 0.8f, -1.2f, -2.2f).set(KR, 0.1f, 0.2f, -1f);
                        follow = hit.copy().add(HR, 1.5f, 1f, 3f);
                    }
                }
            }
        }
        return new Pose[]{wind, mid, hit, follow};
    }

    /**
     * Нога по линии. Вбок — маваши с той стороны, откуда идёт линия (каждый третий — с разворота через спину); вниз — топор; вверх — прямой
     * удар снизу. Бьёт правой, левая — зеркально.
     */
    private static Pose[] kick(Pose s, float u0, float v0, float u1, float v1, float lunge, int turn, boolean air) {
        float du = u1 - u0, dv = v1 - v0, v = (v0 + v1) * 0.5f;
        boolean side = Math.abs(du) >= Math.abs(dv) * 0.6f, left = side && du < 0;
        float x = tx((u0 + u1) * 0.5f), y = ty(Math.max(0.35f, v));
        if (left) {
            x = -x;
            s = mirror(s);
        }
        Pose wind, mid, hit, follow;
        float g = air ? 20f : GROUND, l = lunge;
        if (side) {
            boolean spin = turn % 3 == 2;
            float from = spin ? (float) Math.PI * 2f : 0f; // разворот через спину: к попаданию круг почти замкнут
            wind = s.copy().hip(0.5f, 14f, 0.8f).torso(0.16f, 0.6f, 0f).left(3f, 2f, -8f).right(-5f, 4f, -2f).footR(-3.6f, g, 5.5f).one(PELVIS, 0.5f);
            mid = s.copy().hip(1f, 12.6f, -1.5f - l * 0.7f).torso(0.05f, 0.1f, 0.15f).footL(1.8f, g, -1f - l * 0.7f).footR(-8.5f, Math.min(19f, y + 5f), 2f - l * 0.7f)
                    .set(KR, -1f, -0.5f, -0.5f).left(4f, 2f, -6f - l * 0.7f).right(-7f, 4f, 1f - l * 0.7f).one(PELVIS, -0.2f).one(ROOT, spin ? from * 0.55f : 0f);
            hit = s.copy().hip(1.4f, 12.2f, -2.5f - l).torso(-0.18f, -0.75f, 0.42f).footL(1.2f, g, 0.5f - l).footR(x, y, -14.5f - l)
                    .set(KR, -0.8f, -0.6f, -0.2f).left(2.5f, 2.5f, -5f - l).right(-8f, 7.5f, 3.5f - l).set(ER, -0.6f, 0.4f, 1f).head(0.1f, 0.1f, -0.2f).one(PELVIS, -0.9f).one(ROOT, from);
            follow = hit.copy().footR(x + 9f, y + 2f, -9f - l).torso(-0.1f, -1.05f, 0.3f).one(PELVIS, -1.2f);
            if (spin) wind.one(ROOT, 0.5f);
        } else if (dv < 0) { // топор
            wind = s.copy().hip(0.4f, 14f, 0.8f).torso(0.2f, 0.3f, 0f).footR(-2.4f, g - 2f, 5f);
            mid = s.copy().hip(0.4f, 12.1f, -1.5f - l).torso(-0.5f, 0f, 0f).footL(1.5f, g, -1f - l).footR(x - 1f, Math.max(0f, y - 11f), -8.5f - l).left(7.5f, 4f, -1f - l).right(-7.5f, 4f, 0f - l).set(KR, 0f, -0.5f, -1f);
            hit = s.copy().hip(0.4f, 12.6f, -2.5f - l).torso(0.3f, -0.1f, 0f).footL(1.6f, g, -0.5f - l).footR(x - 0.5f, y, -14f - l).left(6.5f, 6f, -2f - l).right(-6.5f, 7f, -1f - l).set(KR, 0f, -0.3f, -1f).one(PELVIS, 0f);
            follow = hit.copy().footR(x - 0.5f, Math.min(21f, y + 8f), -11.5f - l).torso(0.45f, -0.1f, 0f);
        } else { // прямой снизу вверх
            wind = s.copy().hip(0.5f, 14f, 0.8f).torso(0.24f, 0.3f, 0f).footR(-2.4f, g - 2f, 5f);
            mid = s.copy().hip(0.4f, 12.8f, -1.5f - l).torso(0.05f, 0f, 0f).footL(1.6f, g, -1.5f - l).footR(-1.6f, 17f, -8f - l).left(6f, 4f, -4f - l).right(-6f, 5f, -1f - l).set(KR, 0f, -0.7f, -1f);
            hit = s.copy().hip(0.3f, 12.4f, -2.5f - l).torso(-0.35f, -0.1f, 0f).footL(1.4f, g, -0.5f - l).footR(x - 0.5f, y, -13.5f - l).left(7f, 6f, 0f - l).right(-7f, 6.5f, 1.5f - l).set(KR, 0f, -0.4f, -1f).one(PELVIS, 0f);
            follow = hit.copy().footR(x - 0.5f, y - 3f, -11f - l);
        }
        Pose[] out = {wind, mid, hit, follow};
        if (left) for (int i = 0; i < 4; i++) out[i] = mirror(out[i]);
        return out;
    }

    private static float clamp(float v, float a, float b) {
        return Math.max(a, Math.min(b, v));
    }

    /** Замах, который держит, пока противник решает, отбивать ли: hold мс, потом возвращается в стойку. */
    static Clip windup(int kind, int turn, float u0, float v0, float u1, float v1, float hold, boolean air) {
        Clip c = new Clip();
        Pose w = attack(kind, turn, u0, v0, u1, v1, 0f, air)[0];
        Pose deeper = w.copy();
        deeper.v[HIP + 1] += 0.6f;
        deeper.v[HIP + 2] += 0.5f;
        c.to(220f, w, OUT).to(Math.max(300f, hold), deeper, SMOOTH).to(Math.max(300f, hold) + 260f, null, SMOOTH);
        c.tremble = 0.06f;
        return c;
    }

    /** Сам удар: в цель через contact мс; lunge — на сколько подаётся вперёд. */
    static Clip blow(int kind, int turn, float u0, float v0, float u1, float v1, float contact, float lunge, boolean air) {
        Pose[] a = attack(kind, turn, u0, v0, u1, v1, lunge, air);
        boolean leg = kind == KICK || kind == RISING || kind == SLAM || kind == SWEEP || kind == AIR && turn % 3 == 2;
        return strike(contact, a[0], a[1], a[2], a[3], leg ? 330f : 260f);
    }

    /**
     * Замах с нажатия (0.9.1.7): поза идёт за точкой (u, v) на теле противника и углубляется — depth 0…1, 1 — после Taijutsu.STRONG тиков:
     * сильный удар виден по низкому тазу, отведённому назад кулаку (или колену) и закрученному корпусу.
     */
    static Pose windPose(int kind, int turn, float u, float v, float depth, boolean air) {
        Pose s = air ? live(0f, 0f, true) : stance();
        Pose w = attack(kind, turn, u, v, u, v, 0f, air)[0];
        if (depth < 0.5f) return mix(mix(s, w, 0.65f), w, depth * 2f);
        Pose deep = w.copy();
        deep.add(HIP, 0f, 1.4f, 1.6f);
        deep.v[TORSO] += 0.08f;
        deep.v[TORSO + 1] *= 1.4f;
        int back = w.v[HL + 2] > w.v[HR + 2] ? HL : HR; // какая рука отведена — её ещё дальше
        deep.add(back, 0f, 0.6f, 2.8f);
        if (kind == KICK) deep.add(w.v[FL + 1] < w.v[FR + 1] ? FL : FR, 0f, -1.2f, 1.6f); // нога, что бьёт, поднята выше
        return mix(w, deep, (depth - 0.5f) * 2f);
    }

    /** Руки опущены: блок ничего не отбил, и пока не поднять (0,4 с). */
    static Pose lowered(Pose p) {
        Pose d = p.copy();
        d.set(HL, 4.6f, 13.5f, -3.5f).set(HR, -4.6f, 14f, -1.5f);
        d.v[TORSO] -= 0.05f;
        return d;
    }

    /** Поза блока, которую держит, пока зажата защита: u — вправо от самого защитника, v — высота (как block). */
    static Pose guardPose(float u, float v, boolean air) {
        Pose s = air ? live(0f, 0f, true) : stance();
        float x = -u * 16f;
        Pose up;
        if (v < 0.72f) {
            boolean right = u > 0f;
            up = right ? s.copy() : mirror(s);
            up.hip(1f, 13f, 1.2f).torso(0.4f, -0.25f, -0.1f).footL(1.8f, air ? 20f : GROUND, 0.5f).footR(-3.2f, 18.5f, -4.5f).set(KR, -0.5f, -0.6f, -1f)
                    .right(-4.5f, 9.5f, -6.5f).left(3f, 2.5f, -6.5f).head(0.15f, 0f, 0f).one(PELVIS, -0.25f);
            if (!right) up = mirror(up);
        } else if (Math.abs(u) > 0.22f) {
            boolean right = u > 0f;
            float y = ty(v);
            up = right ? s.copy() : mirror(s);
            up.hip(0.8f, 14.4f, 1.6f).torso(0.2f, -0.35f, 0.12f).right(-6.5f, Math.min(1f, y - 7f), -6f).set(ER, -0.7f, 1f, -0.3f).left(2f, 3f, -6f).head(0.15f, 0f, 0.1f);
            up.footL(3.2f, air ? 20f : GROUND, -3f).footR(-3.6f, air ? 22f : GROUND, 4.5f);
            if (!right) up = mirror(up);
        } else {
            float y = ty(v), hi = v >= 1.45f ? 0f : 1f;
            up = s.copy().hip(0f, 15f, 1.8f).torso(0.26f + 0.12f * hi, 0.1f, 0f).right(3.4f + x * 0.5f, y - 3.5f, -8.5f).left(-3.2f + x * 0.5f, y - 3f, -9.6f)
                    .set(ER, -1f, 1f, 0.1f).set(EL, 1f, 1f, 0.1f).head(0.3f, 0f, 0f);
        }
        return up;
    }

    /** Блок туда, куда пришёл удар: u — вправо от самого защитника, v — высота. Голова — предплечья крестом перед лицом; сбоку — рука той стороны стеной; ноги — поднятая голень. */
    static Clip block(float u, float v, boolean air) {
        Pose up = guardPose(u, v, air);
        Pose shove = up.copy(); // удар пришёл: отъезжает
        shove.add(HIP, 0f, 0.5f, 2f).add(HL, 0f, 0.6f, 2.6f).add(HR, 0f, 0.6f, 2.6f);
        shove.v[TORSO] -= 0.08f;
        return new Clip().to(85f, up, OUT).to(170f, shove, OUT).to(300f, shove, LIN).to(540f, null, SMOOTH);
    }

    /** Пропустил удар: голова откидывается, корпус складывается или нога подкашивается — смотря куда попало. */
    static Clip hurt(float u, float v, boolean hard, boolean air) {
        Pose s = air ? live(0f, 0f, true) : stance();
        float side = Math.max(-1f, Math.min(1f, u * 3f)), k = hard ? 1.35f : 1f; // u > 0 — попали справа: сносит влево
        Pose a;
        if (v >= 1.45f) {
            a = s.copy().hip(0.8f * side, 13.8f, 2.6f * k).torso(-0.3f * k, 0.3f - 0.45f * side, 0.2f * side * k).head(-0.65f * k, 0.55f * side, 0.3f * side)
                    .left(6f, 5.5f, -5f).right(-6f, 6.5f, -2.5f).footR(-3.6f, GROUND, 7.5f);
        } else if (v >= 0.72f) {
            a = s.copy().hip(1f * side, 15f, 4f * k).torso(0.8f * k, 0.25f - 0.5f * side, 0.15f * side).head(0.35f, 0f, 0.1f * side)
                    .left(2.6f, 9.5f, -7f).right(-2.4f, 10f, -6.5f).footL(3f, GROUND, -2.5f).footR(-3.6f, GROUND, 7.5f);
        } else {
            a = s.copy().torso(0.4f, 0.2f, -0.25f).hip(-1.6f, 17.4f, 1.2f).footR(-4f, GROUND, 7.5f).set(KR, -0.3f, 0.6f, -1f).left(6.5f, 4f, -5f).right(-5f, 12f, -4.5f).head(0.25f, 0f, -0.1f);
            if (u < 0f) a = mirror(a);
        }
        if (air) a.footL(3f, 20f, -5f).footR(-3f, 20.5f, -2f);
        Pose rest = mix(a, s, 0.35f);
        return new Clip().to(60f, a, OUT).to(150f, a, LIN).to(260f, rest, SMOOTH).to(470f, null, SMOOTH);
    }

    /** Подброшен: выгибается, голова назад, руки и ноги отстают от тела. */
    static Clip launched() {
        Pose a = stance().hip(0f, 12f, 1f).torso(-0.75f, 0f, 0.1f).head(-0.7f, 0f, 0.1f).left(7.5f, 9f, 2f).right(-7.5f, 10f, 1.5f).footL(2.6f, 22.5f, -4.5f).footR(-2.4f, 21f, -6.5f)
                .set(EL, 1f, 0.3f, 1f).set(ER, -1f, 0.3f, 1f).one(PELVIS, 0f);
        Pose b = a.copy().torso(-0.95f, 0.15f, -0.1f).left(8.5f, 3f, 4f).right(-8.5f, 4.5f, 4f).footL(2.6f, 21f, -6f).footR(-2.6f, 22.5f, -3f);
        return new Clip().to(90f, a, OUT).to(700f, b, SMOOTH).to(1100f, b, LIN).to(1400f, null, SMOOTH);
    }

    /** Оглушён: колени ватные, таз ходит по кругу, голова запаздывает; к концу приходит в себя. */
    static Pose stagger(float t, float length, Pose live) {
        float w = (float) Math.sin(t * 0.0085f), w2 = (float) Math.cos(t * 0.0085f), lag = (float) Math.sin(t * 0.0085f - 1f);
        Pose a = stance().hip(2.4f * w, 15.6f + 0.5f * w2, 1.5f * w2).torso(0.22f + 0.1f * w2, 0.15f * w, 0.24f * w).head(0.35f, 0.2f * lag, 0.45f * lag)
                .left(5.5f + 1.5f * w, 11f, -2.5f).right(-5.5f + 1.5f * w, 11.5f, -1.5f).footL(3.8f + 0.8f * w, GROUND, -3f).footR(-4f + 0.8f * w, GROUND, 4f).one(PELVIS, 0.1f);
        float in = ease(OUT, t / 130f), out = ease(SMOOTH, (t - length * 0.72f) / (length * 0.28f));
        return mix(live, a, in * (1f - out));
    }

    // ------------------------------------------------------------------ скелет

    /** Часть тела: где её шарнир, как повёрнута, насколько согнута в локте или колене. */
    static final class Bone {
        final Vector3f pos = new Vector3f();
        final Quaternionf rot = new Quaternionf();
        float bend;
    }

    static final int B_HEAD = 0, B_BODY = 1, B_RARM = 2, B_LARM = 3, B_RLEG = 4, B_LLEG = 5;

    private static Quaternionf euler(float x, float y, float z) {
        return new Quaternionf().rotationZYX(z, y, x);
    }

    /** Разложить позу по частям модели. lookX, lookY — взгляд (голова относительно тела). shoulderY — высота плеча (2; у тонких рук 2,5). */
    static Bone[] solve(Pose p, float lookX, float lookY, float shoulderY) {
        float[] v = p.v;
        Bone[] b = new Bone[6];
        for (int i = 0; i < 6; i++) b[i] = new Bone();
        Vector3f hip = at(v, HIP);
        Quaternionf torso = euler(v[TORSO], v[TORSO + 1], v[TORSO + 2]), pelvis = new Quaternionf().rotationY(v[PELVIS]);
        b[B_BODY].rot.set(torso);
        b[B_BODY].pos.set(torso.transform(new Vector3f(0f, -12f, 0f)).add(hip));
        b[B_HEAD].pos.set(b[B_BODY].pos);
        b[B_HEAD].rot.set(euler(lookX + v[HEAD], lookY + v[HEAD + 1], v[HEAD + 2]));
        for (int side = 0; side < 2; side++) { // 0 — правая, 1 — левая
            float sx = side == 0 ? -1f : 1f;
            Bone arm = b[B_RARM + side], leg = b[B_RLEG + side];
            arm.pos.set(torso.transform(new Vector3f(5f * sx, shoulderY - 12f, 0f)).add(hip));
            limb(arm, at(v, side == 0 ? HR : HL), at(v, side == 0 ? ER : EL), ARM1, ARM2, false);
            leg.pos.set(pelvis.transform(new Vector3f(1.9f * sx, 0f, 0f)).add(hip));
            limb(leg, at(v, side == 0 ? FR : FL), at(v, side == 0 ? KR : KL), LEG1, LEG2, true);
        }
        if (v[ROOT] != 0f) { // весь целиком вокруг вертикали
            Quaternionf r = new Quaternionf().rotationY(v[ROOT]);
            for (Bone x : b) {
                r.transform(x.pos);
                x.rot.premul(r);
            }
        }
        return b;
    }

    private static Vector3f at(float[] v, int i) {
        return new Vector3f(v[i], v[i + 1], v[i + 2]);
    }

    /** Две кости от шарнира до цели, сустав — в сторону pole. Сустав гнётся вокруг своей оси x: колено назад (+), локоть вперёд (−). */
    private static void limb(Bone b, Vector3f target, Vector3f pole, float l1, float l2, boolean knee) {
        Vector3f dir = target.sub(b.pos);
        float d = dir.length();
        if (d < 1e-3f) {
            dir.set(0f, 1f, 0f);
            d = 1f;
        } else dir.div(d);
        d = clamp(d, Math.abs(l1 - l2) + 1.2f, l1 + l2 - 0.02f);
        Vector3f pp = new Vector3f(pole).sub(new Vector3f(dir).mul(pole.dot(dir)));
        if (pp.lengthSquared() < 1e-4f) pp.set(dir.y, -dir.x, 0.01f);
        pp.normalize();
        float cos = clamp((l1 * l1 + d * d - l2 * l2) / (2f * l1 * d), -1f, 1f), sin = (float) Math.sqrt(1f - cos * cos);
        Vector3f up = new Vector3f(dir).mul(cos).add(new Vector3f(pp).mul(sin)).normalize();          // верхняя кость
        Vector3f w = new Vector3f(dir).mul(sin).sub(new Vector3f(pp).mul(cos)).normalize();            // куда гнётся нижняя
        float bend = (float) Math.acos(clamp((d * d - l1 * l1 - l2 * l2) / (2f * l1 * l2), -1f, 1f));
        Vector3f z = knee ? w : w.negate();
        Vector3f x = new Vector3f(up).cross(z).normalize();
        new Matrix3f(x, up, z).getNormalizedRotation(b.rot);
        b.bend = knee ? bend : -bend;
    }

    /** Точка конечности (в осях части, y вниз) после сгиба сустава на высоте at: сам сустав — косой срез, без щелей и нахлёста. */
    static void bend(Vector3f p, float at, float bend) {
        float y = p.y - at, z = p.z;
        if (y < -1e-3f) return;
        if (y < 1e-3f) {
            float h = bend * 0.5f, k = Math.min(1f / (float) Math.cos(h), 1.35f) * z;
            p.y = at - k * (float) Math.sin(h);
            p.z = k * (float) Math.cos(h);
            return;
        }
        float s = (float) Math.sin(bend), c = (float) Math.cos(bend);
        p.y = at + y * c - z * s;
        p.z = y * s + z * c;
    }

    private DuelRig() {}
}
