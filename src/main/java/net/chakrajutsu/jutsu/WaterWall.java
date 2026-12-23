package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.network.WaterWallPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Стена воды после слайда по воде (хозяин 23.12): когда слайд кончается, вокруг игрока поднимается кольцо воды. Чем быстрее вошёл в слайд,
 * тем она выше, а чем выше — тем дольше стоит (числа в ServerConfig). За ней прячутся: она заслоняет взгляд и ник, мобы снаружи теряют того,
 * кто внутри. Пройти сквозь неё и бросить кунай можно: это не блоки. Сервер рассылает её всем рядом, рисует client.WaterWallClient.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class WaterWall {
    /** Радиус кольца в блоках. */
    public static final float RADIUS = 1.8f;
    /** С какой дальности её видят (рассылка). */
    private static final double SEEN = 96;

    record Wall(ResourceKey<Level> dim, Vec3 at, float height, long until) {}

    private static final List<Wall> WALLS = new ArrayList<>();
    /** Кто сейчас скользит по воде: самая большая скорость за слайд. */
    private static final Map<UUID, Float> SLIDING = new HashMap<>();

    private WaterWall() {}

    /** Высота стены от скорости входа в слайд (блоков за тик): от waterWallMin до waterWallMax. */
    public static float height(double speed) {
        float f = (float) Mth.clamp((speed - 0.15) / 0.65, 0.0, 1.0);
        return Mth.lerp(f, ServerConfig.waterWallMin(), ServerConfig.waterWallMax());
    }

    /** Сколько тиков стоит стена такой высоты: выше — дольше, от waterWallMinSec до waterWallMaxSec. */
    public static int ticks(float height) {
        float lo = ServerConfig.waterWallMin(), hi = Math.max(lo + 0.01f, ServerConfig.waterWallMax());
        float f = Mth.clamp((height - lo) / (hi - lo), 0f, 1f);
        return Math.round(20 * Mth.lerp(f, ServerConfig.waterWallMinSec(), ServerConfig.waterWallMaxSec()));
    }

    /** Точка внутри кольца стены (по горизонтали ближе радиуса, по высоте — от поверхности до верха). */
    public static boolean inside(Vec3 wall, float height, Vec3 pos) {
        double dx = pos.x - wall.x, dz = pos.z - wall.z;
        return dx * dx + dz * dz < RADIUS * RADIUS && pos.y > wall.y - 1 && pos.y < wall.y + height;
    }

    /** Слайд по воде идёт: запоминаем скорость. */
    static void sliding(ServerPlayer p) {
        float speed = (float) p.getKnownMovement().horizontalDistance();
        SLIDING.merge(p.getUUID(), speed, Math::max);
    }

    /** Слайд кончился (или его не было): если он шёл по воде — поднимаем стену. */
    static void notSliding(ServerPlayer p) {
        Float speed = SLIDING.remove(p.getUUID());
        if (speed == null || !net.chakrajutsu.chakra.ServerConfig.waterWall()) return; // выключено до переделки (хозяин, 0.9.0.1)
        Vec3 at = new Vec3(p.getX(), surfaceY(p), p.getZ());
        raise(p.serverLevel(), at, height(speed));
    }

    private static double surfaceY(ServerPlayer p) {
        double s = net.chakrajutsu.chakra.WaterSurface.at(p.level(), p.getX(), p.getY(), p.getZ());
        return Double.isNaN(s) ? p.getY() : s;
    }

    /** Поднять стену высотой height в точке at (на поверхности воды). */
    public static void raise(ServerLevel level, Vec3 at, float height) {
        int life = ticks(height);
        WALLS.add(new Wall(level.dimension(), at, height, level.getGameTime() + life));
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, SEEN, new WaterWallPayload(at.x, at.y, at.z, height, life));
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.2f, 0.7f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 0.9f, 0.8f);
    }

    /** Стоит ли сейчас в этом мире стена, внутри которой pos. */
    public static boolean hidden(Level level, Vec3 pos) {
        long now = level.getGameTime();
        for (Wall w : WALLS) if (w.dim() == level.dimension() && w.until() > now && inside(w.at(), w.height(), pos)) return true;
        return false;
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || WALLS.isEmpty()) return;
        long now = level.getGameTime();
        WALLS.removeIf(w -> w.dim() == level.dimension() && w.until() <= now);
        for (Wall w : WALLS) {
            if (w.dim() != level.dimension()) continue;
            // Мобы снаружи теряют того, кто за стеной.
            for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(w.at(), w.at()).inflate(32))) {
                LivingEntity target = mob.getTarget();
                if (target != null && inside(w.at(), w.height(), target.position()) && !inside(w.at(), w.height(), mob.position())) mob.setTarget(null);
            }
            // Опадает: брызги по кругу в последние полсекунды.
            if (w.until() - now == 10) {
                for (int i = 0; i < 16; i++) {
                    double a = i * Math.PI * 2 / 16;
                    net.chakrajutsu.effect.Fx.send(level, net.minecraft.core.particles.ParticleTypes.SPLASH, w.at().x + Math.cos(a) * RADIUS, w.at().y + 0.2,
                            w.at().z + Math.sin(a) * RADIUS, 6, 0.1, 0.1, 0.1, 0.1);
                }
                level.playSound(null, w.at().x, w.at().y, w.at().z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.8f, 0.9f);
            }
        }
    }
}
