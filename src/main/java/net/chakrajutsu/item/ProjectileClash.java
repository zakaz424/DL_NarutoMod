package net.chakrajutsu.item;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.jutsu.Clans;
import net.chakrajutsu.entity.ThrownKunai;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Снаряды сбивают друг друга в воздухе (хозяин 25.12: «столкнувшиеся снаряды друг от друга отлетают… просто будут разлетаться в стороны»).
 * <p>
 * Только на сервере и только рядом с нашими летящими кунаями и сюрикенами: каждый в своём тике отмечается здесь, а после тика мира, когда все
 * сдвинулись, ищутся встречные снаряды (кунай, сюрикен, стрела, болт арбалета, трезубец). Быстрые снаряды за тик пролетают друг сквозь друга,
 * поэтому сравниваются не рамки, а пути за тик: оба летят равномерно от прошлого места к новому, и ищется наименьшее расстояние между ними
 * в один и тот же момент. Ближе {@link ServerConfig#clashRadius()} — встретились. Порог больше модели куная, но только для встречи снарядов:
 * попадания по мобам, игрокам и блокам считаются как раньше.
 * <p>
 * Каждый снаряд сбивает один встречный (первым — тот, кого встретил раньше в этом тике). Свои снаряды одного хозяина друг друга не сбивают
 * (пара рикошета летит как раньше), соклановцы — тоже, игроки одной команды без дружественного огня — тоже.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class ProjectileClash {
    private ProjectileClash() {}

    /** Урон сбитого снаряда: почти никакого. */
    public static final float SPENT_DAMAGE = 0.5f;
    /** Скорость после встречи: столько от прежней, но не меньше MIN_SPEED (блоков за тик) — отлетает в сторону и падает. */
    static final double KEEP_SPEED = 0.15, MIN_SPEED = 0.22;
    /** Заряженный кунай против простого снаряда: курс сбит на столько градусов (случайно от половины до целого), теряет такую долю заряда и скорости. */
    static final double SAP_DEGREES = 10, SAP_SPEED = 0.85;
    static final float SAP_CHARGE = 0.4f;
    /** Медленнее этого (блоков за тик) снаряд уже не летит, а падает или лежит. */
    static final double FLYING = 0.3;
    static final String SPENT = "chakrajutsu.clashed";

    private static final Map<ServerLevel, Set<ThrownKunai>> NOTED = new IdentityHashMap<>();

    /** Наш снаряд летит в этом тике: после тика мира его проверят на встречи. */
    public static void note(ServerLevel level, ThrownKunai k) {
        if (ServerConfig.projectileClash()) NOTED.computeIfAbsent(level, l -> new HashSet<>()).add(k);
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Set<ThrownKunai> noted = NOTED.remove(level);
        if (noted == null || noted.isEmpty()) return;
        run(level, noted, ServerConfig.clashRadius());
    }

    /**
     * Только что брошенный кунай сразу ищет встречный на своём первом отрезке пути. Бросок приходит пакетом до тика мира, а встречный
     * снаряд старше и в тике идёт первым: долетев до бросающего, он попадал раньше, чем новый кунай успевал сдвинуться.
     */
    @SubscribeEvent
    public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ThrownKunai k) || !ServerConfig.projectileClash() || !k.flying()) return;
        Set<Projectile> used = new HashSet<>();
        for (Meet m : ahead(level, Set.of(k), ServerConfig.clashRadius(), used)) take(level, m, used);
    }

    /** Встреча двух снарядов в момент at (0…1 от начала тика). */
    record Meet(Projectile a, Projectile b, double at, Vec3 pa, Vec3 pb) {}

    static List<Meet> find(ServerLevel level, Set<ThrownKunai> noted, double radius) {
        List<Meet> meets = new ArrayList<>();
        for (ThrownKunai k : noted) {
            if (!k.flying()) continue;
            Vec3 a0 = old(k), a1 = k.position();
            AABB box = new AABB(a0, a1).inflate(radius + 0.5);
            for (Projectile o : level.getEntitiesOfClass(Projectile.class, box, e -> e != k && flying(e))) {
                if (o instanceof ThrownKunai ok && noted.contains(ok) && ok.getId() < k.getId()) continue; // пара наших — один раз
                if (friends(k, o)) continue;
                Vec3 b0 = old(o), b1 = o.position();
                Vec3 d0 = a0.subtract(b0), dv = a1.subtract(a0).subtract(b1.subtract(b0));
                double vv = dv.lengthSqr(), at = vv < 1e-9 ? 0 : Math.max(0, Math.min(1, -d0.dot(dv) / vv));
                if (d0.add(dv.scale(at)).length() <= radius) meets.add(new Meet(k, o, at, a0.lerp(a1, at), b0.lerp(b1, at)));
            }
        }
        meets.sort((x, y) -> Double.compare(x.at, y.at));
        return meets;
    }

    /** Для автотеста: поиск встреч без последствий. */
    public static int findForTest(ServerLevel level, Set<ThrownKunai> noted, double radius) {
        return find(level, noted, radius).size();
    }

    /**
     * Встречи в СЛЕДУЮЩЕМ тике, по прямой от нынешнего места на нынешней скорости (тяжесть и сопротивление за тик сдвигают меньше
     * 0,05 блока). Без этого встреча у самого бросающего терялась: встречный кунай в своём тике долетал до него и попадал раньше, чем
     * мир доходил до проверки. Встреча засчитывается, только если до её точки обоим ничего не мешает: ни блок, ни чьё-то тело (кроме
     * хозяина самого снаряда — из его рук он только что вылетел).
     */
    static List<Meet> ahead(ServerLevel level, Set<ThrownKunai> noted, double radius, Set<Projectile> used) {
        List<Meet> meets = new ArrayList<>();
        for (ThrownKunai k : noted) {
            if (!k.flying() || used.contains(k)) continue;
            Vec3 a0 = k.position(), a1 = a0.add(k.getDeltaMovement());
            AABB box = new AABB(a0, a1).inflate(radius + 4.5); // встречный пролетает за тик до ~4 блоков
            for (Projectile o : level.getEntitiesOfClass(Projectile.class, box, e -> e != k && flying(e) && !used.contains(e))) {
                if (o instanceof ThrownKunai ok && noted.contains(ok) && ok.getId() < k.getId()) continue;
                if (friends(k, o)) continue;
                Vec3 b0 = o.position(), b1 = b0.add(o.getDeltaMovement());
                Vec3 d0 = a0.subtract(b0), dv = a1.subtract(a0).subtract(b1.subtract(b0));
                double vv = dv.lengthSqr(), at = vv < 1e-9 ? 0 : Math.max(0, Math.min(1, -d0.dot(dv) / vv));
                if (d0.add(dv.scale(at)).length() > radius) continue;
                Vec3 pa = a0.lerp(a1, at), pb = b0.lerp(b1, at);
                if (clear(level, k, a0, pa) && clear(level, o, b0, pb)) meets.add(new Meet(k, o, at, pa, pb));
            }
        }
        meets.sort((x, y) -> Double.compare(x.at, y.at));
        return meets;
    }

    /** Путь from → to свободен: ни блока, ни чужого тела (хозяин снаряда не в счёт). */
    static boolean clear(ServerLevel level, Projectile e, Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to) < 1e-8) return true;
        if (level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e)).getType()
                != net.minecraft.world.phys.HitResult.Type.MISS) return false;
        Entity owner = e.getOwner();
        for (Entity t : level.getEntities(e, new AABB(from, to).inflate(0.5), x -> x instanceof net.minecraft.world.entity.LivingEntity && x != owner && x.isPickable() && !x.isSpectator()))
            if (t.getBoundingBox().inflate(0.3).clip(from, to).isPresent() || t.getBoundingBox().contains(from)) return false;
        return true;
    }

    static int run(ServerLevel level, Set<ThrownKunai> noted, double radius) {
        Set<Projectile> used = new HashSet<>();
        int n = 0;
        for (Meet m : find(level, noted, radius)) n += take(level, m, used);
        for (Meet m : ahead(level, noted, radius, used)) n += take(level, m, used);
        return n;
    }

    private static int take(ServerLevel level, Meet m, Set<Projectile> used) {
        if (used.contains(m.a) || used.contains(m.b)) return 0; // каждый сбивает один встречный
        used.add(m.a);
        used.add(m.b);
        meet(level, m);
        return 1;
    }

    private static void meet(ServerLevel level, Meet m) {
        RandomSource r = level.random;
        Vec3 pa = m.pa, pb = m.pb, mid = pa.add(pb).scale(0.5);
        boolean ca = m.a instanceof ThrownKunai k && k.charged(), cb = m.b instanceof ThrownKunai k && k.charged();
        if (ca && !cb) { sap((ThrownKunai) m.a, pa, r); fall(m.b, pb, mid, r); }
        else if (cb && !ca) { sap((ThrownKunai) m.b, pb, r); fall(m.a, pa, mid, r); }
        else { fall(m.a, pa, mid, r); fall(m.b, pb, mid, r); }
        guard(m.a, m.b);
        guard(m.b, m.a);
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CRIT, mid.x, mid.y, mid.z, 10, 0.1, 0.1, 0.1, 0.4);
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.ELECTRIC_SPARK, mid.x, mid.y, mid.z, 6, 0.05, 0.05, 0.05, 0.3);
        level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35f, 1.8f + r.nextFloat() * 0.4f);
    }

    /** Кто сбил снаряд (хозяин встречного): сбитый его уже не ранит, даже если встреча была за шаг перед ним и снаряд долетает по инерции. */
    static final String BLOCKED_BY = "chakrajutsu.clashed_by";

    private static void guard(Projectile hit, Projectile by) {
        if (by.getOwner() != null) hit.getPersistentData().putUUID(BLOCKED_BY, by.getOwner().getUUID());
    }

    /** Отлетает от точки удара в свою сторону со случайным разбросом, почти без скорости, и падает. */
    private static void fall(Projectile e, Vec3 pos, Vec3 mid, RandomSource r) {
        Vec3 away = pos.subtract(mid);
        if (away.lengthSqr() < 1e-6) away = e.getDeltaMovement().cross(new Vec3(0, 1, 0));
        if (away.lengthSqr() < 1e-6) away = new Vec3(1, 0, 0);
        Vec3 scatter = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
        Vec3 dir = away.normalize().scale(0.6).add(scatter.scale(0.4)).add(0, 0.2, 0).normalize();
        Vec3 motion = dir.scale(Math.max(MIN_SPEED, e.getDeltaMovement().length() * KEEP_SPEED));
        e.setPos(pos.add(away.normalize().scale(0.1)));
        if (e instanceof ThrownKunai k) { k.clash(motion); return; }
        e.setDeltaMovement(motion);
        e.hasImpulse = true;
        e.getPersistentData().putBoolean(SPENT, true);
        if (e instanceof AbstractArrow arrow) { arrow.setBaseDamage(0.01); arrow.setCritArrow(false); }
    }

    /** Заряженный кунай сбил простой снаряд: летит дальше, но курс чуть сбит, заряд и скорость меньше. */
    private static void sap(ThrownKunai k, Vec3 pos, RandomSource r) {
        Vec3 v = k.getDeltaMovement(), n = v.normalize();
        Vec3 side = n.cross(new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian())).normalize();
        double turn = Math.toRadians(SAP_DEGREES * (0.5 + 0.5 * r.nextDouble()));
        Vec3 dir = n.scale(Math.cos(turn)).add(side.scale(Math.sin(turn)));
        k.setPos(pos);
        k.sap(SAP_CHARGE, dir.scale(v.length() * SAP_SPEED));
    }

    /** Летит, а не лежит, не воткнулся, не возвращается трезубцем и не сбит раньше. */
    static boolean flying(Entity e) {
        if (e instanceof ThrownKunai k) return k.flying();
        if (!(e instanceof Projectile) || e.isRemoved() || e.noPhysics || e.getPersistentData().getBoolean(SPENT)) return false;
        return e.getDeltaMovement().length() > FLYING && e.position().distanceToSqr(old(e)) > FLYING * FLYING * 0.5;
    }

    /** Свои: один хозяин, один клан, одна команда без дружественного огня. */
    static boolean friends(Projectile a, Projectile b) {
        Entity oa = a.getOwner(), ob = b.getOwner();
        if (oa == null || ob == null) return false;
        if (oa == ob) return true;
        if (oa instanceof ServerPlayer pa && ob instanceof ServerPlayer pb && Clans.same(pa, pb)) return true;
        Team ta = oa.getTeam();
        return ta != null && ta.isAlliedTo(ob.getTeam()) && !ta.isAllowFriendlyFire();
    }

    private static Vec3 old(Entity e) {
        return new Vec3(e.xo, e.yo, e.zo);
    }


    /** Сбитый снаряд не ранит того, кто его сбил; сбитая стрела или трезубец почти не ранят (у кунаев и сюрикенов это решает сам ThrownKunai). */
    @SubscribeEvent
    public static void onHurt(LivingIncomingDamageEvent event) {
        Entity direct = event.getSource().getDirectEntity();
        if (direct != null && direct.getPersistentData().hasUUID(BLOCKED_BY) && direct.getPersistentData().getUUID(BLOCKED_BY).equals(event.getEntity().getUUID())) {
            event.setCanceled(true); // сам сбил — по себе не попадёт
            return;
        }
        if (direct != null && !(direct instanceof ThrownKunai) && direct.getPersistentData().getBoolean(SPENT))
            event.setAmount(Math.min(event.getAmount(), SPENT_DAMAGE));
    }
}
