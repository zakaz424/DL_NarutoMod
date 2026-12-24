package net.chakrajutsu.client;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ShoulderView;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Камера из-за плеча (хозяин 24.12, 0.9.0.11). Minecraft при этом стоит на виде «сзади»; место камеры ставит CameraWallMixin
 * (ShoulderView.place, без захода в блоки), а здесь — порядок F5 и поворот: камера смотрит в точку, куда смотрит сам персонаж,
 * поэтому прицел посередине экрана совпадает с тем, куда летят кунаи, рывки и удары. На стене и потолке «верх» — от опоры (BodyPose).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ShoulderCam {
    /** Как далеко ищется точка взгляда (блоки); дальше — точка на этом расстоянии. */
    private static final double AIM_FAR = 128;
    /** Доли плеча, которые пробуются по очереди, когда сбоку стена. */
    private static final double[] SHARES = {1.0, 0.5, 0.0};
    private static boolean shoulder;
    private static int last = -1;
    /** Глаза персонажа в этом кадре (на стене — повёрнутого тела): от них идёт луч взгляда. */
    static Vec3 eye;

    private ShoulderCam() {}

    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return shoulder && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK && mc.player != null && mc.getCameraEntity() == mc.player;
    }

    static int side() {
        return ClientConfig.Switch.SHOULDER_LEFT.on() ? -1 : 1;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        int now = mc.options.getCameraType().ordinal();
        if (last >= 0 && now != last) {
            ShoulderView.State s = ShoulderView.cycle(new ShoulderView.State(last, shoulder), now, ClientConfig.Switch.SHOULDER_CAM.on());
            shoulder = s.shoulder();
            if (s.type() != now) mc.options.setCameraType(CameraType.values()[s.type()]);
            now = s.type();
        }
        if (!ClientConfig.Switch.SHOULDER_CAM.on()) shoulder = false;
        last = now;
    }

    /**
     * Ставит камеру из-за плеча (зовёт CameraWallMixin в конце Camera.setup); false — вид не тот, ничего не тронуто.
     * Путь глаза → плечо → камера проверяется на блоки: камера останавливается за 0,15 до блока и в стену не заходит.
     */
    public static boolean place(net.minecraft.client.Camera camera, net.minecraft.world.level.BlockGetter level, net.minecraft.world.entity.Entity entity, Vec3 from) {
        if (!active() || entity != Minecraft.getInstance().player) return false;
        eye = from;
        Vector3f up = BodyPose.selfUp();
        Vec3 look = new Vec3(camera.getLookVector());
        // Плечо упёрлось в стену и сзади тесно — пробуем ближе к середине (половина плеча, прямо сзади): берём, где камера дальше от головы.
        Vec3 camAt = null;
        double best = -1;
        for (double share : SHARES) {
            Vec3[] at = ShoulderView.place(from, look, new Vec3(up), side(), share);
            Vec3 shoulderAt = clear(level, entity, from, at[0]), cam = clear(level, entity, shoulderAt, at[1]);
            double back = cam.distanceTo(shoulderAt);
            if (back > best + 0.3) { best = back; camAt = cam; }
            if (back >= ShoulderView.BACK_DIST * 0.8) break;
        }
        ((net.chakrajutsu.mixin.CameraAccess) camera).chakrajutsu$setPosition(camAt);
        return true;
    }

    private static Vec3 clear(net.minecraft.world.level.BlockGetter level, net.minecraft.world.entity.Entity e, Vec3 from, Vec3 to) {
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
        if (hit.getType() == HitResult.Type.MISS) return to;
        Vec3 d = to.subtract(from);
        double len = d.length();
        return len < 1.0E-4 ? from : from.add(d.scale(Math.max(0.0, hit.getLocation().distanceTo(from) - 0.15) / len));
    }

    /** Точка, куда смотрит персонаж: цель под прицелом или первый блок по взгляду. */
    private static Vec3 aim(LocalPlayer p, Vec3 from, Vec3 look) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY) return mc.hitResult.getLocation();
        Vec3 to = from.add(look.scale(AIM_FAR));
        var hit = p.level().clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? to : hit.getLocation();
    }

    @SubscribeEvent(priority = EventPriority.LOW) // после BodyPose: поворот стены уже посчитан
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!active() || eye == null) return;
        LocalPlayer p = Minecraft.getInstance().player;
        Vec3 look = Vec3.directionFromRotation(p.getXRot(), p.getYRot());
        Vec3 cam = event.getCamera().getPosition();
        Vec3 d = aim(p, eye, look).subtract(cam);
        if (d.lengthSqr() < 1.0E-4) return;
        Vector3f dir = d.normalize().toVector3f();
        Quaternionf f = BodyPose.selfFrame();
        float[] a;
        if (f == null) a = new float[]{BodyPose.yawOf(dir), BodyPose.pitchOf(dir), 0f};
        else {
            Vector3f local = new Quaternionf(f).conjugate().transform(new Vector3f(dir));
            a = BodyPose.cameraAngles(f, BodyPose.yawOf(local), BodyPose.pitchOf(local));
        }
        if (!Float.isFinite(a[0]) || !Float.isFinite(a[1])) return;
        event.setYaw(a[0]);
        event.setPitch(a[1]);
    }
}