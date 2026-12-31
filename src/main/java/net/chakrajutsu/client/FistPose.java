package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Кулачный бой (0.9.1.9): стойка за взглядом, замах, удары рукой и ногой, серии, блок (и одной рукой во время удара), пропущенный удар, шаги.
 * Поза в любой миг считается из того, куда боец смотрит, бьёт и чем закрывается; ступни стоят на земле, пока тело не уйдёт от них.
 * Числа — пиксели, радианы и секунды, x влево, y вверх, z вперёд. Точка (u, v): u — вправо от лица того, в кого бьют, v — высота, блоки.
 * Только математика; кто и когда бьёт, знает DuelAnim.
 */
final class FistPose {
    final NinjaLeap parts = new NinjaLeap();

    /** Пикселей модели в блоке мира (модель игрока чуть уменьшена). */
    static final float BLOCK = 16f / .9375f;

    private static final int HIP = 0, PEL = 3, TORSO = 6, HEAD = 9, HL = 12, HR = 15, FL = 18, FR = 21, EL = 24, ER = 27, KL = 30, KR = 33, SIZE = 36;
    private static final float[][] SPRING = {{7f, .7f, 1f}, {6.5f, .7f, 1f}, {5f, .55f, .8f}, {4f, .48f, .3f}, {6f, .55f, .9f}, {6f, .55f, .9f}};
    private static final float STEP = 1f / 120f, PI = (float) Math.PI, NEVER = Float.MAX_VALUE;

    /** Замах входит; полный замах; кулак стоит в цели; проводка; возврат в стойку. */
    private static final float IN = .16f, DEEP = net.chakrajutsu.jutsu.Taijutsu.STRONG / 20f, STAY = .06f, THRU = .15f, BACK = .26f;
    /** Сам удар рукой; нога раскручивается дольше: шаг опорной, таз, колено, хлёст. Раньше FOOT_GAP после другого удара не успевает. */
    private static final float GO = .13f, KICK = .38f, FOOT_GAP = .26f;
    /** Блок встаёт, уходит; пустой держит руки опущенными. */
    private static final float GUARD_IN = .085f, GUARD_OUT = .2f, EMPTY = net.chakrajutsu.jutsu.DuelBody.GUARD_LOCK / 20f;
    /** Удары ближе друг к другу, чем столько, — серия; столько без ударов — снова начинает с правой. */
    private static final float CHAIN = .35f, REST = 1f;
    /** Отскок на место: сколько после касания рукой и ногой, сколько в воздухе. */
    private static final float FIST_HOME = .17f, KICK_HOME = .25f, LEAP = .17f;
    /** Кисть не ближе к плечу; нога от бедра достаёт досюда по земле. */
    private static final float NEAR = 6.4f, REACH = 10.8f;
    /** Быстрее этого (пиксели в секунду) боец идёт приставным шагом. */
    private static final float WALK = 14f;

    /** Один удар: замах с t0, отпустил в open, придёт в c. */
    private static final class Move {
        boolean foot, strong, drawn, back;
        int a;
        /** Линия удара ногой: откуда и куда ведут; u, v — её середина. */
        float u0, v0, u1, v1;
        float t0, u, v, open = NEVER, issued, c = NEVER, off = NEVER, keep = NEVER, d = 33f;

        void line(float a0, float b0, float a1, float b1) {
            u0 = a0;
            v0 = b0;
            u1 = a1;
            v1 = b1;
            u = (a0 + a1) * .5f;
            v = (b0 + b1) * .5f;
            drawn = true;
        }
    }

    /** du, dv — куда бьёт линия (единичная), у точки нули. */
    private record Hurt(float t, float u, float v, float m, boolean big, float du, float dv) {}

    private record Shove(float t, float k) {}

    private static final class Foot {
        final Vector3f at = new Vector3f(), from = new Vector3f(), to = new Vector3f(), off = new Vector3f();
        int mode;
        /** Доля цикла, в которой стопа встанет; меньше нуля — не приставной шаг. */
        float t0, d, h, land = -1f;
    }

    private static final int ON = 0, GOES = 1, AIR = 2;

    private final List<Move> moves = new ArrayList<>();
    private final List<Hurt> hurts = new ArrayList<>();
    private final List<Shove> shoves = new ArrayList<>();
    private final Foot[] feet = {new Foot(), new Foot()};
    private final float[] x = new float[SIZE], y = new float[SIZE], v = new float[SIZE], out = new float[SIZE];
    private float time, seed, gu, gv = 1.25f, tu, tv = 1.25f, guardU, guardV = 1.2f, toU, toV = 1.2f;
    private float guardOn = -9f, guardOff = -9f, lastStrike = -9f, seen, lookPitch, lookYaw, vx, vz;
    private boolean guard, empty, fresh = true;
    private int hand = 1;
    /** Приставной шаг: доля цикла, какая нога шагает первой, кто уже шагнул; пружина в ногах. */
    private float phase, beat, hop, pushX, pushZ;
    private int lead;
    /** До какого мига отскакивает: обе стопы в воздухе. */
    private float leap = -9f;
    private boolean striding;
    private final boolean[] stepped = new boolean[2];

    FistPose(float seed) {
        this.seed = seed;
    }

    // ------------------------------------------------------------------ события

    void gaze(float u, float v) {
        tu = u;
        tv = v;
        if (guard) {
            toU = -u;
            toV = v;
        }
    }

    /** Замах с нажатия; повторное сообщение о том же замахе меняет только точку. */
    void windup(float now, boolean foot, float u, float v) {
        Move m = winding();
        if (m == null) m = next(now, foot);
        m.foot = foot;
        if (!m.drawn) {
            m.u0 = u;
            m.v0 = v;
            m.drawn = true;
        }
        m.u = u;
        m.v = v;
        if (foot) {
            m.a = -1;
            m.line(m.u0, m.v0, u, v);
        }
    }

    void unwind(float now) {
        Move m = winding();
        if (m != null) m.off = now;
    }

    /** Отпустил: удар идёт к противнику, попадёт, когда скажет blow; не позже чем через keep. */
    void release(float now, boolean foot, float u, float v, float keep) {
        Move m = winding();
        if (m == null) m = next(now, foot);
        m.strong = now - m.t0 >= DEEP - .03f;
        m.foot = foot;
        if (foot) m.a = -1;
        m.u = u;
        m.v = v;
        m.open = now;
        m.keep = now + keep;
        lastStrike = now;
    }

    /** Удар ногой по линии (u0, v0) — (u1, v1). */
    void release(float now, float u0, float v0, float u1, float v1, float keep) {
        release(now, true, (u0 + u1) * .5f, (v0 + v1) * .5f, keep);
        moves.stream().filter(m -> m.foot && m.open == now).forEach(m -> m.line(u0, v0, u1, v1));
    }

    void blow(float now, float u0, float v0, float u1, float v1, float in) {
        blow(now, true, (u0 + u1) * .5f, (v0 + v1) * .5f, in);
        moves.stream().filter(m -> m.foot && m.c != NEVER && m.issued == now).forEach(m -> m.line(u0, v0, u1, v1));
    }

    /** Удар в точку (u, v) приходит через ms. */
    void blow(float now, boolean foot, float u, float v, float in) {
        Move best = null;
        for (Move m : moves) {
            if (m.open == NEVER || m.c != NEVER || m.off != NEVER || m.foot != foot) continue;
            if (best == null || far(m, u, v) < far(best, u, v) - .02f) best = m;
        }
        if (best == null) {
            best = next(now, foot);
            if (foot) best.a = -1;
            best.open = now;
            best.u = u;
            best.v = v;
        }
        float c = now + in;
        // Два удара в один миг не приходят. Отбитый долетает быстро и может обогнать прошлый, пропущенный.
        for (Move m : moves) {
            float gap = foot ? FOOT_GAP : .06f;
            if (m != best && m.c != NEVER && c > m.c - .06f && c < m.c + gap) c = m.c + gap;
        }
        best.issued = now;
        best.c = c;
        lastStrike = now;
        // Пришёл раньше тех, что ждут: они бьют после него.
        moves.remove(best);
        int at = 0;
        while (at < moves.size() && moves.get(at).c <= c) at++;
        moves.add(at, best);
    }

    void guard(float now, boolean down, float u, float v, boolean nothing) {
        if (down) {
            toU = u;
            toV = v;
            if (now - guardOff > GUARD_OUT && !guard) {
                guardU = u;
                guardV = v;
            }
            guard = true;
            guardOn = now;
        } else if (guard) {
            guard = false;
            empty = nothing;
            guardOff = now;
        }
    }

    /** Отбил удар в (u, v) своего тела; придёт в руку через in. */
    void parry(float now, float u, float v, float in) {
        if (!guard) {
            if (now - guardOff > GUARD_OUT) guardOn = now;
            guardU = toU = u;
            guardV = toV = v;
            empty = false;
            guardOff = now + in + .12f;
        } else {
            toU = u;
            toV = v;
        }
        boolean soon = !shoves.isEmpty() && now + in - shoves.get(shoves.size() - 1).t < CHAIN;
        shoves.add(new Shove(now + in, soon ? .35f : .55f));
        if (shoves.size() > 4) shoves.remove(0);
    }

