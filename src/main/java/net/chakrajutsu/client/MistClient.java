package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.effect.ModParticles;
import net.chakrajutsu.jutsu.WorldEffects;
import net.chakrajutsu.network.BodyStatePayload;
import net.chakrajutsu.network.HandPosePayload;
import net.chakrajutsu.network.MistPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Киригакуре на экране. Внутри облака мир тонет в белой пелене, как при крошечной дальности прорисовки (создатель
 * видит заметно дальше остальных); снаружи это глухой белый купол: что внутри, не видно. Кто в тумане копит чакру, выдаёт
 * себя силуэтом тем, у кого чакра в глазах, и снаружи тоже; без неё в тумане никто не подсвечивается (hidden). Покров щита, чакра в руке и ногах видны внутри сквозь пелену (ShieldAura).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class MistClient {
    /** Видимость в тумане (блоков): чужом и своём. */
    private static final float SIGHT = 5f, SIGHT_OWN = 16f;

    private record Cloud(Vec3 center, float radius, long from, boolean own) {
        double radiusAt(double now) {
            return radius * WorldEffects.mistGrowth(now - from);
        }
    }

    private static List<Cloud> clouds = List.of();
    /** Насколько камера в тумане (0…1, плавно) и какая там видимость. */
    private static float depth, sight = SIGHT;
    private static long lastFrame;

    public static void set(List<MistPayload.Cloud> list) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        List<Cloud> next = new ArrayList<>();
        for (MistPayload.Cloud c : list) {
            next.add(new Cloud(new Vec3(c.x(), c.y(), c.z()), c.radius(), level.getGameTime() - c.age(), c.own()));
        }
        // Облака больше нет (рассеяли или вышло время) — его разрывает на клочья. Сменился мир — старые облака просто остались там.
        if (level == home) for (Cloud c : clouds) if (next.stream().noneMatch(n -> n.center.equals(c.center))) burst(level, c);
        home = level;
        clouds = next;
    }

    private static ClientLevel home;
    /** Клочья: сколько их на квадратный блок тумана и предел; скорость у середины и у края (блоков в тик). */
    private static final double SHREDS = 0.9, SHRED_SLOW = 0.16, SHRED_FAST = 0.5;
    private static final int SHREDS_MAX = 260;

    /** Туман лопнул: куски летят от середины в разные стороны, а висящие клубы уносит тем же порывом. */
    private static void burst(ClientLevel level, Cloud c) {
        Minecraft mc = Minecraft.getInstance();
        double now = level.getGameTime(), r = c.radiusAt(now);
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        if (cam.distanceTo(c.center) > r + 96) return;
        JutsuParticles.blowMist(c.center, r, level.getGameTime());
        RandomSource rnd = level.random;
        int n = (int) Math.min(SHREDS_MAX, r * r * SHREDS) / (JutsuParticles.reduced() ? 3 : 1);
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, up = rnd.nextDouble(), far = Math.sqrt(rnd.nextDouble());
            double d = r * profile(up) * far, speed = Mth.lerp(far, SHRED_SLOW, SHRED_FAST) * (0.7 + 0.6 * rnd.nextDouble());
            double turn = a + (rnd.nextDouble() - 0.5) * 0.9, lift = 0.04 + 0.22 * rnd.nextDouble();
            var shred = JutsuParticles.shred(level, c.center.x + Math.cos(a) * d, c.center.y + 0.2 + (TOP - 0.4) * up, c.center.z + Math.sin(a) * d,
                    Math.cos(turn) * speed, lift, Math.sin(turn) * speed);
            if (shred != null) mc.particleEngine.add(shred);
        }
    }

    /** Глубина точки в облаке: 0 — снаружи, 1 — от полутора блоков вглубь. */
    private static double depthAt(Cloud c, Vec3 at, double now) {
        return depthAt(c, at, now, 0);
    }

    /** То же для облака, раздутого на wider: перед глазами пелена смыкается ещё до купола, и он не мелькает вплотную. */
    private static double depthAt(Cloud c, Vec3 at, double now, double wider) {
        double dy = at.y - c.center.y;
        if (dy < -3 || dy > 5 + wider) return 0;
        double side = Mth.clamp((c.radiusAt(now) + wider - Math.sqrt(sq(at.x - c.center.x) + sq(at.z - c.center.z))) / 1.5, 0, 1);
        return side * Mth.clamp((5 + wider - dy) / 1.5, 0, 1);
    }

    /** Стоит ли в тумане. */
    static boolean inMist(Entity e) {
        if (clouds.isEmpty()) return false;
        double now = e.level().getGameTime();
        for (Cloud c : clouds) if (depthAt(c, e.position().add(0, 1, 0), now) > 0) return true;
        return false;
    }

    /** Я или противник в чужом тумане: там за спину и рывком с ударом заходит только его хозяин (сервер — WorldEffects.hinders). */
    static boolean hinders(Entity self, Entity target) {
        return foreign(self) || foreign(target);
    }

    /**
     * Единая проверка для всех подсветок и выбора цели: без чакры в глазах сквозь туман, чей угодно, противника не выделить.
     * Сервер — WorldEffects.hidden.
     */
    static boolean hidden(Entity self, Entity target) {
        if (clouds.isEmpty() || ClientState.eyes >= net.chakrajutsu.jutsu.Mobility.EYES_MIN) return false;
        double now = self.level().getGameTime();
        return net.chakrajutsu.jutsu.Targeting.veiled(self.getEyePosition(), target.getBoundingBox().getCenter(), at -> {
            for (Cloud c : clouds) if (depthAt(c, at, now) > 0) return true;
            return false;
        });
    }

    /** Свечение чакры на теле сквозь пелену: без чакры в глазах — не дальше, чем видно само тело. */
    static boolean drowned(Entity target) {
        Player self = Minecraft.getInstance().player;
        return self != null && target != self && hidden(self, target) && target.distanceTo(self) > (hinders(self, target) ? SIGHT : SIGHT_OWN);
    }

    private static boolean foreign(Entity e) {
        double now = e.level().getGameTime();
        for (Cloud c : clouds) if (!c.own && depthAt(c, e.position().add(0, 1, 0), now) > 0) return true;
        return false;
    }

    private static double sq(double v) {
        return v * v;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused() || clouds.isEmpty()) return;
        long now = mc.level.getGameTime();
        RandomSource rnd = mc.level.random;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        for (Cloud c : clouds) {
            double r = c.radiusAt(now);
            if (cam.distanceTo(c.center) > r + 96) continue;
            boolean outside = depthAt(c, cam, now) <= 0;
            int n = (int) Math.ceil(r * r * 0.045) + 1;
            if (JutsuParticles.reduced()) n = Math.max(1, n / 3);
            for (int i = 0; i < n; i++) {
                double a = rnd.nextDouble() * Math.PI * 2, d = Math.sqrt(rnd.nextDouble()) * r, y = 0.2 + rnd.nextDouble() * 3.0;
                if (outside) {
                    // Снаружи клубы идут по самому куполу: размывают его край.
                    double up = rnd.nextDouble();
                    d = r * profile(up);
                    y = BOTTOM + (TOP - BOTTOM) * up;
                }
                mc.level.addAlwaysVisibleParticle(ModParticles.MIST.get(), true, c.center.x + Math.cos(a) * d,
                        c.center.y + y, c.center.z + Math.sin(a) * d, 0, 0, 0);
            }
        }
    }

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double now = mc.level.getGameTime() + event.getPartialTick();
        Vec3 at = event.getCamera().getPosition();
        double want = 0;
        for (Cloud c : clouds) {
            double d = depthAt(c, at, now, 1.2);
            if (d > want) {
                want = d;
                sight = c.own ? SIGHT_OWN : SIGHT;
            }
        }
        long ms = net.minecraft.Util.getMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (ms - lastFrame) / 1000f);
        lastFrame = ms;
        depth += ((float) want - depth) * Math.min(1f, dt * 4f);
        if (depth < 0.01f) return;
        float far = event.getFarPlaneDistance();
        if (far <= sight) return;
        // Видимость сжимается в разы, а не линейно: иначе пелена смыкалась бы рывком в самом конце.
        event.setFarPlaneDistance(far * (float) Math.pow(sight / far, depth));
        event.setNearPlaneDistance(Mth.lerp(depth, event.getNearPlaneDistance(), 0f));
        event.setFogShape(com.mojang.blaze3d.shaders.FogShape.SPHERE);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || depth < 0.01f) return;
        float light = 0.1f + 0.75f * level.getSkyDarken((float) event.getPartialTick());
        event.setRed(Mth.lerp(depth, event.getRed(), light * 0.95f));
        event.setGreen(Mth.lerp(depth, event.getGreen(), light * 0.98f));
        event.setBlue(Mth.lerp(depth, event.getBlue(), light));
    }

    // ------------------------------------------------------------------ купол снаружи

    /** Купол уходит под землю и поднимается до такой высоты над центром (блоки); делений по кругу и по высоте. */
    private static final double BOTTOM = -3, TOP = 4.6;
    private static final int AROUND = 48, RINGS = 14;
    private static final float OPAQUE = 0.985f;

    /** Глухой с обеих сторон: рисуется и изнанка, пишет глубину — всё, что в облаке и за ним, закрыто в любом порядке. */
    private static final RenderType DOME = RenderType.create("chakrajutsu_mist", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536,
            false, false, RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE).createCompositeState(false));

    /** Доля радиуса на высоте up (0 — низ, 1 — верх): внизу отвесно, сверху скругляется. */
    private static double profile(double up) {
        double k = Math.max(0, (up - 0.5) / 0.5);
        return Math.sqrt(Math.max(0, 1 - k * k));
    }

    /** Медленные волны по куполу: ±1. */
    private static double billow(double a, double up, double t) {
        return 0.5 * Math.sin(a * 5 + t * 0.021 + up * 4) + 0.3 * Math.sin(a * 9 - t * 0.034 + up * 7) + 0.2 * Math.sin(a * 14 + t * 0.05 - up * 11);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || clouds.isEmpty() || mc.level == null) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = mc.level.getGameTime() + pt;
        Vec3 cam = event.getCamera().getPosition();
        float view = mc.gameRenderer.getRenderDistance(), light = 0.1f + 0.75f * mc.level.getSkyDarken(pt);
        var buffers = mc.renderBuffers().bufferSource();
        boolean any = false;
        for (Cloud c : clouds) {
            // Внутри облака — пелена, купола нет; в чужом тумане и у предела прорисовки он тает.
            if (depthAt(c, cam, now) > 0) continue;
            double r = c.radiusAt(now);
            float alpha = OPAQUE * (1f - depth) * (float) Mth.clamp((view - cam.distanceTo(c.center)) / (view * 0.2), 0, 1);
            if (alpha < 0.02f) continue;
            dome(event.getPoseStack(), buffers.getBuffer(DOME), c.center.subtract(cam), r, now, light, alpha);
            any = true;
        }
        if (any) buffers.endBatch(DOME);
    }

    private static void dome(PoseStack ps, VertexConsumer vc, Vec3 at, double r, double now, float light, float alpha) {
        var m = ps.last().pose();
        float[][] low = ring(at, r, 0, now, light), high;
        for (int j = 1; j <= RINGS; j++, low = high) {
            high = ring(at, r, j / (double) RINGS, now, light);
            for (int i = 0; i < AROUND; i++) {
                for (float[] v : new float[][]{low[i], low[i + 1], high[i + 1], high[i]}) {
                    vc.addVertex(m, v[0], v[1], v[2]).setColor(v[3] * 0.95f, v[3] * 0.98f, v[3], alpha);
                }
            }
        }
    }

    /** Точки купола на одной высоте: {x, y, z, яркость}. */
    private static float[][] ring(Vec3 at, double r, double up, double now, float light) {
        float[][] out = new float[AROUND + 1][];
        for (int i = 0; i <= AROUND; i++) {
            double a = (i % AROUND) * Math.PI * 2 / AROUND, w = billow(a, up, now), d = r * profile(up) * (1 + 0.05 * w);
            out[i] = new float[]{(float) (at.x + Math.cos(a) * d), (float) (at.y + BOTTOM + (TOP - BOTTOM) * up + 0.15 * w), (float) (at.z + Math.sin(a) * d),
                    light * (float) (0.84 + 0.12 * up + 0.05 * w)};
        }
        return out;
    }

    /** Силуэт: кто-то в тумане копит чакру — в теле, руке или технике. Виден, где бы ни стоял, но только глазам с чакрой. */
    public static boolean silhouette(Entity e) {
        if (clouds.isEmpty() || !(e instanceof Player p)) return false;
        Player self = Minecraft.getInstance().player;
        if (self == null || p == self || p.distanceTo(self) > 40 || ClientState.eyes < net.chakrajutsu.jutsu.Mobility.EYES_MIN) return false;
        int mode = ClientState.pose(p.getId())[0];
        if ((ClientState.body(p.getId()) & BodyStatePayload.FILLING) == 0 && mode != HandPosePayload.CONCENTRATION && mode != HandPosePayload.HAND_FOCUS) return false;
        double now = p.level().getGameTime();
        for (Cloud c : clouds) if (depthAt(c, p.position().add(0, 1, 0), now) > 0) return true;
        return false;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clouds = List.of();
        home = null;
        depth = 0f;
    }

    private MistClient() {}
}