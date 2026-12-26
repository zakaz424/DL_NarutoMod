package net.chakrajutsu.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.network.HandPosePayload;
import org.joml.Quaternionf;

/**
 * Ставит на модель позы NinjaLeap: прыжок на чакре, приземление, перекат, рывки, отскоки, сальто назад, рывок вниз, толчок от стены и подкат. Какое движение идёт и насколько оно видно, решает MoveAnim.
 * От первого лица, в стойке с кунаем, в тайдзюцу и на портрете в инвентаре остаётся прежняя поза MoveAnim.
 */
public final class NinjaLeaps {
    /** За сколько секунд эта поза сменяет прежнюю и обратно. */
    private static final float SWITCH = 0.08f;
    /** На сколько тиков вперёд рывок вниз ищет землю. */
    private static final int LOOK = 8;

    private static final class State {
        final NinjaLeap leap = new NinjaLeap();
        float own, yaw;
    }

    private static final Map<Player, State> STATES = new WeakHashMap<>();

    private NinjaLeaps() {}

    /** Новый кадр: move — движение MoveAnim, t — секунды с его начала, v — скорость (блоки в тик), dir — куда летит, other — ведёт другая нога, weight — насколько движение видно. */
    static void step(Player p, int move, float dt, float t, Vec3 v, Vec3 dir, boolean other, float weight) {
        State s = STATES.computeIfAbsent(p, k -> new State());
        int kind = switch (move) {
            case MoveAnim.JUMP -> NinjaLeap.AIR;
            case MoveAnim.LAND -> NinjaLeap.LAND;
            case MoveAnim.ROLL -> NinjaLeap.ROLL;
            case MoveAnim.DASH -> NinjaLeap.DASH;
            case MoveAnim.HOP -> NinjaLeap.HOP;
            case MoveAnim.FLIP -> NinjaLeap.FLIP;
            case MoveAnim.DIVE -> NinjaLeap.DIVE;
            case MoveAnim.KICK -> NinjaLeap.KICK;
            case MoveAnim.SLIDE -> NinjaLeap.SLIDE;
            default -> move >= MoveAnim.PUSH && move <= MoveAnim.PUSH_LAST ? NinjaLeap.PUSH + move - MoveAnim.PUSH : 0;
        };
        boolean free = p instanceof AbstractClientPlayer && !KunaiStance.active((AbstractClientPlayer) p) && DuelAnim.weight(p) <= 0f;
        float to = free && kind != 0 ? 1f : free && move == MoveAnim.NONE ? s.own : 0f;
        if (weight <= 0f) {
            // До этого кадра тело ничем не было занято: поза встаёт сразу, проявляет её вес движения.
            s.leap.reset();
            s.own = kind != 0 ? to : 0f;
        }
        s.own += Mth.clamp(to - s.own, -dt / SWITCH, dt / SWITCH);
        if (s.own <= 0f) {
            s.leap.reset();
            return;
        }
        // Тот же поворот тела, с которым его рисует игра: иначе поза дёргается, когда тело доворачивается за взглядом.
        float yaw = Mth.rotLerp(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD;
        s.leap.follow((float) Math.IEEEremainder(yaw - s.yaw, Math.PI * 2));
        s.yaw = yaw;
        double flat = dir.horizontalDistance(), ahead = -Math.sin(yaw) * dir.x + Math.cos(yaw) * dir.z, left = Math.cos(yaw) * dir.x + Math.sin(yaw) * dir.z;
        float side = flat < 0.1 ? 0f : (float) Math.atan2(left, ahead);
        float fast = (float) v.horizontalDistance() * 320f; // пиксели в секунду
        // Прыжок на месте, боком или спиной вперёд: тело прямее.
        float lean = flat < 0.1 ? 0f : (float) Mth.clamp(ahead / flat, 0.0, 1.0) * Math.min(1f, fast / 90f);
        // 0 — летит вверх, 1 — ровно, 2 — вниз.
        float steep = dir.lengthSqr() < 0.01 ? 1f : (float) (Math.acos(Mth.clamp(dir.y / dir.length(), -1.0, 1.0)) / (Math.PI / 2));
        s.leap.step(dt, kind, t, (float) v.y * 320f, fast, steep, lean, side, kind == NinjaLeap.DIVE ? landsIn(p, v) : 9f, other);
    }

    /** Через сколько секунд игрок с этой скоростью (блоки в тик) долетит до опоры; дальше LOOK тиков не смотрит. */
    private static float landsIn(Player p, Vec3 v) {
        if (v.lengthSqr() < 1.0E-4) return 9f;
        Vec3 from = p.position(), to = from.add(v.scale(LOOK));
        HitResult hit = p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? 9f : (float) (hit.getLocation().distanceTo(from) / v.length() / 20.0);
    }

    /** Насколько позу движения рисует этот класс, а не MoveAnim (0…1). */
    static float share(Player p) {
        if (FirstPersonBody.drawing || RenderSystem.getProjectionMatrix().m33() != 0f) return 0f;
        State s = STATES.get(p);
        return s == null ? 0f : s.own;
    }

    /** После поз рук и бега (PlayerModelMixin). Рука, которая складывает печать, ест или целится, держит свою позу. */
    public static void pose(PlayerModel<?> m, AbstractClientPlayer p) {
        float k = MoveAnim.drawing(p) ? share(p) * MoveAnim.weight(p) : 0f;
        if (k <= 0.001f) return;
        NinjaLeap g = STATES.get(p).leap;
        boolean both = HandAnimation.poseOf(p)[0] != HandPosePayload.NONE || twoHanded(m.rightArmPose) || twoHanded(m.leftArmPose);
        boolean right = (p.getUsedItemHand() == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT);
        put(m.body, k, true, g.body, BijuGait.WAIST, 0.8f, 0f);
        put(m.rightArm, k, !both && !(p.isUsingItem() && right), g.arms[BijuGait.RIGHT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        put(m.leftArm, k, !both && !(p.isUsingItem() && !right), g.arms[BijuGait.LEFT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        put(m.rightLeg, k, true, g.legs[BijuGait.RIGHT], BijuGait.KNEE, 1.2f, 0f);
        put(m.leftLeg, k, true, g.legs[BijuGait.LEFT], BijuGait.KNEE, 1.2f, 0f);
        // Голова на конце шеи и смотрит, куда смотрела; в перекате кувыркается вместе с телом.
        m.head.setPos(Mth.lerp(k, m.head.x, g.head.at.x), Mth.lerp(k, m.head.y, g.head.at.y), Mth.lerp(k, m.head.z, g.head.at.z));
        m.head.yRot -= k * g.neck;
        if (g.tuck > 0f) BijuPose.turn(m.head, k * g.tuck, new Quaternionf(g.head.turn));
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    private static boolean twoHanded(HumanoidModel.ArmPose pose) {
        return pose.isTwoHanded();
    }

    /** free — часть свободна; занятая рука едет с плечом, но не поворачивается. Сгиб переходит от того, что уже стоит (бег). */
    private static void put(ModelPart part, float k, boolean free, BijuGait.Part to, float joint, float over, float wristAt) {
        part.setPos(Mth.lerp(k, part.x, to.at.x), Mth.lerp(k, part.y, to.at.y), Mth.lerp(k, part.z, to.at.z));
        if (!free) return;
        BijuPose.turn(part, k, new Quaternionf(to.turn));
        BendPart b = (BendPart) (Object) part;
        b.chakrajutsu$cubes(Mth.lerp(k, b.chakrajutsu$bendAngle(), to.bend), joint, over, Mth.lerp(k, b.chakrajutsu$wrist(), to.wrist), wristAt);
    }

    static void reset() {
        STATES.clear();
    }
}
