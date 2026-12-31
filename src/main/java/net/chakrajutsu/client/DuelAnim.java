package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.chakrajutsu.client.DuelRig.Bone;
import net.chakrajutsu.client.DuelRig.Clip;
import net.chakrajutsu.client.DuelRig.Pose;
import net.minecraft.Util;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Тайдзюцу от третьего лица. Сами позы и движения — в DuelRig, здесь — кто что делает сейчас и как это ложится на модель.
 * Бой виден всем: стойку, замах, удар, блок и пропущенный удар сервер присылает каждому, кто видит игрока (DuelPayload.ANIM).
 * Кулаки, ноги, блок и пропущенный удар на земле ведёт FistPose (0.9.1.9); клинок, особые приёмы и бой в воздухе — прежние позы DuelRig.
 * Порядок: противник отметил удар — замах (держит, пока тот решает, отбивать ли), отбит или нет — сам удар приходит в миг урона.
 */
public final class DuelAnim {
    /** Без вестей от сервера столько мс стойка держится, потом сама пропадает (сервер напоминает раз в секунду). */
    private static final long STANCE_KEEP = 2600;
    private static final float STAGGER_MS = 1000f;
    /** За сколько мс тело входит в стойку боя и выходит из неё. */
    private static final float IN_MS = 160f, OUT_MS = 260f;

    private static final class State {
        int foe = -1, turn;
        long stanceUntil, last, start;
        Clip clip;
        boolean stagger, softening;
        Pose from, shown;
        float weight, air, face;
        // Взгляд, замах и блок (0.9.1.7, jutsu.DuelBody): цель взгляда и сглаженная точка, замах с нажатия, блок пока зажата защита.
        float gu, gv = 1.2f, su, sv = 1.2f, guardU, guardV = 1.2f;
        long gazeAt, windStart, guardAt, dropUntil;
        int windKind = -1, windTurn;
        boolean guard;
        /** Кулачный бой: своя поза; old — насколько сейчас вместо неё прежняя (клинок, приём, воздух); kind — вид последнего движения. */
        final FistPose fists;
        float old, px, pz, yaw;
        long epoch;
        int kind = -1;

        State(int id) {
            fists = new FistPose(id * 1.7f);
            epoch = Util.getMillis();
        }

        /** Время этого бойца, секунды. */
        float clock(long now) {
            return (now - epoch) / 1000f;
        }

        boolean busy(long now) {
            return windKind >= 0 || guard || now - guardAt < GUARD_OUT_MS || now < dropUntil;
        }
    }

    /** Блок встаёт и уходит; замах входит; к сильному (Taijutsu.STRONG тиков) доходит за столько мс; взгляд догоняет за ~GAZE_MS. */
    private static final float GUARD_IN_MS = 85f, GUARD_OUT_MS = 200f, WIND_IN_MS = 160f, WIND_DEEP_MS = net.chakrajutsu.jutsu.Taijutsu.STRONG * 50f, GAZE_MS = 90f;
    /** Без вестей о взгляде столько мс — голова снова за настоящим взглядом. */
    private static final long GAZE_KEEP = 2000;
    private static final long DROP_MS = net.chakrajutsu.jutsu.DuelBody.GUARD_LOCK * 50L;

    /** Взгляд в точку (u, v) на теле противника (DuelPayload.GAZE). Держит блок — блок ведёт руку туда же (зеркально, на своём теле). */
    static void gaze(int id, float u, float v) {
        State s = STATES.computeIfAbsent(id, State::new);
        long now = Util.getMillis();
        if (now - s.gazeAt > GAZE_KEEP) {
            s.su = u;
            s.sv = v;
        }
        s.gu = u;
        s.gv = v;
        s.gazeAt = now;
        s.fists.gaze(u, v);
        if (s.guard) {
            s.guardU = -u;
            s.guardV = v;
        }
    }

