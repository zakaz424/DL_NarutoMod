package net.chakrajutsu.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.FireBreath;
import net.chakrajutsu.network.FireBreathPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

/**
 * Великий огненный шар у всех, кто рядом (рисунок — FireShapes). Сервер говорит, кто дует, какой будет шар и сколько уже длится выдох; место каждый кадр
 * берётся от взгляда самого персонажа, поэтому шар идёт за головой без рывков. Тело огня считается на своём потоке 18 раз в секунду (столько раз меняется
 * рисунок), а кадр только ставит готовое на место: игра не ждёт.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class FireFx {
    /** Распад, тики; сколько тиков без вестей от сервера шар ещё живёт; дальше стольких блоков не рисуем. */
    private static final double FADE = 12;
    private static final int SILENCE = 20, SEEN = 160;
    /** Пол снимаем не дальше стольких блоков от середины шара. */
    private static final int WIDE = 18;
    /** На сколько (в радианах) может повернуться взгляд, пока тело огня не пересчитано. */
    private static final double TURN = .04;

    private static final class Live {
        float radius, reach, chaos;
        int duration;
        /** Начало выдоха, последняя весть и конец выдоха по часам мира; end меньше нуля — ещё дует. */
        long born, heard;
        double end = -1;
        /** Где рот и середина шара: после выдоха остаются на месте. */
        Vec3 mouth, at;
        double r;
        /** Насколько растекается по земле; сколько до преграды сейчас показываем и когда это считали: сдвигается плавно, без рывков на ступеньках. */
        double full, hit = -1, moved;
        boolean early;
        /** Готовое тело, для какой смены рисунка оно и считается ли следующее. */
        volatile Drawn drawn;
        volatile boolean busy;
        double beat = -1;
        /** Куда смотрел огонь, когда его считали в последний раз. */
        Vector3f aim = new Vector3f();
        /** Верх пола вокруг огня; снимается заново с каждой сменой рисунка. */
        Ground ground;
        /** Где огонь был раньше, от свежего к старому: по нему рисуется след и догорает земля. */
        final ArrayDeque<Was> past = new ArrayDeque<>();
    }

    /** Готовый рисунок: огонь поворачивается за головой, а след и огонь на земле остаются в мире; cam — где была камера. */
    private record Drawn(FireShapes.Tape fire, FireShapes.Tape wake, Vec3 cam) {}

    private record Was(Vec3 mouth, Vec3 at, double r, double full, double t) {}

    /** Снимок пола столбами блоков: рисунок считается на своём потоке, а мир трогать можно только с главного. */
    private record Ground(int x0, int z0, int wide, int deep, double[] top) implements FireShapes.Floor {
        @Override
        public double at(double x, double z) {
            int i = Mth.floor(x) - x0, j = Mth.floor(z) - z0;
            return i < 0 || j < 0 || i >= wide || j >= deep ? Double.NaN : top[j * wide + i];
        }
    }

    private static final Map<Integer, Live> LIVE = new HashMap<>();

    /** Дует ли он сейчас: по этому тело держит руку у рта (BreathPose). */
    static boolean blows(int id) { Live l = LIVE.get(id); return l != null && l.end < 0; }
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Chakra & Jutsu fire");
        t.setDaemon(true);
        return t;
    });
    private static ClientLevel world;

    private FireFx() {}

    public static void set(FireBreathPayload m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        Live l = LIVE.get(m.entityId());
        if (m.duration() <= 0) {
            if (l != null && l.end < 0) l.end = now;
            return;
        }
        // Кончился или уже начат новый выдох: шар растёт заново.
        if (l == null || l.end >= 0 || now - m.age() > l.born + 10) {
            l = new Live();
            l.born = now - m.age();
            LIVE.put(m.entityId(), l);
        }
        l.radius = m.radius();
        l.reach = m.reach();
        l.chaos = m.chaos();
        l.duration = m.duration();
        l.heard = now;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        LIVE.clear();
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            LIVE.clear();
            world = mc.level;
        }
        if (LIVE.isEmpty() || mc.isPaused()) return;
        long now = world.getGameTime();
        LIVE.values().removeIf(l -> l.end >= 0 && (now - l.end > FADE || l.at == null));
        LIVE.forEach((id, l) -> {
            if (l.end < 0 && (now - l.heard > SILENCE || !(world.getEntity(id) instanceof LivingEntity e) || !e.isAlive())) l.end = now;
        });
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        boolean first = event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (LIVE.isEmpty() || !first && event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level != world) return;
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = mc.level.getGameTime() + partial;
        for (Map.Entry<Integer, Live> entry : LIVE.entrySet()) {
            Live l = entry.getValue();
            LivingEntity e = mc.level.getEntity(entry.getKey()) instanceof LivingEntity x ? x : null;
            boolean near = e != null && e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            if (first) {
                place(l, e, time, partial, near ? cam : null);
                // Та же развилка, что у чакры на теле (LateAura): обычно рисуем после облаков, а за водой и стеклом — до них.
                l.early = l.at != null && (Minecraft.useShaderTransparency() || LateAura.behindTranslucent(l.at.add(0, .4, 0))); // выше глади: шар на воде сам лежит в её блоке
            }
            if (l.at == null || l.r < .05 || l.early != first) continue;
            double size = l.full * 2.6 + 1;
            if (cam.distanceToSqr(l.at) > SEEN * SEEN || !event.getFrustum().isVisible(new AABB(l.mouth, l.at).inflate(size))) continue;
            draw(first ? mc.renderBuffers().bufferSource().getBuffer(ShieldAura.AURA) : BUFFERS.getBuffer(ShieldAura.AURA), l, camera, cam,
                    l.end < 0 ? -1 : Mth.clamp((time - l.end) / FADE, 0, 1), near, ShieldAura.clock(entry.getKey()));
        }
        if (!first) BUFFERS.endBatch();
    }

    /**
     * Рот, середина и радиус шара сейчас: те же формулы, что у сервера, только плавно между тиками. eye — свои глаза от первого лица, иначе null:
     * рот ниже глаз, и вблизи потоки шли бы на экране снизу вверх. Поэтому свой огонь выходит прямо из-под прицела и расходится во все стороны поровну.
     */
    private static void place(Live l, LivingEntity e, double time, float partial, Vec3 eye) {
        if (l.end >= 0 || e == null) return;
        double age = Math.max(0, time - l.born), progress = Math.min(1, age / l.duration);
        Vec3 look = e.getViewVector(partial);
        l.mouth = eye != null ? eye.add(look.scale(0.4)) : FireBreath.mouth(e.getEyePosition(partial), look);
        double r = FireBreath.radius(l.radius, progress);
        l.full = r * Math.min(1, age * .3);
        // Упёрся в землю, воду, ступеньку или стену: шар разбивается о неё, а не прячется внутрь. Это только рисунок, урон считает сервер.
        double far = FireBreath.distance(r, l.reach, progress);
        Vec3 end = l.mouth.add(look.scale(far));
        HitResult wall = e.level().clip(new ClipContext(l.mouth, end, ClipContext.Block.COLLIDER, e.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) ? ClipContext.Fluid.NONE : ClipContext.Fluid.WATER, e));
        double hit = wall.getType() == HitResult.Type.MISS ? far : Math.max(.3, wall.getLocation().distanceTo(l.mouth) - .05);
        l.hit = l.hit < 0 ? hit : Math.min(far, hit + (l.hit - hit) * Math.exp(-Math.max(0, time - l.moved) * .7));
        l.moved = time;
        l.at = l.mouth.add(look.scale(l.hit));
        boolean blocked = l.hit < far;
        l.r = blocked ? FireShapes.burst(l.full, l.hit) : l.full;
        if (blocked) l.full = FireShapes.spill(l.full, l.hit);
    }

    private static void draw(VertexConsumer vc, Live l, Camera camera, Vec3 cam, double out, boolean near, double t) {
        Vector3f mouth = l.mouth.subtract(cam).toVector3f(), at = l.at.subtract(cam).toVector3f(), dir = new Vector3f(at).sub(mouth).normalize();
        JutsuShapes.View view = new JutsuShapes.View(new Vector3f(camera.getLeftVector()).negate(), new Vector3f(camera.getUpVector()), new Vector3f(camera.getLookVector()).negate(),
                Double.NaN, cam.x, cam.z);
        double beat = FireShapes.beat(t), r = l.r, chaos = l.chaos;
        // На быстром повороте считаем чаще, чем сменяется рисунок: чем свежее тело, тем меньше его приходится сдвигать.
        if (!l.busy && (beat != l.beat || l.aim.distanceSquared(dir) > TURN * TURN)) {
            boolean next = beat != l.beat;
            l.beat = beat;
            l.aim.set(dir);
            l.busy = true;
            while (!l.past.isEmpty() && (t - l.past.peekLast().t > FireShapes.SCORCH || l.past.peekFirst().t > t)) l.past.pollLast();
            List<FireShapes.Pose> past = new ArrayList<>();
            for (Was w : l.past) past.add(new FireShapes.Pose(w.mouth.subtract(cam).toVector3f(), w.at.subtract(cam).toVector3f(), w.r, w.full, t - w.t));
            Ground ground = l.ground = ground(l);
            if (next) l.past.addFirst(new Was(l.mouth, l.at, r, l.full, t));
            double full = l.full;
            Vector3f from = new Vector3f(mouth), to = new Vector3f(at);
            WORKER.execute(() -> {
                try {
                    FireShapes.Tape fire = new FireShapes.Tape(from, new Vector3f(to).sub(from).normalize()), wake = new FireShapes.Tape(new Vector3f(), new Vector3f(0, 0, 1));
                    FireShapes.wake(wake, view, ground, cam.y, from, to, r, full, past, out, near, t);
                    FireShapes.flame(fire, view, ground, cam.y, from, to, r, chaos, out, near, t);
                    l.drawn = new Drawn(fire, wake, cam);
                } finally {
                    l.busy = false;
                }
            });
        }
        FireShapes.light(vc, view, l.ground, cam.y, at, r, out, near);
        Drawn drawn = l.drawn;
        if (drawn != null && out < 1) {
            drawn.wake.stay(vc, drawn.cam.subtract(cam).toVector3f());
            drawn.fire.play(vc, mouth, dir, near);
        }
        FireShapes.embers(vc, view, at, dir, r, Math.max(0, out), t);
    }

    /** Пол вокруг огня и там, где он только что был. */
    private static Ground ground(Live l) {
        AABB box = new AABB(l.mouth, l.at).inflate(.5).minmax(AABB.ofSize(l.at, l.full * 4.6, 1, l.full * 4.6));
        for (Was w : l.past) box = box.minmax(AABB.ofSize(w.at, w.full * 4, 1, w.full * 4));
        int x0 = Math.max(Mth.floor(box.minX), Mth.floor(l.at.x) - WIDE), z0 = Math.max(Mth.floor(box.minZ), Mth.floor(l.at.z) - WIDE);
        int wide = Math.min(Mth.floor(box.maxX), Mth.floor(l.at.x) + WIDE) - x0 + 1, deep = Math.min(Mth.floor(box.maxZ), Mth.floor(l.at.z) + WIDE) - z0 + 1;
        int high = Mth.floor(Math.max(l.mouth.y, l.at.y)), low = Mth.floor(Math.min(l.mouth.y - 2, l.at.y) - l.full * 1.5) - 1;
        double[] top = new double[wide * deep];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int j = 0; j < deep; j++) for (int i = 0; i < wide; i++) top[j * wide + i] = top(pos, x0 + i, z0 + j, high, low);
        return new Ground(x0, z0, wide, deep, top);
    }

    /** Верх пола в столбе; стена выше рта и пустота — не пол (NaN). */
    private static double top(BlockPos.MutableBlockPos pos, int x, int z, int high, int low) {
        for (int y = high; y >= low; y--) {
            BlockState state = world.getBlockState(pos.set(x, y, z));
            if (state.isAir()) continue;
            VoxelShape shape = state.getCollisionShape(world, pos);
            // Огонь стелется и по воде.
            double up = !shape.isEmpty() ? shape.max(Direction.Axis.Y) : state.getFluidState().isEmpty() ? 0 : state.getFluidState().getHeight(world, pos);
            if (up > 0) return y == high && !world.getBlockState(pos.set(x, y + 1, z)).isAir() ? Double.NaN : y + up;
        }
        return Double.NaN;
    }
}
