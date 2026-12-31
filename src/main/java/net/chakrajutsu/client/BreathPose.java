package net.chakrajutsu.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Вдох и выдох огненного шара (автор, 31.12): пока чакра течёт в Тигра, грудь набирает воздух — плечи расходятся в стороны и назад,
 * тело чуть отклоняется; отпустил — шаг вперёд, корпус подаётся за огнём. Чистая математика без игры, оси как у SealPose:
 * x влево, y вверх от земли, z вперёд, пиксели. Кто и когда дует, знает BreathAnim, а руки ставит SealHands.
 */
final class BreathPose {
    /** Секунд: вдох, сброс вдоха при выдохе и если технику отменили. */
    private static final float INHALE = .62f, RELEASE = .11f, CANCEL = .25f;

    final BijuGait.Part body = new BijuGait.Part(), head = new BijuGait.Part();
    final BijuGait.Part[] legs = {new BijuGait.Part(), new BijuGait.Part()};
    /** Наклон головы сверх взгляда, радианы; грудь: во сколько раз шире. */
    float nod, chest = 1f;

    private float air, blew, age, rest = 9f;
    private boolean blowing;
    /** Наклон и сдвиг верха тела этого кадра. */
    private final Quaternionf lean = new Quaternionf();
    private final Vector3f waist = new Vector3f(0f, 17f, 0f);
    private float open, up;

    boolean busy() {
        return air > 0f || blowing || rest < 1f;
    }

    /** Прошло dt секунд: набирает воздух (inhales) или дует (blows). */
    void step(float dt, boolean inhales, boolean blows) {
        air = clamp(air + (inhales ? dt / INHALE : -dt / (blows ? RELEASE : CANCEL)), 0f, 1f);
        if (blows) {
            if (!blowing) age = 0f;
            blowing = true;
            age += dt;
            float k = 1f - clamp((age - .04f) / .13f, 0f, 1f);
            blew = 1f - k * k * k;
            return;
        }
        if (blowing) rest = 0f;
        blowing = false;
        rest = Math.min(9f, rest + dt);
    }

    /** Насколько поза сейчас видна (0…1). */
    float shown() {
        return clamp(4f * Math.max(smooth(air), Math.max(blow(), sag())), 0f, 1f);
    }

    private float blow() {
        return blowing ? blew : blew * (1f - smooth(rest / .45f));
    }

    /** Выдохся: плечи и голова опускаются и возвращаются. */
    private float sag() {
        return blowing ? 0f : blew * smooth(rest / .25f) * (1f - smooth((rest - .4f) / .6f));
    }

    /** weight — насколько тело свободно для этой позы, still — стоит на месте (0…1): на ходу ноги и таз не трогаем. */
    void solve(float weight, float still) {
        float in = smooth(air), bl = blow(), sag = sag(), kick = blowing ? bl * (float) Math.exp(-7f * Math.max(0f, age - .15f)) : 0f;
        float pitch = weight * (-.12f * in + .24f * bl + .1f * kick + .1f * sag + (blowing ? .012f * bl * (float) Math.sin(age * 47f) : 0f));
        open = weight * in;
        up = weight * (.6f * in - .25f * bl - .3f * sag);
        nod = pitch * .4f + weight * (-.1f * in - .16f * bl + .12f * sag);
        chest = 1f + weight * (.126f * in - .042f * bl);
        float k = weight * still;
        Vector3f hip = new Vector3f(0f, 12f - k * (.1f * in + 1.5f * bl + .5f * kick + .5f * sag), k * (-.8f * in + 1.3f * bl + .5f * kick));
        Quaternionf all = new Quaternionf(), pelvis = BijuGait.euler(pitch * .35f, 0f, 0f);
        lean.set(BijuGait.euler(pitch, 0f, 0f));
        waist.set(0f, 5f, 0f).rotate(pelvis).add(hip);
        Vector3f neck = carry(new Vector3f(0f, 24f, 0f));
        body.bend = pitch * .35f - pitch;
        BijuGait.put(head, all, new Vector3f(neck), new Quaternionf());
        BijuGait.put(body, all, neck, new Quaternionf(lean));
        float step = blowing ? age / .15f : 1f - (rest - .35f) / .25f, lift = (float) Math.sin(Math.PI * clamp(step, 0f, 1f));
        if (blew <= 0f) step = lift = 0f;
        step = smooth(step);
        for (int i = 0; i < 2; i++) {
            float s = i == BijuGait.LEFT ? 1f : -1f;
            Vector3f foot = new Vector3f(1.9f * s + .7f * s * step, s > 0f ? 1.3f * lift : 0f, s > 0f ? 5.2f * step : -4.2f * step);
            BijuGait.limb(legs[i], all, new Vector3f(1.9f * s, 0f, 0f).add(hip), foot, new Vector3f(.12f * s, 0f, 1f), false, 0f, 0f);
        }
    }

    /** Точка верха тела (как стоит прямо) — где она при этом наклоне; меняет и возвращает v. */
    Vector3f carry(Vector3f v) {
        return v.sub(0f, 17f, 0f).rotate(lean).add(waist);
    }

    /** То же для целого рисунка. */
    Matrix4f carry() {
        return new Matrix4f().translation(waist).rotate(lean).translate(0f, -17f, 0f);
    }

    /**
     * Рука в этой позе: плечо from и кисть to. Вдох разводит плечи и локти, кисти в печати подтягиваются к груди; seal — насколько кисти
     * держат печать (у рта и у рисунка печати их не двигаем).
     */
    void arm(boolean right, Vector3f from, SealPose.Hand to, float seal) {
        float s = right ? -1f : 1f;
        from.add(1.25f * s * open, up, -1.3f * open);
        to.at.add(0f, .18f * open * seal, -2.34f * open * seal);
        to.elbow.add(1.1f * s * open, .3f * open, -.5f * open);
        carry(from);
        carry(to.at);
        to.turn.premul(lean);
        to.elbow.rotate(lean);
    }

    private static float smooth(float x) {
        x = clamp(x, 0f, 1f);
        return x * x * (3f - 2f * x);
    }

    private static float clamp(float x, float a, float b) {
        return Math.max(a, Math.min(b, x));
    }
}
