package net.chakrajutsu.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;

/**
 * Обычный бег ниндзя: ставит на модель бег из NinjaGait. Бежит ли игрок, решает BodyPose (run); здесь только поза и наклон.
 * От первого лица, в стойке с кунаем и в тайдзюцу остаётся прежняя поза: BodyPose наклоняет всё тело, ноги и руки — MoveAnim и HandAnimation.
 */
public final class NinjaRun {
    /** За сколько секунд новая поза сменяет прежнюю и обратно. */
    private static final float SWITCH = 0.15f;
    /** Падал быстрее (блоков в тик) — приземление видно: ноги пружинят. */
    private static final float FALL = 0.25f;

    private static final class State {
        final NinjaGait gait = new NinjaGait();
        float now, yaw, turn, own;
        /** Самая большая скорость падения с тех пор, как оторвался от земли (блоков в тик); меньше нуля — на земле. */
        float fall = -1f;
    }

    private static final Map<Player, State> STATES = new WeakHashMap<>();

    private NinjaRun() {}

    /** Насколько бег рисуется здесь, а не прежней позой (0…1). Зовёт BodyPose перед отрисовкой: на эту долю тело целиком не наклоняется. */
    static float share(AbstractClientPlayer p) {
        if (elsewhere()) return 0f;
        State s = STATES.computeIfAbsent(p, k -> new State());
        float now = clock(), dt = now - s.now;
        if (dt < 0f || dt > 1f) {
            s.gait.reset();
            s.yaw = p.yBodyRot;
            s.turn = 0f;
        }
        dt = Mth.clamp(dt, 0f, 0.1f);
        s.now = now;
        boolean free = !KunaiStance.active(p) && DuelAnim.weight(p) <= 0f;
        s.own = Mth.clamp(s.own + (free ? dt : -dt) / SWITCH, 0f, 1f);
        if (p.onGround()) {
            if (s.fall > FALL) s.gait.land(s.fall * 320f);
            s.fall = -1f;
        } else s.fall = Math.max(Math.max(s.fall, 0f), (float) (p.yo - p.getY()));
        if (BodyPose.run(p) <= 0f) {
            s.gait.reset();
            s.yaw = p.yBodyRot;
            s.turn = 0f;
            return s.own;
        }
        boolean wall = BodyPose.onWall(p);
        double x = p.getX() - p.xo, y = wall ? p.getY() - p.yo : 0, z = p.getZ() - p.zo;
        float speed = (float) Math.sqrt(x * x + y * y + z * z) * 320f; // блоки за тик → пиксели в секунду
        if (dt > 0f) {
            float rate = Mth.wrapDegrees(p.yBodyRot - s.yaw) * Mth.DEG_TO_RAD / dt;
            s.turn += (Mth.clamp(rate, -6f, 6f) - s.turn) * Math.min(1f, dt * 8f);
            s.yaw = p.yBodyRot;
        }
        // На стене наклон от скорости такой же, как на земле, только без завала в поворот. По воде бежит как по земле: высота не меняется.
        s.gait.step(dt, speed, wall ? 0f : -speed * s.turn, 1f, wall || p.onGround() || Math.abs(p.getY() - p.yo) < 0.03);
        return s.own;
    }

    /** После поз рук (PlayerModelMixin): тело, ноги и свободные руки. Занятая рука держит свою позу, только плечо едет с телом. */
    public static void pose(PlayerModel<?> m, Player p) {
        if (elsewhere() || !MoveAnim.drawing(p) && !BodyPose.wallDrawn(p)) return;
        State s = STATES.get(p);
        float k = s == null ? 0f : BodyPose.run(p) * s.own * (1f - MoveAnim.weight(p) * (1f - NinjaLeaps.share(p))) * (1f - BijuPose.four(p)); // поверх бега прыжок ложится сам
        if (k <= 0.001f) return;
        NinjaGait g = s.gait;
        put(m.body, k, 1f, g.body, BijuGait.WAIST, 0.8f, 0f);
        put(m.rightArm, k, 1f - HandAnimation.busy[0], g.arms[NinjaGait.RIGHT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        put(m.leftArm, k, 1f - HandAnimation.busy[1], g.arms[NinjaGait.LEFT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        put(m.rightLeg, k, 1f, g.legs[NinjaGait.RIGHT], BijuGait.KNEE, 1.2f, 0f);
        put(m.leftLeg, k, 1f, g.legs[NinjaGait.LEFT], BijuGait.KNEE, 1.2f, 0f);
        // Голова на конце шеи и смотрит туда же, куда смотрела.
        m.head.setPos(Mth.lerp(k, m.head.x, g.body.at.x), Mth.lerp(k, m.head.y, g.body.at.y), Mth.lerp(k, m.head.z, g.body.at.z));
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    /** k — насколько встала поза, free — насколько часть ею повёрнута (занятая рука — нет). */
    private static void put(ModelPart part, float k, float free, BijuGait.Part to, float joint, float over, float wristAt) {
        part.setPos(Mth.lerp(k, part.x, to.at.x), Mth.lerp(k, part.y, to.at.y), Mth.lerp(k, part.z, to.at.z));
        if (free <= 0f) return;
        BijuPose.turn(part, k * free, new Quaternionf(to.turn));
        ((BendPart) (Object) part).chakrajutsu$cubes(to.bend * k * free, joint, over, to.wrist * k * free, wristAt);
    }

    /** От первого лица и на портрете в инвентаре поза прежняя. */
    private static boolean elsewhere() {
        return FirstPersonBody.drawing || RenderSystem.getProjectionMatrix().m33() != 0f;
    }

    private static float clock() {
        return (Util.getMillis() % 3_600_000L) / 1000f;
    }
}