    void hurt(float now, float u, float v, boolean big) {
        hurt(now, u, v, u, v, big);
    }

    /** Линия, что пришла по телу: тело уходит туда, куда она вела. */
    void hurt(float now, float u0, float v0, float u1, float v1, boolean big) {
        float u = (u0 + u1) * .5f, v = (v0 + v1) * .5f, len = (float) Math.hypot(u1 - u0, v1 - v0), du = len < .1f ? 0f : (u1 - u0) / len, dv = len < .1f ? 0f : (v1 - v0) / len;
        boolean soon = !hurts.isEmpty() && now - hurts.get(hurts.size() - 1).t < CHAIN;
        hurts.add(new Hurt(now, u, dv > .7f ? Math.max(v0, v1) : v, big ? 1f : soon ? .45f : .8f, big, du, dv));
        if (hurts.size() > 4) hurts.remove(0);
    }

    /** Голова, пока о взгляде в точку вестей нет: наклон вниз и поворот влево. */
    void look(float pitch, float yaw, boolean known, float dt) {
        lookPitch = pitch;
        lookYaw = yaw;
        seen = clamp(seen + (known ? dt : -dt) / .2f, 0f, 1f);
    }

    private static float far(Move m, float u, float v) {
        return Math.abs(m.u - u) + Math.abs(m.v - v);
    }

    private Move winding() {
        for (Move m : moves) if (m.open == NEVER && m.off == NEVER) return m;
        return null;
    }

    /** Новый удар: руки чередуются, нога всегда правая. */
    private Move next(float now, boolean foot) {
        if (now - lastStrike > REST && pending() == 0) hand = 1;
        Move m = new Move();
        m.t0 = now;
        m.foot = foot;
        m.a = hand = foot ? -1 : -hand;
        moves.add(m);
        return m;
    }

    private int pending() {
        int n = 0;
        for (Move m : moves) if (m.off == NEVER && m.c > time) n++;
        return n;
    }

    /** До противника distance (по земле, пиксели); front — где его тело или блок на высоте удара. */
    void aim(float distance, FistPose foe) {
        for (Move m : moves) {
            if (time > m.c) continue;
            boolean blocked = foe != null && foe.blocks();
            float front = foe == null ? 3f : foe.front(m.v, blocked);
            m.d = clamp(distance + 3f - front + (blocked ? 0f : m.foot ? -1.2f : -2.4f), 12f, 48f);
        }
    }

    boolean blocks() {
        return guard || time < guardOff;
    }

    /** Где впереди тело на высоте v блоков; blocked — встречает руками. */
    private float front(float v, boolean blocked) {
        if (blocked) return Math.max(out[HL + 2], out[HR + 2]) + 1.5f;
        float h = v * 16f;
        if (h < 12f) return out[HIP + 2] + 2f;
        float a = clamp(h - 17f, -3f, 11f);
        Vector3f waist = turn(out, PEL).transform(new Vector3f(0f, 5f, 0f)).add(vec(out, HIP));
        return turn(out, TORSO).transform(new Vector3f(0f, a, a > 7f ? 4f : 2f)).add(waist).z;
    }

    /** Замах, удар, блок или боль ещё видны. */
    boolean busy() {
        return !moves.isEmpty() || guard || time < guardOff + (empty ? EMPTY + .2f : GUARD_OUT) || !hurts.isEmpty();
    }

    // ------------------------------------------------------------------ время

    /**
     * Тело к мигу now; за это время боец сдвинулся на (dx, dz) влево и вперёд и повернулся на turn влево: стоящие ступни остаются в мире.
     */
    void step(float now, float dx, float dz, float turned) {
        float dt = now - time;
        if (fresh || dt > .25f || dt < 0f || dx * dx + dz * dz > 1600f) {
            snap(now);
            solve();
            return;
        }
        if (dt <= 0f) return;
        float k = 1f - (float) Math.exp(-dt / .06f);
        vx += (dx / dt - vx) * k;
        vz += (dz / dt - vz) * k;
        int n = (int) Math.ceil(dt / STEP);
        float h = dt / n;
        for (int i = 0; i < n; i++) {
            time += h;
            float g = 1f - (float) Math.exp(-h / .09f), b = 1f - (float) Math.exp(-h / .05f);
            gu += (tu - gu) * g;
            gv += (tv - gv) * g;
            guardU += (toU - guardU) * b;
            guardV += (toV - guardV) * b;
            spring(raw(time), h);
            walk(h, dx / n, dz / n, turned / n);
        }
        time = now;
        bounce(dt);
        moves.removeIf(m -> m.off != NEVER ? time > m.off + BACK : m.c != NEVER ? time > m.c + .6f : m.keep != NEVER && time > m.keep && drop(m));
        hurts.removeIf(q -> time > q.t + 1.4f);
        shoves.removeIf(q -> time > q.t + .6f);
        solve();
    }

    /** Сколько длится один приставной шаг: за него боец проходит около блока. */
    private static float cycle(float speed) {
        return clamp(18.5f / Math.max(speed, 1f), .26f, .5f);
    }

    /** На месте только дышит; на ходу тело переходит рывком вместе с ногами и замирает в стойке, корпус чуть клонится туда, куда идёт. */
    private void bounce(float dt) {
        float speed = (float) Math.hypot(vx, vz), go = seg(speed, WALK, 28f), k = 1f - (float) Math.exp(-dt / .035f), q = clamp(phase / .6f, 0f, 1f);
        beat += dt * .9f;
        hop += (lerp(.22f * (float) Math.sin(2f * PI * beat + seed), -.6f * (float) Math.sin(PI * q), go) - hop) * k;
        float push = go * cycle(speed) * (ease(q, IO) - phase - .19f), slow = 1f - (float) Math.exp(-dt / (speed > WALK ? .035f : .1f));
        pushX += (vx * push - pushX) * slow;
        pushZ += (vz * push - pushZ) * slow;
        out[HIP] += pushX;
        out[HIP + 1] += hop;
        out[HIP + 2] += pushZ;
        out[TORSO] += clamp(vz * .0016f, -.07f, .08f);
        out[TORSO + 2] -= clamp(vx * .0016f, -.07f, .07f);
        for (int i = 0; i < 2; i++) {
            float free = 1f - pin(i == 0 ? 1 : -1, time);
            int c = i == 0 ? HL : HR;
            out[c] += pushX * free;
            out[c + 1] += .7f * hop * free;
            out[c + 2] += pushZ * free;
        }
    }

    /** Удар так и не пришёл: мягко в стойку. */
    private boolean drop(Move m) {
        m.off = time;
        return false;
    }

    private void snap(float now) {
        time = now;
        gu = tu;
        gv = tv;
        guardU = toU;
        guardV = toV;
        vx = vz = 0f;
        float[] p = raw(now);
        System.arraycopy(p, 0, x, 0, SIZE);
        System.arraycopy(p, 0, y, 0, SIZE);
        System.arraycopy(p, 0, out, 0, SIZE);
        Arrays.fill(v, 0f);
        for (int i = 0; i < 2; i++) {
            feet[i].mode = ON;
            feet[i].at.set(vec(p, i == 0 ? FL : FR));
        }
        fresh = false;
    }

    private void spring(float[] p, float h) {
        // Серия: тело успевает за ударами.
        float soft = 1f;
        for (int i = 1; i < moves.size(); i++) {
            Move a = moves.get(i - 1), b = moves.get(i);
            if (b.c != NEVER && b.c - a.c < CHAIN) soft = Math.max(soft, 1f + .9f * seg(time, a.c - .16f, a.c - .1f) * (1f - seg(time, b.c + .1f, b.c + .3f)));
        }
        for (Move m : moves) if (m.foot && m.c != NEVER) soft = Math.max(soft, 1f + .8f * seg(time, m.c - .22f, m.c - .12f) * (1f - seg(time, m.c + .45f, m.c + .6f)));
        soft = Math.max(soft, 1f + .8f * (1f - seg(time, leap, leap + .1f)));
        for (int i = 0; i < SIZE; i++) {
            float to = p[i];
            if (i >= FL) {
                x[i] = y[i] = to;
                continue;
            }
            float[] s = SPRING[i / 3];
            float f = s[0] * soft, k1 = s[1] / (PI * f), w = 2f * PI * f, k3 = s[2] * s[1] / w;
            float k2 = Math.max(1f / (w * w), Math.max(h * h / 2f + h * k1 / 2f, h * k1));
            float speed = (to - x[i]) / h;
            x[i] = to;
            y[i] += h * v[i];
            v[i] += h * (to + k3 * speed - y[i] - k1 * v[i]) / k2;
        }
        System.arraycopy(y, 0, out, 0, SIZE);
        // Кулак в миг удара и рука в блоке — точно в точке, без отставания пружины.
        for (int i = 0; i < 2; i++) {
            float pin = pin(i == 0 ? 1 : -1, time);
            int c = i == 0 ? HL : HR;
            for (int j = 0; j < 3; j++) out[c + j] = lerp(out[c + j], p[c + j], pin);
        }
    }

