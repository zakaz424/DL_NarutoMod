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
                if (age < 8f && !WaterFx.on()) ring(vc, m, n, age);
                prev = n;
            }
        }
        buffers.endBatch(ShieldAura.TYPE);
        ps.popPose();
    }

    /** Пиксель воды: 1/16 блока. След рисуется квадратиками по сетке пикселей (хозяин 23.12: «волны тоже лучше сделать пиксельными»). */
    private static final float PX = 1f / 16f;

    /** Одно плечо клина между двумя узлами: гребень из пикселей отходит вбок со временем и тает ступенями. */
    private static void arm(VertexConsumer vc, Matrix4f m, Node a, Node b, int side, float now) {
        float ageA = now - a.born(), ageB = now - b.born();
        if (ageA > LIFE) return;
        float offA = 0.25f + SPREAD * ageA, offB = 0.25f + SPREAD * ageB;
        float alpha = fade(ageA) * a.power();
        if (alpha < 0.08f) return;
        // Поперёк хода: (-dz, dx).
        double ax = a.x() - a.dz() * side * offA, az = a.z() + a.dx() * side * offA;
        double bx = b.x() - b.dz() * side * offB, bz = b.z() + b.dx() * side * offB;
        double len = Math.sqrt((bx - ax) * (bx - ax) + (bz - az) * (bz - az));
        int steps = Math.max(1, (int) (len / (PX * 1.5)));
        int c = SpeedLines.argb(alpha > 0.5f ? 0.85f : alpha > 0.25f ? 0.6f : 0.35f, alpha > 0.4f ? FOAM : CORE);
        int size = a.power() > 0.7f ? 2 : 1;
        for (int i = 0; i < steps; i++) {
            double k = i / (double) steps;
            pixel(vc, m, ax + (bx - ax) * k, a.y() + 0.01, az + (bz - az) * k, size, c);
        }
    }

    /** Пенное кольцо у ног: пиксели по кругу расходятся и гаснут за несколько тиков. */
    private static void ring(VertexConsumer vc, Matrix4f m, Node n, float age) {
        float r = 0.2f + age * 0.08f, alpha = (1f - age / 8f) * n.power();
        if (alpha < 0.1f) return;
        int c = SpeedLines.argb(alpha > 0.5f ? 0.85f : 0.5f, FOAM), dots = 10 + (int) (r * 20);
        for (int i = 0; i < dots; i++) {
            float a = i * Mth.TWO_PI / dots;
            pixel(vc, m, n.x() + Mth.cos(a) * r, n.y() + 0.01, n.z() + Mth.sin(a) * r, 1, c);
        }
    }

    /** Квадратик size×size пикселей на поверхности воды, привязан к сетке пикселей мира — без размытия и полутонов. */
    private static void pixel(VertexConsumer vc, Matrix4f m, double x, double y, double z, int size, int c) {
        float x0 = (float) (Math.floor(x / PX) * PX), z0 = (float) (Math.floor(z / PX) * PX), s = size * PX, yy = (float) y;
        vc.addVertex(m, x0, yy, z0).setColor(c);
        vc.addVertex(m, x0, yy, z0 + s).setColor(c);
        vc.addVertex(m, x0 + s, yy, z0 + s).setColor(c);
        vc.addVertex(m, x0 + s, yy, z0).setColor(c);
    }
    private static float fade(float age) {
        float t = Mth.clamp(age / LIFE, 0f, 1f);
        return (1f - t) * (1f - t) * Math.min(1f, age / 3f + 0.3f);
    }

    /** Мод Wakes рисует свой след: наш по умолчанию тогда выключен (ClientConfig). */
    static boolean wakesInstalled() {
        return ModList.get() != null && ModList.get().isLoaded("wakes");
    }
}
