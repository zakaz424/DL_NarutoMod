package net.chakrajutsu.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.jutsu.Mobility;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Далёкая чакра для глаз с чакрой: кунай и заряженный человек издалека — пара точек, а на снегу их голубого свечения не видно вовсе.
 * Поэтому с расстоянием поверх свечения (ShieldAura) проявляется метка: насыщенная синяя искра в тёмной кайме, которая на
 * экране не становится меньше LEAST. Вблизи метки нет — там хватает самого свечения.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class SenseMarks {
    /** Наименьший поперечник искры на экране высотой 1080 (на других — в той же доле) и её настоящий размер в блоках. */
    static final float LEAST = 7f, SCREEN = 1080f, KUNAI_SIZE = 0.16f, BODY_SIZE = 0.3f;
    /** С какого расстояния метка проявляется и где уже видна полностью: у куная и у человека (он сам крупнее). */
    private static final float KUNAI_FROM = 5f, KUNAI_FULL = 14f, BODY_FROM = 26f, BODY_FULL = 48f;
    /** Кайма и мягкий тёмный ореол — во столько раз шире искры; за стеной метка бледнее. */
    private static final float EDGE = 1.55f, HALO = 3f, HIDDEN = 0.55f;
    private static final int CORE = 0xBFE8FF, BLUE = 0x1478FF, DARK = 0x06122E;

    /** Поперечник искры в блоках на расстоянии dist: на экране — не меньше LEAST; fov — вертикальный угол обзора, радианы. */
    static float size(float real, double dist, double fov) {
        return (float) Math.max(real, LEAST / SCREEN * 2 * Math.tan(fov / 2) * dist);
    }

    /** Дальность метки своего куная: обычное чутьё (или рывок к нему), а с чакрой в глазах — до kunaiMarkFar на полном заряде. */
    static double kunaiRange(ThrownKunai k) {
        var me = Minecraft.getInstance().player;
        double base = ClientState.sense;
        if (me != null) base = Math.max(base, KunaiMark.reach(me, k) + 2);
        float eyes = Math.min(1f, ClientState.eyes / net.chakrajutsu.chakra.Limbs.hold(ClientState.control));
        return Math.max(base, base + (ClientConfig.kunaiMarkFar() - base) * eyes);
    }

    /** Метка куная с чакрой: 0 — не видно; иначе ровная, тусклее лишь к краю дальности. */
    static float kunaiMark(ThrownKunai k) {
        if (k.trace() <= 0f || ClientState.eyes < Mobility.EYES_MIN) return 0f;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dist = Math.sqrt(cam.distanceToSqr(k.position())), range = kunaiRange(k);
        if (dist > range) return 0f;
        return (float) Math.min(1.0, 0.45 + 0.55 * (range - dist) / Math.max(8.0, range * 0.25));
    }

    /** Насколько метка проявилась. */
    static float shown(double dist, boolean body) {
        float from = body ? BODY_FROM : KUNAI_FROM, full = body ? BODY_FULL : KUNAI_FULL;
        return Mth.clamp((float) (dist - from) / (full - from), 0f, 1f);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || mc.level == null || mc.player == null || mc.options.hideGui
                || ClientState.eyes < Mobility.EYES_MIN) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        double fov = 2 * Math.atan(1 / event.getProjectionMatrix().m11());
        BufferBuilder b = null;
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        for (Entity e : mc.level.entitiesForRendering()) {
            float alpha;
            boolean body = e instanceof AbstractClientPlayer;
            Vec3 at;
            if (e instanceof ThrownKunai k) {
                // Метка куная с чакрой — всегда, пока он в дальности глаз (стоишь, бежишь, смотришь прямо), а не только когда ярко чуется.
                alpha = kunaiMark(k);
                at = k.getPosition(partial).add(0, 0.1, 0);
            } else if (e instanceof AbstractClientPlayer p) {
                alpha = FlickerSmear.hides(p) ? 0f : ShieldAura.sensedBody(p);
                at = p.getPosition(partial).add(0, p.getBbHeight() * 0.6, 0);
            } else continue;
            if (alpha <= 0f) continue;
            double dist = at.distanceTo(cam);
            // Метка куная тише: она лишь не даёт ему потеряться вдали; ярче — когда к нему сейчас привёл бы рывок.
            alpha = body ? shown(dist, true) * Math.min(1f, 0.55f + 0.45f * alpha) : alpha * Math.max(0.6f, shown(dist, false));
            if (e instanceof ThrownKunai k && !AimJump.aimsAt(k)) alpha *= 0.75f;
            if (alpha < 0.02f) continue;
            if (mc.level.clip(new ClipContext(cam, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() != HitResult.Type.MISS) alpha *= HIDDEN;
            if (b == null) b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            ps.mulPose(event.getCamera().rotation());
            spark(b, ps.last().pose(), size(body ? BODY_SIZE : KUNAI_SIZE, dist, fov) / 2, alpha);
            ps.popPose();
        }
        ps.popPose();
        if (b == null) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /** Искра радиусом r: тёмный ореол, тёмная кайма, синий ромб, светлая середина. На снегу её держит кайма, в темноте — сам цвет. */
    static void spark(VertexConsumer b, Matrix4f m, float r, float alpha) {
        disc(b, m, r * HALO, SpeedLines.argb(alpha * 0.25f, DARK), SpeedLines.argb(0f, DARK));
        star(b, m, r * EDGE, SpeedLines.argb(alpha * 0.55f, DARK));
        star(b, m, r, SpeedLines.argb(alpha, BLUE));
        star(b, m, r * 0.45f, SpeedLines.argb(alpha, CORE));
    }

    /** Круг из клиньев: в середине inner, к краю outer. */
    private static void disc(VertexConsumer b, Matrix4f m, float r, int inner, int outer) {
        int n = 12;
        for (int i = 0; i < n; i++) {
            float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            b.addVertex(m, 0f, 0f, 0f).setColor(inner);
            b.addVertex(m, 0f, 0f, 0f).setColor(inner);
            b.addVertex(m, r * Mth.cos(a1), r * Mth.sin(a1), 0f).setColor(outer);
            b.addVertex(m, r * Mth.cos(a0), r * Mth.sin(a0), 0f).setColor(outer);
        }
    }

    private static void star(VertexConsumer b, Matrix4f m, float r, int c) {
        b.addVertex(m, 0f, r * 1.25f, 0f).setColor(c);
        b.addVertex(m, -r, 0f, 0f).setColor(c);
        b.addVertex(m, 0f, -r * 1.25f, 0f).setColor(c);
        b.addVertex(m, r, 0f, 0f).setColor(c);
    }

    private SenseMarks() {}
}
