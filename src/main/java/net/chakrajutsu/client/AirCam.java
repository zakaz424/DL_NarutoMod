package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Камера воздушной серии тайдзюцу (AirCombo): у обоих бойцов — неподвижно сбоку, от третьего лица, чуть сверху. Не вращается
 * (мышь камеру не крутит, чтобы не кружилась голова), плавно отъезжает из глаз в начале и возвращается в конце; потом прежний вид.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class AirCam {
    /** Вход и выход (мс); отъезд (блоки); наклон вниз (градусы). */
    private static final float BLEND_MS = 350f, DISTANCE = 5.5f, PITCH = 12f;

    private static int attacker = -1, defender = -1;
    private static long since, until;
    private static float yaw;
    private static CameraType before;
    private static boolean on;

    /** Сервер: серия началась (a = 1) или кончилась. */
    static void onPayload(int attackerId, boolean start, int defenderId) {
        Minecraft mc = Minecraft.getInstance();
        if (start) {
            attacker = attackerId;
            defender = defenderId;
            Entity a = mc.level == null ? null : mc.level.getEntity(attackerId), d = mc.level == null ? null : mc.level.getEntity(defenderId);
            float view = mc.player == null ? 0f : mc.player.getYRot();
            if (a != null && d != null) {
                // Смотрит поперёк линии между бойцами — из двух сторон та, что ближе к нынешнему взгляду.
                float line = (float) (Mth.atan2(d.getZ() - a.getZ(), d.getX() - a.getX()) * Mth.RAD_TO_DEG) - 90f;
                float left = line + 90f, right = line - 90f;
                yaw = Math.abs(Mth.wrapDegrees(left - view)) < Math.abs(Mth.wrapDegrees(right - view)) ? left : right;
            } else yaw = view;
            if (!on) before = mc.options.getCameraType();
            on = true;
            since = Util.getMillis();
            until = 0;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (on && until == 0) {
            until = Util.getMillis() + (long) BLEND_MS;
        }
    }

    private static long cueSince, cueUntil;

    /** Защитнику: удар летит, долетит через ms — нажми защиту (кольцо по центру экрана сжимается к моменту удара). */
    static void cue(long ms) {
        cueSince = Util.getMillis();
        cueUntil = cueSince + ms;
    }

    static void renderCue(net.minecraft.client.gui.GuiGraphics g) {
        long now = Util.getMillis();
        if (!on || now > cueUntil + 120) return;
        float left = Mth.clamp((cueUntil - now) / (float) Math.max(1, cueUntil - cueSince), 0f, 1f);
        drawCue(g, g.guiWidth() / 2f, g.guiHeight() / 2f, left);
    }

    static void drawCue(net.minecraft.client.gui.GuiGraphics g, float cx, float cy, float left) {
        HudStyle.Ink ink = HudStyle.on(g);
        float[] c = HudStyle.rgb(HudStyle.VIOLET);
        ink.put(HudStyle.GLOW, cx, cy, 44f, c, 0.25f + 0.35f * (1f - left));
        ink.put(HudStyle.FRAME, cx, cy, 22f, HudStyle.mix(c, HudStyle.WHITE, 0.4f), 0.9f);
        HudStyle.approach(ink, cx, cy, 11f, c, left, 1f);
        g.flush();
    }

    /** Нападающий в воздушной серии — атака там просто удар по нажатию. */
    static boolean striking(Entity p) {
        return on && until == 0 && p.getId() == attacker;
    }

    /** Любой из двоих в серии: обычные клавиши боя не работают. */
    static boolean active(Entity p) {
        return on && until == 0 && (p.getId() == attacker || p.getId() == defender);
    }

    /** Насколько камера ушла в бок (0…1). */
    private static float weight() {
        long now = Util.getMillis();
        float in = Mth.clamp((now - since) / BLEND_MS, 0f, 1f);
        float out = until == 0 ? 1f : Mth.clamp((until - now) / BLEND_MS, 0f, 1f);
        float w = Math.min(in, out);
        return w * w * (3f - 2f * w);
    }

    private static void finish() {
        Minecraft mc = Minecraft.getInstance();
        if (before != null) mc.options.setCameraType(before);
        on = false;
        attacker = defender = -1;
        before = null;
    }

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!on) return;
        if (until != 0 && Util.getMillis() >= until) {
            finish();
            return;
        }
        if (!event.getCamera().isDetached()) return;
        float w = weight();
        float from = event.getYaw();
        event.setYaw(from + Mth.wrapDegrees(yaw - from) * w);
        event.setPitch(Mth.lerp(w, event.getPitch(), PITCH));
    }

    @SubscribeEvent
    public static void onDistance(CalculateDetachedCameraDistanceEvent event) {
        if (!on) return;
        float base = before == CameraType.FIRST_PERSON ? 0.3f : event.getDistance();
        event.setDistance(Mth.lerp(weight(), base, DISTANCE));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (on) finish();
    }

    private AirCam() {}
}
