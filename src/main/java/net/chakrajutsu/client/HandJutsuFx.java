package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.network.HandJutsuPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Расенган и Чидори в ведущей руке игроков рядом. Что в руке, решает сервер (jutsu.HandJutsu → HandJutsuPayload), здесь только вид: шар или
 * молнии ставит HandGlow на месте перчатки, борозда Чидори на бегу лежит на земле отдельно. Рисунок — JutsuShapes.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class HandJutsuFx {
    /** Сколько секунд видно удар. */
    private static final double HIT = 0.45;
    /** Борозда гаснет столько тиков после того, как рука перестала пахать. */
    private static final int FADE = 16;
    private static final int MARKS = 24;

    private static final class Live {
        int kind;
        float power, shown;
        double seen, hit = -10;
        /** Путь в пикселях, прошлый и нынешний тик; куда и как быстро бежит. */
        double way, wayWas;
        final Vector3f back = new Vector3f();
        float pace, paceWas;
        final List<JutsuShapes.Mark> marks = new ArrayList<>();
        boolean gap = true;
        int idle;
        /** Опора под игроком: высота в мире, NaN — далеко. */
        double ground = Double.NaN;
    }

    private static final Map<Integer, Live> LIVE = new HashMap<>();

    private HandJutsuFx() {}

    private static double now() {
        return Util.getMillis() / 1000.0;
    }

    public static void set(HandJutsuPayload m) {
        Live l = LIVE.get(m.entityId());
        if (l == null) {
            if (m.kind() == HandJutsuPayload.NONE) return;
            LIVE.put(m.entityId(), l = new Live());
            l.seen = now();
        }
        if (m.kind() != HandJutsuPayload.NONE) l.kind = m.kind();
        l.power = m.kind() == HandJutsuPayload.NONE ? 0f : Mth.clamp(m.power(), 0f, 1f);
        if (m.hit()) l.hit = now();
    }

    /** В руке есть техника (или ещё гаснет): перчатку на этой руке она сменяет. */
    static boolean active(AbstractClientPlayer p) {
        return !LIVE.isEmpty() && LIVE.containsKey(p.getId());
    }

    /** Рисует технику на руке side; false — на этой руке её нет. m — пространство руки, как у LimbAura.hand. */
    static boolean draw(VertexConsumer vc, Matrix4f m, double x, double tip, double half, int side, AbstractClientPlayer p, boolean near, double t) {
        Live l = LIVE.get(p.getId());
        if (l == null || side != (p.getMainArm() == HumanoidArm.RIGHT ? 1 : -1)) return false;
        double now = now(), dt = Mth.clamp(now - l.seen, 0, 0.1);
        l.seen = now;
        // Механика гасит технику сразу после удара: пока видно попадание, она ещё в руке целиком.
        if (l.power > 0f || now - l.hit > HIT) l.shown += (float) ((l.power - l.shown) * (1 - Math.exp(-dt * (l.power > l.shown ? 6 : 14))));
        double hit = (now - l.hit) / HIT;
        if (hit > 1) hit = -1;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        // Оси экрана — из поворота вида: он один и для мира, и для руки в кадре.
        Matrix4f look = RenderSystem.getModelViewMatrix();
        JutsuShapes.View view = new JutsuShapes.View(new Vector3f(look.m00(), look.m10(), look.m20()).normalize(), new Vector3f(look.m01(), look.m11(), look.m21()).normalize(),
                new Vector3f(look.m02(), look.m12(), look.m22()).normalize(), l.ground - cam.y, cam.x, cam.z);
        boolean ball = l.kind == HandJutsuPayload.RASENGAN;
        LimbAura.light(vc, m, x, tip, half + .3, 8, .55 * Math.min(1, l.shown * 2), ball ? ChakraPixels.MID : 0x96BEFF);
        if (ball) JutsuShapes.rasengan(vc, view, m, x, tip, l.shown, hit, near, t);
        else JutsuShapes.chidori(vc, view, m, x, tip, l.shown, hit, near, l.pace > 0.15f ? l.back : null, Mth.lerp(partial, l.paceWas, l.pace), Mth.lerp(partial, l.wayWas, l.way), t);
        return true;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        LIVE.clear();
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (LIVE.isEmpty() || mc.isPaused()) return;
        if (mc.level == null) {
            LIVE.clear();
            return;
        }
        double now = now();
        LIVE.entrySet().removeIf(e -> {
            Live l = e.getValue();
            if (!(mc.level.getEntity(e.getKey()) instanceof AbstractClientPlayer p)) return true;
            tick(l, p);
            // Не в кадре draw не зовут, и сила сама не догонит: погасшую технику убирает время.
            return l.power <= 0f && (l.shown < 0.02f || now - l.seen > 0.5) && now - l.hit > HIT && l.idle > FADE;
        });
    }

    private static void tick(Live l, AbstractClientPlayer p) {
        Vec3 move = new Vec3(p.getX() - p.xo, p.getY() - p.yo, p.getZ() - p.zo);
        double speed = move.length();
        if (speed > 8) speed = 0; // переместился, а не пробежал
        l.wayWas = l.way;
        l.way += speed * 16;
        l.paceWas = l.pace;
        l.pace += ((float) Mth.clamp((speed - 0.12) / 0.5, 0, 1) - l.pace) * 0.4f;
        if (speed > 0.05) l.back.set((float) -move.x, (float) -move.y, (float) -move.z).normalize();
        // Рука у бедра ведущей стороны: опора под ней.
        float yaw = p.yBodyRot * Mth.DEG_TO_RAD, side = p.getMainArm() == HumanoidArm.RIGHT ? 0.5f : -0.5f;
        Vec3 hand = p.position().add(-Mth.cos(yaw) * side, 0.9, -Mth.sin(yaw) * side);
        BlockHitResult below = p.level().clip(new ClipContext(hand, hand.add(0, -1.7, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        boolean floor = below.getType() == HitResult.Type.BLOCK && below.getDirection() == net.minecraft.core.Direction.UP;
        l.ground = floor ? below.getLocation().y : Double.NaN;
        boolean ploughs = l.kind == HandJutsuPayload.CHIDORI && l.power > 0f && floor && p.onGround() && speed > 0.18;
        if (!ploughs) {
            l.gap = true;
            if (++l.idle > FADE) l.marks.clear();
            return;
        }
        l.idle = 0;
        BlockPos at = below.getBlockPos();
        Vec3 to = below.getLocation();
        l.marks.add(new JutsuShapes.Mark(to.x, to.y, to.z, l.way, p.level().getBlockState(at).getMapColor(p.level(), at).col, l.gap));
        l.gap = false;
        if (l.marks.size() > MARKS) l.marks.remove(0);
    }

    /** Борозда Чидори на земле. */
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || LIVE.isEmpty()) return;
        PixelPen pen = null;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (Map.Entry<Integer, Live> e : LIVE.entrySet()) {
            Live l = e.getValue();
            if (l.marks.size() < 2) continue;
            if (pen == null) {
                pen = WaterFx.pen(event, new Matrix4f(event.getPoseStack().last().pose()));
                pen.vc = buffers.getBuffer(ShieldAura.TYPE);
            }
            boolean on = l.idle == 0;
            double front = on ? Mth.lerp(partial, l.wayWas, l.way) : l.marks.get(l.marks.size() - 1).way();
            // На скорости следа из сорока пикселей хватило бы на два тика: тянем его за рукой не меньше шести.
            double length = Math.min(160, Math.max(JutsuShapes.FURROW, (l.way - l.wayWas) * 6));
            JutsuShapes.furrow(pen, l.marks, front, length, on ? 1 : 1 - Math.min(1, (l.idle + partial) / FADE), ShieldAura.clock(e.getKey()));
        }
        if (pen != null) buffers.endBatch(ShieldAura.TYPE);
    }
}
