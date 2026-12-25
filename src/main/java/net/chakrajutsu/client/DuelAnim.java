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
        boolean stagger;
        Pose from, shown;
        float weight, air, face;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    /** Сервер прислал: f — {вид, u0, v0, u1, v1, ...}; что дальше, зависит от вида (DuelPayload.ANIM). */
    static void start(int id, float[] f) {
        if (f.length < 5) return;
        State s = STATES.computeIfAbsent(id, k -> new State());
        long now = Util.getMillis();
        int kind = (int) f[0];
        float more = f.length > 5 ? f[5] : 0f;
        if (kind == DuelRig.STANCE) {
            s.foe = f[1] > 0f ? (int) f[2] : -1;
            s.stanceUntil = f[1] > 0f ? now + STANCE_KEEP : 0;
            return;
        }
        boolean air = s.air > 0.5f;
        float u = (f[1] + f[3]) * 0.5f, v = (f[2] + f[4]) * 0.5f;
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

    static void clear() {
        STATES.clear();
    }

    /** Насколько тело сейчас в боевой позе, 0…1. */
    static float weight(LivingEntity e) {
        State s = STATES.get(e.getId());
        return s == null ? 0f : s.weight;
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
        }
        boolean stance = now < s.stanceUntil, on = (stance || s.clip != null || s.stagger) && free(p);
        s.weight = Mth.clamp(s.weight + (on ? dt / IN_MS : -dt / OUT_MS), 0f, 1f);
        if (s.weight <= 0f) {
            s.shown = null;
            if (!stance && s.clip == null && !s.stagger) STATES.remove(p.getId());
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
        s.shown = shown;

        Pose turned = shown.copy();
        turned.v[DuelRig.ROOT] += s.face;
        float w = s.weight * s.weight * (3f - 2f * s.weight) * (p instanceof Player mover ? 1f - MoveAnim.weight(mover) : 1f);
        if (w <= 0.001f) return;
        Bone[] b = DuelRig.solve(turned, headPitch * Mth.DEG_TO_RAD, headYaw * Mth.DEG_TO_RAD - s.face, m.rightArm.getInitialPose().y);
        put(m.head, b[DuelRig.B_HEAD], w, 0f);
        put(m.body, b[DuelRig.B_BODY], w, 0f);
        put(m.rightArm, b[DuelRig.B_RARM], w, DuelRig.ARM1);
        put(m.leftArm, b[DuelRig.B_LARM], w, DuelRig.ARM1);
        put(m.rightLeg, b[DuelRig.B_RLEG], w, DuelRig.LEG1);
        put(m.leftLeg, b[DuelRig.B_LLEG], w, DuelRig.LEG1);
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
        if (joint > 0f) ((BendPart) (Object) part).chakrajutsu$bend(b.bend * w, joint);
    }

    private DuelAnim() {}
}