    /** Замах с нажатия: a = 1 или 2 — начал (kind — вид ANIM_*), 0 — отменил: мягко уходит в стойку. */
    static void windup(int id, int a, int kind, float u, float v) {
        State s = STATES.computeIfAbsent(id, State::new);
        long now = Util.getMillis();
        if (a == 0) {
            if (s.windKind >= 0) soften(s, now);
            s.windKind = -1;
            s.fists.unwind(s.clock(now));
            return;
        }
        if (fist(kind)) s.fists.windup(s.clock(now), kind == DuelRig.KICK, u, v);
        if (s.windKind < 0) {
            s.windStart = now;
            s.windTurn = ++s.turn;
        }
        s.windKind = kind;
        gaze(id, u, v);
    }

    /** Блок: поставил в (u, v) своего тела или убрал; empty — ничего не отбил: руки опускаются на DuelBody.GUARD_LOCK тиков. */
    static void guard(int id, boolean down, float u, float empty) {
        State s = STATES.computeIfAbsent(id, State::new);
        long now = Util.getMillis();
        s.fists.guard(s.clock(now), down, down ? u : 0f, down ? empty : 0f, !down && u > 0f);
        if (down) {
            s.guard = true;
            s.guardU = u;
            s.guardV = empty;
            s.dropUntil = 0;
        } else {
            if (!s.guard) return;
            s.guard = false;
            if (empty > 0f) s.dropUntil = now + DROP_MS;
        }
        s.guardAt = now;
    }

