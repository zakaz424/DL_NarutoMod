package net.chakrajutsu.client;

import java.util.HashMap;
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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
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

    private static final class Live {
        float radius, reach, chaos;
        int duration;
        /** Начало выдоха, последняя весть и конец выдоха по часам мира; end меньше нуля — ещё дует. */
        long born, heard;
        double end = -1;
        /** Где рот и середина шара: после выдоха остаются на месте. */
        Vec3 mouth, at;
        double r;
        boolean early;
        /** Готовое тело, для какой смены рисунка оно и считается ли следующее. */
        volatile FireShapes.Tape tape;
        volatile boolean busy;
        double beat = -1;
        final Map<Long, Double> floor = new HashMap<>();
    }

    private static final Map<Integer, Live> LIVE = new HashMap<>();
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
            l.floor.clear();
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
                l.early = l.at != null && (Minecraft.useShaderTransparency() || LateAura.behindTranslucent(l.at));
            }
            if (l.at == null || l.r < .05 || l.early != first) continue;
            double size = l.r * 2.2 + 1;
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
        l.at = l.mouth.add(look.scale(FireBreath.distance(r, l.reach, progress)));
        l.r = r * Math.min(1, age * .3);
    }

    private static void draw(VertexConsumer vc, Live l, Camera camera, Vec3 cam, double out, boolean near, double t) {
        Vector3f mouth = l.mouth.subtract(cam).toVector3f(), at = l.at.subtract(cam).toVector3f(), dir = new Vector3f(at).sub(mouth).normalize();
        JutsuShapes.View view = new JutsuShapes.View(new Vector3f(camera.getLeftVector()).negate(), new Vector3f(camera.getUpVector()), new Vector3f(camera.getLookVector()).negate(),
                Double.NaN, cam.x, cam.z);
        double beat = FireShapes.beat(t), r = l.r, chaos = l.chaos;
        if (!l.busy && beat != l.beat) {
            l.beat = beat;
            l.busy = true;
            Vector3f from = new Vector3f(mouth), to = new Vector3f(at);
            WORKER.execute(() -> {
                try {
                    FireShapes.Tape tape = new FireShapes.Tape(from, new Vector3f(to).sub(from).normalize());
                    FireShapes.flame(tape, view, from, to, r, chaos, out, near, t);
                    l.tape = tape;
                } finally {
                    l.busy = false;
                }
            });
        }
        FireShapes.light(vc, view, (x, z) -> floor(l, x, z), cam.y, at, r, out, near);
        FireShapes.Tape tape = l.tape;
        if (tape != null && out < 1) tape.play(vc, mouth, dir);
        FireShapes.embers(vc, view, at, dir, r, Math.max(0, out), t);
    }

    /** Верх пола под шаром в этом столбе блоков; раз за тик на столб. */
    private static double floor(Live l, double x, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        return l.floor.computeIfAbsent(BlockPos.asLong(bx, 0, bz), key -> {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int y = Mth.floor(l.at.y), low = Mth.floor(l.at.y - l.r * 2) - 1; y >= low; y--) {
                pos.set(bx, y, bz);
                VoxelShape shape = world.getBlockState(pos).getCollisionShape(world, pos);
                if (!shape.isEmpty()) return y + shape.max(net.minecraft.core.Direction.Axis.Y);
            }
            return Double.NaN;
        });
    }
}