    private float pin(int side, float t) {
        float k = guardOn > -5f ? .7f * seg(t, guardOn, guardOn + .05f) * (guard ? 1f : 1f - seg(t, guardOff, guardOff + .05f)) : 0f;
        for (Move m : moves) if (!m.foot && m.a == side && m.c != NEVER) k = Math.max(k, seg(t, m.c - .05f, m.c - .01f) * (1f - seg(t, m.c + .06f, m.c + .15f)));
        return k;
    }

    // ------------------------------------------------------------------ поза в миг t

    private float[] raw(float t) {
        float[] rest = stance(gu, gv, t);
        if (seen < 1f) {
            rest[HEAD] = lerp(clamp(lookPitch, -.9f, 1.2f), rest[HEAD], seen);
            rest[HEAD + 1] = lerp(clamp(lookYaw, -1.2f, 1.2f), rest[HEAD + 1], seen);
        }
        Move past = null, next = null, then = null, after = null;
        float busy = 0f;
        int side = 0;
        for (Move m : moves) {
            if (t < m.t0) continue;
            if (m.off != NEVER) {
                rest = mix(rest, wind(m, t), seg(t, m.t0, m.t0 + IN, OUT) * (1f - seg(t, m.off, m.off + BACK)));
            } else if (m.c <= t) past = m;
            else if (m.c == NEVER) { // ждёт ответа противника: виден последний замах
                float k = seg(t, m.t0, m.t0 + IN, OUT);
                rest = mix(rest, wind(m, t), k);
                busy = Math.max(busy, k);
                side = m.a;
                after = m;
            } else if (next == null) next = m;
            else if (then == null) then = m;
        }
        if (then != null) after = then;
        if (next != null) {
            float[] w = wind(next, t);
            if (after != null && !next.foot) { // следующий удар уже ждёт: вторая рука тоже готова
                float k = seg(t, after.t0, after.t0 + .14f, OUT);
                blend(w, next.a < 0 ? HL : HR, -next.a * 5f, 15.6f, 8.2f, k);
                blend(w, next.a < 0 ? EL : ER, -next.a * .5f, -.85f, -.15f, k);
            }
            busy = Math.max(busy, seg(t, next.t0, next.t0 + IN, OUT));
            rest = mix(rest, w, seg(t, next.t0, next.t0 + IN, OUT) * (after == null || after == then ? 1f : seg(t, next.issued, next.issued + .08f)));
            side = next.a;
        }
        float[] p = rest;
        if (past != null) {
            float e = past.c + STAY + THRU;
            if (past.foot) {
                p = home(kick(past, t - past.c, null), rest, t - past.c - KICK_HOME);
            } else {
                float[] h = hit(past, seg(t, past.c + STAY, e, OUT) * (past.strong ? 1f : .12f));
                p = soon(past, t) ? mix(h, rest, seg(t, e, e + BACK)) : home(h, rest, t - past.c - FIST_HOME);
            }
            if (past.foot) e = past.c + KICK_HOME;
            float left = 1f - seg(t, e, e + .2f);
            if (left > busy) {
                busy = left;
                side = past.a;
            }
        }
        if (next != null && next.c != NEVER) {
            boolean chain = past != null && next.c - past.c < CHAIN + .1f;
            float from = chain ? Math.max(next.issued, past.c + .03f) : next.issued;
            float go = Math.min(next.foot ? KICK : GO, next.c - from), k = go < .01f ? 1f : (t - next.c + go) / Math.max(.01f, go - .004f);
            if (k > 0f) {
                if (next.foot) p = kick(next, (t - next.c) * KICK / Math.max(.01f, go), p);
                else p = mix(p, hit(next, 0f), ease(k, chain ? IO : FAST));
            }
        }
        float gw = guardOn < -5f ? 0f : seg(t, guardOn, guardOn + GUARD_IN, OUT);
        boolean off = !guard && t >= guardOff;
        if (gw > 0f && !(off && t > guardOff + EMPTY + .21f)) {
            float all = 1f - busy;
            if (all > 0f) {
                float[] q = guard(guardU, guardV, t);
                for (Shove s : shoves) shove(q, t - s.t, s.k);
                float[] to = q;
                float k = gw;
                if (off && empty) {
                    to = mix(q, lowered(t), seg(t, guardOff, guardOff + .14f));
                    k *= 1f - seg(t, guardOff + EMPTY, guardOff + EMPTY + .2f);
                } else if (off) k *= 1f - seg(t, guardOff, guardOff + GUARD_OUT);
                p = mix(p, to, k * all);
            }
            if (busy > 0f && !(off && t > guardOff + GUARD_OUT)) { // бьёт и закрывается разом: свободная рука
                float k = busy * gw * (off ? 1f - seg(t, guardOff, guardOff + .18f) : 1f), hi = high(guardV);
                float z = p[HIP + 2] + lerp(7f, 9.5f, hi);
                for (Shove s : shoves) if (t > s.t) z -= 2.6f * seg(t, s.t, s.t + .04f, OUT) * (1f - seg(t, s.t + .08f, s.t + .4f));
                int free = -side;
                blend(p, free > 0 ? HL : HR, free * lerp(4.6f, 1.4f, hi), lerp(17f, 28f, hi), z, k);
                blend(p, free > 0 ? EL : ER, free * .8f, -.9f, .2f, k);
            }
        }
        for (Hurt h : hurts) {
            float u = t - h.t;
            if (u < 0f || u > .75f) continue;
            p = mix(p, driven(hurtPose(h.u, h.v, h.m), h), seg(u, 0f, .05f, OUT) * (1f - seg(u, .2f, .7f)));
        }
        return p;
    }

    /** Удар ногой уводит тело по своей линии. */
    private static float[] driven(float[] q, Hurt h) {
        float up = Math.max(0f, h.dv), down = Math.max(0f, -h.dv);
        q[HIP] -= 3f * h.du;
        q[HIP + 1] += 1.6f * up - 3.4f * down;
        q[PEL + 1] -= .3f * h.du;
        q[PEL + 2] += .15f * h.du;
        q[TORSO] += .55f * down - .25f * up;
        q[TORSO + 1] -= .6f * h.du;
        q[TORSO + 2] += .38f * h.du;
        q[HEAD] += .5f * down - .35f * up;
        q[HEAD + 1] -= .7f * h.du;
        q[HEAD + 2] += .3f * h.du;
        for (int c = HL; c <= HR; c += 3) {
            q[c] -= 3.5f * h.du;
            q[c + 1] += 4f * up - 3f * down;
        }
        return q;
    }

    /** Следом уже идёт другой удар: на место не отскакивает. */
    private boolean soon(Move past, float t) {
        for (Move m : moves) if (m != past && m.off == NEVER && m.c > past.c && (m.c != NEVER ? m.c - past.c < CHAIN + .15f : m.t0 < past.c + .1f)) return true;
        return false;
    }

    /** Отскок: толкнулся передней, обе ноги по воздуху, таз первым, и сел в стойку; u — время от толчка. */
    private static float[] home(float[] from, float[] rest, float u) {
        if (u <= 0f) return from;
        float[] p = mix(from, rest, ease(u / LEAP, IO));
        float hip = ease(u / (LEAP * .8f), OUT), z = lerp(from[HIP + 2], rest[HIP + 2], hip) - p[HIP + 2];
        p[HIP + 2] += z;
        for (int c = HL; c <= HR; c += 3) p[c + 2] += z * .6f;
        float land = seg(u, LEAP - .03f, LEAP + .05f) * (1f - seg(u, LEAP + .07f, LEAP + .24f));
        p[HIP + 1] += 1.1f * (float) Math.sin(PI * clamp(u / LEAP, 0f, 1f)) - 2.2f * land;
        p[TORSO] += .16f * (float) Math.sin(PI * clamp(u / (LEAP * 1.3f), 0f, 1f)) + .1f * land;
        return p;
    }

    /** Сильный удар отбрасывает тело назад и отпускает. */
    private float root(float t) {
        float z = 0f;
        for (Hurt h : hurts) if (h.big) z -= 6f * seg(t, h.t, h.t + .35f, OUT) * (1f - seg(t, h.t + .9f, h.t + 1.3f));
        return z;
    }

    private static void shove(float[] q, float u, float k) {
        if (u <= 0f || u >= .54f) return;
        float r = k * seg(u, 0f, .045f, OUT) * (1f - seg(u, .1f, .54f));
        q[HIP + 2] -= 4.4f * r;
        q[HIP + 1] -= .8f * r;
        q[TORSO] -= .2f * r;
        q[HL + 2] -= 5.6f * r;
        q[HR + 2] -= 5.6f * r;
        q[FR + 2] -= 2.5f * r;
        q[HEAD] += .12f * r;
    }

    private static float low(float v) {
        return 1f - seg(v, .45f, 1.15f);
    }

    private static float high(float v) {
        return seg(v, 1.25f, 1.6f);
    }