    /** Замах отменён: из того, что видно сейчас, плавно в стойку. */
    private static void soften(State s, long now) {
        s.from = s.shown == null ? null : s.shown.copy();
        s.clip = new Clip().to(260f, null, DuelRig.SMOOTH);
        s.softening = true;
        s.start = now;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    /** Сервер прислал: f — {вид, u0, v0, u1, v1, ...}; что дальше, зависит от вида (DuelPayload.ANIM). */
    static void start(int id, float[] f) {
        if (f.length < 5) return;
        State s = STATES.computeIfAbsent(id, State::new);
        long now = Util.getMillis();
        int kind = (int) f[0];
        float more = f.length > 5 ? f[5] : 0f;
        if (kind == DuelRig.STANCE) {
            s.foe = f[1] > 0f ? (int) f[2] : -1;
            s.stanceUntil = f[1] > 0f ? now + STANCE_KEEP : 0;
            return;
        }
        s.kind = kind == DuelRig.BLOW ? f.length > 6 ? (int) f[6] : DuelRig.PUNCH : kind;
        fists(s, kind, f, s.clock(now));
        boolean air = s.air > 0.5f;
        float u = (f[1] + f[3]) * 0.5f, v = (f[2] + f[4]) * 0.5f;
        if (kind != DuelRig.BLOCK) s.windKind = -1; // замах перешёл в удар (или его сбили): дальше ведёт присланное движение
        s.softening = false;
        s.stagger = kind == DuelRig.STAGGER;
        s.clip = switch (kind) {
            case DuelRig.PUNCH, DuelRig.KICK, DuelRig.SLASH, DuelRig.UPPERCUT, DuelRig.RISING, DuelRig.THROW, DuelRig.SWEEP ->
                    DuelRig.windup(kind, ++s.turn, f[1], f[2], f[3], f[4], (f.length > 7 ? f[7] : 800f) + 300f, air);
            case DuelRig.BLOW -> DuelRig.blow(f.length > 6 ? (int) f[6] : DuelRig.PUNCH, s.turn, f[1], f[2], f[3], f[4], Math.max(60f, more), lunge(id, s), air);
            case DuelRig.AIR, DuelRig.SLAM -> DuelRig.blow(kind, ++s.turn, f[1], f[2], f[3], f[4], Math.max(60f, more), lunge(id, s), true);
            case DuelRig.COUNTER -> DuelRig.blow(kind, s.turn, u, v, u, v, 70f, lunge(id, s), air);
            case DuelRig.BLOCK -> DuelRig.block(u, v, air);
            case DuelRig.HIT -> DuelRig.hurt(u, v, more > 0f, air);
            case DuelRig.LAUNCHED -> DuelRig.launched();
            default -> null;
        };
        s.start = now;
        s.from = s.shown == null ? null : s.shown.copy();
        if (s.from != null) s.from.v[DuelRig.ROOT] = (float) Math.IEEEremainder(s.from.v[DuelRig.ROOT], Math.PI * 2);
    }

    /** Рука и нога на земле: их ведёт FistPose. */
    private static boolean fist(int kind) {
        return kind == DuelRig.PUNCH || kind == DuelRig.KICK;
    }

    private static void fists(State s, int kind, float[] f, float now) {
        float u = (f[1] + f[3]) * 0.5f, v = (f[2] + f[4]) * 0.5f;
        switch (kind) {
            case DuelRig.PUNCH -> s.fists.release(now, false, u, v, (f.length > 7 ? f[7] : 800f) / 1000f + 0.5f);
            // Удар ногой — линия: откуда и куда её провели, такой и удар.
            case DuelRig.KICK -> s.fists.release(now, f[1], f[2], f[3], f[4], (f.length > 7 ? f[7] : 800f) / 1000f + 0.5f);
            case DuelRig.BLOW -> {
                float in = Math.max(60f, f.length > 5 ? f[5] : 0f) / 1000f;
                if (s.kind == DuelRig.KICK) s.fists.blow(now, f[1], f[2], f[3], f[4], in);
                else if (fist(s.kind)) s.fists.blow(now, false, u, v, in);
            }
            case DuelRig.BLOCK -> s.fists.parry(now, u, v, 0.08f);
            case DuelRig.HIT -> s.fists.hurt(now, f[1], f[2], f[3], f[4], f.length > 5 && f[5] > 0f);
            default -> { }
        }
    }

    static void clear() {
        STATES.clear();
    }

    /** Насколько тело сейчас в боевой позе, 0…1. */
    static float weight(LivingEntity e) {
        State s = STATES.get(e.getId());
        return s == null ? 0f : s.weight;
    }

    /** Прямо сейчас бьёт, замахивается, закрывается или пропускает удар: руки нужны бою. */
    static boolean fighting(int id) {
        State s = STATES.get(id);
        long now = Util.getMillis();
        return s != null && (s.clip != null && now - s.start < s.clip.length() || s.stagger && now - s.start < STAGGER_MS || s.busy(now));
    }

    /** Насколько податься вперёд, чтобы кулак дошёл до противника (единицы модели). */
    private static float lunge(int id, State s) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return 2f;
        Entity me = level.getEntity(id), foe = s.foe < 0 ? null : level.getEntity(s.foe);
        return me == null || foe == null ? 2f : Mth.clamp((float) me.position().subtract(foe.position()).horizontalDistance() * 16f - 20f, 0f, 16f);
    }

    /** Этой модели сейчас можно ставить боевую позу: жив, на ногах, руки не заняты печатями или броском куная. */
    private static boolean free(LivingEntity e) {
        if (!(e instanceof AbstractClientPlayer p)) return e.isAlive() && !e.isPassenger();
        return p.isAlive() && !p.isPassenger() && !p.isSwimming() && !p.isFallFlying() && !p.isSleeping() && !p.isSpectator() && BodyPose.sit(p) <= 0f
                && HandAnimation.poseOf(p)[0] == 0 && !KunaiStance.active(p);
    }

