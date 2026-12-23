package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Ударная волна Быка (jutsu.OxQuake): полупрозрачное кольцо по воздуху разлетается от точки приземления и гаснет у края волны.
 * Без искажения воздуха — дружит с шейдерами. Кто рядом, у того коротко вздрагивает камера (опция «Дрожь камеры при приземлении»).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class QuakeClient {
    private record Wave(Vec3 at, float radius, long born) {}

    private static final List<Wave> WAVES = new ArrayList<>();
    /** Сколько тиков кольцо летит до края. */
    private static final float LIFE = 9f;
    private static final int SEGMENTS = 40, COLOR = 0xEAF2FF;

    private QuakeClient() {}

    public static void add(double x, double y, double z, float radius) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 at = new Vec3(x, y, z);
        WAVES.add(new Wave(at, radius, mc.level.getGameTime()));
        if (mc.player != null) {
            double d = mc.player.position().distanceTo(at);
            if (d < radius * 1.6) LandingFx.shake((float) Mth.clamp(1.0 - d / (radius * 1.6), 0.2, 1.0));
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || WAVES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        WAVES.removeIf(w -> time - w.born() > LIFE);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(ShieldAura.TYPE);
        for (Wave w : WAVES) {
            float t = Mth.clamp((time - w.born()) / LIFE, 0f, 1f), ease = 1f - (1f - t) * (1f - t);
            float r = 0.6f + (w.radius() - 0.6f) * ease, band = 0.5f + 0.9f * t, h = 0.25f + 0.9f * (1f - t), alpha = 0.5f * (1f - t);
            float y = (float) w.at().y + 0.15f;
            int c = SpeedLines.argb(alpha, COLOR), e = SpeedLines.argb(0f, COLOR);
            for (int i = 0; i < SEGMENTS; i++) {
                float a0 = i * Mth.TWO_PI / SEGMENTS, a1 = (i + 1) * Mth.TWO_PI / SEGMENTS;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                float x = (float) w.at().x, z = (float) w.at().z;
                // Плоское кольцо по земле: внутренний край прозрачный, гребень яркий.
                vc.addVertex(m, x + c0 * (r - band), y, z + s0 * (r - band)).setColor(e);
                vc.addVertex(m, x + c1 * (r - band), y, z + s1 * (r - band)).setColor(e);
                vc.addVertex(m, x + c1 * r, y, z + s1 * r).setColor(c);
                vc.addVertex(m, x + c0 * r, y, z + s0 * r).setColor(c);
                // Стенка волны по воздуху: яркая снизу, тает кверху.
                vc.addVertex(m, x + c0 * r, y, z + s0 * r).setColor(c);
                vc.addVertex(m, x + c1 * r, y, z + s1 * r).setColor(c);
                vc.addVertex(m, x + c1 * (r + 0.15f), y + h, z + s1 * (r + 0.15f)).setColor(e);
                vc.addVertex(m, x + c0 * (r + 0.15f), y + h, z + s0 * (r + 0.15f)).setColor(e);
            }
        }
        buffers.endBatch(ShieldAura.TYPE);
        ps.popPose();
    }
}