    /** Стойка: левая впереди, кулаки у подбородка; передняя рука, голова и корпус тянутся к точке взгляда. */
    private float[] stance(float u, float v, float t) {
        float lo = low(v), hi = high(v), b2 = (float) Math.sin(t * 2.6f + seed), x = u * 16f;
        return new float[] {.25f * b2, 10.5f + .3f * hi - 2.1f * lo, -.6f + .4f * b2 + 1.2f * lo,
                .12f + .12f * lo, -.5f + .012f * x, 0f, .27f + .34f * lo - .12f * hi, -.62f + .03f * x, 0f,
                lerp(lerp(.24f, .7f, lo), -.1f, hi), clamp((float) Math.atan2(x, 33f) * 1.5f, -.6f, .6f), 0f,
                1.6f + .4f * x, lerp(lerp(20.2f, 15.5f, lo), 23.5f, hi), 10.4f + .4f * b2, -2.9f + .1f * x, lerp(20.6f, 17.5f, lo) + .8f * hi, 7f,
                3f, 0f, 5f, -3.5f, 0f, -5.2f, .55f, -.8f, -.2f, -.6f, -.8f, -.1f, .2f, 0f, 1f, -.45f, 0f, 1f};
    }

    // ------------------------------------------------------------------ удары ногой: пружина

    /**
     * Какой удар даёт линия: доли кругового (справа налево), вертушки (слева направо), снизу вверх и сверху вниз.
     * Все бьют правой: корпус закручен до упора, ударная на носке, опорная разворачивается, и всё это отпускается разом.
     */
    private static float[] kinds(Move m) {
        float du = m.u1 - m.u0, dv = m.v1 - m.v0, len = (float) Math.hypot(du, dv);
        if (len < .08f) return new float[] {1f, 0f, 0f, 0f};
        du /= len;
        dv /= len;
        float rise = seg(Math.abs(dv), .72f, .86f);
        return new float[] {du >= 0f ? 1f - rise : 0f, du < 0f ? 1f - rise : 0f, dv > 0f ? rise : 0f, dv <= 0f ? rise : 0f};
    }

    /** Кисть и локоть в осях корпуса: руки уходят вместе с закруткой. */
    private static void arm(float[] p, int side, float x, float y, float z, float ex, float ey, float ez) {
        Quaternionf q = turn(p, TORSO);
        Vector3f waist = turn(p, PEL).transform(new Vector3f(0f, 5f, 0f)).add(vec(p, HIP));
        Vector3f h = q.transform(new Vector3f(side * x, y, z)).add(waist), e = q.transform(new Vector3f(side * ex, ey, ez));
        set(p, side > 0 ? HL : HR, h.x, h.y, h.z);
        set(p, side > 0 ? EL : ER, e.x, e.y, e.z);
    }

    private static float[] body(float hx, float hy, float hz, float px, float py, float pz, float tx, float ty, float tz, float head, float headYaw) {
        float[] p = new float[SIZE];
        set(p, HIP, hx, hy, hz);
        set(p, PEL, px, py, pz);
        set(p, TORSO, tx, ty, tz);
        set(p, HEAD, head, headYaw, 0f);
        return p;
    }

    /** Замах: обе ноги на земле, вес на опорной, ударная на носке, корпус взведён в сторону от удара. */
    private static float[] coil(Move m, float k, float sh) {
        float[] w = kinds(m), o = new float[SIZE];
        float lo = low(m.v), dip = 1.1f * k + .8f * lo;
        for (int i = 0; i < 4; i++) {
            if (w[i] == 0f) continue;
            float[] p;
            switch (i) {
                case 0 -> {
                    p = body(.9f + sh, 9.7f - dip, 1.3f, .14f, -.55f - .3f * k, .04f, .34f, -.95f - .55f * k, .1f, .15f, 0f);
                    arm(p, 1, 3f, 5.5f, 8.4f, .7f, -.7f, 0f);
                    arm(p, -1, 8f, .2f, -3f - 1.5f * k, .3f, -.1f, -1f);
                    set(p, KL, .5f, 0f, 1f);
                    set(p, KR, .1f, 0f, 1f);
                }
                case 1 -> {
                    p = body(.9f + sh, 9.7f - dip, 1.2f, .14f, .1f + .25f * k, 0f, .32f, .35f + .5f * k, -.08f, .12f, 0f);
                    arm(p, 1, 8f, .2f, -3f - 1.5f * k, .3f, -.1f, -1f);
                    arm(p, -1, .5f, 5f, 8f, .7f, -.7f, 0f);
                    set(p, KL, -.35f, 0f, 1f);
                    set(p, KR, .25f, 0f, 1f);
                }
                case 2 -> {
                    p = body(.6f + sh, 9.3f - dip, .8f, .22f, -.35f - .15f * k, 0f, .5f + .16f * k, -.5f - .2f * k, 0f, -.05f, 0f);
                    arm(p, 1, 2.5f, 5.5f, 8f, .7f, -.7f, 0f);
                    arm(p, -1, 7.5f, -2.5f, -3f - 2f * k, .3f, -.1f, -1f);
                    set(p, KL, .35f, 0f, 1f);
                    set(p, KR, -.1f, 0f, 1f);
                }
                default -> {
                    p = body(.6f + sh, 9.5f - dip, .8f, .1f, -.35f - .15f * k, 0f, .16f - .1f * k, -.5f - .2f * k, 0f, .1f, 0f);
                    arm(p, 1, 3f, 7f, 7f, .7f, -.7f, 0f);
                    arm(p, -1, 8.5f, 1.5f, -6f, .3f, -.1f, -1f);
                    set(p, KL, .4f, 0f, 1f);
                    set(p, KR, -.2f, 0f, 1f);
                }
            }
            set(p, FL, 3f, 0f, 5f);
            set(p, FR, -3.6f, 1.2f, -5.8f);
            for (int j = 0; j < SIZE; j++) o[j] += p[j] * w[i];
        }
        return o;
    }

    /** Нога вытянута от бедра к точке q на расстояние r; q — на теле противника. */
    private static void leg(float[] p, float qx, float qy, float qz, float r) {
        Vector3f j = joint(p), d = new Vector3f(qx, qy, qz).sub(j);
        d.normalize(r).add(j);
        set(p, FR, d.x, d.y, d.z);
    }

    private static Vector3f joint(float[] p) {
        return BijuGait.euler(0f, p[PEL + 1], p[PEL + 2]).transform(new Vector3f(-1.9f, 0f, 0f)).add(vec(p, HIP));
    }

    private static void tuck(float[] p, float x, float y, float z) {
        Vector3f j = joint(p);
        set(p, FR, j.x + x, j.y + y, j.z + z);
    }

