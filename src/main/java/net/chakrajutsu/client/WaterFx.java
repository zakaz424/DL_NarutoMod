package net.chakrajutsu.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.WaterSurface;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Вода из-под ног и от тела (хозяин 24.12). Чем быстрее, тем больше: шаг и бег — брызги; большая скорость — две стены воды по бокам; слайд — волна
 * 3…10 блоков за спиной; влетел в воду — стена языков или круглая корона, она на секунду закрывает обзор; самый быстрый бег (RUSH) — столбы пены
 * блоков в десять, а при резкой остановке они летят дальше вперёд. Только вид: ни урона, ни преграды. Каждый клиент считает сам по движению тех,
 * кого видит. Рисунок — WaterShapes. Волны непрозрачные и рисуются до существ: прячут тех, кто за ними, но не пятна чакры, видимые Птицей сквозь стены.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class WaterFx {
    /** Дальше стольких блоков не считаем; больше стольких блоков за тик — перенос, а не движение. */
    private static final double RANGE = 128, TELEPORT = 8;
    /** Скорости по воде (блоков за тик): заметный шаг, бег, крылья по бокам. */
    private static final double STEP = 0.06, RUN = 0.24, WINGS = 0.5;
    /** Столбы: на воде — с WaterShapes.RUSH два тика подряд, рывком над водой — с FLY; держатся, пока не медленнее KEEP. */
    private static final double FLY = 2.4, KEEP = 1.2;
    /** Влетел в воду быстрее этого вбок или вниз — встаёт стена воды; медленнее — обычный всплеск. */
    private static final double SLAM = 0.7, PLUNGE = 0.95, DIP = 0.3;
    /** Столько живых волн и столбов одновременно; старые уступают место. */
    private static final int MOST_SPIKES = 220, MOST_PLUMES = 48, MOST_SPLASHES = 48;

    /** Непрозрачная вода: пишет глубину. */
    private static final RenderType WAVE = RenderType.create("chakrajutsu_wave", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16,
            false, false, RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE).createCompositeState(false));

    private record Spiked(WaterShapes.Spike s, double from) {}

    private record Plumed(WaterShapes.Plume p, double from) {}

    private record Splashed(double x, double y, double z, double power, double from, int seed) {}

    /** Что было с этим существом тик назад. */
    private static final class Track {
        long tick;
        boolean known, on, in;
        double vx, vy, vz, speed;
        /** Путь с последнего шага, языка волны и столба; весь путь по воде — для ряби крыльев. */
        double step, wave, column, way;
        double wings, wasWings, surf;
        int count, fast;
        boolean rush;
        long limitAt = -100, surgeAt = -100, slamAt = -100;
    }

    private static final Map<Integer, Track> TRACKS = new HashMap<>();
    private static final ArrayDeque<Spiked> SPIKES = new ArrayDeque<>();
    private static final ArrayDeque<Plumed> PLUMES = new ArrayDeque<>();
    private static final ArrayDeque<Splashed> SPLASHES = new ArrayDeque<>();

    private WaterFx() {}

    static boolean on() {
        return ClientConfig.Switch.WATER_SPLASH.on();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static void clear() {
        TRACKS.clear();
        SPIKES.clear();
        PLUMES.clear();
        SPLASHES.clear();
    }

    // ------------------------------------------------------------------ когда

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        if (!on()) {
            if (!TRACKS.isEmpty()) clear();
            return;
        }
        long now = mc.level.getGameTime();
        double t = now / 20.0;
        SPIKES.removeIf(s -> t - s.from > s.s.life() || t < s.from - 1);
        PLUMES.removeIf(p -> t - p.from > p.p.life() || t < p.from - 1);
        SPLASHES.removeIf(s -> t - s.from > WaterShapes.splashLife(s.power) || t < s.from - 1);
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity l) || e instanceof WaterAnimal || e.isSpectator() || e.isPassenger() || e.distanceToSqr(mc.player) > RANGE * RANGE) continue;
            track(mc.level, l, now, t);
        }
        if (now % 40 == 0) TRACKS.values().removeIf(k -> now - k.tick > 5);
    }

    private static void track(ClientLevel level, LivingEntity e, long now, double t) {
        Track k = TRACKS.computeIfAbsent(e.getId(), id -> new Track());
        if (now - k.tick > 2) k.known = false;
        k.tick = now;
        double vx = e.getX() - e.xo, vy = e.getY() - e.yo, vz = e.getZ() - e.zo, speed = Math.sqrt(vx * vx + vz * vz);
        if (speed > TELEPORT || Math.abs(vy) > TELEPORT) {
            k.known = false;
            return;
        }
        boolean in = e.isInWater();
        double surf = in ? Double.NaN : WaterSurface.at(level, e.getX(), e.getY(), e.getZ());
        boolean on = !Double.isNaN(surf) && Math.abs(e.getY() - surf) <= 0.3;
        if (on) k.surf = surf;
        k.wasWings = k.wings;
        if (k.known) {
            if (in && !k.in && !k.on) enter(level, e, k, Math.max(speed, k.speed), Math.min(vy, k.vy), now, t);
            else if (on && !k.on && !k.in && k.vy < -DIP) splash(e.getX(), surf, e.getZ(), Mth.clamp(0.35 + (-k.vy - DIP) * 0.9, 0.35, 1), t, k);
            if (e instanceof Player p) move(level, p, k, on, vx, vz, speed, now, t);
        }
        k.known = true;
        k.in = in;
        k.on = on;
        k.vx = vx;
        k.vy = vy;
        k.vz = vz;
        k.speed = speed;
    }

    /** Тело ушло в воду: быстро вбок — стена языков по пути, быстро вниз — корона, медленно — всплеск. */
    private static void enter(ClientLevel level, LivingEntity e, Track k, double speed, double vy, long now, double t) {
        double top = Double.NaN;
        for (int i = 0; i < 6 && Double.isNaN(top); i++) top = WaterSurface.at(level, e.getX(), e.getY() + 0.21 + i, e.getZ());
        if (Double.isNaN(top)) return; // вошёл в воду сбоку: поверхности рядом нет
        int seed = ++k.count * 31 + e.getId();
        double size = Mth.clamp(e.getBbHeight() / 1.8, 0.4, 1.5);
        boolean along = speed >= SLAM && speed > -vy * 0.7;
        if (now - k.slamAt < 15 || !along && -vy < PLUNGE) {
            if (-vy > DIP || speed > DIP) splash(e.getX(), top, e.getZ(), Mth.clamp(Math.max(-vy, speed) * size, 0.15, 1), t, k);
            return;
        }
        k.slamAt = now;
        if (along) {
            double dx = k.speed > 0.05 ? k.vx / k.speed : 1, dz = k.speed > 0.05 ? k.vz / k.speed : 0, high = Mth.clamp(2.3 + 1.1 * speed, 3, 4.2) * size;
            for (WaterShapes.Spike s : WaterShapes.trail(e.getX() - dx * 0.5, top, e.getZ() - dz * 0.5, dx, dz, Math.min(7, 3 + 2 * speed), high, seed)) add(s, t);
        } else for (WaterShapes.Spike s : WaterShapes.crown(e.getX(), top, e.getZ(), Mth.clamp(2 - vy * 1.4, 3, 5) * size, seed)) add(s, t);
        SPLASHES.addLast(new Splashed(e.getX(), top, e.getZ(), 1, t, seed));
        sound(level, e.getX(), top, e.getZ(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1f, 0.8f);
    }

    /** Игрок на воде: шаги, крылья, слайд, столбы. */
    private static void move(ClientLevel level, Player p, Track k, boolean on, double vx, double vz, double speed, long now, double t) {
        double dx = speed > 1e-3 ? vx / speed : 0, dz = speed > 1e-3 ? vz / speed : 0;
        boolean slide = on && p.getPose() == Pose.SLIDING;
        k.fast = on && !slide && speed >= WaterShapes.RUSH ? k.fast + 1 : 0;
        k.rush = !slide && (k.fast >= 2 || speed >= FLY || k.rush && speed >= KEEP);
        boolean limit = k.rush;
        double want = on && !slide && !limit && speed >= WINGS ? 0.65 + 0.35 * Mth.clamp((speed - WINGS) / 0.6, 0, 1) : 0;
        k.wings += (want - k.wings) * 0.4;
        if (k.wings < 0.03) k.wings = 0;
        k.way += speed;
        if (on && slide) {
            double high = WaterShapes.slideHeight(speed), gap = 0.45 + 0.04 * high;
            if (speed > 0.15) for (k.wave += speed; k.wave >= gap; k.wave -= gap) {
                double back = Math.min(speed, k.wave) + 0.3;
                List<WaterShapes.Spike> made = new ArrayList<>();
                WaterShapes.slide(made, p.getX() - dx * back, k.surf, p.getZ() - dz * back, dx, dz, high, ++k.count);
                for (WaterShapes.Spike s : made) add(s, t);
            }
        } else if (on && !limit && speed >= STEP) {
            double stride = speed < RUN ? 0.85 : speed < WINGS ? 1.5 : 2.4;
            if ((k.step += speed) >= stride && !p.isInvisible()) {
                k.step = 0;
                double side = (++k.count & 1) == 0 ? 0.13 : -0.13;
                splash(p.getX() - dz * side, k.surf, p.getZ() + dx * side, speed < RUN ? 0.06 : 0.36, t, k);
            }
        } else if (!on) k.step = k.wave = 0;

        // Столбы за спиной: и на воде, и пролетая над самой водой.
        double under = on ? k.surf : WaterSurface.at(level, p.getX(), p.getY() - 1, p.getZ());
        if (limit && !Double.isNaN(under) && p.getY() - under < 2) {
            if (now - k.limitAt > 20) sound(level, p.getX(), under, p.getZ(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.4f, 0.55f);
            k.limitAt = now;
            k.surf = under;
            for (k.column += speed; k.column >= COLUMN; k.column -= COLUMN) {
                int sd = ++k.count + p.getId() * 17;
                double back = 0.9 + Math.min(speed, k.column), off = (ChakraPixels.hash(sd, 1) - 0.5) * 2.4, far = back + WaterShapes.columnGap(speed);
                double cx = p.getX() - dx * far - dz * off, cz = p.getZ() - dz * far + dx * off;
                if (WaterSurface.at(level, cx, under + 0.1, cz) == under) add(new WaterShapes.Plume(cx, under, cz, 8 + 3 * ChakraPixels.hash(sd, 2),
                        3.3 + 1.2 * ChakraPixels.hash(sd, 3), 0, 0.45, -dx * 1.4, -dz * 1.4, sd), t);
                for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 2; i++) {
                    int q = sd * 5 + side + i * 2;
                    double b = back + i * COLUMN / 2, ox = -dz * side, oz = dx * side;
                    add(new WaterShapes.Spike(p.getX() - dx * b + ox * 0.6, under, p.getZ() - dz * b + oz * 0.6, ox * 0.8 - dx * 0.5, oz * 0.8 - dz * 0.5,
                            1 + 1.3 * ChakraPixels.hash(q, 1), 1.1, 0, 0.16, 0.25, ox * 1.2, oz * 1.2, q), t);
                }
            }
        }
        // Только что летел на пределе и резко встал: волна летит дальше сама.
        if (now - k.limitAt <= 4 && now - k.surgeAt > 40 && speed < WaterShapes.RUSH * 0.5 && k.speed > 1e-3) {
            k.surgeAt = now;
            double bx = k.vx / k.speed, bz = k.vz / k.speed;
            for (WaterShapes.Plume q : WaterShapes.surge(p.getX(), k.surf, p.getZ(), bx, bz, ++k.count + p.getId()))
                if (WaterSurface.at(level, q.x(), k.surf + 0.1, q.z()) == k.surf) add(q, t); // по суше волна не идёт
            sound(level, p.getX() + bx * 4, k.surf, p.getZ() + bz * 4, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.6f, 0.5f);
            // Своя остановка: волна и правда отталкивает тех, кто впереди (сервер, BrakeWave; 0.9.0.10).
            if (p == Minecraft.getInstance().player) net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                    new net.chakrajutsu.network.MoveBoostPayload(net.chakrajutsu.network.MoveBoostPayload.BRAKE_WAVE, (float) Math.atan2(bz, bx)));
        }
    }

    /** Через сколько блоков пути встаёт новый столб. */
    private static final double COLUMN = 3;

    private static void add(WaterShapes.Spike s, double t) {
        if (SPIKES.size() >= MOST_SPIKES) SPIKES.pollFirst();
        SPIKES.addLast(new Spiked(s, t));
    }

    private static void add(WaterShapes.Plume p, double t) {
        if (PLUMES.size() >= MOST_PLUMES) PLUMES.pollFirst();
        PLUMES.addLast(new Plumed(p, t));
    }

    private static void splash(double x, double y, double z, double power, double t, Track k) {
        if (SPLASHES.size() >= MOST_SPLASHES) SPLASHES.pollFirst();
        SPLASHES.addLast(new Splashed(x, y, z, power, t, ++k.count));
    }

    private static void sound(ClientLevel level, double x, double y, double z, SoundEvent what, float volume, float pitch) {
        level.playLocalSound(x, y, z, what, SoundSource.PLAYERS, volume, pitch, false);
    }

    // ------------------------------------------------------------------ рисование

    static PixelPen pen(RenderLevelStageEvent event, Matrix4f m) {
        Camera cam = event.getCamera();
        Vec3 at = cam.getPosition();
        return new PixelPen(m, at.x, at.y, at.z, new Vector3f(cam.getLeftVector()).negate(), new Vector3f(cam.getUpVector()));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        boolean solid = event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS;
        if (!solid && event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || TRACKS.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double t = (mc.level.getGameTime() + partial) / 20.0;
        // Пока рисуются блоки, поворот камеры ещё не в общей матрице игры: добавляем то, чего в ней нет.
        Matrix4f m = solid ? new Matrix4f(RenderSystem.getModelViewMatrix()).invert().mul(event.getModelViewMatrix()) : new Matrix4f(event.getPoseStack().last().pose());
        PixelPen pen = pen(event, m);
        RenderType type = solid ? WAVE : ShieldAura.TYPE;
        var buffers = mc.renderBuffers().bufferSource();
        if (solid ? SPIKES.isEmpty() && PLUMES.isEmpty() : false) return;
        pen.vc = buffers.getBuffer(type);
        for (Spiked q : SPIKES) {
            WaterShapes.Spike s = q.s;
            if (!event.getFrustum().isVisible(new AABB(s.x() - 3, s.y(), s.z() - 3, s.x() + 3, s.y() + s.h() + 1, s.z() + 3))) continue;
            pen.shade = shade(mc.level, s.x(), s.y(), s.z(), partial);
            double far = pen.at(s.x(), s.y(), s.z()).length();
            if (solid) WaterShapes.spike(pen, s, t - q.from, far < 24 ? 8 : far < 56 ? 4 : 2);
            else if (far < 48) WaterShapes.spray(pen, s, t - q.from);
        }
        for (Plumed q : PLUMES) {
            WaterShapes.Plume p = q.p;
            if (!event.getFrustum().isVisible(new AABB(p.x() - 5, p.y(), p.z() - 5, p.x() + 5, p.y() + p.top() + 3, p.z() + 5))) continue;
            pen.shade = shade(mc.level, p.x(), p.y(), p.z(), partial);
            double far = pen.at(p.x(), p.y(), p.z()).length();
            if (solid) WaterShapes.plume(pen, p, t - q.from, far < 24 ? 8 : far < 56 ? 4 : 2);
            else if (far < 64) WaterShapes.plumeSpray(pen, p, t - q.from);
        }
        if (!solid) {
            for (Splashed s : SPLASHES) {
                double far = pen.at(s.x, s.y, s.z).length();
                if (far > 64) continue;
                pen.shade = shade(mc.level, s.x, s.y, s.z, partial);
                WaterShapes.splash(pen, s.x, s.y, s.z, t - s.from, s.power, s.seed, far > 20);
            }
            for (var e : TRACKS.entrySet()) {
                Track k = e.getValue();
                double power = Mth.lerp(partial, k.wasWings, k.wings);
                Entity p = power > 0.03 ? mc.level.getEntity(e.getKey()) : null;
                if (p == null || p.isInvisible() || k.speed < 1e-3) continue;
                Vec3 at = p.getPosition(partial);
                if (pen.at(at.x, k.surf, at.z).length() > 64) continue;
                pen.shade = shade(mc.level, at.x, k.surf, at.z, partial);
                WaterShapes.wings(pen, at.x, k.surf, at.z, k.vx / k.speed, k.vz / k.speed, k.way - k.speed * (1 - partial), t, k.speed * 20, power);
            }
        }
        buffers.endBatch(type);
    }

    /** Насколько светло у воды: ночью белая пена не светится сама. */
    private static double shade(ClientLevel level, double x, double y, double z, float partial) {
        BlockPos at = BlockPos.containing(x, y + 0.5, z);
        float light = Math.max(level.getBrightness(LightLayer.SKY, at) / 15f * level.getSkyDarken(partial), level.getBrightness(LightLayer.BLOCK, at) / 15f);
        return 0.3 + 0.7 * Mth.clamp(light, 0f, 1f);
    }
}
