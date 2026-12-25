package net.chakrajutsu.client;

import java.util.ArrayDeque;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.WaterSurface;
import net.chakrajutsu.network.FlashPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Чакра видна в тот миг, когда сработала (хозяин 24.12): щит Собаки, удар по Быку, толчок прыжка, удар Кабана насквозь приходят с сервера
 * (FlashPayload), следы Змеи на стене и воде каждый клиент ставит сам. Рисунок — ChakraShapes.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ChakraFlash {
    private record Live(FlashPayload f, double from, int seed) {
        double life() {
            return switch (f.kind()) {
                case FlashPayload.SHIELD -> ChakraShapes.SHIELD;
                case FlashPayload.OX -> ChakraShapes.OX;
                case FlashPayload.PUSH -> ChakraShapes.PUSH;
                case FlashPayload.WEDGE -> f.power();
                default -> ChakraShapes.PIERCE;
            };
        }
    }

    private record Print(Vec3 at, Vector3f fw, Vector3f n, double from, int seed) {}

    private static final ArrayDeque<Live> FLASHES = new ArrayDeque<>();
    private static final ArrayDeque<Print> PRINTS = new ArrayDeque<>();
    /** Путь каждого по стене или воде с последнего следа. */
    private static final java.util.Map<Integer, double[]> WAYS = new java.util.HashMap<>();
    /** Дальше стольких блоков не рисуем; сколько вспышек и следов живёт одновременно; шаг между следами (блоков). */
    private static final double RANGE = 64, STRIDE = 0.8;
    private static final int MOST = 32, MOST_PRINTS = 96;
    private static int count;

    private ChakraFlash() {}

    private static double now() {
        return Util.getMillis() / 1000.0;
    }

    public static void add(FlashPayload f) {
        if (f.kind() == FlashPayload.PIERCE) FLASHES.removeIf(l -> l.f.kind() == FlashPayload.WEDGE && l.f.entityId() == f.entityId()); // долетел — клин сменяет удар
        if (FLASHES.size() >= MOST) FLASHES.pollFirst();
        FLASHES.addLast(new Live(f, now(), ++count % 1000));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        FLASHES.clear();
        PRINTS.clear();
        WAYS.clear();
    }

    /** Насколько сейчас сдвинут вбок покров Быка: вздрагивает от удара. */
    static float shudder(int id) {
        double s = 0;
        for (Live l : FLASHES) if (l.f.kind() == FlashPayload.OX && l.f.entityId() == id) s += ChakraShapes.shudder(now() - l.from);
        return (float) s;
    }

    /** Кто не оставляет следов: невидимый, наблюдатель и тот, у кого в стойке заряжена Крыса (0.9.0.10; заряды чужой стойки приходят в ShroudPayload). */
    private static boolean hidden(AbstractClientPlayer p) {
        return p.isInvisible() || p.isSpectator() || net.chakrajutsu.jutsu.BodyNature.charged(ClientState.points(p.getId()), net.chakrajutsu.jutsu.HandSeal.RAT)
                || (ClientState.body(p.getId()) & net.chakrajutsu.network.BodyStatePayload.HIDDEN) != 0;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        double t = now();
        FLASHES.removeIf(l -> t - l.from > l.life());
        PRINTS.removeIf(p -> t - p.from > ChakraShapes.PRINT);
        if (mc.isPaused()) return;
        for (AbstractClientPlayer p : mc.level.players()) {
            if (hidden(p) || p.distanceToSqr(mc.player) > RANGE * RANGE) continue;
            int side = BodyPose.side(p);
            Vec3 move = new Vec3(p.getX() - p.xo, p.getY() - p.yo, p.getZ() - p.zo);
            double speed = move.length(), surf = side >= 0 || p.isInWater() ? Double.NaN : WaterSurface.at(mc.level, p.getX(), p.getY(), p.getZ());
            boolean water = !Double.isNaN(surf) && Math.abs(p.getY() - surf) <= 0.3 && p.getPose() != net.minecraft.world.entity.Pose.SLIDING;
            double[] way = WAYS.computeIfAbsent(p.getId(), id -> new double[2]);
            if (side < 0 && !water || speed > 2) {
                way[0] = STRIDE; // первый же шаг оставит след
                continue;
            }
            if (speed < 0.03) continue;
            way[0] += speed;
            if (way[0] < STRIDE * (speed > 0.3 ? 1.8 : 1)) continue;
            way[0] = 0;
            Vector3f n = side >= 0 ? BodyPose.outward(side) : new Vector3f(0, 1, 0);
            Vector3f fw = move.toVector3f();
            fw.fma(-fw.dot(n), n);
            if (fw.length() < 0.01f) continue;
            fw.normalize();
            Vec3 at = new Vec3(p.getX(), water ? surf : p.getY(), p.getZ());
            if (side >= 0) { // точно на грань под ступнями; нет грани — нет и следа
                Vec3 out = new Vec3(n);
                BlockHitResult hit = mc.level.clip(new ClipContext(at.add(out.scale(0.6)), at.add(out.scale(-0.9)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                if (hit.getType() == HitResult.Type.MISS || hit.isInside()) continue;
                at = hit.getLocation();
            }
            Vector3f across = new Vector3f(n).cross(fw).mul((way[1] = 1 - way[1]) > 0 ? 0.15f : -0.15f);
            if (PRINTS.size() >= MOST_PRINTS) PRINTS.pollFirst();
            PRINTS.addLast(new Print(at.add(across.x, across.y, across.z), fw, n, t, ++count % 1000));
        }
        if (mc.level.getGameTime() % 200 == 0) WAYS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        boolean first = mc.options.getCameraType().isFirstPerson(), dash = !first && TargetDash.piercing();
        if (mc.level == null || mc.player == null || FLASHES.isEmpty() && PRINTS.isEmpty() && !dash) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double t = now();
        PixelPen pen = WaterFx.pen(event, new Matrix4f(event.getPoseStack().last().pose()));
        var buffers = mc.renderBuffers().bufferSource();
        pen.vc = buffers.getBuffer(ShieldAura.TYPE);
        for (Print p : PRINTS) ChakraShapes.print(pen, pen.at(p.at.x, p.at.y, p.at.z), p.fw, p.n, t - p.from, p.seed);
        for (Live l : FLASHES) draw(pen, mc, l, t - l.from, partial, first);
        if (dash) wedge(pen, mc.player, mc.player.getDeltaMovement().toVector3f(), 1, t, partial); // свой рывок с Кабаном виден ещё до удара
        buffers.endBatch(ShieldAura.TYPE);
    }

    private static void draw(PixelPen pen, Minecraft mc, Live l, double a, float partial, boolean first) {
        FlashPayload f = l.f;
        Entity e = mc.level.getEntity(f.entityId());
        Vector3f to = new Vector3f(f.dx(), f.dy(), f.dz());
        boolean own = first && e == mc.player;
        switch (f.kind()) {
            case FlashPayload.SHIELD, FlashPayload.OX -> {
                if (e == null) return;
                Vec3 at = e.getPosition(partial);
                Vector3f c = pen.at(at.x + f.x(), at.y + f.y(), at.z + f.z());
                if (c.length() > RANGE) return;
                if (own) { // перед собственными глазами — дальше и бледнее, чтобы не закрывало бой
                    c.fma(0.7f, to);
                    pen.alpha = 0.5;
                }
                if (f.kind() == FlashPayload.SHIELD) ChakraShapes.shield(pen, c, to, a, f.power() <= 0f ? ChakraShapes.BROKEN : f.power() < 0.35f ? ChakraShapes.CRACKED : ChakraShapes.WHOLE, l.seed);
                else if (own) ChakraShapes.burst(pen, c, a, l.seed, 0.42);
                else ChakraShapes.ox(pen, c, pen.at(at.x, at.y + e.getBbHeight() * 0.5, at.z), a, l.seed);
                pen.alpha = 1;
            }
            case FlashPayload.PUSH -> {
                if (pen.at(f.x(), f.y(), f.z()).length() > RANGE) return;
                if (f.dy() > 0f) ChakraShapes.push(pen, f.x(), f.y(), f.z(), a, f.power());
                if (e == null || own) return;
                Vec3 at = e.getPosition(partial);
                float yaw = (e instanceof net.minecraft.world.entity.LivingEntity b ? Mth.rotLerp(partial, b.yBodyRotO, b.yBodyRot) : e.getYRot()) * Mth.DEG_TO_RAD;
                for (int side = -1; side <= 1; side += 2) ChakraShapes.jet(pen, pen.at(at.x + Mth.cos(yaw) * 0.12 * side, at.y, at.z + Mth.sin(yaw) * 0.12 * side), a, f.power(), l.seed + side);
            }
            case FlashPayload.PIERCE -> {
                Vector3f c = pen.at(f.x(), f.y(), f.z());
                if (c.length() > RANGE) return;
                ChakraShapes.pierce(pen, c, to, own ? 0.3 : 2.4, 3.4, a, l.seed);
                if (e != null && !own && a < 0.25) wedge(pen, e, to, 1 - a / 0.25, a, partial);
            }
            case FlashPayload.WEDGE -> { // чужой рывок с Кабаном: клин виден с начала подлёта (0.9.0.10)
                if (e == null || e == mc.player) return;
                Vec3 at = e.getPosition(partial);
                if (pen.at(at.x, at.y, at.z).length() > RANGE) return;
                Vector3f way = new Vector3f((float) (e.getX() - e.xo), (float) (e.getY() - e.yo), (float) (e.getZ() - e.zo));
                if (way.length() < 0.05f) way = to;
                wedge(pen, e, way, 1 - 0.5 * a / Math.max(0.1, f.power()), a, partial);
            }
            default -> {}
        }
    }

    /** Клин перед плечом летящего; развёрнут плоскостью к камере. */
    private static void wedge(PixelPen pen, Entity e, Vector3f way, double power, double t, float partial) {
        if (way.length() < 0.05f) return;
        way = new Vector3f(way).normalize();
        Vec3 at = e.getPosition(partial);
        Vector3f c = pen.at(at.x, at.y + e.getBbHeight() * 0.65, at.z).fma(0.75f, way), side = new Vector3f(way).cross(c);
        if (side.length() < 0.05f) side = new Vector3f(pen.right);
        ChakraShapes.wedge(pen, c, way, side.normalize(), power, t);
    }
}