    /** Ключи удара: 0 — колено, 1 — начало линии, 2 — касание, 3 — конец линии, 4 — нога упала на землю, тело провалилось следом. */
    private static float[] key(Move m, int kind, int n) {
        float du = m.u1 - m.u0, dv = m.v1 - m.v0, len = Math.max(.01f, (float) Math.hypot(du, dv)), half = clamp(len * 8f, 5f, 9f);
        if (len < .08f) {
            du = 1f;
            dv = 0f;
            len = 1f;
        }
        du /= len;
        dv /= len;
        float x = m.u * 16f, y = m.v * 16f, z = m.d - 3f, hi = high(m.v), lo = low(m.v), at = n <= 1 ? -half : n == 2 ? 0f : half + 2f;
        // Таз стоит так, что в касании прямая нога ровно достаёт до точки.
        float r = 11.9f + .9f * hi, hy = 11.2f + 1.5f * hi - 2f * lo, dy = Math.min(Math.abs(y - hy - .5f), r * .84f);
        float side = kind < 2 ? 1.7f : .8f, hz = clamp(z - side - (float) Math.sqrt(Math.max(9f, r * r - dy * dy)), -1f, 17f);
        float qx = x + du * at, qy = y + dv * at;
        float[] p;
        switch (kind) {
            case 0 -> { // круговой: таз открывается первым, корпус за ним, голень хлещет последней
                float[] py = {.35f, .85f, 1.2f, 1.55f, 1.15f}, ty = {-.55f, .35f, .95f, 1.5f, 1.35f}, fz = {-3.5f, -.8f, 0f, 0f, -2f}, kx = {.7f, .9f, 1f, 1f, .8f};
                float roll = n == 0 ? .5f : n == 4 ? 0f : 1f;
                p = body(.4f, hy - (n == 4 ? 2.4f + .5f * hi : 0f), hz + fz[n], .02f, py[n], -(.2f + .22f * hi) * roll, n == 4 ? .42f : .12f, ty[n], -(.22f + .4f * hi - .3f * lo) * roll, .12f, n == 4 ? .35f : .1f);
                arm(p, 1, 2.6f, 6f, 6f, .7f, -.7f, 0f);
                arm(p, -1, 8f + .4f * n, -3.6f, n == 0 ? -1f : -3.5f, .3f, 0f, -1f);
                set(p, KL, kx[n], 0f, n == 0 ? .6f : .15f);
                if (n == 0) tuck(p, -4.6f, -2.6f + 1.5f * hi, -1.5f);
                else if (n == 4) set(p, FR, 1.2f, 0f, hz + 4f);
                else leg(p, qx, qy, z, n == 1 ? r - 2.6f : r);
                set(p, KR, n == 4 ? .5f : .9f, n == 0 ? .5f : .3f, n == 0 ? .8f : n == 4 ? .9f : .3f);
            }
            case 1 -> { // вертушка: полный оборот спиной вперёд (его добавляет spin), пятка проходит слева направо
                float[] py = {.55f, 1.35f, 1.15f, .8f, -.15f}, ty = {.75f, 1.25f, .85f, .4f, -.7f}, fz = {-4f, -.6f, 0f, 0f, -2.5f};
                float roll = n == 0 ? .3f : n == 4 ? 0f : 1f;
                p = body(.4f, hy - (n == 0 ? 1f : n == 4 ? 1.9f + .5f * hi : 0f), hz + fz[n], .02f, py[n], -(.2f + .22f * hi) * roll, n == 4 ? .36f : .14f, ty[n], -(.25f + .4f * hi - .3f * lo) * roll, .12f, 0f);
                if (n == 0) {
                    arm(p, 1, 2f, 4f, 6f, .7f, -.7f, 0f);
                    arm(p, -1, 2f, 4f, 6f, .7f, -.7f, 0f);
                } else {
                    arm(p, 1, 3f, 5.5f, 6f, .7f, -.7f, 0f);
                    arm(p, -1, 10f, -2.4f, -3.4f, .3f, 0f, -1f);
                }
                set(p, KL, n == 4 ? .3f : .9f, 0f, n == 4 ? 1f : .4f);
                if (n == 0) tuck(p, -1f, -5.4f, 2f);
                else if (n == 4) set(p, FR, -4.4f, 0f, hz - 5f);
                else leg(p, qx, qy, z, r);
                set(p, KR, n == 4 ? -.3f : .9f, .3f, n == 0 || n == 4 ? .9f : .3f);
            }
            case 2 -> { // снизу вверх, как Рок Ли: падает на руки под противника и выстреливает ногой в подбородок
                hz = clamp(z - 6.5f, 0f, 19f);
                float[] py = {-.15f, -.55f, -.75f, -.8f, .1f}, tx = {.1f, -.85f, -1.2f, -1.25f, .35f}, hh = {7.6f, 6.8f, 7.8f, 8.6f, 8.2f}, fz = {-4f, -1.5f, 0f, .4f, -4f};
                p = body(.6f, hh[n], hz + fz[n], py[n], .12f, 0f, tx[n], .05f, 0f, n == 0 || n == 4 ? .1f : -.55f, 0f);
                if (n == 4) {
                    arm(p, 1, 3.5f, 5.5f, 7f, .7f, -.7f, 0f);
                    arm(p, -1, 5f, 3.5f, 7f, .7f, -.7f, 0f);
                } else {
                    float gone = n == 0 ? .55f : 0f;
                    set(p, HL, 6.5f, 1f + 5f * gone, hz - 13.5f + 3f * gone);
                    set(p, HR, -6.5f, 1f + 5f * gone, hz - 13.5f + 3f * gone);
                    set(p, EL, .5f, .1f, -1f);
                    set(p, ER, -.5f, .1f, -1f);
                }
                set(p, KL, .8f, .2f, .8f);
                if (n == 0) tuck(p, -.2f, -2.4f, 5.6f);
                else if (n == 4) set(p, FR, -3f, 0f, hz - 7f);
                else leg(p, qx, qy + (n == 3 ? 5f : 1f), z - (n == 3 ? 2.5f : 0f), n == 1 ? 8.5f : n == 2 ? r + 3.8f : r + 4.2f);
                set(p, KR, -.2f, .5f, 1f);
                set(p, FL, 2.6f, 0f, hz - (n == 4 ? -.5f : 1f));
                return p;
            }
            default -> { // сверху вниз, как Рок Ли: взлетает, нога вытянута в небо, и падает пяткой всем телом
                hz = clamp(z - 10.5f, 0f, 17f);
                float[] tx = {-.3f, -.42f, .35f, .75f, .85f}, px = {-.35f, -.45f, .1f, .3f, .25f}, hh = {15f, 17.5f, 15f, 11.5f, 7f}, fz = {-3f, -1.5f, 0f, .4f, -1f};
                p = body(.5f, hh[n], hz + fz[n], px[n], .25f, n == 4 ? 0f : -.12f, tx[n], n < 2 ? -.1f : .3f, 0f, n < 2 ? -.05f : .4f, 0f);
                if (n < 2) { // руки раскинуты, тело натянуто струной
                    arm(p, 1, 13f, 9f + 2f * n, 1f, .2f, -.2f, -1f);
                    arm(p, -1, 13f, 7f + 2f * n, -4f, .2f, -.2f, -1f);
                } else if (n < 4) {
                    arm(p, 1, 9f, -2f, -6f, .3f, 0f, -1f);
                    arm(p, -1, 9f, -3f, -7f, .3f, 0f, -1f);
                } else {
                    arm(p, 1, 3.5f, 4f, 7f, .7f, -.7f, 0f);
                    set(p, HR, -6.5f, 1f, hz + 4.5f); // приземлился на руку
                    set(p, ER, -.7f, .2f, -.5f);
                }
                Vector3f j = joint(p);
                if (n < 2) leg(p, j.x - .6f - du * 2f, j.y + 11f, j.z + (n == 0 ? 5f : 2.5f), n == 0 ? r + 1.5f : r + 4.5f);
                else if (n == 4) set(p, FR, -2.4f, 0f, hz + 6f);
                else leg(p, qx, qy, z, r + 3f);
                set(p, KR, -.1f, .7f, .8f);
                set(p, KL, .4f, .1f, 1f);
                if (n == 4) set(p, FL, 3f, 0f, hz - 5f);
                else set(p, FL, 2.6f, hh[n] - (n < 2 ? 8.5f : 10f), hz + fz[n] - (n < 2 ? 6f : 7f)); // толчковая поджата сзади
                return p;
            }
        }
        set(p, FL, 1.9f, n == 0 || n == 4 ? 0f : .3f + .9f * hi, Math.min(hz - .6f, m.d - 10f));
        return p;
    }

    private static float[] keys(Move m, int n) {
        float[] w = kinds(m), o = new float[SIZE];
        for (int i = 0; i < 4; i++) {
            if (w[i] == 0f) continue;
            float[] p = key(m, i, n);
            for (int j = 0; j < SIZE; j++) o[j] += p[j] * w[i];
        }
        return o;
    }

    private static final float[] KEYS = {-.14f, -.045f, 0f, .1f, .26f};
    /** Нога вязнет в теле. */
    private static final float STUCK = .045f;

    /** Удар в миг e от касания; from — из чего раскручивается. */
    private static float[] kick(Move m, float e, float[] from) {
        if (e < -.14f && from != null) { // шаг опорной: таз поехал, корпус ещё взведён
            float[] to = keys(m, 0), c = coil(m, 1f, 0f);
            float go = seg(e, -KICK, -.2f), up = seg(e, -.23f, -.14f), hip = Math.max(.42f * go, up), turn = seg(e, -.28f, -.14f);
            c = mix(from, c, seg(e, -KICK, -KICK + .1f));
            float[] p = mix(c, to, up);
            for (int j = 0; j < 3; j++) {
                p[HIP + j] = lerp(c[HIP + j], to[HIP + j], hip);
                p[PEL + j] = lerp(c[PEL + j], to[PEL + j], turn);
                p[KL + j] = lerp(c[KL + j], to[KL + j], go);
            }
            float rise = Math.max(0f, to[FL + 1]), jump = rise < 1.3f ? 0f : up;
            set(p, FL, to[FL], rise < 1.3f ? to[FL + 1] : rise * jump, rise < 1.3f ? to[FL + 2] : lerp(Math.max(c[FL + 2], to[HIP + 2] - 1f), to[FL + 2], jump));
            return p;
        }
        if (e <= -.045f) return mix(keys(m, 0), keys(m, 1), ease((e + .14f) / .095f, IO));
        if (e <= 0f) return mix(keys(m, 1), keys(m, 2), clamp((e + .045f) / .045f, 0f, 1f));
        if (e <= .1f) return mix(keys(m, 2), keys(m, 3), seg(e, STUCK * .6f, .1f));
        return mix(keys(m, 3), keys(m, 4), seg(e, .11f, .26f));
    }

    /** Вертушка: таз и корпус проходят полный оборот вправо к началу линии; голова догоняет последней. */
    private void spin(float[] p) {
        for (Move m : moves) {
            if (!m.foot || m.c == NEVER || m.off != NEVER || time >= m.c - .03f) continue;
            float share = kinds(m)[1], go = Math.min(KICK, m.c - m.issued), e = clamp((time - m.c + go * .8f) / (go * .8f - .03f), 0f, 1f);
            if (share <= 0f || e <= 0f) continue;
            float a = -2f * PI * (share < .5f ? 0f : 1f) * (e * e * (2.2f - 1.2f * e)), c = (float) Math.cos(a), s = (float) Math.sin(a), ox = p[HIP], oz = p[HIP + 2];
            float all = a + p[TORSO + 1], back = seg(-all, 2.3f, 3.9f);
            for (int j : new int[] {HL, HR, FR}) {
                if (j == FR && feet[1].mode != AIR) continue;
                float x = p[j] - ox, z = p[j + 2] - oz;
                p[j] = ox + x * c + z * s;
                p[j + 2] = oz - x * s + z * c;
            }
            for (int j : new int[] {EL, ER, KL, KR}) {
                if (j == KR && feet[1].mode != AIR) continue;
                float x = p[j], z = p[j + 2];
                p[j] = x * c + z * s;
                p[j + 2] = z * c - x * s;
            }
            p[PEL + 1] += a;
            p[TORSO + 1] += a;
            p[HEAD + 1] = clamp(lerp(0f, -2f * PI, back), all + lerp(-1.25f, -1.25f, back), all + 1.25f);
        }
    }

