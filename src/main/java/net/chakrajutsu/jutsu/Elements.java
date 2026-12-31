package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.ModGameRules;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Как стихии действуют друг на друга. Туман — техника воды, поэтому для огня и молнии он то же, что вода:
 * огонь в нём слабее и даёт пар, а молния расходится по воде и туману и бьёт всех, кто в них стоит, — и того, кто её пустил.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class Elements {
    /** Сколько урона остаётся у огня в тумане. */
    private static final float FIRE_IN_MIST = 0.75f;

    /** Пар за тик: клубов с воды под шаром и в тумане; раз в сколько тиков шипит и как громко; с какой высоты жар достаёт воду (блоки). */
    private static final int WATER_PUFFS = 5, MIST_PUFFS = 3, HISS_TICKS = 12;
    /** Тому, кто выдыхает, пар ближе этого к глазам не показываем: иначе он закрывает весь экран. */
    private static final double STEAM_CLEAR_EYES = 3.0;
    private static final float HISS_VOLUME = 0.25f;
    private static final double STEAM_DEPTH = 1.5;

    /** Заряженная вода: радиус (блоки) и время (тики) при минимуме чакры и при максимуме. */
    private static final float ZONE_NEAR = 3f, ZONE_FAR = 6f, ZONE_SHORT = 60f, ZONE_LONG = 100f;
    /** Бьёт раз в столько тиков такой долей урона самого разряда; ноги при этом сводит. */
    private static final int SHOCK_TICKS = 10, CRAMP_TICKS = 15;
    private static final float SHOCK_PART = 0.12f;
    /** Как далеко под точкой удара и над ней ищется вода (блоки). */
    private static final int SURFACE_UP = 2, SURFACE_DOWN = 3;

    private record Zone(ResourceKey<Level> dim, Vec3 center, float radius, long from, long until, float damage, UUID owner) {}

    private static final List<Zone> ZONES = new ArrayList<>();

    // ------------------------------------------------------------------ огонь

    /** Во сколько раз слабее огонь в этом месте. */
    static float fire(ServerLevel level, Vec3 at) {
        return WorldEffects.inMist(level, at) ? FIRE_IN_MIST : 1f;
    }

    /** Огненный шар проходит над водой или сквозь туман: густые клубы пара и тихое шипение. */
    static void steam(ServerLevel level, RandomSource rnd, Vec3 center, double radius, int age) {
        steam(level, rnd, center, radius, age, null);
    }

    static void steam(ServerLevel level, RandomSource rnd, Vec3 center, double radius, int age, Entity source) {
        boolean any = false;
        for (int i = 0; i < WATER_PUFFS + MIST_PUFFS; i++) {
            boolean water = i < WATER_PUFFS;
            Vec3 at = center.add(spread(rnd, water ? radius * 1.3 : radius), water ? radius : spread(rnd, radius), spread(rnd, water ? radius * 1.3 : radius));
            double y = water ? surface(level, at, radius * 2 + STEAM_DEPTH) : WorldEffects.inMist(level, at) ? at.y : Double.NaN;
            if (Double.isNaN(y)) continue;
            any = true;
            double vx = (rnd.nextDouble() - 0.5) * 0.06, vy = 0.05 + 0.07 * rnd.nextDouble(), vz = (rnd.nextDouble() - 0.5) * 0.06;
            Vec3 puff = new Vec3(at.x, y, at.z);
            for (ServerPlayer viewer : level.players()) {
                if (viewer == source && viewer.getEyePosition().distanceToSqr(puff) < STEAM_CLEAR_EYES * STEAM_CLEAR_EYES) continue;
                level.sendParticles(viewer, net.chakrajutsu.effect.ModParticles.STEAM.get(), false, at.x, y, at.z, 0, vx, vy, vz, 1);
            }
        }
        if (any && age % HISS_TICKS == 0) {
            level.playSound(null, center.x, center.y, center.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, HISS_VOLUME, 1.4f);
        }
    }

    /** Поверхность воды под точкой не глубже depth; нет её или мешает блок — NaN. */
    private static double surface(ServerLevel level, Vec3 from, double depth) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(from).mutable();
        if (level.getFluidState(pos).is(FluidTags.WATER)) return Double.NaN; // шар целиком под водой
        while (pos.getY() >= from.y - depth) {
            if (level.getFluidState(pos).is(FluidTags.WATER)) return pos.getY() + 1.05;
            if (level.getBlockState(pos).blocksMotion()) return Double.NaN;
            pos.move(0, -1, 0);
        }
        return Double.NaN;
    }

    private static double spread(RandomSource rnd, double radius) {
        return (rnd.nextDouble() * 2 - 1) * radius;
    }

    // ------------------------------------------------------------------ молния

    /** Разряд ударил сюда: если тут вода или туман, они какое-то время бьют током. power — сила техники 0…1, damage — её урон. */
    static void electrify(ServerLevel level, ServerPlayer owner, Vec3 at, float power, float damage) {
        if (!WorldEffects.inMist(level, at) && !waterAt(level, at)) return;
        long now = level.getGameTime();
        ZONES.add(new Zone(level.dimension(), at, Mth.lerp(power, ZONE_NEAR, ZONE_FAR), now,
                now + Math.round(Mth.lerp(power, ZONE_SHORT, ZONE_LONG)), damage * SHOCK_PART, owner.getUUID()));
    }

    /** Вода у самой точки: разряд останавливается на поверхности, чуть выше неё. */
    private static boolean waterAt(ServerLevel level, Vec3 at) {
        return level.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER)
                || level.getFluidState(BlockPos.containing(at.x, at.y - 0.3, at.z)).is(FluidTags.WATER);
    }

    /** Касается воды (плывёт, стоит в ней или на ней) или стоит в тумане. */
    private static boolean wet(ServerLevel level, Entity e) {
        return e.isInWater() || waterAt(level, e.position()) || WorldEffects.inMist(level, e.position());
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || ZONES.isEmpty()) return;
        long now = level.getGameTime();
        Iterator<Zone> it = ZONES.iterator();
        while (it.hasNext()) {
            Zone z = it.next();
            if (!z.dim.equals(level.dimension())) continue;
            if (now > z.until) {
                it.remove();
                continue;
            }
            sparks(level, z);
            long age = now - z.from;
            if (age > 0 && age % SHOCK_TICKS == 0) shock(level, z);
        }
    }

    private static void shock(ServerLevel level, Zone z) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(z.owner);
        var source = owner == null ? level.damageSources().magic() : level.damageSources().indirectMagic(owner, owner);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(z.center, z.center).inflate(z.radius))) {
            if (!e.isAlive() || e.position().distanceTo(z.center) > z.radius || !wet(level, e)) continue;
            boolean[] hurt = {false};
            ElementPierce.asJutsu(net.chakrajutsu.chakra.Nature.LIGHTNING, () -> hurt[0] = e.hurt(source, z.damage * ModGameRules.damage(level)));
            if (hurt[0]) {
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CRAMP_TICKS, 2, false, false));
            }
        }
        level.playSound(null, z.center.x, z.center.y, z.center.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.2f, 1.8f);
    }

    /** Искры пробегают по поверхности воды и в тумане по всей зоне: видно, куда не надо заходить. */
    private static void sparks(ServerLevel level, Zone z) {
        RandomSource rnd = level.random;
        int n = Math.round(z.radius * 2);
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = Math.sqrt(rnd.nextDouble()) * z.radius;
            double x = z.center.x + Math.cos(a) * r, y0 = z.center.y, zz = z.center.z + Math.sin(a) * r;
            double y = surface(level, x, y0, zz);
            if (Double.isNaN(y)) {
                y = y0 + 0.1 + rnd.nextDouble() * 1.6;
                if (!WorldEffects.inMist(level, new Vec3(x, y, zz))) continue;
            }
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, zz, 2, 0.15, 0.03, 0.15, 0.15);
        }
    }

    /** Высота поверхности воды в этом столбе рядом с y или NaN. */
    private static double surface(ServerLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(x, y + SURFACE_UP, z).mutable();
        for (int i = 0; i <= SURFACE_UP + SURFACE_DOWN; i++, pos.move(0, -1, 0)) {
            var fluid = level.getFluidState(pos);
            if (fluid.is(FluidTags.WATER)) return i == 0 ? Double.NaN : pos.getY() + fluid.getHeight(level, pos) + 0.05;
        }
        return Double.NaN;
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ZONES.clear();
    }

    private Elements() {}
}