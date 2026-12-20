package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Камера от третьего лица, пока свой персонаж заходит мерцанием за спину (FlickerSmear): точка, вокруг которой она стоит, и поворот
 * плавно переезжают со старого места на новое, а не скачут. Мышь при этом работает. От первого лица ничего не меняется.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class FlickerCam {
    /** Столько же, сколько идёт весь показ: персонаж встал — камера уже на месте. */
    static final float MOVE_MS = (FlickerSmear.RISE + FlickerSmear.GONE + FlickerSmear.DROP) * 50f;

    private static Vec3 from, to;
    private static float yaw, pitch;
    /** Когда сервер переставил персонажа (мс); 0 — ещё нет: камере пока незачем двигаться. */
    private static long since;

    static void start(LocalPlayer p, Vec3 target) {
        from = p.position();
        to = target;
        yaw = p.getYRot();
        pitch = p.getXRot();
        since = 0;
    }

    static void reset() {
        from = to = null;
        since = 0;
    }

    /** Сколько ещё осталось от старого места: 1 — вся камера там, 0 — уже на новом. */
    static float left(float ms) {
        float t = Mth.clamp(ms / MOVE_MS, 0f, 1f);
        return 1f - t * t * (3f - 2f * t);
    }

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        if (to == null || !(event.getCamera().getEntity() instanceof LocalPlayer p)) return;
        long now = Util.getMillis();
        if (since == 0) {
            if (p.position().distanceToSqr(to) > p.position().distanceToSqr(from)) return;
            since = now;
            yaw = Mth.wrapDegrees(yaw - p.getYRot());
            pitch -= p.getXRot();
        }
        if (now - since >= MOVE_MS) {
            reset();
            return;
        }
        if (!event.getCamera().isDetached()) return;
        float w = left(now - since);
        event.setYaw(event.getYaw() + yaw * w);
        event.setPitch(event.getPitch() + pitch * w);
    }

    /** На сколько сдвинуть точку опоры камеры от персонажа; null — не двигать. */
    public static Vec3 shift() {
        return since == 0 || to == null ? null : from.subtract(to).scale(left(Util.getMillis() - since));
    }

    private FlickerCam() {}
}