    /** Замах: кулак уходит назад, корпус закручивается; пока держит — глубже, полный дрожит. */
    private float[] wind(Move m, float t) {
        float z = t - m.t0, k = Math.max(m.open == NEVER ? 0f : .35f, ease((Math.min(t, m.open) - m.t0) / DEEP, IO));
        if (m.foot) return coil(m, k, m.open == NEVER && k > .98f ? (float) Math.sin(z * 46f) * .14f : 0f);
        return wind(m.foot, m.a, m.u, m.v, k, m.open == NEVER || m.strong ? z : 0f);
    }

    float[] wind(boolean foot, int a, float u, float v, float k, float z) {
        float lo = low(v), hi = high(v), x = u * 16f, sh = k > .98f ? (float) Math.sin(z * 46f) * .16f : 0f;
        float[] s = stance(u, v, 0f);
        boolean right = a < 0;
        float yaw = right ? -.95f - .4f * k : .5f + .35f * k;
        set(s, HIP, (right ? -.8f : .6f) + sh, s[HIP + 1] - 1.2f - 1.5f * k, right ? -2.6f - 1.6f * k : .8f);
        set(s, PEL, s[PEL], lerp(s[PEL + 1], yaw, .55f), 0f);
        set(s, TORSO, s[TORSO] + .05f - .12f * hi, yaw, a * .08f * hi);
        if (right) {
            set(s, HR, a * (7.6f + 1.4f * k), lerp(lerp(12.8f, 8.8f, lo), 25.5f, hi), -4.2f - 3.2f * k);
            set(s, ER, a * lerp(lerp(.45f, .5f, lo), .9f, hi), lerp(lerp(.35f, .5f, lo), .6f, hi), -.8f);
            set(s, HL, 2.5f + .5f * x, lerp(lerp(17.5f, 11f, lo), 22.5f, hi), 10.6f);
        } else {
            set(s, HL, 9.4f + .8f * k, lerp(lerp(13.2f, 10f, lo), 21.5f, hi), 2.4f - 2.4f * k);
            set(s, EL, .75f, -.1f, -.75f);
            set(s, HR, -2.6f, lerp(20f, 17f, lo) + 1.5f * hi, 11f);
            set(s, ER, -.6f, -.75f, -.1f);
        }
        return s;
    }

    private static float[] hit(Move m, float th) {
        return hit(m.foot, m.a, m.u, m.v, th, m.d);
    }

    /** Удар: выпад такой, чтобы кулак или стопа легли точно в точку; th — проводка (0…1). */
    static float[] hit(boolean foot, int a, float u, float v, float th, float d) {
        float qx = u * 16f, qy = v * 16f, qz = d - 3f, lo = low(v), hi = high(v);
        boolean right = a < 0;
        float yaw = right ? .95f + .3f * th : -1.15f - .2f * th, lean = .32f + .55f * lo - .18f * hi + .08f * th, pel = .12f + .15f * lo;
        float hy = 9.4f - 3.4f * lo + .5f * hi, hx = -a * .4f + u * 3f;
        Vector3f s = BijuGait.euler(lean, yaw, 0f).transform(new Vector3f(5f * a, 5f, 0f)).add(BijuGait.euler(pel, yaw * .6f, 0f).transform(new Vector3f(0f, 5f, 0f)));
        float dx = qx - hx - s.x, dy = qy - hy - s.y, hz = clamp(qz - (float) Math.sqrt(Math.max(9f, 10.6f * 10.6f - dx * dx - dy * dy)) - s.z, 0f, 17f);
        float fx = qx - a * 3.2f * th, fy = qy - 1.2f * th, fz = qz + .4f * th;
        float[] o = {hx, hy, hz, pel, yaw * .6f, 0f, lean, yaw, 0f, clamp((float) Math.atan2(26f - qy, 14f), -.2f, .7f), .05f, 0f, fx, fy, fz, fx, fy, fz,
                3f, 0f, Math.min(hz + 8.5f, d - 9f), -3.4f, .5f, hz - 9.5f, .8f, -.1f, -.2f, -.8f, -.1f, -.2f, .3f, 0f, 1f, -.35f, -.1f, 1f};
        if (right) {
            set(o, HL, 7.6f, 15.5f, hz - 1.5f);
            set(o, EL, .7f, .1f, -.7f);
        } else {
            set(o, HR, -5f, 18.5f, hz + 4.5f);
            set(o, ER, -.8f, -.5f, -.1f);
        }
        return o;
    }

    /** Блок в точке своего тела: голова — предплечья крестом, бок — рука стеной, ноги — голень. */
    float[] guard(float u, float v, float t) {
        float x = -u * 16f, wl = seg(x, -2.5f, 2.5f), sg = wl * 2f - 1f, hd = seg(v, 1.32f, 1.52f), lg = 1f - seg(v, .58f, .8f), y = clamp(v * 16f, 11f, 23f);
        float[] h = stance(0f, v, t), b = h.clone(), g = h.clone();
        set(h, HIP, 0f, 8.7f, -3f);
        set(h, PEL, .12f, -.18f, 0f);
        set(h, TORSO, .2f, -.16f + .02f * x, 0f);
        set(h, HEAD, .3f, 0f, 0f);
        set(h, HL, -3.4f + .35f * x, 28f, 6.2f);
        set(h, HR, 3.4f + .35f * x, 26.6f, 7.4f);
        set(h, EL, .95f, -.75f, .25f);
        set(h, ER, -.95f, -.75f, .25f);
        set(b, HIP, -.8f * sg, 9f, -3f);
        set(b, PEL, .1f, lerp(.12f, -.32f, wl), 0f);
        set(b, TORSO, .2f, lerp(.3f, -.45f, wl), -.06f * sg);
        set(b, HEAD, .18f, .04f * x, 0f);
        set(b, HL, lerp(3.6f, Math.max(3.2f, x + .6f), wl), lerp(18.6f, y + 4.4f, wl), lerp(6.6f, 6f, wl));
        set(b, HR, lerp(Math.min(-3.2f, x - .6f), -3.6f, wl), lerp(y + 4.4f, 18.6f, wl), lerp(6f, 6.6f, wl));
        set(b, EL, .35f, -1f, .35f);
        set(b, ER, -.35f, -1f, .35f);
        // Поднята всегда одна нога: удар прямо между ними встречает левая.
        wl = x >= 0f ? 1f : 0f;
        sg = wl * 2f - 1f;
        set(g, HIP, -1.9f * sg, 10.9f, -2.6f);
        set(g, PEL, -.12f, lerp(.2f, -.3f, wl), 0f);
        set(g, TORSO, .24f, lerp(.15f, -.35f, wl), -.12f * sg);
        set(g, HEAD, .5f, .03f * x, 0f);
        set(g, HL, 5.4f, 14.8f, 8.4f);
        set(g, HR, -5.4f, 14.8f, 8f);
        set(g, EL, .8f, -.4f, -.3f);
        set(g, ER, -.8f, -.4f, -.3f);
        set(g, FL, lerp(3f, Math.max(2.6f, x), wl), 4.6f * wl, lerp(4f, 6.2f, wl));
        set(g, FR, lerp(Math.min(-2.6f, x), -3f, wl), 4.6f * (1f - wl), lerp(6.2f, -3f, wl));
        set(g, KL, .35f, .35f, 1f);
        set(g, KR, -.35f, .35f, 1f);
        return mix(mix(b, h, hd), g, lg);
    }

    /** Блок ничего не отбил: руки опущены, тяжело дышит. */
    private static float[] lowered(float t) {
        return new float[] {0f, 10.4f, -2.4f, .12f, -.2f, 0f, .36f + .05f * (float) Math.sin(t * 9f), -.2f, 0f, -.05f, 0f, 0f, 7.4f, 10.6f, 4.6f, -7.4f, 10f, 2.6f,
                3f, 0f, 3.6f, -3.4f, 0f, -5f, .7f, .2f, -.7f, -.7f, .2f, -.7f, .25f, 0f, 1f, -.5f, 0f, 1f};
    }

