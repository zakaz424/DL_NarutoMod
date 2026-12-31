package net.chakrajutsu.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.chakrajutsu.chakra.WallState;
import net.chakrajutsu.item.KunaiItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Бросок Итачи в прыжке: ведёт позу ItachiPose по волнам из KunaiWaves, ставит её на модель и рисует кунаи между пальцами.
 * Пока поза видна, стойка с кунаем (KunaiStance) тело не трогает. От первого лица и на портрете в инвентаре остаётся стойка.
 */
public final class ItachiThrow {
    /** За сколько секунд поза уступает обычным. */
    private static final float LEAVE = 0.15f;
    /** Столько секунд после приземления присед держится, даже если игрок уже побежал. */
    private static final float CROUCH = 0.25f;
    /** Кунаев между пальцами одной руки не больше. */
    private static final int FINGERS = 3;

    private static final class State {
        final ItachiPose pose = new ItachiPose();
        KunaiWaves.State from;
        long last;
        float weight;
        boolean planned, over;
    }

    private static final Map<Player, State> STATES = new WeakHashMap<>();

    private ItachiThrow() {}

    private static State update(AbstractClientPlayer p) {
        State s = STATES.computeIfAbsent(p, k -> new State());
        long now = Util.getMillis();
        if (now == s.last) return s;
        float dt = s.last == 0 ? 0f : Math.min(0.1f, (now - s.last) / 1000f);
        s.last = now;
        KunaiWaves.State w = KunaiWaves.state(p.getId());
        boolean free = !p.isSleeping() && !p.isPassenger() && !p.isFallFlying() && !p.isInWater() && DuelAnim.weight(p) <= 0f;
        if (w != null && w != s.from && free && !w.broken && !w.landed && !WallState.stands(p)) {
            s.from = w;
            s.pose.start(KunaiStance.upside(p));
            s.weight = 1f;
            s.planned = s.over = false;
        }
        if (s.weight <= 0f) return s;
        float t = (p.level().getGameTime() - s.from.flipAt + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true)) / 20f;
        if (s.from.planned && !s.planned) {
            s.planned = true;
            float[] due = new float[s.from.waves];
            for (int i = 0; i < due.length; i++) due[i] = (s.from.due[i] - s.from.flipAt) / 20f;
            s.pose.plan(due, s.from.yaw.clone());
        }
        if (s.planned) for (int i = Math.max(0, s.from.lastWave + 1); i < s.from.waves; i++) s.pose.aimAt(i, s.from.yaw[i]);
        if (s.from.landed || t > 0.15f && WallState.stands(p)) s.pose.land();
        else if (w != s.from || s.from.broken || !free) s.pose.leave();
        s.pose.step(t);
        // Побежал — из приседа выходит сразу.
        s.over |= s.pose.done() || !free || s.pose.sinceLand() > CROUCH && p.walkAnimation.speed() > 0.3f;
        if (s.over) s.weight = Math.max(0f, s.weight - dt / LEAVE);
        return s;
    }

    /** Насколько тело ведёт этот бросок (0…1). */
    static float weight(Player p) {
        if (!(p instanceof AbstractClientPlayer a) || FirstPersonBody.drawing || RenderSystem.getProjectionMatrix().m33() != 0f) return 0f;
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) return 0f;
        return update(a).weight;
    }

    /** Все волны ушли: стойке больше незачем держать его вниз головой. */
    static boolean spent(AbstractClientPlayer p) {
        KunaiWaves.State w = KunaiWaves.state(p.getId());
        if (w != null && w.planned && w.lastWave >= w.waves - 1) return true;
        State s = STATES.get(p);
        return s != null && s.weight > 0f && s.pose.spent();
    }

    /** После остальных поз (PlayerModelMixin): целиком заменяет их. */
    public static void pose(PlayerModel<?> m, AbstractClientPlayer p) {
        float k = MoveAnim.drawing(p) ? weight(p) : 0f;
        if (k <= 0.001f) return;
        k = k * k * (3f - 2f * k);
        NinjaLeap g = STATES.get(p).pose.parts;
        NinjaLeaps.put(m.body, k, true, g.body, BijuGait.WAIST, 0.8f, 0f);
        NinjaLeaps.put(m.rightArm, k, true, g.arms[BijuGait.RIGHT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        NinjaLeaps.put(m.leftArm, k, true, g.arms[BijuGait.LEFT], BijuGait.ELBOW, 1.2f, BijuGait.WRIST);
        NinjaLeaps.put(m.rightLeg, k, true, g.legs[BijuGait.RIGHT], BijuGait.KNEE, 1.2f, 0f);
        NinjaLeaps.put(m.leftLeg, k, true, g.legs[BijuGait.LEFT], BijuGait.KNEE, 1.2f, 0f);
        m.head.setPos(Mth.lerp(k, m.head.x, g.head.at.x), Mth.lerp(k, m.head.y, g.head.at.y), Mth.lerp(k, m.head.z, g.head.at.z));
        BijuPose.turn(m.head, k, new Quaternionf(g.head.turn));
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    /** Сколько кунаев ещё между пальцами этой руки. */
    private static int fingers(AbstractClientPlayer p, State s, boolean right) {
        if (s.pose.sinceLand() >= 0f) return 0;
        if (!s.planned) {
            int all = Math.max(p.getMainHandItem().getItem() instanceof KunaiItem ? p.getMainHandItem().getCount() : 0,
                    p.getOffhandItem().getItem() instanceof KunaiItem ? p.getOffhandItem().getCount() : 0);
            return Math.min(FINGERS, right ? (all + 1) / 2 : all / 2);
        }
        int left = 0;
        for (int i = 0; i < s.from.waves; i++) {
            if (s.from.thrown[i] >= 0) continue;
            int kind = s.pose.kind(i), n = s.from.count[i];
            left += kind == ItachiPose.BACK ? right ? (n + 1) / 2 : n / 2 : (kind == ItachiPose.RIGHT) != right ? n : 0;
        }
        return Math.min(FINGERS, left);
    }

    /** Кунаи веером между пальцами обеих рук; из слоя HandAnimation. */
    static void render(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer p, PlayerModel<AbstractClientPlayer> m) {
        State s = STATES.get(p);
        if (s == null || s.over) return;
        for (int side = 1; side >= -1; side -= 2) {
            int n = fingers(p, s, side > 0);
            for (int i = 0; i < n; i++) {
                float q = i - (n - 1) / 2f;
                ps.pushPose();
                m.translateToHand(side > 0 ? HumanoidArm.RIGHT : HumanoidArm.LEFT, ps);
                ps.translate((-side + q * 1.3f) / 16f, 11f / 16f, 0f);
                KunaiStance.blade(ps, buffers, light, p, new Vector3f(0.42f * q, 1f, 0f), new Vector3f(0f, 0f, 1f), 0.6f);
                ps.popPose();
            }
        }
    }

    static void reset() {
        STATES.clear();
    }
}