    /** Руки, ноги, корпус и голова модели после ванильной анимации и поз движения. */
    public static void pose(PlayerModel<?> m, LivingEntity p, float limbSwing, float limbAmount, float headYaw, float headPitch) {
        State s = STATES.get(p.getId());
        if (s == null || p instanceof Player drawn && !MoveAnim.drawing(drawn)) return; // рука от первого лица — без поз
        long now = Util.getMillis();
        float dt = Math.min(100f, now - s.last), t = now - s.start;
        s.last = now;
        if (s.clip != null && t >= s.clip.length() || s.stagger && t >= STAGGER_MS) {
            s.clip = null;
            s.stagger = false;
            s.softening = false;
        }
        boolean busy = s.busy(now), stance = now < s.stanceUntil, on = (stance || s.clip != null || s.stagger || busy) && free(p);
        // Клинок, особые приёмы, оглушение и воздух — прежними позами, остальное — FistPose.
        boolean before = s.air > 0.5f || s.stagger || s.clip != null && !fist(s.kind) && s.kind != DuelRig.BLOCK && s.kind != DuelRig.HIT || s.windKind >= 0 && !fist(s.windKind);
        s.old = s.weight <= 0f ? before ? 1f : 0f : Mth.clamp(s.old + (before ? dt : -dt) / IN_MS, 0f, 1f);
        s.weight = Mth.clamp(s.weight + (on ? dt / IN_MS : -dt / OUT_MS), 0f, 1f);
        float follow = Math.min(1f, dt / GAZE_MS);
        s.su += (s.gu - s.su) * follow;
        s.sv += (s.gv - s.sv) * follow;
        if (s.weight <= 0f) {
            s.shown = null;
            if (!stance && s.clip == null && !s.stagger && !busy && now - s.gazeAt > GAZE_KEEP) STATES.remove(p.getId());
            return;
        }
        s.air = Mth.clamp(s.air + (net.chakrajutsu.chakra.WallState.stands(p) ? -dt : dt) / 180f, 0f, 1f);

        Pose live = DuelRig.live(now % 3600000L / 1000f, p.getId() * 1.7f, false);
        if (s.air > 0f) live = DuelRig.mix(live, DuelRig.live(now % 3600000L / 1000f, p.getId() * 1.7f, true), s.air);
        float yaw = p.yBodyRot * Mth.DEG_TO_RAD, vx = (float) (p.getX() - p.xo), vz = (float) (p.getZ() - p.zo), speed = Mth.sqrt(vx * vx + vz * vz);
        // Лицом к противнику, куда бы ни отстало тело от взгляда.
        Entity foe = s.foe < 0 ? null : p.level().getEntity(s.foe);
        float face = 0f;
        if (foe != null && foe.distanceToSqr(p) > 0.1) {
            float want = (float) Math.atan2(-(foe.getX() - p.getX()), foe.getZ() - p.getZ());
            face = (float) Math.IEEEremainder(want - yaw, Math.PI * 2);
        }
        s.face += (float) Math.IEEEremainder(face - s.face, Math.PI * 2) * Math.min(1f, dt / 80f);
        if (speed > 0.01f && s.air < 0.5f) { // шаги: куда идёт тело относительно того, куда развёрнуто
            float a = yaw + s.face, left = (vx * Mth.cos(a) + vz * Mth.sin(a)) / speed, ahead = (-vx * Mth.sin(a) + vz * Mth.cos(a)) / speed, k = Math.min(1f, limbAmount * 1.3f);
            DuelRig.walk(live, limbSwing * 0.6662f, left * k, -ahead * k);
        }
        Pose from = s.from == null ? live : s.from;
        Pose shown = s.stagger ? DuelRig.stagger(t, STAGGER_MS, t < 130f ? DuelRig.mix(from, live, t / 130f) : live) : s.clip != null ? s.clip.at(t, from, live) : live;
        boolean own = s.clip == null || s.softening; // присланное движение (удар, отбитый блок, пропущенный удар) важнее
        boolean airy = s.air > 0.5f;
        if (own && s.windKind >= 0) { // замах с нажатия: за точкой взгляда, глубже со временем, сильный — дрожит
            float held = now - s.windStart, depth = Math.min(1f, held / WIND_DEEP_MS);
            Pose wind = DuelRig.windPose(s.windKind, s.windTurn, s.su, s.sv, depth, airy);
            if (held >= WIND_DEEP_MS) wind.add(DuelRig.HIP, 0.12f * (float) Math.sin(now * 0.09f), 0f, 0f);
            shown = DuelRig.mix(shown, wind, DuelRig.ease(DuelRig.OUT, held / WIND_IN_MS));
        }
        float gw = s.guard ? DuelRig.ease(DuelRig.OUT, (now - s.guardAt) / GUARD_IN_MS) : 1f - DuelRig.ease(DuelRig.SMOOTH, (now - s.guardAt) / GUARD_OUT_MS);
        if (own && gw > 0f && s.guardAt > 0) shown = DuelRig.mix(shown, DuelRig.guardPose(s.guardU, s.guardV, airy), gw);
        if (now < s.dropUntil) { // пустой блок: руки опущены
            float left = s.dropUntil - now, dw = Math.min(Math.min(1f, (DROP_MS - left) / 80f), Math.min(1f, left / 120f));
            shown = DuelRig.mix(shown, DuelRig.lowered(shown), dw);
        }
        s.shown = shown;

        Pose turned = shown.copy();
        turned.v[DuelRig.ROOT] += s.face;
        float w = s.weight * s.weight * (3f - 2f * s.weight) * (p instanceof Player mover ? 1f - MoveAnim.weight(mover) : 1f);
        if (w <= 0.001f) return;
        float known = now - s.gazeAt < GAZE_KEEP ? 1f : 0f;
        fists(s, m, p, foe, w, (float) Math.min(0.1, dt / 1000.0), known > 0f, headYaw, headPitch, now);
        if (s.old <= 0f) return;
        w *= s.old * s.old * (3f - 2f * s.old);
        // Взгляд: голова, корпус и передняя рука тянутся к точке на противнике — голова, живот и ноги различимы с двух блоков.
        float look = headPitch * Mth.DEG_TO_RAD;
        float seen = known;
        if (seen > 0f) {
            double d = foe == null ? 2.0 : Math.max(0.7, foe.position().subtract(p.position()).horizontalDistance());
            float pitch = (float) Math.atan2(1.62 - s.sv, d) * 1.3f, low = Mth.clamp((1.3f - s.sv) / 1.1f, -0.4f, 1f);
            look = Mth.lerp(seen, look, Mth.clamp(pitch, -0.9f, 1.2f));
            turned.v[DuelRig.TORSO] += 0.2f * low * seen;
            turned.v[DuelRig.HL + 1] += Mth.clamp((DuelRig.ty(s.sv) - DuelRig.ty(1.35f)) * 0.3f, -2.5f, 3.5f) * seen;
            turned.v[DuelRig.HL] += DuelRig.tx(s.su) * 0.12f * seen;
        }
        Bone[] b = DuelRig.solve(turned, look, headYaw * Mth.DEG_TO_RAD - s.face, m.rightArm.getInitialPose().y);
        put(m.head, b[DuelRig.B_HEAD], w, 0f);
        put(m.body, b[DuelRig.B_BODY], w, 0f);
        BendPart waist = (BendPart) (Object) m.body;
        waist.chakrajutsu$cubes(waist.chakrajutsu$bendAngle() * (1f - w), BijuGait.WAIST, 0.8f, 0f, 0f);
        put(m.rightArm, b[DuelRig.B_RARM], w, DuelRig.ARM1);
        put(m.leftArm, b[DuelRig.B_LARM], w, DuelRig.ARM1);
        put(m.rightLeg, b[DuelRig.B_RLEG], w, DuelRig.LEG1);
        put(m.leftLeg, b[DuelRig.B_LLEG], w, DuelRig.LEG1);
        layers(m);
    }

