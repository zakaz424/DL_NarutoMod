package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.effect.ModParticles;
import net.chakrajutsu.jutsu.WorldEffects;
import net.chakrajutsu.network.HandPosePayload;
import net.chakrajutsu.network.MistPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Киригакуре на экране. Внутри облака мир тонет в белой пелене, как при крошечной дальности прорисовки (создатель
 * видит заметно дальше остальных); снаружи — стелющиеся клубы. Кто в тумане вливает чакру, выдаёт себя силуэтом.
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
        clouds = next;
    }

    /** Глубина точки в облаке: 0 — снаружи, 1 — от полутора блоков вглубь. */
    private static double depthAt(Cloud c, Vec3 at, double now) {
        double dy = at.y - c.center.y;
        if (dy < -3 || dy > 5) return 0;
        double side = Mth.clamp((c.radiusAt(now) - Math.sqrt(sq(at.x - c.center.x) + sq(at.z - c.center.z))) / 1.5, 0, 1);
        return side * Mth.clamp((5 - dy) / 1.5, 0, 1);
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
            int n = (int) Math.ceil(r * r * 0.045) + 1;
            if (JutsuParticles.reduced()) n = Math.max(1, n / 3);
            for (int i = 0; i < n; i++) {
                double a = rnd.nextDouble() * Math.PI * 2, d = Math.sqrt(rnd.nextDouble()) * r;
                mc.level.addAlwaysVisibleParticle(ModParticles.MIST.get(), true, c.center.x + Math.cos(a) * d,
                        c.center.y + 0.2 + rnd.nextDouble() * 3.0, c.center.z + Math.sin(a) * d, 0, 0, 0);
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
            double d = depthAt(c, at, now);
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

    /** Силуэт: я в тумане, рядом кто-то вливает чакру или держит печать концентрации. */
    public static boolean silhouette(Entity e) {
        if (depth < 0.3f || clouds.isEmpty() || !(e instanceof Player p)) return false;
        Player self = Minecraft.getInstance().player;
        if (self == null || p == self || p.distanceTo(self) > 40) return false;
        int mode = ClientState.pose(p.getId())[0];
        if (mode != HandPosePayload.INFUSING && mode != HandPosePayload.CONCENTRATION && mode != HandPosePayload.HAND_FOCUS) return false;
        double now = p.level().getGameTime();
        for (Cloud c : clouds) if (depthAt(c, p.position().add(0, 1, 0), now) > 0) return true;
        return false;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clouds = List.of();
        depth = 0f;
    }

    private MistClient() {}
}