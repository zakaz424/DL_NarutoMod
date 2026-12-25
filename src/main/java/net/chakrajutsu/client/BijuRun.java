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
import net.chakrajutsu.entity.CloneEntity;

/**
 * Бег под красным покровом и второй стадией (1–4 хвоста): ставит на модель бег из BijuGait. Когда вставать на четвереньки, решает BijuPose;
 * здесь только сама поза, поверх его. У скелета (6 хвостов) поза пока прежняя.
 */
public final class BijuRun {
    private static final int LAST = 4;

    private static final class State {
        final BijuGait gait = new BijuGait();
        float now, yaw, turn;
    }

    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();

    private BijuRun() {}

    /** Зовётся сразу после BijuPose.pose (PlayerModelMixin), сколько угодно раз за кадр. */
    public static void pose(PlayerModel<?> m, LivingEntity e) {
        AbstractClientPlayer owner = e instanceof CloneEntity c ? CloneRenderer.owner(c) : e instanceof AbstractClientPlayer p ? p : null;
        int stage = owner == null ? 0 : BijuCloak.stage(owner);
        if (stage <= 0 || stage > LAST || FirstPersonBody.drawing || RenderSystem.getProjectionMatrix().m33() != 0f) return;
        if (e instanceof AbstractClientPlayer p && !MoveAnim.drawing(p)) return;
        float k = BijuPose.moves(e, owner, stage).four;
        k = k * k * (3f - 2f * k) * (e instanceof AbstractClientPlayer p ? 1f - MoveAnim.weight(p) : 1f);
        State s = STATES.computeIfAbsent(e, x -> new State());
        if (k <= 0.001f) {
            s.gait.reset();
            return;
        }
        place(m, k, step(s, e, stage >= 4));
    }

    private static BijuGait step(State s, LivingEntity e, boolean wild) {
        float now = (Util.getMillis() % 3_600_000L) / 1000f, dt = now - s.now;
        if (dt < 0f || dt > 1f) {
            s.gait.reset();
            s.yaw = e.yBodyRot;
            s.turn = 0f;
        }
        dt = Mth.clamp(dt, 0f, 0.1f);
        s.now = now;
        // Блоки за тик → пиксели в секунду.
        float speed = (float) Math.hypot(e.getX() - e.xo, e.getZ() - e.zo) * 320f, up = (float) (e.getY() - e.yo) * 320f;
        if (dt > 0f) {
            float rate = Mth.wrapDegrees(e.yBodyRot - s.yaw) * Mth.DEG_TO_RAD / dt;
            s.turn += (Mth.clamp(rate, -6f, 6f) - s.turn) * Math.min(1f, dt * 8f);
            s.yaw = e.yBodyRot;
        }
        s.gait.step(wild, dt, speed, -speed * s.turn, up, e.onGround());
        return s.gait;
    }

    private static void place(PlayerModel<?> m, float k, BijuGait g) {
        put(m.body, k, g.body, BijuGait.WAIST, 0.8f, 0f);
        put(m.rightArm, k, g.arms[BijuGait.RIGHT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        put(m.leftArm, k, g.arms[BijuGait.LEFT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        put(m.rightLeg, k, g.legs[BijuGait.RIGHT], BijuGait.KNEE, 1.2f, 0f);
        put(m.leftLeg, k, g.legs[BijuGait.LEFT], BijuGait.KNEE, 1.2f, 0f);
        // Голова на конце шеи и смотрит туда же, куда смотрела.
        m.head.setPos(Mth.lerp(k, m.head.x, g.body.at.x), Mth.lerp(k, m.head.y, g.body.at.y), Mth.lerp(k, m.head.z, g.body.at.z));
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    private static void put(ModelPart part, float k, BijuGait.Part to, float joint, float over, float wristAt) {
        part.setPos(Mth.lerp(k, part.x, to.at.x), Mth.lerp(k, part.y, to.at.y), Mth.lerp(k, part.z, to.at.z));
        BijuPose.turn(part, k, to.turn);
        ((BendPart) (Object) part).chakrajutsu$cubes(to.bend * k, joint, over, to.wrist * k, wristAt);
    }
}