    /** Пропустил удар в точку своего тела, m — сила. */
    float[] hurtPose(float u, float v, float m) {
        float x = -u * 16f, hi = high(v), lo = 1f - seg(v, .55f, .8f);
        float[] s = stance(0f, 1.1f, 0f), h = s.clone(), b = s.clone(), g = s.clone();
        set(h, HIP, 0f, 9.6f, -2.4f);
        set(h, PEL, -.05f, -.35f, 0f);
        set(h, TORSO, -.2f, -.45f - .04f * x, .08f);
        set(h, HEAD, -.5f, -.3f - .05f * x, .15f);
        set(h, HL, 9.5f, 17f, 4f);
        set(h, HR, -9.5f, 15f, -1f);
        set(h, FL, 3.4f, 0f, 2.5f);
        set(h, FR, -3.4f, 0f, -8f);
        set(h, EL, .6f, .2f, -.7f);
        set(h, ER, -.6f, .2f, -.7f);
        set(b, HIP, 0f, 9.4f, -6.5f);
        set(b, PEL, .6f, -.2f, 0f);
        set(b, TORSO, 1.05f, -.2f, 0f);
        set(b, HEAD, .75f, 0f, 0f);
        set(b, HL, 5f, 10f, 7f);
        set(b, HR, -4f, 10f, 7f);
        set(b, FL, 3.2f, 0f, 1.5f);
        set(b, FR, -3.4f, 0f, -8f);
        set(b, EL, .8f, .1f, -.4f);
        set(b, ER, -.8f, .1f, -.4f);
        set(g, HIP, .8f, 7.2f, -3f);
        set(g, PEL, .4f, -.3f, .15f);
        set(g, TORSO, .75f, -.3f, .12f);
        set(g, HEAD, .3f, 0f, 0f);
        set(g, HL, 8f, 9f, 6f);
        set(g, HR, -8.5f, 13f, 1f);
        set(g, FL, 4.5f, 0f, -1.5f);
        set(g, FR, -3.6f, 0f, -5.5f);
        return mix(s, mix(mix(b, h, hi), g, lo), m);
    }

    // ------------------------------------------------------------------ шаги

    /** Где ступня должна быть через ahead секунд. */
    private Vector3f want(float[] p, int i, float ahead) {
        return vec(p, i == 0 ? FL : FR).add(vx * ahead, 0f, vz * ahead + root(time + ahead));
    }

    private Vector3f flatWant(int i, float left) {
        Vector3f to = want(raw(time + Math.max(0f, left)), i, Math.max(0f, left));
        to.y = 0f;
        return to;
    }

    private Vector3f hip(int i, float ahead) {
        Vector3f h = BijuGait.euler(y[PEL], y[PEL + 1], y[PEL + 2]).transform(new Vector3f(i == 0 ? 2f : -2f, 0f, 0f));
        return h.add(pushX + y[HIP] + v[HIP] * ahead + vx * ahead, 0f, pushZ + y[HIP + 2] + v[HIP + 2] * ahead + vz * ahead + root(time + ahead));
    }

    private static float flat(Vector3f a, Vector3f b) {
        return (float) Math.hypot(a.x - b.x, a.z - b.z);
    }

    /** Куда встанет шагающая стопа: стойка вокруг того места, где тело замрёт после рывка. */
    private Vector3f lands(int i, Foot f, float t) {
        float left = Math.max(0f, f.t0 + f.d - t), speed = (float) Math.hypot(vx, vz), ahead = f.land < 0f || speed <= WALK ? 0f : cycle(speed) * (.81f - f.land);
        Vector3f to = want(raw(t + left), i, left).add(vx * ahead, 0f, vz * ahead);
        to.y = 0f;
        return to;
    }

    /** Ступня стоит в мире, пока таз не уйдёт от неё, потом переступает по воздуху; обе сразу отрываются, только если нога уже не достаёт. */
    private void walk(float h, float dx, float dz, float turned) {
        float c = (float) Math.cos(turned), s = (float) Math.sin(turned);
        for (Foot f : feet) for (Vector3f q : new Vector3f[] {f.at, f.from, f.to}) {
            float px = q.x - dx, pz = q.z - dz;
            q.x = px * c - pz * s;
            q.z = px * s + pz * c;
        }
        float t = time;
        float[] soon = raw(t + .02f), later = raw(t + .07f);
        float[] off = new float[2];
        boolean[] up = new boolean[2];
        for (int i = 0; i < 2; i++) {
            up[i] = want(soon, i, .02f).y > 1.3f;
            off[i] = up[i] && feet[i].mode == GOES ? 0f : feet[i].mode != ON ? -1f : Math.max(flat(want(soon, i, .02f), feet[i].at), flat(want(later, i, .07f), feet[i].at));
        }
        float speed = (float) Math.hypot(vx, vz);
        boolean calm = moves.isEmpty() && hurts.isEmpty();
        // Приставной шаг: первой шагает нога, что ближе к цели, вторая её догоняет; ноги не скрещиваются.
        // Пока тело в выпаде, стопы ведёт удар; шаги продолжаются, когда боец вернулся в стойку.
        float rest = stance(0f, 1.4f, t)[FL + 2];
        boolean lunge = !moves.isEmpty() && Math.max(Math.abs(raw(t)[FL + 2] - rest), Math.abs(later[FL + 2] - rest)) > 3f;
        boolean walks = speed > WALK && !lunge;
        // Рывок и стойка: шагает передняя, следом вторая, тело переходит вместе с ними, а остаток цикла боец стоит в стойке.
        float cycle = cycle(speed), swing = .43f, late = .17f;
        if (walks) {
            int to = Math.abs(vz) > Math.abs(vx) * .8f ? vz > 0f ? 0 : 1 : vx > 0f ? 0 : 1;
            phase += h / cycle;
            if (phase >= 1f || !striding || to != lead && phase > .8f) {
                phase = striding && phase >= 1f ? phase - 1f : 0f;
                lead = to;
                stepped[0] = stepped[1] = false;
            }
        }
        for (Move m : moves) {
            if (m.back || m.c == NEVER || m.off != NEVER || t < m.c + (m.foot ? KICK_HOME : FIST_HOME) || soon(m, t)) continue;
            m.back = true;
            if (feet[0].at.z < 9f && feet[1].at.z < 1f && feet[0].mode == ON && feet[1].mode == ON) continue;
            leap = t + LEAP;
            for (int i = 0; i < 2; i++) {
                Foot f = feet[i];
                f.mode = GOES;
                f.t0 = t;
                f.d = LEAP - .02f * i;
                f.land = -1f;
                f.h = 1.9f;
                f.from.set(f.at);
                f.to.set(want(raw(t + LEAP), i, LEAP));
                f.to.y = 0f;
            }
        }
        if (t < leap) walks = false;
        striding = walks;
        int first = walks ? lead : off[0] >= off[1] + (vz < -2f || vx < -2f ? .4f : 0f) ? 0 : 1;
        for (int n = t < leap ? 2 : 0; n < 2; n++) {
            int i = n == 0 ? first : 1 - first;
            Foot f = feet[i], o = feet[1 - i];
            if (walks && f.mode == GOES && f.land < 0f && !stepped[i] && phase < .3f) { // уже переступал, когда пошёл: этот шаг и есть первый
                f.land = (i == lead ? 0f : late) + swing;
                f.from.set(f.at.x, 0f, f.at.z);
                f.t0 = t;
                f.d = Math.max(.1f, (f.land - phase) * cycle);
                f.h = Math.max(f.h, 1.8f);
                stepped[i] = true;
            }
            if (off[i] < 0f) continue;
            if (up[i]) {
                f.mode = AIR;
                f.t0 = t;
                f.off.set(f.at).sub(want(raw(t), i, 0f));
                continue;
            }
            if (walks) {
                float start = i == lead ? 0f : late;
                // Не достаёт до опоры — шагает вне очереди.
                boolean torn = flat(hip(i, .03f), f.at) > 11.2f;
                if (!torn && (stepped[i] || phase < start || phase > start + .3f)) continue;
                stepped[i] = true;
                f.mode = GOES;
                f.t0 = t;
                f.d = torn ? .14f : Math.max(.1f, (start + swing - phase) * cycle);
                f.land = start + swing;
                f.from.set(f.at);
                f.to.set(lands(i, f, t));
                f.h = clamp(1.4f + .02f * speed, 1.6f, 2.8f);
                continue;
            }
            float stretch = flat(hip(i, .03f), f.at);
            boolean reach = stretch > REACH, far = stretch > 13f;
            if (off[i] <= (reach ? .9f : 1.7f) || !(o.mode == ON || far || reach && (o.mode == AIR || t - o.t0 > o.d * .45f))) continue;
            float d = reach ? .12f : calm ? .24f : off[i] > 6f ? .14f : .17f;
            for (; d < .3f; d += .02f) if (flat(hip(i, d - .02f), want(raw(t + d + .1f), i, d + .1f)) < REACH) break;
            float a = d + (i == 1 ? .02f : .1f);
            Vector3f to = want(raw(t + a), i, a);
            if (to.y > 1.3f) to = want(raw(t + d), i, d);
            to.add(vx * .08f, 0f, vz * .08f);
            if (to.y > 1.3f) to.y = .5f;
            f.mode = GOES;
            f.t0 = t;
            f.d = d;
            f.land = -1f;
            f.from.set(f.at);
            f.to.set(to);
            f.h = clamp(1.1f + .22f * f.from.distance(f.to), 1.4f, 3.4f);
        }
        for (int i = 0; i < 2; i++) {
            Foot f = feet[i];
            if (f.mode == ON) f.at.y += (Math.min(1.3f, want(soon, i, 0f).y) - f.at.y) * (1f - (float) Math.exp(-h / .03f)); // на носок и обратно
            else if (f.mode == GOES) {
                // Разогнался, повернул или остановился посреди шага: стопа приходит туда, где боец встанет.
                if (t < leap) f.to.lerp(flatWant(i, f.t0 + f.d - t), 1f - (float) Math.exp(-h / .03f));
                else if (walks ? f.land >= 0f : calm && f.to.y == 0f) f.to.lerp(lands(i, f, t), 1f - (float) Math.exp(-h / .04f));
                float u = Math.min(1f, (t - f.t0) / f.d);
                f.at.set(f.from).lerp(f.to, u * u * (3f - 2f * u));
                if (u < 1f) f.at.y += f.h * (float) Math.sin(PI * Math.min(1f, u * 1.02f));
                else f.mode = ON;
            } else if (f.mode == AIR) {
                f.at.set(want(raw(t), i, 0f)).fma(1f - seg(t, f.t0, f.t0 + .08f), f.off);
                if (!up[i] && t > f.t0 + .05f) {
                    f.mode = GOES;
                    f.t0 = t;
                    f.d = .1f;
                    f.land = -1f;
                    f.from.set(f.at);
                    f.to.set(want(raw(t + .1f), i, .1f));
                    f.h = .3f;
                }
            }
        }
    }

