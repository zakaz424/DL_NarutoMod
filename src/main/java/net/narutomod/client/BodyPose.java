package net.narutomod.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.narutomod.NarutoMod;
import net.narutomod.network.BodyStatePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Положение тела: хождение по стене и бег ниндзя.
 * <ul>
 *   <li>Стена: персонаж разворачивается горизонтально, ногами на стену. Модель поворачивается на 90° вокруг
 *       оси вдоль стены (ступни касаются стены), камера — вместе с ним: стена становится «полом», мышь водит
 *       взгляд относительно новой ориентации. Переход ~0,25 с. Хитбокс остаётся вертикальным.</li>
 *   <li>Бег ниндзя: при спринте с чакрой в ногах корпус наклонён вперёд, руки отведены назад (руки рисует
 *       HandAnimation). Переход ~0,15 с. Печати и стена главнее бега.</li>
 * </ul>
 * Ориентация на стене — кватернион F(t): поворот на 90°·t вокруг оси up × n (n — нормаль стены наружу),
 * он переводит «верх» в n, а направление «в стену» — в мировой верх. Взгляд игрока хранится в локальных
 * углах (до поворота), мировые yRot/xRot выставляются из F · локальное направление — по ним работают
 * прицел, удары и техники.
 */
@EventBusSubscriber(modid = NarutoMod.MODID, value = Dist.CLIENT)
public final class BodyPose {
    private static final float WALL_TIME = 0.25f, RUN_TIME = 0.15f;
    private static final float LEAN = (float) Math.toRadians(25);

    /** Плавные состояния по игрокам: {стена 0…1, бег 0…1, сторона стены (2D), время последнего кадра}. */
    private static final class Blend {
        float wall, run;
        int side = -1;
        long last;
    }

    private static final Map<Integer, Blend> BLENDS = new HashMap<>();

    // Свой игрок: локальные углы взгляда и прошлое положение мыши.
    private static boolean camActive;
    private static float localYaw, localPitch;
    private static double lastMouseX = Double.NaN, lastMouseY;

    // ------------------------------------------------------------------ математика

    /** Нормаль стены наружу (от стены к игроку). */
    static Vector3f outward(int side2d) {
        Direction d = Direction.from2DDataValue(side2d);
        return new Vector3f(-d.getStepX(), 0, -d.getStepZ());
    }

    /** Поворот тела/камеры на стене, t = 0…1. */
    static Quaternionf frame(int side2d, float t) {
        Vector3f n = outward(side2d);
        Vector3f axis = new Vector3f(0, 1, 0).cross(n).normalize();
        return new Quaternionf().rotationAxis((float) (Math.PI / 2) * t, axis);
    }

    /** Направление взгляда Minecraft по углам (градусы). */
    static Vector3f dir(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new Vector3f((float) (-Math.sin(y) * Math.cos(p)), (float) -Math.sin(p), (float) (Math.cos(y) * Math.cos(p)));
    }

    static float yawOf(Vector3f d) {
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    static float pitchOf(Vector3f d) {
        return (float) Math.toDegrees(Math.asin(Math.max(-1f, Math.min(1f, -d.y / d.length()))));
    }

    /** Ориентация камеры Minecraft для углов (как Camera.setRotation). */
    static Quaternionf camera(float yaw, float pitch) {
        return new Quaternionf().rotationYXZ((float) Math.PI - (float) Math.toRadians(yaw), -(float) Math.toRadians(pitch), 0f);
    }

    /**
     * Камера на стене: {yaw, pitch, roll} в градусах. Мировой поворот камеры = F · камера(локальные углы);
     * yaw/pitch — по её направлению, roll — остаток вокруг оси взгляда (как его применяет ViewportEvent).
     */
    static float[] cameraAngles(Quaternionf f, float localYaw, float localPitch) {
        Quaternionf world = new Quaternionf(f).mul(camera(localYaw, localPitch));
        Vector3f fwd = f.transform(dir(localYaw, localPitch));
        float yaw = yawOf(fwd), pitch = pitchOf(fwd);
        Quaternionf rest = camera(yaw, pitch).conjugate().mul(world);
        Vector3f up = rest.transform(new Vector3f(0, 1, 0));
        float roll = (float) Math.toDegrees(Math.atan2(up.x, up.y));
        return new float[]{yaw, pitch, roll};
    }

    /**
     * Движение по стене: ввод (вперёд/вбок) относительно локального взгляда, повёрнутый на стену.
     * Возвращает мировой вектор длиной до 1 (в плоскости стены).
     */
    static net.minecraft.world.phys.Vec3 wallMove(int side2d, float worldYaw, float worldPitch, float forward, float strafe) {
        Quaternionf f = frame(side2d, 1f);
        Vector3f local = new Quaternionf(f).conjugate().transform(dir(worldYaw, worldPitch));
        double yaw = Math.toRadians(yawOf(local));
        double sin = Math.sin(yaw), cos = Math.cos(yaw);
        Vector3f m = new Vector3f((float) (strafe * cos - forward * sin), 0, (float) (forward * cos + strafe * sin));
        if (m.lengthSquared() > 1f) m.normalize();
        f.transform(m);
        return new net.minecraft.world.phys.Vec3(m.x, m.y, m.z);
    }

    /** Шаги ног на стене: ванильная анимация ходьбы считает только горизонталь — добавляем вертикаль. */
    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (!p.level().isClientSide()) return;
        Blend b = BLENDS.get(p.getId());
        if (b == null || b.side < 0 || b.wall < 0.5f) return;
        double dx = p.getX() - p.xo, dy = p.getY() - p.yo, dz = p.getZ() - p.zo;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        p.walkAnimation.update(Math.min(dist * 4f, 1f), 0.4f);
    }

