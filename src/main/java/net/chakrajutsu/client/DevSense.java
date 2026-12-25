package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.MobChakra;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * /dev sense (0.9.0.17, хозяин 25.12: «шары своего восприятия чужой чакры и как далеко видно чакру объектов»). Тонкие сферы вокруг себя: всё чутьё
 * (голубая) и граница сквозь стены для мобов (оранжевая); у игроков и мобов рядом — кольцо и подпись: с какого расстояния видно на виду и
 * сквозь стену, сколько до них, видно ли сейчас. Всё — теми же функциями, что рисуют настоящие пятна (ShieldAura, MobSense). Глубину не пишет.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class DevSense {
    public static boolean on;
    private static final RenderType LINES = RenderType.create("chakrajutsu_dev_sense", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.DEBUG_LINES,
            1 << 16, false, true, RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    private static final int SENSE = 0x6FD8FF, WALL = 0xFFA040, AURA = 0xC890FF, SEEN = 0x7CFF7C, HIDDEN = 0xFF6060;
    /** Дальше этого других не подписываем: и так видно, что вне чутья. */
    private static final double LABEL_FAR = 80;

    /** Одна строка подписи для игрока/моба: для тестов — то же, что на экране. */
    public record Info(double seen, double wall, double dist, boolean visible) {}

    public static Info player(AbstractClientPlayer p, Vec3 eye) {
        double dist = p.getBoundingBox().getCenter().distanceTo(eye);
        return new Info(ShieldAura.playerRange(p), ShieldAura.playerWallRange(p), dist, ShieldAura.seesPlayer(p, dist));
    }

    public static Info mob(LivingEntity e, Vec3 eye, Vec3 look) {
        double dist = e.position().add(0, e.getBbHeight() * 0.55, 0).distanceTo(eye);
        return new Info(MobSense.range(), MobSense.wallRange(), dist, MobSense.sees(e, eye, look));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (!on || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        Camera cam = event.getCamera();
        Vec3 c = cam.getPosition(), look = new Vec3(cam.getLookVector());
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(LINES);
        Matrix4f m = ps.last().pose();
        Vec3 me = mc.player.getEyePosition(event.getPartialTick().getGameTimeDeltaTicks());
        sphere(vc, m, me.subtract(c), ClientState.sense, SENSE, 0.55f);
        double wall = MobSense.wallRange();
        if (wall > 0) sphere(vc, m, me.subtract(c), wall, WALL, 0.45f);
        label(ps, buffers, me.add(0, 0.6, 0).add(look.scale(2)).subtract(c), String.format("чутьё %.0f   сквозь стену (мобы) %.0f", (double) ClientState.sense, wall), SENSE);
        Vec3 eye = c;
        AABB near = mc.player.getBoundingBox().inflate(LABEL_FAR);
        for (AbstractClientPlayer p : mc.level.players()) {
            if (p == mc.player || p.isSpectator()) continue;
            Info i = player(p, eye);
            if (i.dist > LABEL_FAR) continue;
            Vec3 at = p.getBoundingBox().getCenter();
            ring(vc, m, at.subtract(c), i.seen - ClientState.sense, AURA, 0.5f);
            label(ps, buffers, at.add(0, p.getBbHeight() * 0.5 + 0.6, 0).subtract(c), text(i), i.visible ? SEEN : HIDDEN);
        }
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, near, e -> !(e instanceof AbstractClientPlayer) && MobChakra.of(e) > 0f)) {
            Info i = mob(e, eye, look);
            label(ps, buffers, e.position().add(0, e.getBbHeight() + 0.5, 0).subtract(c), text(i), i.visible ? SEEN : HIDDEN);
        }
        buffers.endBatch(LINES);
        buffers.endBatch();
    }

    private static String text(Info i) {
        return String.format("видно с %.0f   стена %.0f   до %.1f   %s", i.seen, i.wall, i.dist, i.visible ? "видно" : "нет");
    }

    private static void sphere(VertexConsumer vc, Matrix4f m, Vec3 o, double r, int rgb, float a) {
        int lat = 8, seg = 48;
        for (int i = 1; i < lat; i++) { // широты
            double phi = Math.PI * i / lat, y = Math.cos(phi) * r, rr = Math.sin(phi) * r;
            circle(vc, m, o.add(0, y, 0), rr, rgb, a, seg);
        }
        for (int k = 0; k < 8; k++) { // меридианы
            double th = Math.PI * k / 8;
            for (int s = 0; s < seg; s++) {
                double p0 = 2 * Math.PI * s / seg, p1 = 2 * Math.PI * (s + 1) / seg;
                line(vc, m, o.add(Math.cos(th) * Math.sin(p0) * r, Math.cos(p0) * r, Math.sin(th) * Math.sin(p0) * r),
                        o.add(Math.cos(th) * Math.sin(p1) * r, Math.cos(p1) * r, Math.sin(th) * Math.sin(p1) * r), rgb, a);
            }
        }
    }

    private static void ring(VertexConsumer vc, Matrix4f m, Vec3 o, double r, int rgb, float a) {
        if (r > 0.05) circle(vc, m, o, r, rgb, a, 48);
    }

    private static void circle(VertexConsumer vc, Matrix4f m, Vec3 o, double r, int rgb, float a, int seg) {
        for (int s = 0; s < seg; s++) {
            double a0 = 2 * Math.PI * s / seg, a1 = 2 * Math.PI * (s + 1) / seg;
            line(vc, m, o.add(Math.cos(a0) * r, 0, Math.sin(a0) * r), o.add(Math.cos(a1) * r, 0, Math.sin(a1) * r), rgb, a);
        }
    }

    private static void line(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, int rgb, float al) {
        int c = (Math.round(al * 255) << 24) | rgb;
        vc.addVertex(m, (float) a.x, (float) a.y, (float) a.z).setColor(c);
        vc.addVertex(m, (float) b.x, (float) b.y, (float) b.z).setColor(c);
    }

    private static void label(PoseStack ps, MultiBufferSource buffers, Vec3 at, String s, int rgb) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        ps.pushPose();
        ps.translate(at.x, at.y, at.z);
        ps.mulPose(mc.gameRenderer.getMainCamera().rotation());
        float k = 0.025f * (float) Math.max(1.0, at.length() / 8.0);
        ps.scale(k, -k, k);
        font.drawInBatch(s, -font.width(s) / 2f, 0, 0xFF000000 | rgb, false, ps.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, 0x60000000, LightTexture.FULL_BRIGHT);
        ps.popPose();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        on = false;
        DevChakraHud.clear();
    }

    private DevSense() {}
}