    // ------------------------------------------------------------------ тело

    private void solve() {
        float[] p = out;
        float back = root(time);
        set(p, FL, feet[0].at.x, feet[0].at.y, feet[0].at.z - back);
        set(p, FR, feet[1].at.x, feet[1].at.y, feet[1].at.z - back);
        spin(p);
        // Таз опускается ровно настолько, чтобы стоящая нога достала до земли; не хватило и этого — ступня встаёт на носок.
        float high = p[HIP + 1];
        for (int i = 0; i < 2; i++) {
            if (feet[i].mode == AIR) continue;
            int c = i == 0 ? FL : FR;
            Vector3f h = BijuGait.euler(0f, p[PEL + 1], p[PEL + 2]).transform(new Vector3f(i == 0 ? 1.9f : -1.9f, 0f, 0f));
            float r = Math.min(11.2f, (float) Math.hypot(p[c] - p[HIP] - h.x, p[c + 2] - p[HIP + 2] - h.z));
            high = Math.min(high, p[c + 1] - h.y + (float) Math.sqrt(11.9f * 11.9f - r * r));
        }
        p[HIP + 1] = Math.max(high, p[HIP + 1] - 3.2f);
        float pull = 0f;
        for (Move m : moves) if (m.foot && m.c != NEVER) {
            float[] w = kinds(m);
            pull = Math.max(pull, (w[2] + w[3]) * seg(time, m.c - .2f, m.c - .08f) * (1f - seg(time, m.c + .12f, m.c + KICK_HOME)));
        }
        Vector3f hip = vec(p, HIP);
        Quaternionf pq = turn(p, PEL), tq = turn(p, TORSO), hips = BijuGait.euler(0f, p[PEL + 1], p[PEL + 2]), all = new Quaternionf();
        Vector3f waist = pq.transform(new Vector3f(0f, 5f, 0f)).add(hip);
        spread(p, tq, waist, kicking());
        Vector3f move = new Vector3f(0f, 0f, back), neck = tq.transform(new Vector3f(0f, 7f, 0f)).add(waist).add(move);
        parts.body.bend = p[PEL] - p[TORSO];
        BijuGait.put(parts.head, all, new Vector3f(neck), turn(p, HEAD));
        BijuGait.put(parts.body, all, neck, new Quaternionf(tq));
        for (int i = 0; i < 2; i++) {
            boolean left = i == BijuGait.LEFT;
            float s = left ? 1f : -1f;
            Vector3f shoulder = tq.transform(new Vector3f(5f * s, 5f, 0f)).add(waist).add(move), thigh = hips.transform(new Vector3f(1.9f * s, 0f, 0f)).add(hip).add(move);
            // Удары Рока Ли: конечности отрываются от тела и дотягиваются дальше своей длины.
            pull(shoulder, vec(p, left ? HL : HR).add(move), 10.2f, 4f * pull);
            pull(thigh, vec(p, left ? FL : FR).add(move), 11.9f, 4.5f * pull);
            BijuGait.limb(parts.arms[i], all, shoulder, vec(p, left ? HL : HR).add(move), vec(p, left ? EL : ER), true, 0f, 0f);
            BijuGait.limb(parts.legs[i], all, thigh, vec(p, left ? FL : FR).add(move), vec(p, left ? KL : KR), false, 0f, 0f);
        }
    }

    private static void pull(Vector3f from, Vector3f to, float reach, float most) {
        Vector3f d = to.sub(from);
        float len = d.length(), over = clamp(len - reach, 0f, most);
        if (over > 0f) from.fma(over / len, d);
    }

    private static final float STRAIGHT = 10.1f;

    /** Насколько тело сейчас занято ударом ногой (0…1): от замаха до возврата в стойку, но не раньше, чем пришёл прошлый удар рукой. */
    private float kicking() {
        float most = 0f;
        for (Move m : moves) {
            if (!m.foot) continue;
            float from = m.t0, to = m.off != NEVER ? m.off : m.c != NEVER ? m.c + KICK_HOME : NEVER;
            for (Move o : moves) if (!o.foot && o.c != NEVER && (m.c == NEVER || o.c < m.c)) from = Math.max(from, o.c + .03f);
            most = Math.max(most, seg(time, from, from + .08f) * (1f - seg(time, to, to + .2f)));
        }
        return most;
    }

    /** Рука не складывается сильнее, чем может: кисть обходит плечо спереди, а локоть не перескакивает, когда рука почти вдоль его направления. */
    private static void spread(float[] p, Quaternionf tq, Vector3f waist, float kick) {
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1f : -1f;
            int h = i == 0 ? HL : HR, e = i == 0 ? EL : ER;
            Vector3f from = tq.transform(new Vector3f(5f * s, 5f, 0f)).add(waist), d = vec(p, h).sub(from);
            float len = Math.max(d.length(), .001f);
            // В ударе ногой отведённая назад рука прямая: за спиной локоть не сгибается. В ударе рукой кулак взведён, локоть согнут.
            Vector3f own = new Quaternionf(tq).conjugate().transform(new Vector3f(d));
            float gone = kick * seg(-own.z, -1.5f, 2.5f);
            if (gone > 0f && len < STRAIGHT) {
                own.div(len);
                own.y = lerp(own.y, Math.min(own.y, -.45f), gone);
                own.x = lerp(own.x, s * Math.max(own.x * s, .2f), gone);
                len = lerp(len, STRAIGHT, gone);
                tq.transform(own.normalize(len), d);
                Vector3f to = new Vector3f(from).add(d);
                set(p, h, to.x, to.y, to.z);
            }
            if (len < NEAR + 1.6f) {
                float w = seg(len, NEAR + 1.6f, 2.2f), over = Math.max(0f, len - NEAR + 1.6f);
                d.div(len).lerp(new Vector3f(s * .35f, -.5f, .8f).normalize(), .85f * w).normalize();
                Vector3f to = new Vector3f(from).fma(Math.max(NEAR, NEAR + (len > NEAR - 1.6f ? .5f * over * over / 3.2f : 0f)), d);
                set(p, h, to.x, to.y, to.z);
            } else d.div(len);
            Vector3f pole = vec(p, e).normalize();
            pole.lerp(new Vector3f(s * .55f, -.8f, -.25f), .9f * seg(Math.abs(pole.dot(d)), .6f, .95f));
            set(p, e, pole.x, pole.y, pole.z);
        }
    }

    // ------------------------------------------------------------------ числа

    private static final int IO = 0, OUT = 1, FAST = 2;

    private static float ease(float x, int how) {
        x = clamp(x, 0f, 1f);
        return how == IO ? x * x * (3f - 2f * x) : how == OUT ? 1f - (1f - x) * (1f - x) * (1f - x) : x * x * x;
    }

    /** Доля пути от a до b, сглаженная. */
    private static float seg(float t, float a, float b) {
        return ease((t - a) / (b - a), IO);
    }

    private static float seg(float t, float a, float b, int how) {
        return ease((t - a) / (b - a), how);
    }

    private static float[] mix(float[] a, float[] b, float k) {
        float[] o = new float[SIZE];
        for (int i = 0; i < SIZE; i++) o[i] = a[i] + (b[i] - a[i]) * k;
        return o;
    }

    private static void set(float[] p, int c, float x, float y, float z) {
        p[c] = x;
        p[c + 1] = y;
        p[c + 2] = z;
    }

    private static void blend(float[] p, int c, float x, float y, float z, float k) {
        set(p, c, lerp(p[c], x, k), lerp(p[c + 1], y, k), lerp(p[c + 2], z, k));
    }

    private static Vector3f vec(float[] p, int c) {
        return new Vector3f(p[c], p[c + 1], p[c + 2]);
    }

    private static Quaternionf turn(float[] p, int c) {
        return BijuGait.euler(p[c], p[c + 1], p[c + 2]);
    }

    private static float lerp(float a, float b, float k) {
        return a + (b - a) * k;
    }

    private static float clamp(float x, float a, float b) {
        return Math.max(a, Math.min(b, x));
    }
}