    // ------------------------------------------------------------------ состояния

    /** Сторона стены (2D) и бег — у своего игрока из клиента, у остальных — с сервера. */
    private static int[] target(Player p) {
        if (p == Minecraft.getInstance().player) {
            int side = ClientMovement.wallSide();
            boolean running = side < 0 ? p.isSprinting() : ClientMovement.wallRunning();
            boolean run = running && ClientState.legs > 1f && HandAnimation.localPose()[0] == 0;
            return new int[]{side, run ? 1 : 0};
        }
        int flags = ClientState.body(p.getId());
        int side = (flags & BodyStatePayload.SIDE_MASK) - 1;
        boolean run = (flags & BodyStatePayload.RUN) != 0 && (side >= 0 || p.isSprinting()) && ClientState.pose(p.getId())[0] == 0;
        return new int[]{side, run ? 1 : 0};
    }

    private static Blend update(Player p) {
        Blend b = BLENDS.computeIfAbsent(p.getId(), k -> new Blend());
        long now = Util.getMillis();
        float dt = b.last == 0 ? 1f : Math.min(0.1f, (now - b.last) / 1000f);
        b.last = now;
        int[] t = target(p);
        if (t[0] >= 0) b.side = t[0];
        b.wall = approach(b.wall, t[0] >= 0 ? 1f : 0f, dt / WALL_TIME);
        b.run = approach(b.run, t[1], dt / RUN_TIME);
        if (b.wall <= 0f && t[0] < 0) b.side = -1;
        return b;
    }

    private static float approach(float v, float target, float step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }

    /**
     * Позиция камеры от первого лица (из миксина Camera): на стене — глаза повёрнутого тела (1,62 от стены),
     * в переходе — плавно от прежних глаз. null — не трогать.
     */
    public static net.minecraft.world.phys.Vec3 cameraEye(net.minecraft.world.entity.Entity e, net.minecraft.world.phys.Vec3 feet,
                                                         net.minecraft.world.phys.Vec3 vanilla) {
        Blend b = BLENDS.get(e.getId());
        if (b == null || b.side < 0 || b.wall <= 0f) return null;
        net.minecraft.world.phys.Vec3 n = net.narutomod.chakra.WallState.out(b.side);
        double eye = net.narutomod.chakra.WallState.EYE, half = net.narutomod.chakra.WallState.HALF;
        net.minecraft.world.phys.Vec3 wallEye, other;
        if (net.narutomod.chakra.WallState.side(e) >= 0) {
            wallEye = feet.add(n.scale(eye));
            other = feet.add(n.scale(half)).add(0, eye - net.narutomod.chakra.WallState.RAISE, 0); // где были глаза стоя
        } else {
            other = vanilla;
            wallEye = feet.add(n.scale(eye - half)).add(0, 0.3, 0); // ступни на стене были выше и ближе к ней
        }
        return other.lerp(wallEye, b.wall);
    }

    /** Насколько игрок в позе бега ниндзя (0…1) — для рук в HandAnimation. */
    static float run(Player p) {
        Blend b = BLENDS.get(p.getId());
        return b == null ? 0f : b.run;
    }

    /** Свой игрок на стене или в переходе — мышь ведёт этот класс, ванильный поворот стоит. */
    static boolean cameraActive() {
        return camActive;
    }

