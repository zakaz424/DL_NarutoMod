package net.chakrajutsu.client;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * След на воде (хозяин 23.12, своё, без кода и текстур мода Wakes): кто бежит или скользит по воде на чакре, за тем по поверхности
 * расходятся две волны клином и плавно гаснут; у ног — пенное кольцо. Сила — от скорости, в слайде — сильнее. Считает и рисует каждый клиент
 * сам по видимым игрокам, поэтому след видят все. Сегментов не больше MAX_NODES на игрока; с установленным модом Wakes и в настройке
 * «Экран» его можно выключить (ClientConfig.Switch.WATER_WAKE).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class WaterWake {
    /** Узел следа: где и куда шёл, насколько сильно, сколько тиков живёт. */
    private record Node(double x, double y, double z, float dx, float dz, float power, long born) {}

    private static final Map<Integer, ArrayDeque<Node>> TRAILS = new HashMap<>();
    /** Сколько живёт узел (тики), сколько узлов у одного игрока, дальше скольких блоков не считаем. */
    static final int LIFE = 50, MAX_NODES = 40;
    private static final double RANGE = 64;
    /** Насколько быстро расходится клин (блоков за тик) и ширина гребня волны. */
    private static final float SPREAD = 0.045f, CREST = 0.14f;
    private static final int CORE = 0xEAF6FF, FOAM = 0xBFE3FF;

    private WaterWake() {}

    static boolean enabled() {
        return ClientConfig.Switch.WATER_WAKE.on() && !wakesInstalled();
    }

    static double surface(Level level, double x, double y, double z) {
        return net.chakrajutsu.chakra.WaterSurface.at(level, x, y, z);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        long now = mc.level.getGameTime();
        for (Iterator<ArrayDeque<Node>> it = TRAILS.values().iterator(); it.hasNext(); ) {
            ArrayDeque<Node> trail = it.next();
            while (!trail.isEmpty() && now - trail.peekFirst().born() > LIFE) trail.pollFirst();
            if (trail.isEmpty()) it.remove();
        }
        if (!enabled()) return;
        for (AbstractClientPlayer p : mc.level.players()) {
            if (p.isSpectator() || p.isInWater() || p.distanceToSqr(mc.player) > RANGE * RANGE) continue;
            double surf = surface(mc.level, p.getX(), p.getY(), p.getZ());
            if (Double.isNaN(surf) || Math.abs(p.getY() - surf) > 0.3) continue; // идёт по воде, а не плывёт и не летит над ней
            double vx = p.getX() - p.xo, vz = p.getZ() - p.zo, speed = Math.sqrt(vx * vx + vz * vz);
            if (speed < 0.04) continue;
            boolean slide = p.getPose() == net.minecraft.world.entity.Pose.SLIDING;
            float power = (float) Math.min(1.0, speed / 0.5) * (slide ? 1f : 0.55f);
            ArrayDeque<Node> trail = TRAILS.computeIfAbsent(p.getId(), id -> new ArrayDeque<>());
            trail.addLast(new Node(p.getX(), surf + 0.015, p.getZ(), (float) (vx / speed), (float) (vz / speed), power, now));
            while (trail.size() > MAX_NODES) trail.pollFirst();
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || TRAILS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float now = mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(ShieldAura.TYPE);
        for (ArrayDeque<Node> trail : TRAILS.values()) {
            Node prev = null;
            for (Node n : trail) {
                if (prev != null) for (int side = -1; side <= 1; side += 2) arm(vc, m, prev, n, side, now);
                float age = now - n.born();
                if (age < 8f) ring(vc, m, n, age);
                prev = n;
            }
        }
        buffers.endBatch(ShieldAura.TYPE);
        ps.popPose();
    }

    /** Одно плечо клина между двумя узлами: гребень отходит вбок со временем и тает. */
    private static void arm(VertexConsumer vc, Matrix4f m, Node a, Node b, int side, float now) {
        float ageA = now - a.born(), ageB = now - b.born();
        if (ageA > LIFE) return;
        float offA = 0.25f + SPREAD * ageA, offB = 0.25f + SPREAD * ageB;
        float alphaA = fade(ageA) * a.power(), alphaB = fade(ageB) * b.power();
        // Поперёк хода: (-dz, dx).
        double ax = a.x() - a.dz() * side * offA, az = a.z() + a.dx() * side * offA;
        double bx = b.x() - b.dz() * side * offB, bz = b.z() + b.dx() * side * offB;
        float wA = CREST * (0.6f + 0.4f * a.power()), wB = CREST * (0.6f + 0.4f * b.power());
        int cA = SpeedLines.argb(0.55f * alphaA, CORE), cB = SpeedLines.argb(0.55f * alphaB, CORE);
        int eA = SpeedLines.argb(0f, FOAM), eB = SpeedLines.argb(0f, FOAM);
        // Гребень: середина ярче, края прозрачные — две полосы наружу и внутрь.
        for (int k = -1; k <= 1; k += 2) {
            quad(vc, m, ax, a.y(), az, ax - a.dz() * side * wA * k, az + a.dx() * side * wA * k,
                    bx - b.dz() * side * wB * k, bz + b.dx() * side * wB * k, bx, b.y(), bz, cA, eA, eB, cB);
        }
    }

    /** Пенное кольцо у ног: расходится и гаснет за несколько тиков. */
    private static void ring(VertexConsumer vc, Matrix4f m, Node n, float age) {
        float r = 0.2f + age * 0.08f, w = 0.06f, alpha = (1f - age / 8f) * 0.5f * n.power();
        int c = SpeedLines.argb(alpha, FOAM), e = SpeedLines.argb(0f, FOAM);
        int seg = 10;
        for (int i = 0; i < seg; i++) {
            float a0 = i * Mth.TWO_PI / seg, a1 = (i + 1) * Mth.TWO_PI / seg;
            quad(vc, m, n.x() + Mth.cos(a0) * r, n.y(), n.z() + Mth.sin(a0) * r, n.x() + Mth.cos(a0) * (r + w), n.z() + Mth.sin(a0) * (r + w),
                    n.x() + Mth.cos(a1) * (r + w), n.z() + Mth.sin(a1) * (r + w), n.x() + Mth.cos(a1) * r, n.y(), n.z() + Mth.sin(a1) * r, c, e, e, c);
        }
    }

    private static float fade(float age) {
        float t = Mth.clamp(age / LIFE, 0f, 1f);
        return (1f - t) * (1f - t) * Math.min(1f, age / 3f + 0.3f);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, double x0, double y0, double z0, double x1, double z1, double x2, double z2,
                             double x3, double y3, double z3, int c0, int c1, int c2, int c3) {
        vc.addVertex(m, (float) x0, (float) y0, (float) z0).setColor(c0);
        vc.addVertex(m, (float) x1, (float) y0, (float) z1).setColor(c1);
        vc.addVertex(m, (float) x2, (float) y3, (float) z2).setColor(c2);
        vc.addVertex(m, (float) x3, (float) y3, (float) z3).setColor(c3);
    }

    /** Мод Wakes рисует свой след: наш по умолчанию тогда выключен (ClientConfig). */
    static boolean wakesInstalled() {
        return ModList.get() != null && ModList.get().isLoaded("wakes");
    }
}
