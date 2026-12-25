package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Техники рангом выше (0.9.1). Хозяин 25.12: «эффективность условного огненного испепеления выше, чем столько же чакры в огненном шаре».
 * Поэтому урон на единицу чакры у них выше, чем у перелитой техники ранга ниже, и бьют они по площади.
 * <ul>
 *   <li>Великое огненное уничтожение (Катон: Гока Мэккяку): стена огня шириной 9–15 блоков и высотой 3–4 катится вперёд на 14–22 блока;
 *       каждого, кого накрыла, жжёт за всё время до 30–90 урона, поджигает траву и дерево.</li>
 *   <li>Водяной дракон (Суитон: Суирюдан): поток воды змеёй летит по взгляду и доворачивает к цели под прицелом; попал — 20–45 урона
 *       и сильный отброс, по пути тушит огонь. Дальность 20–32.</li>
 * </ul>
 * Вид временный, из частиц (огонь мода, брызги, пузыри); красивый рисунок — у художника (fx-jutsu-0.9.1).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class GreatJutsu {
    // ------------------------------------------------------------ числа
    /** Огонь: ширина, высота, путь (блоки) и урон каждому за всё время — при минимуме и максимуме чакры. */
    static final float FIRE_WIDTH_MIN = 9f, FIRE_WIDTH_MAX = 15f, FIRE_HEIGHT_MIN = 3f, FIRE_HEIGHT_MAX = 4f;
    static final float FIRE_REACH_MIN = 14f, FIRE_REACH_MAX = 22f, FIRE_DAMAGE_MIN = 30f, FIRE_DAMAGE_MAX = 90f;
    /** Скорость стены (блоков за тик) и как часто она жжёт. */
    static final float FIRE_SPEED = 0.55f;
    static final int FIRE_HIT_EVERY = 5;
    /** Вода: урон попадания, дальность, скорость (блоков за тик), радиус головы, отброс. */
    static final float DRAGON_DAMAGE_MIN = 20f, DRAGON_DAMAGE_MAX = 45f, DRAGON_REACH_MIN = 20f, DRAGON_REACH_MAX = 32f;
    static final float DRAGON_SPEED = 0.9f, DRAGON_RADIUS = 1.2f, DRAGON_KNOCK = 1.6f, DRAGON_TURN = 0.18f;

    /** Урон каждому от стены огня: power 0…1, size и damage — множители перелива. */
    public static float fireDamage(float power) {
        return Mth.lerp(power, FIRE_DAMAGE_MIN, FIRE_DAMAGE_MAX) * Overfill.damage();
    }

    public static float dragonDamage(float power) {
        return Mth.lerp(power, DRAGON_DAMAGE_MIN, DRAGON_DAMAGE_MAX) * Overfill.damage();
    }

    // ------------------------------------------------------------ огонь
    private static final class Wave {
        final UUID owner;
        final ServerLevel level;
        final Vec3 start, dir, side;
        final float width, height, reach, damage;
        final Map<Integer, Float> dealt = new HashMap<>();
        int age;

        Wave(ServerPlayer p, float power, float control) {
            owner = p.getUUID();
            level = p.serverLevel();
            Vec3 look = p.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0, look.z);
            dir = flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, p.getYRot()) : flat.normalize();
            side = new Vec3(-dir.z, 0, dir.x);
            start = p.position().add(dir.scale(1.5));
            float size = Overfill.size();
            width = Mth.lerp(power, FIRE_WIDTH_MIN, FIRE_WIDTH_MAX) * size * (0.85f + 0.15f * control);
            height = Mth.lerp(power, FIRE_HEIGHT_MIN, FIRE_HEIGHT_MAX) * Math.min(1.6f, size);
            reach = Mth.lerp(power, FIRE_REACH_MIN, FIRE_REACH_MAX) * size;
            damage = fireDamage(power) * net.chakrajutsu.ModGameRules.damage(level);
        }

        float front() { return Math.min(reach, age * FIRE_SPEED); }
        /** Ширина растёт по ходу: от ладоней веером. */
        float span() { return width * Math.min(1f, 0.35f + 0.65f * front() / Math.max(1f, reach * 0.5f)); }
        int life() { return Mth.ceil(reach / FIRE_SPEED) + 10; }
    }

    private static final List<Wave> WAVES = new ArrayList<>();

    public static void fireAnnihilation(ServerPlayer p, float t) {
        float control = Limbs.effectiveControl(p.getData(ModAttachments.CHAKRA).controlNow(), p.getData(ModAttachments.CAST).concentration);
        WAVES.removeIf(w -> w.owner.equals(p.getUUID()));
        WAVES.add(new Wave(p, t, Mth.clamp(control, 0f, 1f)));
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.4f, 0.45f);
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.4f, 0.5f);
    }

    private static void tick(Wave w) {
        ServerLevel level = w.level;
        var rnd = level.random;
        float front = w.front(), span = w.span();
        Vec3 at = w.start.add(w.dir.scale(front));
        // Стена: фронт из языков пламени по всей ширине и высоте, за ним — догорающая полоса.
        int n = (int) Math.min(90, 10 + span * w.height * 1.2f);
        for (int i = 0; i < n; i++) {
            double s = (rnd.nextDouble() - 0.5) * span, h = rnd.nextDouble() * w.height, back = rnd.nextDouble() * 1.6;
            Vec3 q = at.add(w.side.scale(s)).add(w.dir.scale(-back)).add(0, h, 0);
            level.sendParticles(net.chakrajutsu.effect.ModParticles.KATON.get(), q.x, q.y, q.z, 0, w.dir.x, 0.25, w.dir.z, 0.18 + rnd.nextDouble() * 0.12);
        }
        for (int i = 0; i < n / 4; i++) {
            double s = (rnd.nextDouble() - 0.5) * span, back = 1.5 + rnd.nextDouble() * Math.min(front, 5);
            Vec3 q = at.add(w.side.scale(s)).add(w.dir.scale(-back));
            level.sendParticles(i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME, q.x, q.y + 0.2, q.z, 0, 0, 0.6, 0, 0.05);
        }
        if (w.age % 6 == 0) level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_AMBIENT, SoundSource.PLAYERS, 2f, 0.5f + rnd.nextFloat() * 0.2f);
        if (w.age % FIRE_HIT_EVERY == 0) {
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(w.owner);
            float each = w.damage * 0.5f; // фронт проходит через стоящего за ~9 тиков: два ожога по половине — весь урон, не больше
            AABB box = new AABB(at, at).inflate(Math.max(1, span / 2 + 1), 0, Math.max(1, span / 2 + 1)).expandTowards(0, w.height, 0).inflate(0, 0.5, 0);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.getUUID().equals(w.owner))) {
                Vec3 rel = e.position().subtract(w.start);
                double along = rel.dot(w.dir), across = Math.abs(rel.dot(w.side));
                if (along < front - 4 || along > front + 1 || across > span / 2 + e.getBbWidth()) continue;
                float done = w.dealt.getOrDefault(e.getId(), 0f), hit = Math.min(each, w.damage - done);
                if (hit <= 0.01f) continue;
                w.dealt.put(e.getId(), done + hit);
                float k = hit * Elements.fire(level, e.position());
                ElementPierce.asJutsu(Nature.FIRE, () -> e.hurt(level.damageSources().inFire(), k));
                e.igniteForSeconds(6f);
            }
            if (net.chakrajutsu.ModGameRules.griefing(level)) ignite(level, at, w.side, span);
            WorldEffects.damageWalls(level, at.add(0, w.height / 2, 0), span / 2, each);
        }
    }

    /** Поджигает горючее вдоль фронта; ничего не ломает. */
    private static void ignite(ServerLevel level, Vec3 at, Vec3 side, float span) {
        var rnd = level.random;
        for (int i = 0; i < 4; i++) {
            BlockPos pos = BlockPos.containing(at.add(side.scale((rnd.nextDouble() - 0.5) * span)));
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos q = pos.above(dy);
                if (!level.getBlockState(q).isAir()) continue;
                boolean near = false;
                for (Direction d : Direction.values()) if (level.getBlockState(q.relative(d)).isFlammable(level, q.relative(d), d.getOpposite())) { near = true; break; }
                if (near && BaseFireBlock.canBePlacedAt(level, q, Direction.UP)) { level.setBlockAndUpdate(q, BaseFireBlock.getState(level, q)); break; }
            }
        }
    }

    // ------------------------------------------------------------ вода
    private static final class Dragon {
        final UUID owner;
        final ServerLevel level;
        final float reach, damage, radius;
        final List<Vec3> body = new ArrayList<>();
        Vec3 head, dir;
        float flown;
        int target = -1;

        Dragon(ServerPlayer p, float power) {
            owner = p.getUUID();
            level = p.serverLevel();
            float size = Overfill.size();
            reach = Mth.lerp(power, DRAGON_REACH_MIN, DRAGON_REACH_MAX) * size;
            radius = DRAGON_RADIUS * size;
            damage = dragonDamage(power) * net.chakrajutsu.ModGameRules.damage(level);
            dir = p.getLookAngle();
            head = p.getEyePosition().add(dir.scale(1.5));
            LivingEntity t = Targeting.aimed(p, reach);
            if (t != null && !WorldEffects.hidden(p, t)) target = t.getId();
        }
    }

    private static final List<Dragon> DRAGONS = new ArrayList<>();
    private static final net.minecraft.core.particles.DustParticleOptions WATER_DEEP = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.16f, 0.42f, 0.85f), 2.2f),
            WATER_LIGHT = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.65f, 0.85f, 1f), 1.6f);

    public static void waterDragon(ServerPlayer p, float t) {
        DRAGONS.add(new Dragon(p, t));
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.6f, 0.6f);
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.ELDER_GUARDIAN_AMBIENT, SoundSource.PLAYERS, 0.5f, 1.6f);
    }

    /** true — дракон кончился. */
    private static boolean tick(Dragon d) {
        ServerLevel level = d.level;
        var rnd = level.random;
        if (d.target >= 0 && level.getEntity(d.target) instanceof LivingEntity t && t.isAlive()) {
            Vec3 want = t.getBoundingBox().getCenter().subtract(d.head).normalize();
            d.dir = d.dir.add(want.subtract(d.dir).scale(DRAGON_TURN)).normalize();
        }
        // Змеится: голова качается поперёк пути.
        Vec3 side = d.dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 wave = side.scale(Math.sin(d.flown * 0.6) * 0.25);
        Vec3 next = d.head.add(d.dir.scale(DRAGON_SPEED)).add(wave.scale(0.3));
        var clip = level.clip(new net.minecraft.world.level.ClipContext(d.head, next, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        boolean wall = clip.getType() != net.minecraft.world.phys.HitResult.Type.MISS;
        d.head = wall ? clip.getLocation() : next;
        d.flown += DRAGON_SPEED;
        d.body.add(0, d.head);
        if (d.body.size() > 14) d.body.remove(d.body.size() - 1);
        for (int i = 0; i < d.body.size(); i++) {
            Vec3 q = d.body.get(i);
            double r = d.radius * (1 - i / 18.0);
            int k = i == 0 ? 10 : 3;
            for (int m = 0; m < k; m++) {
                double ox = (rnd.nextDouble() - 0.5) * r * 2, oy = (rnd.nextDouble() - 0.5) * r * 2, oz = (rnd.nextDouble() - 0.5) * r * 2;
                level.sendParticles(m % 3 == 0 ? ParticleTypes.BUBBLE_POP : ParticleTypes.SPLASH, q.x + ox, q.y + oy, q.z + oz, 0, d.dir.x, d.dir.y, d.dir.z, 0.2);
            }
            if (i % 4 == 0) level.sendParticles(ParticleTypes.FALLING_WATER, q.x, q.y, q.z, 2, r * 0.5, r * 0.5, r * 0.5, 0);
            // Тело дракона — плотная синяя вода (временный вид, пока художник не нарисует свой).
            int dense = i == 0 ? 26 : 12;
            for (int m = 0; m < dense; m++) {
                double hh = rnd.nextDouble() * 2 - 1, aa = rnd.nextDouble() * Math.PI * 2, ss = Math.sqrt(1 - hh * hh), rr = r * Math.cbrt(rnd.nextDouble());
                level.sendParticles(m % 3 == 0 ? WATER_LIGHT : WATER_DEEP, q.x + Math.cos(aa) * ss * rr, q.y + hh * rr, q.z + Math.sin(aa) * ss * rr, 1, 0, 0, 0, 0);
            }
        }
        douse(level, d.head, d.radius + 0.5);
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(d.owner);
        AABB box = new AABB(d.head, d.head).inflate(d.radius + 0.3);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.getUUID().equals(d.owner))) {
            burst(level, d);
            float dmg = d.damage;
            ElementPierce.asJutsu(Nature.WATER, () -> e.hurt(owner != null ? level.damageSources().indirectMagic(owner, owner) : level.damageSources().drown(), dmg));
            e.clearFire();
            e.knockback(DRAGON_KNOCK * Math.min(2f, Overfill.size()), -d.dir.x, -d.dir.z);
            e.hurtMarked = true;
            return true;
        }
        if (wall || d.flown >= d.reach) {
            burst(level, d);
            return true;
        }
        return false;
    }

    private static void burst(ServerLevel level, Dragon d) {
        level.sendParticles(ParticleTypes.SPLASH, d.head.x, d.head.y, d.head.z, 60, d.radius, d.radius, d.radius, 0.3);
        level.sendParticles(ParticleTypes.BUBBLE_POP, d.head.x, d.head.y, d.head.z, 30, d.radius, d.radius, d.radius, 0.1);
        level.playSound(null, d.head.x, d.head.y, d.head.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 2f, 0.7f);
        douse(level, d.head, d.radius + 1.5);
    }

    /** Тушит огонь вокруг. */
    private static void douse(ServerLevel level, Vec3 at, double r) {
        BlockPos c = BlockPos.containing(at);
        int n = Mth.ceil(r);
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-n, -n, -n), c.offset(n, n, n)))
            if (level.getBlockState(q).is(BlockTags.FIRE)) level.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
    }

    // ------------------------------------------------------------ тик
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (Iterator<Wave> it = WAVES.iterator(); it.hasNext(); ) {
            Wave w = it.next();
            tick(w);
            if (++w.age > w.life()) it.remove();
        }
        DRAGONS.removeIf(GreatJutsu::tick);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        WAVES.clear();
        DRAGONS.clear();
    }

    /** Для автотестов: сколько урона уже нанесла стена этому существу (0 — не задела). */
    public static float dealtBy(ServerPlayer p, LivingEntity e) {
        for (Wave w : WAVES) if (w.owner.equals(p.getUUID())) return w.dealt.getOrDefault(e.getId(), 0f);
        return 0f;
    }

    public static boolean active(ServerPlayer p) {
        return WAVES.stream().anyMatch(w -> w.owner.equals(p.getUUID())) || DRAGONS.stream().anyMatch(d -> d.owner.equals(p.getUUID()));
    }

    private GreatJutsu() {}
}