    // ------------------------------------------------------------------ камера

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        Blend b = update(p);
        if (b.side < 0 || b.wall <= 0f) {
            camActive = false;
            lastMouseX = Double.NaN;
            return;
        }
        if (!camActive) {
            // Вход на стену: пока F = I, локальные углы равны мировым — без скачка.
            camActive = true;
            localYaw = p.getYRot();
            localPitch = p.getXRot();
        }
        turnByMouse(mc);
        Quaternionf f = frame(b.side, b.wall);
        Vector3f look = f.transform(dir(localYaw, localPitch));
        float yaw = yawOf(look), pitch = pitchOf(look);
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yRotO = yaw;
        p.xRotO = pitch;
        p.setYHeadRot(yaw);
        p.yHeadRotO = yaw;
        // Без покачивания камеры и раскачки рук на стене: мировой yaw у взгляда «вверх по стене» скачет,
        // ванильная раскачка рук (xBob/yBob) и шаги (bob) давали бы дрожь.
        p.xBob = p.xBobO = pitch;
        p.yBob = p.yBobO = yaw;
        p.bob = p.oBob = 0f;
        if (mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) return; // вид спереди — без крена
        float[] a = cameraAngles(f, localYaw, localPitch);
        event.setYaw(a[0]);
        event.setPitch(a[1]);
        event.setRoll(event.getRoll() + a[2]);
    }

    /** Поворот мышью в локальных углах — как ванильный (чувствительность, инверсия). */
    private static void turnByMouse(Minecraft mc) {
        double x = mc.mouseHandler.xpos(), y = mc.mouseHandler.ypos();
        if (Double.isNaN(lastMouseX) || !mc.mouseHandler.isMouseGrabbed() || SealWheel.active() || mc.screen != null) {
            lastMouseX = x;
            lastMouseY = y;
            return;
        }
        double dx = x - lastMouseX, dy = y - lastMouseY;
        lastMouseX = x;
        lastMouseY = y;
        double s = mc.options.sensitivity().get() * 0.6 + 0.2;
        double k = s * s * s * 8.0 * 0.15;
        if (mc.options.invertYMouse().get()) dy = -dy;
        localYaw += (float) (dx * k);
        localPitch = Math.max(-90f, Math.min(90f, localPitch + (float) (dy * k)));
    }

    // ------------------------------------------------------------------ модель

    /** Что подменили на время отрисовки модели: {yBodyRot, yBodyRotO, yHeadRot, yHeadRotO, xRot, xRotO}. */
    private static final Map<Integer, float[]> SAVED = new HashMap<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPre(RenderPlayerEvent.Pre event) {
        if (event.isCanceled() || !(event.getEntity() instanceof AbstractClientPlayer p)) return;
        Blend b = update(p);
        boolean wall = b.side >= 0 && b.wall > 0f;
        if (!wall && b.run <= 0f) return;
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        SAVED.put(p.getId(), new float[]{p.yBodyRot, p.yBodyRotO, p.yHeadRot, p.yHeadRotO, p.getXRot(), p.xRotO});
        if (wall) {
            Quaternionf f = frame(b.side, b.wall);
            Vector3f n = outward(b.side);
            // Опора — ступни на стене. Пока игрок на стене, его позиция уже там; в переходе опора плавно
            // смещается от прежних ступней (стоя у стены) к ступням на стене.
            float k = 1f - b.wall;
            if (net.narutomod.chakra.WallState.side(p) >= 0) {
                ps.translate(n.x * 0.3f * k, -0.9f * k, n.z * 0.3f * k);
            } else {
                ps.translate(-n.x * 0.3f * b.wall, 0.3f * b.wall, -n.z * 0.3f * b.wall);
            }
            ps.mulPose(f);
            // Тело смотрит по локальному взгляду.
            Vector3f local = new Quaternionf(f).conjugate().transform(dir(p.getYRot(), p.getXRot()));
            float yaw = yawOf(local), pitch = pitchOf(local);
            p.yBodyRot = p.yBodyRotO = yaw;
            p.yHeadRot = p.yHeadRotO = yaw;
            p.setXRot(pitch);
            p.xRotO = pitch;
            if (b.run > 0f) {
                // Бег по стене: тот же наклон вперёд, в повёрнутой системе.
                float yr = (float) Math.toRadians(yaw);
                ps.mulPose(new Quaternionf().rotationAxis(LEAN * b.run, new Vector3f((float) Math.cos(yr), 0, (float) Math.sin(yr))));
            }
        } else {
            // Бег ниндзя: корпус наклонён вперёд по направлению тела.
            float bodyYaw = (float) Math.toRadians(p.yBodyRotO + (p.yBodyRot - p.yBodyRotO) * event.getPartialTick());
            Vector3f axis = new Vector3f((float) Math.cos(bodyYaw), 0, (float) Math.sin(bodyYaw));
            ps.mulPose(new Quaternionf().rotationAxis(LEAN * b.run, axis));
        }
    }

    @SubscribeEvent
    public static void onRenderPost(RenderPlayerEvent.Post event) {
        float[] s = SAVED.remove(event.getEntity().getId());
        if (s == null) return;
        Player p = event.getEntity();
        p.yBodyRot = s[0];
        p.yBodyRotO = s[1];
        p.yHeadRot = s[2];
        p.yHeadRotO = s[3];
        p.setXRot(s[4]);
        p.xRotO = s[5];
        event.getPoseStack().popPose();
    }

    static void reset() {
        BLENDS.clear();
        SAVED.clear();
        camActive = false;
        lastMouseX = Double.NaN;
    }

    private BodyPose() {}
}
