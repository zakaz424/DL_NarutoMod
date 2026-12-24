package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.effect.Fx;
import net.chakrajutsu.network.FxPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Пиксельные частицы мода: плоские квадраты в 1–3 пикселя блока (1/16), без размытия, лицом к камере, как свет глаз. Вид (effect.Fx):
 * облачко и дым плывут и тают, крошки и капли падают, искры и огонь коротко вспыхивают, чакра поднимается. Настройка частиц
 * («Уменьшенные», «Минимум») уменьшает их число.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class PixelFx {
    private static final int MOST = 3000;
    private static final float PX = 1f / 16f;
    private static final List<Dot> DOTS = new ArrayList<>();
    private static final Random R = new Random();

    private static final class Dot {
        double x, y, z, vx, vy, vz;
        int age, life, color;
        float size, gravity, drag;
        boolean glow, chakra;
    }

    private PixelFx() {}

    public static void spawn(FxPayload m) {
        if (m.kind() == Fx.GATHER || m.kind() == Fx.BURST) {
            ChakraScraps.add(m);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int n = m.count() <= 0 ? 1 : m.count();
        ParticleStatus status = mc.options.particles().get();
        if (status == ParticleStatus.DECREASED) n = Math.max(1, n / 2);
        else if (status == ParticleStatus.MINIMAL) n = Math.max(1, n / 4);
        for (int i = 0; i < n && DOTS.size() < MOST; i++) {
            Dot d = new Dot();
            if (m.count() <= 0) {
                d.x = m.x();
                d.y = m.y();
                d.z = m.z();
                d.vx = m.dx() * m.speed();
                d.vy = m.dy() * m.speed();
                d.vz = m.dz() * m.speed();
            } else {
                d.x = m.x() + R.nextGaussian() * m.dx();
                d.y = m.y() + R.nextGaussian() * m.dy();
                d.z = m.z() + R.nextGaussian() * m.dz();
                d.vx = R.nextGaussian() * m.speed();
                d.vy = R.nextGaussian() * m.speed();
                d.vz = R.nextGaussian() * m.speed();
            }
            shape(d, m.kind(), m.color());
            DOTS.add(d);
        }
    }

    private static void shape(Dot d, int kind, int color) {
        d.color = color;
        d.drag = 0.92f;
        switch (kind) {
            case Fx.PUFF -> { d.size = 2 * PX; d.life = 10 + R.nextInt(8); d.vy += 0.01; }
            case Fx.SMOKE -> { d.size = 2 * PX; d.life = 16 + R.nextInt(10); d.vy += 0.02; }
            case Fx.BLOCK -> { d.size = (1 + R.nextInt(2)) * PX; d.life = 18 + R.nextInt(12); d.gravity = 0.04f; d.drag = 0.96f; d.vy += 0.08; }
            case Fx.WATER -> { d.size = PX; d.life = 14 + R.nextInt(10); d.gravity = 0.04f; d.drag = 0.97f; d.vy += 0.06; }
            case Fx.SPARK -> { d.size = PX; d.life = 4 + R.nextInt(4); d.glow = true; d.drag = 0.8f; }
            case Fx.FIRE -> { d.size = PX * (1 + R.nextInt(2)); d.life = 8 + R.nextInt(6); d.glow = true; d.vy += 0.02; d.drag = 0.9f; }
            case Fx.CHAKRA -> { d.chakra = true; d.size = PX; d.life = 10 + R.nextInt(10); d.glow = true; d.vy += 0.012; d.drag = 0.88f; }
            case Fx.HIT -> { d.size = PX; d.life = 5 + R.nextInt(4); d.glow = true; d.drag = 0.75f; }
            case Fx.FLASH -> { d.size = 6 * PX; d.life = 4; d.glow = true; d.drag = 0f; }
            default -> { d.size = PX; d.life = 10; }
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (DOTS.isEmpty()) return;
        if (Minecraft.getInstance().level == null || Minecraft.getInstance().isPaused()) {
            if (Minecraft.getInstance().level == null) DOTS.clear();
            return;
        }
        DOTS.removeIf(d -> {
            d.x += d.vx;
            d.y += d.vy;
            d.z += d.vz;
            d.vx *= d.drag;
            d.vz *= d.drag;
            d.vy = d.vy * d.drag - d.gravity;
            return ++d.age >= d.life;
        });
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || DOTS.isEmpty()) return;
        Vec3 cam = event.getCamera().getPosition();
        Vector3f left = event.getCamera().getLeftVector(), up = event.getCamera().getUpVector();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        Matrix4f m = ps.last().pose();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(ShieldAura.TYPE);
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (Dot d : DOTS) {
            float k = (d.age + partial) / d.life;
            // Пиксель не плавно тает, а под конец «съёживается» на пиксель — без размытия.
            float s = d.size * (k > 0.7f && d.size > PX ? 0.5f : 1f) * 0.5f;
            float alpha = d.glow ? 0.95f : k > 0.8f ? 0.6f : 0.9f;
            // Чакра: рождается почти белой, потом голубая, в конце тёмно-синяя.
            int c = SpeedLines.argb(alpha, !d.chakra ? d.color : k < 0.3f ? ChakraPixels.HOT : k < 0.7f ? ChakraPixels.MID : ChakraPixels.DEEP);
            float x = (float) (d.x + d.vx * partial - cam.x), y = (float) (d.y + d.vy * partial - cam.y), z = (float) (d.z + d.vz * partial - cam.z);
            vc.addVertex(m, x + (left.x + up.x) * s, y + (left.y + up.y) * s, z + (left.z + up.z) * s).setColor(c);
            vc.addVertex(m, x + (left.x - up.x) * s, y + (left.y - up.y) * s, z + (left.z - up.z) * s).setColor(c);
            vc.addVertex(m, x - (left.x + up.x) * s, y - (left.y + up.y) * s, z - (left.z + up.z) * s).setColor(c);
            vc.addVertex(m, x - (left.x - up.x) * s, y - (left.y - up.y) * s, z - (left.z - up.z) * s).setColor(c);
        }
        buffers.endBatch(ShieldAura.TYPE);
        ps.popPose();
    }
}