    /** Поза кулачного боя: ступни стоят в мире, поэтому ей нужно знать, куда сдвинулось и повернулось тело. */
    private static void fists(State s, PlayerModel<?> m, LivingEntity p, Entity foe, float w, float dt, boolean known, float headYaw, float headPitch, long now) {
        float part = net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        float yaw = Mth.rotLerp(part, p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD + s.face;
        float x = (float) Mth.lerp(part, p.xo, p.getX()), z = (float) Mth.lerp(part, p.zo, p.getZ());
        float vx = (x - s.px) * FistPose.BLOCK, vz = (z - s.pz) * FistPose.BLOCK, c = Mth.cos(s.yaw), n = Mth.sin(s.yaw);
        if (foe != null) {
            State other = STATES.get(foe.getId());
            double away = Math.hypot(Mth.lerp(part, foe.xo, foe.getX()) - x, Mth.lerp(part, foe.zo, foe.getZ()) - z);
            s.fists.aim((float) away * FistPose.BLOCK, other == null || other.weight <= 0f || other.old > 0.5f ? null : other.fists);
        }
        s.fists.look(headPitch * Mth.DEG_TO_RAD, s.face - headYaw * Mth.DEG_TO_RAD, known, dt);
        s.fists.step(s.clock(now), vx * c + vz * n, vz * c - vx * n, -(float) Math.IEEEremainder(yaw - s.yaw, Math.PI * 2));
        s.px = x;
        s.pz = z;
        s.yaw = yaw;
        if (s.old >= 1f) return;
        NinjaLeap g = s.fists.parts;
        // Тело стоит лицом к противнику, даже если модель отстаёт от взгляда.
        Quaternionf face = new Quaternionf().rotationY(s.face);
        limb(m.body, w, face, g.body, BijuGait.WAIST, 0.8f, 0f);
        limb(m.rightArm, w, face, g.arms[BijuGait.RIGHT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        limb(m.leftArm, w, face, g.arms[BijuGait.LEFT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        limb(m.rightLeg, w, face, g.legs[BijuGait.RIGHT], BijuGait.KNEE, 1.2f, 0f);
        limb(m.leftLeg, w, face, g.legs[BijuGait.LEFT], BijuGait.KNEE, 1.2f, 0f);
        Vector3f at = face.transform(new Vector3f(g.head.at));
        m.head.setPos(Mth.lerp(w, m.head.x, at.x), Mth.lerp(w, m.head.y, at.y), Mth.lerp(w, m.head.z, at.z));
        BijuPose.turn(m.head, w, new Quaternionf(face).mul(g.head.turn));
        layers(m);
    }

    private static void limb(ModelPart part, float w, Quaternionf face, BijuGait.Part to, float joint, float over, float wrist) {
        BijuGait.Part t = new BijuGait.Part();
        face.transform(to.at, t.at);
        face.mul(to.turn, t.turn);
        t.bend = to.bend;
        t.wrist = to.wrist;
        NinjaLeaps.put(part, w, true, t, joint, over, wrist);
    }

    private static void layers(PlayerModel<?> m) {
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    /** Подмешивает кость к части модели; joint — где у неё сустав (0 — нет). */
    private static void put(ModelPart part, Bone b, float w, float joint) {
        part.x = Mth.lerp(w, part.x, b.pos.x);
        part.y = Mth.lerp(w, part.y, b.pos.y);
        part.z = Mth.lerp(w, part.z, b.pos.z);
        Quaternionf q = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot).slerp(b.rot, w);
        // Углы части — из её осей: getEulerAnglesZYX у JOML 1.10.5 ошибается, когда поворот больше 90 градусов.
        Vector3f x = q.transform(new Vector3f(1f, 0f, 0f)), y = q.transform(new Vector3f(0f, 1f, 0f)), z = q.transform(new Vector3f(0f, 0f, 1f));
        part.setRotation((float) Math.atan2(y.z, z.z), (float) Math.asin(Mth.clamp(-x.z, -1f, 1f)), (float) Math.atan2(x.y, x.x));
        if (joint <= 0f) return;
        BendPart bent = (BendPart) (Object) part;
        bent.chakrajutsu$cubes(Mth.lerp(w, bent.chakrajutsu$bendAngle(), b.bend), joint, 1.2f, bent.chakrajutsu$wrist() * (1f - w), joint == DuelRig.ARM1 ? BijuGait.WRIST : 0f);
    }

    private DuelAnim() {}
}
