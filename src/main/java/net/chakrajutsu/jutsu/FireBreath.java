package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.ModAttachments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Катон: Гокакю — не снаряд. Персонаж выдыхает перед собой (изо рта, по направлению взгляда) поток частиц огня,
 * который за 1–2 с выдоха разрастается в большой огненный шар перед ним. Поворот головы ведёт поток, двигаться можно.
 * Игрок выдувает огонь непрерывно, пока сам не отменит: ЛКМ (шаг 8 механики печатей) или кнопка рассеивания.
 * Поток всё это время идёт изо рта по взгляду и держит шар перед игроком. Прерывается смертью,
 * сменой измерения и выходом из мира. Размер и урон — от влитой чакры и контроля.
 * <ul>
 *   <li>чакра (0…1) — длительность выдоха, размер шара, дальность и урон (всего 6–16);</li>
 *   <li>контроль — лучше: шар крупнее и ровнее; слабый: рваный, разброс направления и размера, непредсказуемо.</li>
 * </ul>
 * Урон и поджог считаются на сервере по объёму шара и потока раз в 10 тиков; горючие блоки поджигаются, блоки не ломаются.
 * Частицы рассылаются всем рядом через sendParticles.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class FireBreath {
    private static final int HIT_INTERVAL = 10;

    private static final class Breath {
        final UUID owner;
        final int duration;
        ServerLevel level;
        final float power, scale, chaos;
        final float totalDamage;
        /** Перелив (Overfill): во сколько раз больше шар. */
        final float grow;
        int age;
        Vec3 lastCenter;
        double lastRadius, lastDistance;
        double jitterX, jitterY, jitterZ;
        /** Туман, который этот шар уже подпалил: выдох один — и время тумана сокращает один раз. */
        final java.util.Set<Object> burntMists = new java.util.HashSet<>();

        Breath(UUID owner, int duration, float power, float scale, float chaos) {
            this.owner = owner;
            this.duration = duration;
            this.power = power;
            this.scale = scale;
            this.chaos = chaos;
            this.totalDamage = (6f + 10f * power) * Overfill.damage();
            this.grow = Overfill.size();
        }
    }

    private static final List<Breath> ACTIVE = new ArrayList<>();

    public static void start(ServerPlayer p, float t) {
        float control = Limbs.effectiveControl(p.getData(ModAttachments.CHAKRA).controlNow(), p.getData(ModAttachments.CAST).concentration);
        float chaos = Mth.clamp((0.35f - control) / 0.35f, 0f, 1f);
        float scale = 0.75f + 0.5f * control;
        RandomSource rnd = p.getRandom();
        // Слабый контроль — сила выходит непредсказуемой.
        t = Mth.clamp(t * (1f + (rnd.nextFloat() - 0.5f) * 0.6f * chaos), 0f, 1f);
        ACTIVE.removeIf(b -> b.owner.equals(p.getUUID()));
        ACTIVE.add(new Breath(p.getUUID(), 20 + Math.round(20 * t), t, scale, chaos));
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.9f, 0.6f);
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.0f + t * 0.5f, 0.7f);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Iterator<Breath> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Breath b = it.next();
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(b.owner);
            if (b.level == null && p != null) b.level = p.serverLevel();
            if (p == null || !p.isAlive() || p.serverLevel() != b.level) {
                if (p != null && p.isAlive()) fizzle(b.level, b, p);
                it.remove();
                continue;
            }
            tick(p, b);
            b.age++;
        }
    }

    private static void tick(ServerPlayer p, Breath b) {
        ServerLevel level = p.serverLevel();
        RandomSource rnd = p.getRandom();
        float progress = Math.min(1f, (b.age + 1) / (float) b.duration);
        boolean exhaling = true; // выдувает, пока не отменит

        // Направление — взгляд; при слабом контроле поток «гуляет».
        b.jitterX = b.jitterX * 0.85 + (rnd.nextDouble() - 0.5) * 0.12 * b.chaos;
        b.jitterY = b.jitterY * 0.85 + (rnd.nextDouble() - 0.5) * 0.12 * b.chaos;
        b.jitterZ = b.jitterZ * 0.85 + (rnd.nextDouble() - 0.5) * 0.12 * b.chaos;
        Vec3 dir = p.getLookAngle().add(b.jitterX, b.jitterY, b.jitterZ).normalize();
        Vec3 mouth = mouth(p, dir);

        // Шар разрастается перед игроком: радиус и дальность растут с выдохом и чакрой.
        double maxRadius = (1.2 + 1.8 * b.power) * b.scale * b.grow;
        double radius = maxRadius * (0.25 + 0.75 * Math.sqrt(progress));
        if (b.chaos > 0) radius *= 1.0 + (rnd.nextDouble() - 0.5) * 0.5 * b.chaos;
        double distance = 1.0 + radius + (1.0 + 2.0 * b.power) * progress;
        Vec3 center = mouth.add(dir.scale(distance));

        b.lastCenter = center;
        b.lastRadius = radius;
        b.lastDistance = distance;
        spawnParticles(level, rnd, b, mouth, dir, center, radius, distance, exhaling);
        Elements.steam(level, rnd, center, radius, b.age);
        WorldEffects.burnMists(level, center, b.burntMists);
        // Двойники «выдыхают» такой же шар туда, куда смотрят сами: он не жжёт и ничего не поджигает.
        for (net.chakrajutsu.entity.CloneEntity clone : net.chakrajutsu.entity.CloneEntity.of(p)) {
            Vec3 way = CloneEcho.look(clone).add(b.jitterX, b.jitterY, b.jitterZ).normalize(), lips = mouth(clone, way);
            Vec3 at = lips.add(way.scale(distance));
            spawnParticles(level, rnd, b, lips, way, at, radius, distance, exhaling);
            Elements.steam(level, rnd, at, radius, b.age);
        }

        if (b.age % 6 == 0) {
            level.playSound(null, center.x, center.y, center.z, SoundEvents.FIRE_AMBIENT, SoundSource.PLAYERS, 1.2f, 0.6f + rnd.nextFloat() * 0.3f);
        }
        if (b.age % HIT_INTERVAL == 0) {
            int hits = Math.max(1, (b.duration + HIT_INTERVAL - 1) / HIT_INTERVAL);
            damage(level, p, b, mouth, dir, center, radius, exhaling ? distance : 0, b.totalDamage / hits * Elements.fire(level, center));
            if (net.chakrajutsu.ModGameRules.griefing(level)) ignite(level, rnd, center, radius);
            WorldEffects.damageWalls(level, center, radius, b.totalDamage / hits);
        }
    }

    private static Vec3 mouth(LivingEntity e, Vec3 dir) {
        return e.getEyePosition().add(0, -0.15, 0).add(dir.scale(0.4));
    }

    private static void spawnParticles(ServerLevel level, RandomSource rnd, Breath b, Vec3 mouth, Vec3 dir, Vec3 center,
                                       double radius, double distance, boolean exhaling) {
        // Поток изо рта к шару (только пока выдыхает): частицы летят вперёд и расходятся конусом.
        int stream = exhaling ? 6 : 0;
        for (int i = 0; i < stream; i++) {
            double f = rnd.nextDouble() * distance;
            double spread = 0.08 + f * 0.12 + b.chaos * 0.2;
            Vec3 at = mouth.add(dir.scale(f));
            double sx = (rnd.nextDouble() - 0.5) * spread, sy = (rnd.nextDouble() - 0.5) * spread, sz = (rnd.nextDouble() - 0.5) * spread;
            // count = 0: скорость задаётся направлением.
            level.sendParticles(net.chakrajutsu.effect.ModParticles.KATON.get(), at.x + sx, at.y + sy, at.z + sz, 0, dir.x, dir.y, dir.z, 0.25 + rnd.nextDouble() * 0.2);
        }
        // Сам шар: кипящая огненная сфера — раскалённая сердцевина и оболочка, языки которой закручены вокруг оси потока.
        // Ровный при хорошем контроле, рваный при слабом.
        Vec3 axis = new Vec3(0, 1, 0).add(dir.scale(0.4)).normalize();
        int shell = (int) (14 + 22 * b.power * b.scale);
        for (int i = 0; i < shell; i++) {
            double h = rnd.nextDouble() * 2 - 1, a = rnd.nextDouble() * Math.PI * 2, s = Math.sqrt(1 - h * h);
            Vec3 n = new Vec3(Math.cos(a) * s, h, Math.sin(a) * s);
            Vec3 swirl = axis.cross(n).scale(0.14 + 0.05 * radius);
            double r = radius * (0.88 + (rnd.nextDouble() - 0.5) * (0.12 + 1.1 * b.chaos));
            level.sendParticles(net.chakrajutsu.effect.ModParticles.KATON.get(), center.x + n.x * r, center.y + n.y * r, center.z + n.z * r, 0,
                    swirl.x + n.x * 0.03, swirl.y + 0.04, swirl.z + n.z * 0.03, 1.0);
        }
        int ball = (int) (8 + 14 * b.power * b.scale);
        for (int i = 0; i < ball; i++) {
            double dx, dy, dz;
            do {
                dx = rnd.nextDouble() * 2 - 1;
                dy = rnd.nextDouble() * 2 - 1;
                dz = rnd.nextDouble() * 2 - 1;
            } while (dx * dx + dy * dy + dz * dz > 1);
            double r = 0.75 * radius * (1.0 + (rnd.nextDouble() - 0.4) * 1.2 * b.chaos);
            double out = 0.02 + 0.1 * b.chaos * rnd.nextDouble();
            level.sendParticles(i % 4 == 0 ? ParticleTypes.FLAME : net.chakrajutsu.effect.ModParticles.KATON.get(),
                    center.x + dx * r, center.y + dy * r, center.z + dz * r, 0, dx, dy, dz, out);
        }
        level.sendParticles(ParticleTypes.LARGE_SMOKE, center.x, center.y + radius * 0.6, center.z, 2, radius * 0.4, 0.2, radius * 0.4, 0.01);
        if (rnd.nextFloat() < 0.3f) {
            level.sendParticles(ParticleTypes.LAVA, center.x, center.y, center.z, 1, radius * 0.4, radius * 0.4, radius * 0.4, 0);
        }
    }

    private static void damage(ServerLevel level, ServerPlayer p, Breath b, Vec3 mouth, Vec3 dir, Vec3 center,
                               double radius, double distance, float amount) {
        AABB area = new AABB(mouth, center).inflate(radius + 0.5);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != p && e.isAlive())) {
            Vec3 c = e.getBoundingBox().getCenter();
            double toCenter = c.distanceTo(center);
            boolean inBall = toCenter <= radius + e.getBbWidth() * 0.5;
            // В потоке: близко к лучу между ртом и шаром.
            Vec3 rel = c.subtract(mouth);
            double along = rel.dot(dir);
            boolean inStream = along > 0 && along < distance && rel.subtract(dir.scale(along)).length() < 0.6 + along * 0.12;
            if (!inBall && !inStream) continue;
            float k = inBall ? (float) (1.0 - 0.4 * Math.min(1.0, toCenter / Math.max(0.1, radius))) : 0.5f;
            float hit = amount * k * net.chakrajutsu.ModGameRules.damage(level);
            ElementPierce.asJutsu(net.chakrajutsu.chakra.Nature.FIRE, () -> e.hurt(level.damageSources().inFire(), hit));
            e.igniteForSeconds(4f + 4f * b.power);
        }
    }

    /** Поджигает горючие блоки в шаре; негорючее не трогает, ничего не ломает. */
    private static void ignite(ServerLevel level, RandomSource rnd, Vec3 center, double radius) {
        int tries = (int) (4 + radius * 3);
        for (int i = 0; i < tries; i++) {
            BlockPos pos = BlockPos.containing(center.x + (rnd.nextDouble() - 0.5) * 2 * radius,
                    center.y + (rnd.nextDouble() - 0.5) * 2 * radius, center.z + (rnd.nextDouble() - 0.5) * 2 * radius);
            if (!level.getBlockState(pos).isAir()) continue;
            boolean nearFlammable = false;
            for (Direction d : Direction.values()) {
                BlockPos n = pos.relative(d);
                BlockState s = level.getBlockState(n);
                if (s.isFlammable(level, n, d.getOpposite())) {
                    nearFlammable = true;
                    break;
                }
            }
            if (nearFlammable && BaseFireBlock.canBePlacedAt(level, pos, Direction.UP)) {
                level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
            }
        }
    }

    public static boolean isActive(ServerPlayer p) {
        for (Breath b : ACTIVE) if (b.owner.equals(p.getUUID())) return true;
        return false;
    }

    /** ЛКМ или кнопка рассеивания: шар распадается. */
    public static void stop(ServerPlayer p) {
        Iterator<Breath> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Breath b = it.next();
            if (!b.owner.equals(p.getUUID())) continue;
            fizzle(p.serverLevel(), b, p);
            it.remove();
        }
    }

    /** Шар распадается облаком дыма и искр. */
    private static void fizzle(ServerLevel level, Breath b, ServerPlayer p) {
        if (b.lastCenter == null) return;
        Vec3 c = b.lastCenter;
        smoke(level, c, b.lastRadius);
        for (net.chakrajutsu.entity.CloneEntity clone : net.chakrajutsu.entity.CloneEntity.of(p)) {
            if (clone.level() != level) continue;
            Vec3 way = CloneEcho.look(clone);
            smoke(level, mouth(clone, way).add(way.scale(b.lastDistance)), b.lastRadius);
        }
        level.playSound(null, c.x, c.y, c.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 0.8f);
    }

    private static void smoke(ServerLevel level, Vec3 c, double r) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 12, r * 0.5, r * 0.5, r * 0.5, 0.03);
        level.sendParticles(net.chakrajutsu.effect.ModParticles.KATON.get(), c.x, c.y, c.z, 26, r * 0.6, r * 0.6, r * 0.6, 0.08);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE.clear();
    }

    private FireBreath() {}
}
