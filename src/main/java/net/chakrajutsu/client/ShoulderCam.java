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
 * (ShoulderView.place, без захода в блоки), а здесь — клавиша вида (F6) и поворот: камера смотрит в точку, куда смотрит сам персонаж,
 * поэтому прицел посередине экрана совпадает с тем, куда летят кунаи, рывки и удары. На стене и потолке «верх» — от опоры (BodyPose).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ShoulderCam {
    /** Как далеко ищется точка взгляда (блоки); дальше — точка на этом расстоянии. */
    private static final double AIM_FAR = 128;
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

    /** Какой вид был до включения из-за плеча: туда же вернёт повторное нажатие. */
    private static CameraType before = CameraType.FIRST_PERSON;

    /**
     * 0.9.1.6 (хозяин 25.12): вид из-за плеча на своей клавише (F6), а не третьим шагом F5. Нажал — из-за плеча; ещё раз — прежний вид.
     * F5 из-за плеча идёт дальше по своему кругу, как из обычного вида сзади.
     */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        int now = mc.options.getCameraType().ordinal();
        if (last >= 0 && now != last) shoulder = false; // F5 или кто-то другой сменил вид
        while (ClientSetup.SHOULDER_VIEW.consumeClick()) {
            if (!ClientConfig.Switch.SHOULDER_CAM.on() || mc.player == null) continue;
            if (shoulder) {
                shoulder = false;
                mc.options.setCameraType(before == CameraType.THIRD_PERSON_BACK ? CameraType.FIRST_PERSON : before);
            } else {
                before = mc.options.getCameraType();
                shoulder = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        }
        if (!ClientConfig.Switch.SHOULDER_CAM.on()) shoulder = false;
        last = mc.options.getCameraType().ordinal();
    }

    /** Сколько показано: доля плеча и расстояние назад (сглаживаются, ShoulderView.ease); когда считали. */
    private static double shownShare = Double.NaN, shownBack = Double.NaN;
    private static long shownAt;
    /** От стены камера отходит не быстрее: доля плеча и блоки за секунду. */
    private static final double SHARE_OUT = 2.5, BACK_OUT = 6.0;
    /** Запас до блока (блоки). */
    private static final double MARGIN = 0.2;

    /**
     * Ставит камеру из-за плеча (зовёт CameraWallMixin в конце Camera.setup); false — вид не тот, ничего не тронуто.
     * Одно непрерывное смещение: вбок — насколько свободно до стены, назад — насколько свободно позади. К стене камера подходит сразу
     * (в блоки не заходит), от стены отходит плавно, поэтому у стены и в углах не дёргается каждый кадр. Направления — от взгляда персонажа,
     * а не от камеры (её поворот зависит от места, и место — от поворота: так камеру раскачивало).
     */
    public static boolean place(net.minecraft.client.Camera camera, net.minecraft.world.level.BlockGetter level, net.minecraft.world.entity.Entity entity, Vec3 from) {
        if (!active() || entity != Minecraft.getInstance().player) {
            shownShare = shownBack = Double.NaN;
            return false;
        }
        LocalPlayer p = (LocalPlayer) entity;
        eye = from;
        float pt = camera.getPartialTickTime();
        Vec3 look, right, up = new Vec3(BodyPose.selfUp());
        float[] local = BodyPose.selfLocal();
        Quaternionf frame = BodyPose.selfFrame();
        if (local != null && frame != null) {
            look = new Vec3(frame.transform(Vec3.directionFromRotation(local[1], local[0]).toVector3f()));
            right = new Vec3(frame.transform(ShoulderView.right(local[0]).toVector3f()));
        } else {
            look = Vec3.directionFromRotation(p.getViewXRot(pt), p.getViewYRot(pt));
            right = ShoulderView.right(p.getViewYRot(pt));
        }
        int side = side();
        // Вбок: сколько свободно до стены у плеча (с запасом).
        Vec3 full = ShoulderView.at(from, look, right, up, side, 1.0, 0.0);
        double share = free(level, entity, from, full) ;
        Vec3 shoulderAt = ShoulderView.at(from, look, right, up, side, share, 0.0);
        // Назад: сколько свободно позади плеча.
        double dist = ClientConfig.shoulderDistance();
        double back = free(level, entity, shoulderAt, shoulderAt.subtract(look.scale(dist))) * dist;
        long now = net.minecraft.Util.getNanos();
        double dt = shownAt == 0 ? 0 : (now - shownAt) / 1.0E9;
        shownAt = now;
        shownShare = ShoulderView.ease(shownShare, share, dt, SHARE_OUT);
        shownBack = ShoulderView.ease(shownBack, back, dt, BACK_OUT);
        Vec3 camAt = ShoulderView.at(from, look, right, up, side, shownShare, shownBack);
        // Последняя проверка: от глаз до камеры — ни одного блока (сглаживание не должно завести в стену). Не одним лучом, а и по углам
        // ближней плоскости при нынешнем угле обзора: на бегу FOV растёт, плоскость шире, и её угол заходил в стену рядом (хозяин 24.12).
        double safe = free(level, entity, from, camAt);
        if (safe < 1.0) camAt = from.add(camAt.subtract(from).scale(safe));
        camAt = clear(entity, from, camAt, nearCorner());
        ((net.chakrajutsu.mixin.CameraAccess) camera).chakrajutsu$setPosition(camAt);
        return true;
    }

    /** Угол обзора последнего кадра (с бегом, зельями и модами — ViewportEvent.ComputeFov в самом конце). */
    private static double fov = 70.0;

    @net.neoforged.bus.api.SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov event) {
        if (event.usedConfiguredFov()) fov = event.getFOV();
    }

    /** Ближняя плоскость Minecraft (блоки). */
    private static final double NEAR = 0.05, CORNER_SPARE = 0.05, BOB_SPARE = 0.1;

    /** Как далеко от камеры угол ближней плоскости при нынешнем FOV и сторонах окна, с запасом. */
    static double nearCorner() {
        var w = Minecraft.getInstance().getWindow();
        // Покачивание камеры при ходьбе (ванильное bobView) сдвигает вид и в третьем лице — до ~0,1 блока на бегу: держим запас и на него.
        double bob = Minecraft.getInstance().options.bobView().get() ? BOB_SPARE : 0.0;
        return corner(fov, w.getHeight() > 0 ? (double) w.getWidth() / w.getHeight() : 16.0 / 9.0) + CORNER_SPARE + bob;
    }

    /** Расстояние от камеры до угла ближней плоскости: fov — вертикальный угол (градусы), aspect — ширина/высота. */
    static double corner(double fov, double aspect) {
        double t = Math.tan(Math.toRadians(Math.min(179.0, fov)) / 2.0);
        return NEAR * Math.sqrt(1.0 + t * t * (1.0 + aspect * aspect));
    }

    /**
     * Куб с полустороной r вокруг камеры не должен задевать блоки (в нём углы ближней плоскости): задел — камеру выталкивает из блока
     * по самой короткой оси, как тело из стены. Вытолкнуло за стену (луч от глаз пересёк блок) — камера подходит к глазам, пока куб не свободен.
     */
    static Vec3 clear(net.minecraft.world.entity.Entity e, Vec3 from, Vec3 cam, double r) {
        Vec3 c = cam;
        for (int i = 0; i < 4; i++) {
            Vec3 push = push(e.level(), c, r);
            if (push == null) break;
            c = c.add(push);
        }
        if (push(e.level(), c, r) == null && free(e.level(), e, from, c) >= 0.999) return c;
        for (int k = 1; k <= 10; k++) { // ближе к глазам
            Vec3 q = cam.add(from.subtract(cam).scale(k / 10.0));
            if (push(e.level(), q, r) == null) return q;
        }
        return cam;
    }

    /** На сколько вытолкнуть куб из блоков (самая короткая ось у самого глубокого пересечения); null — не задевает. */
    private static Vec3 push(net.minecraft.world.level.Level level, Vec3 c, double r) {
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(c, c).inflate(r);
        Vec3 best = null;
        for (net.minecraft.world.phys.shapes.VoxelShape shape : level.getBlockCollisions(null, box))
            for (net.minecraft.world.phys.AABB b : shape.toAabbs()) {
                if (!b.intersects(box)) continue;
                double px = c.x < (b.minX + b.maxX) / 2 ? b.minX - box.maxX : b.maxX - box.minX;
                double py = c.y < (b.minY + b.maxY) / 2 ? b.minY - box.maxY : b.maxY - box.minY;
                double pz = c.z < (b.minZ + b.maxZ) / 2 ? b.minZ - box.maxZ : b.maxZ - box.minZ;
                double ax = Math.abs(px), ay = Math.abs(py), az = Math.abs(pz);
                Vec3 p = ax <= ay && ax <= az ? new Vec3(px, 0, 0) : ay <= az ? new Vec3(0, py, 0) : new Vec3(0, 0, pz);
                if (best == null || p.lengthSqr() > best.lengthSqr()) best = p;
            }
        return best == null ? null : best.scale(1.0 + 1.0E-3 / Math.max(1.0E-3, best.length()));
    }
    /** Какая доля пути from → to свободна от блоков с запасом MARGIN (0…1). */
    private static double free(net.minecraft.world.level.BlockGetter level, net.minecraft.world.entity.Entity e, Vec3 from, Vec3 to) {
        double len = to.distanceTo(from);
        if (len < 1.0E-4) return 1.0;
        var hit = level.clip(new ClipContext(from, to.add(to.subtract(from).scale(MARGIN / len)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
        if (hit.getType() == HitResult.Type.MISS) return 1.0;
        return Math.max(0.0, Math.min(1.0, (hit.getLocation().distanceTo(from) - MARGIN) / len));
    }
    /** Точка, куда смотрит персонаж: цель под прицелом или первый блок по взгляду. */
    private static Vec3 aim(LocalPlayer p, Vec3 from, Vec3 look) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY) return mc.hitResult.getLocation();
        Vec3 to = from.add(look.scale(AIM_FAR));
        var hit = p.level().clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? to : hit.getLocation();
    }

    /**
     * Поправка рысканья на смещение плеча гаснет, когда смотришь почти отвесно (cos² наклона): там рысканье вырождается, и поправка
     * в несколько градусов крутила картинку на десятки — «камера багается, когда веду вниз» (хозяин 24.12).
     */
    static float steady(float aimYaw, float ownYaw, float pitch) {
        double c = Math.cos(Math.toRadians(pitch));
        return ownYaw + (float) (net.minecraft.util.Mth.wrapDegrees(aimYaw - ownYaw) * c * c);
    }

    /** Даль, куда смотрит камера (сглажена), и когда считали; ближе AIM_NEAR не смотрит; скорость догонки (доля в секунду, по логарифму дали). */
    private static double aimFar = Double.NaN;
    private static long aimAt;
    static final double AIM_NEAR = 4.0, AIM_RATE = 8.0;

    @SubscribeEvent(priority = EventPriority.LOW) // после BodyPose: поворот стены уже посчитан
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!active() || eye == null) return;
        LocalPlayer p = Minecraft.getInstance().player;
        Vec3 look = Vec3.directionFromRotation(p.getXRot(), p.getYRot());
        Vec3 cam = event.getCamera().getPosition();
        // Камера смотрит в точку взгляда, но не ближе AIM_NEAR и со сглаживанием дали: иначе у стены и при взгляде в пол точка прыгает
        // с далёкой на близкую, и поворот камеры от смещения плеча скачет на десятки градусов (хозяин 24.12, «камера багается»).
        double far = aim(p, eye, look).distanceTo(eye);
        long now = net.minecraft.Util.getNanos();
        double dt = aimAt == 0 ? 1.0 : Math.min(0.1, (now - aimAt) / 1.0E9);
        aimAt = now;
        aimFar = ShoulderView.follow(aimFar, Math.max(AIM_NEAR, far), dt, AIM_RATE);
        Vec3 d = eye.add(look.scale(aimFar)).subtract(cam);
        if (d.lengthSqr() < 1.0E-4) return;
        Vector3f dir = d.normalize().toVector3f();
        Quaternionf f = BodyPose.selfFrame();
        float[] a;
        float[] own = BodyPose.selfLocal();
        if (f == null) a = new float[]{steady(BodyPose.yawOf(dir), p.getYRot(), BodyPose.pitchOf(dir)), BodyPose.pitchOf(dir), 0f};
        else {
            Vector3f local = new Quaternionf(f).conjugate().transform(new Vector3f(dir));
            float pitch = BodyPose.pitchOf(local);
            a = BodyPose.cameraAngles(f, own == null ? BodyPose.yawOf(local) : steady(BodyPose.yawOf(local), own[0], pitch), pitch);
        }
        if (!Float.isFinite(a[0]) || !Float.isFinite(a[1])) return;
        event.setYaw(a[0]);
        event.setPitch(a[1]);
    }
}