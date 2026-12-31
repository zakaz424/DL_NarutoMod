package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.chakrajutsu.network.FireBreathPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Катон: Гокакю — не снаряд. Персонаж выдыхает перед собой (изо рта, по направлению взгляда) поток огня,
 * который за 1–2 с выдоха разрастается в большой огненный шар перед ним. Поворот головы ведёт поток, двигаться можно.
 * Игрок выдувает огонь непрерывно, пока сам не отменит: ЛКМ (шаг 8 механики печатей) или кнопка рассеивания.
 * Поток всё это время идёт изо рта по взгляду и держит шар перед игроком. Прерывается смертью,
 * сменой измерения и выходом из мира. Размер и урон — от влитой чакры и контроля.
 * <ul>
 *   <li>чакра (0…1) — длительность выдоха, размер шара, дальность и урон (всего 6–16);</li>
 *   <li>контроль — лучше: шар крупнее и ровнее; слабый: рваный, разброс направления и размера, непредсказуемо.</li>
 * </ul>
 * Урон и поджог считаются на сервере по объёму шара и потока раз в 10 тиков; горючие блоки поджигаются, блоки не ломаются.
 * Огонь рисует клиент (client.FireFx): сервер только говорит всем рядом, кто дует и какой у него шар.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class FireBreath {
    private static final int HIT_INTERVAL = 10;
    /** Раз в сколько тиков напоминать клиентам о шаре: кто подошёл позже, тоже увидит. */
    private static final int SHOW_INTERVAL = 5;

    private static final class Breath {
        final UUID owner;
        final int duration;
        ServerLevel level;
        final float power, scale, chaos;
        final float totalDamage;
        /** Перелив (Overfill): во сколько раз больше шар. */
        final float grow;
        int age;
        /** Сколько чакры влито на самом деле (с переливом): оплачивает рост шара; удержание дальше стоит её долю за тик. */
        float infused;
        /** Списано за удержание (для проверок). */
        float held;
        Vec3 lastCenter;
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

        double maxRadius() {
            return (1.2 + 1.8 * power) * scale * grow;
        }

        float reach() {
            return 1f + 2f * power;
        }
    }

    private static final List<Breath> ACTIVE = new ArrayList<>();
    /** Влитое в шар — из Jutsu.cast, перед start. */
    static float infusedNow;

    public static void start(ServerPlayer p, float t) {
        float control = Limbs.effectiveControl(p.getData(ModAttachments.CHAKRA).controlNow(), p.getData(ModAttachments.CAST).concentration);
        float chaos = Mth.clamp((0.35f - control) / 0.35f, 0f, 1f);
        float scale = 0.75f + 0.5f * control;
        RandomSource rnd = p.getRandom();
        // Слабый контроль — сила выходит непредсказуемой.
        t = Mth.clamp(t * (1f + (rnd.nextFloat() - 0.5f) * 0.6f * chaos), 0f, 1f);
        ACTIVE.removeIf(b -> b.owner.equals(p.getUUID()));
        Breath b = new Breath(p.getUUID(), 20 + Math.round(20 * t), t, scale, chaos);
        b.infused = infusedNow;
        infusedNow = 0f;
        ACTIVE.add(b);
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
                else if (p != null) hide(p);
                it.remove();
                continue;
            }
            if (!hold(p, b)) { // чакра на удержание кончилась — шар гаснет сам, без обморока
                fizzle(b.level, b, p);
                it.remove();
                continue;
            }
            tick(p, b);
            b.age++;
        }
    }

    /**
     * Удержание (хозяин 27.12, 0.9.1.7: «не расходует чакру, пока выдуваешь, а должен»). Рост шара (duration тиков) оплачен влитым.
     * Дальше каждый тик — влитое / duration × fireHoldCost, той же смесью инь и ян и с той же ценой (costFactor: правила мира,
     * гроза, творческий режим), что вливание. Чакры меньше, чем нужно на тик, — false. Ян ниже усталости не берётся (drainChakra).
     */
    static boolean hold(ServerPlayer p, Breath b) {
        if (b.age < b.duration) return true;
        float got = payHold(p, b.infused, b.duration);
        if (got < 0f) return false;
        b.held += got;
        return true;
    }

    /**
     * Один тик удержания: сколько списано; −1 — не хватило (шар гаснет). Бесплатно (обе доли 0, правило мира без цены, ничего не влито) — 0.
     * С 0.9.1.10 и в творческом режиме (автор 31.12: каст там платный, а удержание было бесплатным — шар держался вечно).
     * Не меньше fireHoldFloor полного запаса в секунду: большой запас (Джонин, Бог шиноби) больше не держит шар минутами.
     */
    static float payHold(ServerPlayer p, float infused, int duration) {
        var c = p.getData(ModAttachments.CHAKRA);
        float yin = net.chakrajutsu.chakra.YinYang.jutsu(Jutsu.FIRE_FIREBALL);
        float need = holdNeed(infused, duration, net.chakrajutsu.chakra.ServerConfig.fireHoldCost(), Jutsu.FIRE_FIREBALL.costFactor(p),
                net.chakrajutsu.chakra.ServerConfig.fireHoldFloor(), net.chakrajutsu.ModGameRules.cost(p.level()), c.spiritMax(), c.bodyMax(), yin);
        if (infused <= 0f || need <= 0f) return 0f;
        float got = c.drainChakra(need, yin);
        return got >= need * 0.999f ? got : -1f;
    }

    /**
     * Цена тика удержания числами: влитое / рост × доля × costFactor, но не меньше floor полного запаса в секунду — так, чтобы запас,
     * который кончится первым (инь или ян, по смеси yin), опустел не быстрее чем за 1 / floor секунд. rule — цена по правилам мира.
     */
    public static float holdNeed(float infused, int duration, float share, float k, float floor, float rule, float spiritMax, float bodyMax, float yin) {
        if (infused <= 0f || duration <= 0) return 0f;
        float byShare = infused / duration * share * k;
        float pool = Math.min(yin > 0f ? spiritMax / yin : Float.MAX_VALUE, yin < 1f ? bodyMax / (1f - yin) : Float.MAX_VALUE);
        float byFloor = pool == Float.MAX_VALUE ? 0f : pool * floor / 20f * rule;
        return Math.max(0f, Math.max(byShare, byFloor));
    }

    /** Сколько чакры списано за удержание шара игрока (для проверок); −1 — не выдувает. */
    public static float heldBy(ServerPlayer p) {
        for (Breath b : ACTIVE) if (b.owner.equals(p.getUUID())) return b.held;
        return -1f;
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
        double radius = radius(b.maxRadius(), progress);
        if (b.chaos > 0) radius *= 1.0 + (rnd.nextDouble() - 0.5) * 0.5 * b.chaos;
        double distance = distance(radius, b.reach(), progress);
        Vec3 center = mouth.add(dir.scale(distance));

        b.lastCenter = center;
        if (b.age % SHOW_INTERVAL == 0) show(p, b);
        Elements.steam(level, rnd, center, radius, b.age, p);
        WorldEffects.burnMists(level, center, b.burntMists);
        // Двойники «выдыхают» такой же шар туда, куда смотрят сами: он не жжёт и ничего не поджигает.
        for (net.chakrajutsu.entity.CloneEntity clone : net.chakrajutsu.entity.CloneEntity.of(p)) {
            Vec3 way = CloneEcho.look(clone).add(b.jitterX, b.jitterY, b.jitterZ).normalize(), lips = mouth(clone, way);
            Vec3 at = lips.add(way.scale(distance));
            Elements.steam(level, rnd, at, radius, b.age, p);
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
        return mouth(e.getEyePosition(), dir);
    }

    // Место и размер шара: одни и те же у сервера (урон) и у клиента (рисунок, client.FireFx).
    public static Vec3 mouth(Vec3 eye, Vec3 dir) {
        return eye.add(0, -0.15, 0).add(dir.scale(0.4));
    }

    /** Радиус шара по ходу выдоха, progress 0…1. */
    public static double radius(double max, double progress) {
        return max * (0.25 + 0.75 * Math.sqrt(progress));
    }

    /** Сколько от рта до середины шара. */
    public static double distance(double radius, double reach, double progress) {
        return 1.0 + radius + reach * progress;
    }

    /** Рисунок у клиентов (client.FireFx): игроку, его двойникам и всем, кто их видит. */
    private static void show(ServerPlayer p, Breath b) {
        for (LivingEntity e : breathers(p)) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, new FireBreathPayload(e.getId(), (float) b.maxRadius(), b.reach(), b.chaos, b.age, b.duration));
        }
    }

    private static void hide(ServerPlayer p) {
        for (LivingEntity e : breathers(p)) PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, FireBreathPayload.off(e.getId()));
    }

    private static List<LivingEntity> breathers(ServerPlayer p) {
        List<LivingEntity> all = new ArrayList<>();
        all.add(p);
        all.addAll(net.chakrajutsu.entity.CloneEntity.of(p));
        return all;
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

    /** Шар рвётся на клочья и гаснет: рисует клиент. */
    private static void fizzle(ServerLevel level, Breath b, ServerPlayer p) {
        hide(p);
        if (b.lastCenter == null) return;
        Vec3 c = b.lastCenter;
        level.playSound(null, c.x, c.y, c.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 0.8f);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE.clear();
    }

    private FireBreath() {}
}
