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
    private static final float LIFE = 14f, CELL = 0.125f;
    private static final int RIM = 0xEAF6FF, GLOW = 0x5FB4FF;
    private static final float[] STEPS = {0f, 0.45f, 0.25f, 0.1f};

    private static float snap(float v) {
        return Mth.floor(v / CELL) * CELL;
    }

    /** Клетка по земле. */
    private static void cell(VertexConsumer vc, Matrix4f m, float x, float y, float z, float s, int c) {
        vc.addVertex(m, x, y, z).setColor(c);
        vc.addVertex(m, x, y, z + s).setColor(c);
        vc.addVertex(m, x + s, y, z + s).setColor(c);
        vc.addVertex(m, x + s, y, z).setColor(c);
    }

    /** Клетка стоймя, лицом от центра волны. */
    private static void wall(VertexConsumer vc, Matrix4f m, float x, float y, float z, float a, int c) {
        float tx = -Mth.sin(a) * CELL, tz = Mth.cos(a) * CELL;
        vc.addVertex(m, x, y, z).setColor(c);
        vc.addVertex(m, x + tx, y, z + tz).setColor(c);
        vc.addVertex(m, x + tx, y + CELL, z + tz).setColor(c);
        vc.addVertex(m, x, y + CELL, z).setColor(c);
    }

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
            // Пиксельно, как свет глаз: кольцо из клеток в 1/8 блока, яркий гребень и ореол ступенями внутрь; над ним — стена из клеток,
            // тает ступенями кверху; второе кольцо — по воздуху на уровне груди, чуть отстаёт.
            float t = Mth.clamp((time - w.born()) / LIFE, 0f, 1f), ease = 1f - (1f - t) * (1f - t), fade = 1f - t * t;
            float x = (float) w.at().x, z = (float) w.at().z, y = (float) w.at().y + 0.06f;
            float r = 0.6f + (w.radius() - 0.6f) * ease;
            int cells = Math.max(24, Math.round(Mth.TWO_PI * r / CELL));
            for (int i = 0; i < cells; i++) {
                float a = i * Mth.TWO_PI / cells, ca = Mth.cos(a), sa = Mth.sin(a);
                float cx = snap(x + ca * r), cz = snap(z + sa * r);
                cell(vc, m, cx, y, cz, CELL, SpeedLines.argb(0.95f * fade, RIM)); // гребень
                for (int k = 1; k <= 3; k++) { // ореол внутрь ступенями
                    float rr = r - k * CELL;
                    if (rr > 0.2f) cell(vc, m, snap(x + ca * rr), y, snap(z + sa * rr), CELL, SpeedLines.argb(STEPS[k] * fade, GLOW));
                }
                int high = Math.round((1f - t) * 5f); // стена волны по воздуху
                for (int k = 0; k < high; k++) if ((i + k) % 2 == 0 || k == 0) wall(vc, m, cx, y + k * CELL, cz, a, SpeedLines.argb((0.7f - k * 0.13f) * fade, k == 0 ? RIM : GLOW));
                float ra = 0.6f + (w.radius() * 0.8f - 0.6f) * Mth.clamp(ease * 1.1f - 0.1f, 0f, 1f);
                if (i % 2 == 0 && ra > 0.6f) wall(vc, m, snap(x + ca * ra), y + 1.0f, snap(z + sa * ra), a, SpeedLines.argb(0.55f * fade, GLOW));
            }
        }        buffers.endBatch(ShieldAura.TYPE);
        ps.popPose();
    }
}
