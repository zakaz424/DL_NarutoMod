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
 * Рисует стену воды после слайда (jutsu.WaterWall): кольцо блоков воды поднимается, стоит и опадает. Рисуется до сущностей и пишет глубину, поэтому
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

    /** Вода из блоков: тот же анимированный рисунок, что у воды в мире, почти непрозрачная, пишет глубину. */
    private static final RenderType BLOCKS = RenderType.entityTranslucent(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);

    /**
     * Стена — кольцо столбов воды по сетке блоков (хозяин 23.12: «не майнкрафтовская»): каждый столб — блок воды шириной в блок, высота
     * растёт по 1/8 блока (пиксельными ступенями), верх у соседних столбов чуть разный. Рисунок — сама вода Minecraft, цвет — вода биома.
     */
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
        PoseStack.Pose pose = ps.last();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(BLOCKS);
        var sprite = mc.getModelManager().getAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS)
                .getSprite(net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/water_still"));
        for (Wall w : WALLS) {
            float h = now(w, time);
            if (h < 0.1f) continue;
            int bx = Mth.floor(w.at().x), bz = Mth.floor(w.at().z), reach = (int) Math.ceil(WaterWall.RADIUS) + 1;
            float y0 = (float) w.at().y - 0.1f;
            var at = net.minecraft.core.BlockPos.containing(w.at());
            int tint = net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(mc.level, at);
            int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level, at.above());
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    if (!ring(w, bx + dx, bz + dz)) continue;
                    // Ступенями по 1/8 блока, у каждого столба свой гребень, гуляет во времени.
                    float wave = 0.85f + 0.15f * Mth.sin((bx + dx) * 1.7f + (bz + dz) * 2.3f + time * 0.3f);
                    float top = Math.round(h * wave * 8f) / 8f;
                    if (top < 0.125f) continue;
                    column(vc, pose, sprite, bx + dx, bz + dz, y0, top, tint, light, w);
                }
            }
        }
        buffers.endBatch(BLOCKS);
        ps.popPose();
    }

    /** Блок (x, z) входит в кольцо стены: его середина между внутренним и внешним краем. */
    private static boolean ring(Wall w, int x, int z) {
        double cx = x + 0.5 - w.at().x, cz = z + 0.5 - w.at().z, d = Math.sqrt(cx * cx + cz * cz);
        return d >= WaterWall.RADIUS - 0.75 && d <= WaterWall.RADIUS + 0.75;
    }

    private static void column(VertexConsumer vc, PoseStack.Pose pose, net.minecraft.client.renderer.texture.TextureAtlasSprite s, int x, int z,
                               float y0, float h, int tint, int light, Wall w) {
        int c = SpeedLines.argb(0.92f, tint);
        // Бока — только наружу и внутрь кольца (между соседними столбами не рисуем); каждый блок высоты — свой квадрат рисунка.
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : sides) {
            if (ring(w, x + d[0], z + d[1])) continue;
            for (float yb = 0f; yb < h; yb += 1f) {
                float yt = Math.min(h, yb + 1f), v1 = yt - yb;
                float ax, az, bx2, bz2;
                if (d[0] != 0) { ax = bx2 = x + (d[0] > 0 ? 1 : 0); az = z; bz2 = z + 1; }
                else { az = bz2 = z + (d[1] > 0 ? 1 : 0); ax = x; bx2 = x + 1; }
                quad(vc, pose, s, c, light, d[0], 0, d[1],
                        ax, y0 + yb, az, bx2, y0 + yb, bz2, bx2, y0 + yt, bz2, ax, y0 + yt, az, v1);
            }
        }
        quad(vc, pose, s, SpeedLines.argb(0.85f, tint), light, 0, 1, 0, x, y0 + h, z, x, y0 + h, z + 1, x + 1, y0 + h, z + 1, x + 1, y0 + h, z, 1f);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, net.minecraft.client.renderer.texture.TextureAtlasSprite s, int c, int light,
                             float nx, float ny, float nz, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float vSpan) {
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), vv = s.getV(vSpan);
        int ov = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        vc.addVertex(pose, x0, y0, z0).setColor(c).setUv(u0, vv).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(c).setUv(u1, vv).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(c).setUv(u1, v0).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(c).setUv(u0, v0).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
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
