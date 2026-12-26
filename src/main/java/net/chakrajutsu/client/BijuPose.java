package net.chakrajutsu.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.chakrajutsu.entity.CloneEntity;
import net.chakrajutsu.network.HandPosePayload;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Четвереньки под покровом: красный покров — на быстром бегу, в прыжке и рывке на чакре, вторая стадия и скелет — всегда, золотой союз — никогда. Только вид, хитбокс прежний.
 * Печати, кунай, удары, рывки, стена, вода и предмет в деле важнее: на это время тело встаёт.
 */
public final class BijuPose {
    /** Наклон корпуса вокруг бёдер. */
    static final float LEAN = 1.12f;

    /** Сглаженное у каждого: насколько бежит, насколько на четвереньках, насколько разгорелся покров, насколько чакра облегает тело; now — когда считали, секунды. */
    static final class Moves {
        float run, four, lit, now, close;
    }

    private static final Map<LivingEntity, Moves> MOVES = new WeakHashMap<>();

    private BijuPose() {}

    /** Зовётся сколько угодно раз за кадр: движется только по времени. */
    static Moves moves(LivingEntity e, AbstractClientPlayer owner, int stage) {
        Moves m = MOVES.computeIfAbsent(e, k -> new Moves());
        float now = (Util.getMillis() % 3_600_000L) / 1000f, dt = now - m.now;
        m.now = now;
        if (dt < 0f || dt > 1f) m.lit = m.run = m.four = 0f; // давно не видели: разгорается заново
        dt = Mth.clamp(dt, 0f, 0.1f);
        double speed = Math.hypot(e.getX() - e.xo, e.getZ() - e.zo);
        float run = (float) Mth.clamp((speed - 0.22) / 0.06, 0, 1);
        m.run += (run - m.run) * Math.min(1f, dt * 7f);
        boolean leaps = MoveAnim.fox(e), down = stage == 4 || stage >= 6 && stage < 9 || stage > 0 && stage < 4 && (m.run > 0.5f || leaps);
        m.four = Mth.clamp(m.four + (down && free(e, owner) ? dt * (leaps ? 14f : 5f) : -dt * 5f), 0f, 1f);
        m.lit = Math.min(1f, m.lit + dt * 2.5f);
        // Бежит, лёг, плывёт или летит — чакра облегает тело, а не стоит столбом.
        boolean close = m.run > 0.5f || m.four > 0.5f || e.getPose() != Pose.STANDING && e.getPose() != Pose.CROUCHING;
        m.close = Mth.clamp(m.close + (close ? dt : -dt) * 5f, 0f, 1f);
        return m;
    }

    static boolean free(LivingEntity e, AbstractClientPlayer owner) {
        if (e.isPassenger() || e.isInWater() || e.isUsingItem() || e.getPose() != Pose.STANDING && e.getPose() != Pose.CROUCHING) return false;
        if (owner != null && HandAnimation.poseOf(owner)[0] != HandPosePayload.NONE) return false;
        return !(e instanceof AbstractClientPlayer p) || !KunaiStance.active(p) && !BodyPose.onWall(p) && BodyPose.sit(p) <= 0f && DuelAnim.weight(p) <= 0f;
    }

    /** Насколько игрок на четвереньках: обычный наклон бега на столько же убирается. */
    static float four(LivingEntity e) {
        if (!(e instanceof AbstractClientPlayer p) || FirstPersonBody.drawing || BijuCloak.stage(p) == 0) return 0f;
        Moves m = MOVES.get(e);
        return m == null ? 0f : ease(m.four) * (1f - MoveAnim.weight(p));
    }

    private static float ease(float k) {
        return k * k * (3f - 2f * k);
    }

    /** Последней ставит части модели (PlayerModelMixin): корпус лёг вперёд от бёдер, руки достают до земли, голова смотрит туда же, куда смотрела. */
    public static void pose(PlayerModel<?> m, LivingEntity e, float limbSwing, float limbAmount) {
        AbstractClientPlayer owner = e instanceof CloneEntity c ? CloneRenderer.owner(c) : e instanceof AbstractClientPlayer p ? p : null;
        int stage = owner == null ? 0 : BijuCloak.stage(owner);
        if (stage <= 0 || stage >= 9 || FirstPersonBody.drawing || RenderSystem.getProjectionMatrix().m33() != 0f) return;
        if (e instanceof AbstractClientPlayer p && !MoveAnim.drawing(p)) return; // рука от первого лица или стена
        Moves v = moves(e, owner, stage);
        float k = ease(v.four) * (e instanceof AbstractClientPlayer p ? 1f - MoveAnim.weight(p) : 1f);
        if (k > 0.001f) place(m, k, limbSwing, Math.min(1f, limbAmount * 1.4f));
    }

    /** Части модели на четвереньках: k — насколько встал, limbSwing — путь ног, walk — насколько идёт 0…1. */
    static void place(PlayerModel<?> m, float k, float limbSwing, float walk) {
        float swing = Mth.sin(limbSwing * 0.6662f) * 0.55f * walk, sin = Mth.sin(LEAN), cos = Mth.cos(LEAN), still = 1f - walk;
        m.head.y = Mth.lerp(k, m.head.y, 12f - 12f * cos);
        m.head.z = Mth.lerp(k, m.head.z, -12f * sin);
        m.body.x = Mth.lerp(k, m.body.x, 0f);
        m.body.y = Mth.lerp(k, m.body.y, 12f - 12f * cos);
        m.body.z = Mth.lerp(k, m.body.z, -12f * sin);
        m.body.setRotation(Mth.lerp(k, m.body.xRot, LEAN), Mth.lerp(k, m.body.yRot, 0f), Mth.lerp(k, m.body.zRot, 0f));
        for (int s = 1; s >= -1; s -= 2) { // 1 — правая
            ModelPart arm = s > 0 ? m.rightArm : m.leftArm, leg = s > 0 ? m.rightLeg : m.leftLeg;
            arm.x = Mth.lerp(k, arm.x, -5f * s);
            arm.y = Mth.lerp(k, arm.y, 12f - 10f * cos);
            arm.z = Mth.lerp(k, arm.z, -10f * sin);
            // Галоп: передние вместе, задние вместе, вторая чуть отстаёт.
            float late = s > 0 ? 1f : 0.6f;
            turn(arm, k, new Quaternionf().rotationX(LEAN).rotateZ(s * Mth.lerp(still, 0.12f, 0.42f)).rotateX(-1.1f - swing * late));
            leg.y = Mth.lerp(k, leg.y, 12f);
            leg.z = Mth.lerp(k, leg.z, 0.1f);
            turn(leg, k, new Quaternionf().rotationZ(s * Mth.lerp(still, 0.06f, 0.4f)).rotateX(swing * late + still * (s > 0 ? -0.3f : 0.25f)));
        }
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    /** Углы части — из её осей, как в DuelAnim: getEulerAnglesZYX у JOML ошибается за 90 градусов. */
    static void turn(ModelPart part, float k, Quaternionf to) {
        Quaternionf q = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot).slerp(to, k);
        Vector3f x = q.transform(new Vector3f(1f, 0f, 0f)), y = q.transform(new Vector3f(0f, 1f, 0f)), z = q.transform(new Vector3f(0f, 0f, 1f));
        part.setRotation((float) Math.atan2(y.z, z.z), (float) Math.asin(Mth.clamp(-x.z, -1f, 1f)), (float) Math.atan2(x.y, x.x));
    }
}
