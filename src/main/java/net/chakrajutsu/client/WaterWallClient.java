package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.WaterWall;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.joml.Matrix4f;

/**
 * Рисует стену воды после слайда (jutsu.WaterWall): кольцо воды поднимается, стоит и опадает. Рисуется до сущностей и пишет глубину, поэтому
 * игрок за ней не виден (а аура в сенсорике видна: она рисуется и там, где заслонено). Ник того, кто за стеной, тоже не виден.
 * Не частицы: от настройки частиц не зависит.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class WaterWallClient {
    private record Wall(Vec3 at, float height, long born, int life) {}

    private static final List<Wall> WALLS = new ArrayList<>();
    private static final int SEGMENTS = 24, RISE = 5, FALL = 10;
    private static final int DEEP = 0x2E6FB8, LIGHT = 0x7FC4F0, FOAM = 0xF2FAFF;

    /** Почти непрозрачная вода, пишет глубину: сущности за ней не рисуются. */
    private static final RenderType TYPE = RenderType.create("chakrajutsu_water_wall", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096,
            false, true, RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE).createCompositeState(false));

    private WaterWallClient() {}

    public static void add(double x, double y, double z, float height, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        WALLS.add(new Wall(new Vec3(x, y, z), height, mc.level.getGameTime(), ticks));
    }

    public static void clear() {
        WALLS.clear();
    }

    /** Высота стены сейчас: быстро растёт, стоит, опадает. */
    private static float now(Wall w, float time) {
        float age = time - w.born();
        if (age < 0 || age > w.life()) return 0f;
        float up = Mth.clamp(age / RISE, 0f, 1f), down = Mth.clamp((w.life() - age) / FALL, 0f, 1f);
        float ease = 1f - (1f - up) * (1f - up);
        return w.height() * ease * down;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS || WALLS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        WALLS.removeIf(w -> time - w.born() > w.life() + 1);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(TYPE);
        for (Wall w : WALLS) {
            float h = now(w, time);
            if (h < 0.05f) continue;
            float r = WaterWall.RADIUS;
            for (int i = 0; i < SEGMENTS; i++) {
                float a0 = i * Mth.TWO_PI / SEGMENTS, a1 = (i + 1) * Mth.TWO_PI / SEGMENTS;
                // Неровный гребень: высота чуть гуляет по кругу и во времени.
                float t0 = h * (0.88f + 0.12f * Mth.sin(a0 * 3 + time * 0.35f)), t1 = h * (0.88f + 0.12f * Mth.sin(a1 * 3 + time * 0.35f));
                float x0 = (float) w.at().x + Mth.cos(a0) * r, z0 = (float) w.at().z + Mth.sin(a0) * r;
                float x1 = (float) w.at().x + Mth.cos(a1) * r, z1 = (float) w.at().z + Mth.sin(a1) * r;
                float y = (float) w.at().y - 0.05f;
                int bottom = SpeedLines.argb(0.93f, DEEP), mid = SpeedLines.argb(0.9f, LIGHT), top = SpeedLines.argb(0.75f, FOAM);
                // Два пояса: тёмная вода внизу, светлее к гребню, пенный край сверху (чуть шире — гребень наклонён наружу).
                float m0 = t0 * 0.7f, m1 = t1 * 0.7f, out = 1.08f;
                vc.addVertex(m, x0, y, z0).setColor(bottom);
                vc.addVertex(m, x1, y, z1).setColor(bottom);
                vc.addVertex(m, x1, y + m1, z1).setColor(mid);
                vc.addVertex(m, x0, y + m0, z0).setColor(mid);
                float ox0 = (float) w.at().x + Mth.cos(a0) * r * out, oz0 = (float) w.at().z + Mth.sin(a0) * r * out;
                float ox1 = (float) w.at().x + Mth.cos(a1) * r * out, oz1 = (float) w.at().z + Mth.sin(a1) * r * out;
                vc.addVertex(m, x0, y + m0, z0).setColor(mid);
                vc.addVertex(m, x1, y + m1, z1).setColor(mid);
                vc.addVertex(m, ox1, y + t1, oz1).setColor(top);
                vc.addVertex(m, ox0, y + t0, oz0).setColor(top);
            }
        }
        buffers.endBatch(TYPE);
        ps.popPose();
    }

    /** Ник того, кто за стеной (или в ней, а камера снаружи), не рисуется. */
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (WALLS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 pos = event.getEntity().position().add(0, event.getEntity().getBbHeight(), 0);
        float time = mc.level.getGameTime();
        for (Wall w : WALLS) {
            float h = now(w, time);
            if (h < 1f) continue;
            if (blocks(w.at(), h, cam, pos)) {
                event.setCanRender(TriState.FALSE);
                return;
            }
        }
    }

    /** Отрезок от глаза до цели проходит сквозь стену кольца (один конец внутри, другой снаружи, или режет кольцо насквозь). */
    static boolean blocks(Vec3 at, float h, Vec3 eye, Vec3 target) {
        boolean a = WaterWall.inside(at, h, eye), b = WaterWall.inside(at, h, target);
        if (a != b) return true;
        if (a) return false;
        // Оба снаружи: ближайшая к центру точка отрезка по горизонтали внутри круга и ниже гребня.
        double dx = target.x - eye.x, dz = target.z - eye.z, len = dx * dx + dz * dz;
        double t = len < 1e-6 ? 0 : Mth.clamp(((at.x - eye.x) * dx + (at.z - eye.z) * dz) / len, 0, 1);
        Vec3 near = eye.add(target.subtract(eye).scale(t));
        return WaterWall.inside(at, h, near);
    }
}
