package net.chakrajutsu.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.chakrajutsu.chakra.WallState;
import net.chakrajutsu.network.HandPosePayload;
import org.joml.Quaternionf;

/**
 * Ставит на модель позы NinjaHang: зацеп за стену, вис на одной руке, взбирание и вис под блоком. Где тело и куда повёрнуто, решает HandAnimation.
 * От первого лица и на портрете в инвентаре остаётся прежняя поза. Рука, которая держит в висе на одной, тоже прежняя: её до точки хвата доводит HangPose.
 */
public final class NinjaHangs {
    /** За сколько секунд поза встаёт и сходит. */
    private static final float ENTER = 0.08f, LEAVE = 0.12f;

    private static final class State {
        final NinjaHang hang = new NinjaHang();
        float now, start, own, grip;
    }

    private static final Map<Player, State> STATES = new WeakHashMap<>();

    private NinjaHangs() {}

    /** После поз рук и бега (PlayerModelMixin). Рука, которая складывает печать или держит предмет в деле, остаётся в своей позе. */
    public static void pose(PlayerModel<?> m, AbstractClientPlayer p) {
        if (FirstPersonBody.drawing || RenderSystem.getProjectionMatrix().m33() != 0f || !MoveAnim.drawing(p)) return;
        int mode = HandAnimation.poseOf(p)[0], side = HandAnimation.grabSide(p);
        boolean hangs = side >= 0 && mode != HandPosePayload.NONE && DuelAnim.weight(p) <= 0f;
        State s = STATES.get(p);
        if (s == null) {
            if (!hangs) return;
            STATES.put(p, s = new State());
        }
        float now = (Util.getMillis() % 3_600_000L) / 1000f, dt = now - s.now;
        if (dt < 0f || dt > 1f) {
            dt = 0f;
            s.own = 0f;
        }
        s.now = now;
        if (hangs && s.own <= 0f) {
            s.hang.reset();
            s.start = now;
            dt = Math.max(dt, 0.01f);
        }
        s.own = Mth.clamp(s.own + (hangs ? dt / ENTER : -dt / LEAVE), 0f, 1f);
        if (s.own <= 0f) return;
        float one = 0f;
        boolean left = false;
        if (hangs) {
            boolean under = side == WallState.CEILING;
            float climb = p == Minecraft.getInstance().player ? ClientMovement.climb() : -1f, turn = under ? 0f : HandAnimation.shownTurn(p);
            one = under ? 0f : HandAnimation.oneHanded(turn);
            left = turn > 0f;
            // Пока взбирается, край отсчитывается от той высоты, с которой начал.
            if (!under && climb < 0f) s.grip = HandAnimation.grip(p, side);
            s.hang.hang(dt, under, now - s.start, climb, one, turn * Mth.DEG_TO_RAD, left, s.grip);
        }
        NinjaHang g = s.hang;
        boolean seals = hangs && mode != HandPosePayload.GRAB, using = p.isUsingItem();
        boolean mainRight = (p.getUsedItemHand() == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT);
        int only = seals ? HandAnimation.oneHand(p) : 0;
        float right = seals && only >= 0 || using && mainRight ? 0f : left ? 1f : 1f - one;
        float other = seals && only <= 0 || using && !mainRight ? 0f : left ? 1f - one : 1f;
        put(m.body, s.own, 1f, g.body, BijuGait.WAIST, 0.8f, 0f);
        put(m.rightArm, s.own, right, g.arms[BijuGait.RIGHT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        put(m.leftArm, s.own, other, g.arms[BijuGait.LEFT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        put(m.rightLeg, s.own, 1f, g.legs[BijuGait.RIGHT], BijuGait.KNEE, 1.2f, 0f);
        put(m.leftLeg, s.own, 1f, g.legs[BijuGait.LEFT], BijuGait.KNEE, 1.2f, 0f);
        // Голова на конце шеи и смотрит, куда смотрела.
        m.head.setPos(Mth.lerp(s.own, m.head.x, g.head.at.x), Mth.lerp(s.own, m.head.y, g.head.at.y), Mth.lerp(s.own, m.head.z, g.head.at.z));
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    /** k — насколько встала поза, free — насколько часть ею повёрнута: занятая рука только едет с плечом. */
    private static void put(ModelPart part, float k, float free, BijuGait.Part to, float joint, float over, float wristAt) {
        part.setPos(Mth.lerp(k, part.x, to.at.x), Mth.lerp(k, part.y, to.at.y), Mth.lerp(k, part.z, to.at.z));
        if (free <= 0f) return;
        BijuPose.turn(part, k * free, new Quaternionf(to.turn));
        BendPart b = (BendPart) (Object) part;
        b.chakrajutsu$cubes(Mth.lerp(k, b.chakrajutsu$bendAngle(), to.bend * free), joint, over, Mth.lerp(k, b.chakrajutsu$wrist(), to.wrist * free), wristAt);
    }

    static void reset() {
        STATES.clear();
    }
}
