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
 * Камера воздушной серии тайдзюцу (AirCombo): у каждого из бойцов — из-за своей спины, немного сбоку, от третьего лица: свой персонаж впереди,
 * противник за ним. Мышь её не крутит, она сама мягко следит за противником; плавно отъезжает из глаз в начале и возвращается в конце; потом
 * прежний вид.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class AirCam {
    /** Вход и выход (мс); отъезд (блоки); наклон вниз и насколько камера сбоку от прямой «я — противник» (градусы). */
    private static final float BLEND_MS = 350f, DISTANCE = 4.2f, PITCH = 10f, SIDE = 28f;
    /** За сколько камера догоняет противника (мс); ближе стольких блоков по горизонтали сторону не меняет: он прямо над или под. */
    private static final float FOLLOW_MS = 140f;
    private static final double OVERHEAD = 0.6;

    private static int attacker = -1, defender = -1;
    private static long since, until;
    private static float yaw, pitch, aside;
    private static long followed;
    private static CameraType before;
    private static boolean on;

    /** Сервер: серия началась (a = 1) или кончилась. */
    static void onPayload(int attackerId, boolean start, int defenderId) {
        Minecraft mc = Minecraft.getInstance();
        if (start) {
            attacker = attackerId;
            defender = defenderId;
            Entity a = mc.level == null ? null : mc.level.getEntity(attackerId), d = mc.level == null ? null : mc.level.getEntity(defenderId);
            yaw = mc.player == null ? 0f : mc.player.getYRot();
            aside = SIDE;
            Entity foe = mc.player == null ? null : a == mc.player ? d : a;
            if (foe != null) {
                // Из двух сторон — та, что ближе к нынешнему взгляду.
                float line = toward(mc.player.position(), foe.position(), yaw);
                aside = Mth.wrapDegrees(yaw - line) < 0 ? -SIDE : SIDE;
                yaw = line + aside;
            }
            pitch = PITCH;
            followed = Util.getMillis();
            if (!on) before = mc.options.getCameraType();
            on = true;
            since = Util.getMillis();
            until = 0;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (on && until == 0) {
            until = Util.getMillis() + (long) BLEND_MS;
        }
    }

    /** Куда повернуться, чтобы смотреть от me на foe; он почти над или под — прежний поворот now. */
    static float toward(net.minecraft.world.phys.Vec3 me, net.minecraft.world.phys.Vec3 foe, float now) {
        double dx = foe.x - me.x, dz = foe.z - me.z;
        return dx * dx + dz * dz < OVERHEAD * OVERHEAD ? now : (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
    }

    private static Entity foe(Minecraft mc) {
        if (mc.player == null || mc.level == null) return null;
        return mc.level.getEntity(mc.player.getId() == attacker ? defender : attacker);
    }

    /** Персонаж сам поворачивается лицом к противнику: спина — к камере. Раз в тик. */
    static void face(net.minecraft.client.player.LocalPlayer p) {
        Entity foe = foe(Minecraft.getInstance());
        if (foe == null) return;
        p.setYRot(p.getYRot() + Mth.wrapDegrees(toward(p.position(), foe.position(), p.getYRot()) - p.getYRot()) * 0.5f);
        p.setXRot(p.getXRot() * 0.6f);
    }

    /** Камера мягко догоняет противника: он смещается, а по высоте расходятся — она слегка наклоняется вслед. */
    private static void follow(float partial) {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float k = 1f - (float) Math.exp(-(now - followed) / FOLLOW_MS);
        followed = now;
        Entity foe = foe(mc);
        if (foe == null || until != 0) return;
        var me = mc.player.getPosition(partial);
        var at = foe.getPosition(partial);
        yaw += Mth.wrapDegrees(toward(me, at, yaw - aside) + aside - yaw) * k;
        double flat = Math.max(1.5, Math.hypot(at.x - me.x, at.z - me.z));
        pitch += (Mth.clamp(PITCH + (float) (Mth.atan2(me.y - at.y, flat) * Mth.RAD_TO_DEG) * 0.5f, -15f, 45f) - pitch) * k;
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

    /** Насколько камера ушла за спину (0…1). */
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
        follow((float) event.getPartialTick());
        float w = weight();
        float from = event.getYaw();
        event.setYaw(from + Mth.wrapDegrees(yaw - from) * w);
        event.setPitch(Mth.lerp(w, event.getPitch(), pitch));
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
