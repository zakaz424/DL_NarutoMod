package net.chakrajutsu.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.mixin.ArrowAccessor;
import net.chakrajutsu.network.HandPosePayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Отбивание кунаем в стойке (ПКМ): в своё окно после нажатия — у новичка миг, у мастера вся стойка (Access.parryTicks) — кунай, стрела, снежок или яйцо, летящие спереди, уходят туда,
 * куда смотрит игрок. Трезубец тяжёлый — просто падает, и хозяин у него остаётся прежний.
 * <p>
 * Путь снаряда за тик проверяется целиком и до его движения, поэтому даже быстрый заряженный кунай не проскочит.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class KunaiParry {
    /** Сколько сюрикендзюцу даёт отбитый снаряд. */
    private static final float LEARN = 0.005f;
    /** Доля скорости снаряда после отбивания и наименьшая скорость. */
    private static final double KEEP = 0.8, SLOWEST = 0.8;
    /** Отбивает то, что летит не дальше 45° от взгляда (по сторонам света); почти отвесно сверху — нет. */
    private static final double CONE = Math.cos(Math.toRadians(45)), FLAT = 0.2;
    /** На сколько блоков мимо тела клинок ещё достаёт снаряд. */
    private static final double REACH = 0.5;

    /** Снаряд за этот тик долетит до кого-то в стойке — отбит у самого клинка. */
    @SubscribeEvent
    public static void onTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Projectile shot) || !(shot.level() instanceof ServerLevel level) || !catchable(shot)) return;
        Vec3 from = shot.position(), way = shot.getDeltaMovement(), to = from.add(way);
        ServerPlayer who = null;
        Vec3 where = null;
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, shot.getBoundingBox().expandTowards(way).inflate(REACH + 1))) {
            if (p == shot.getOwner() || p.isSpectator() || !parries(p, way)) continue;
            AABB body = p.getBoundingBox().inflate(REACH, 0.3, REACH);
            Vec3 at = body.contains(from) ? from : body.clip(from, to).orElse(null);
            if (at == null || where != null && at.distanceToSqr(from) >= where.distanceToSqr(from)) continue;
            if (level.clip(new ClipContext(from, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shot)).getType() != HitResult.Type.MISS) continue;
            who = p;
            where = at;
        }
        if (who == null) return;
        // Ближе к нему стоит кто-то другой — снаряд достанется тому.
        ServerPlayer p = who;
        if (ProjectileUtil.getEntityHitResult(level, shot, from, where, shot.getBoundingBox().expandTowards(way).inflate(1),
                e -> e != p && e != shot.getOwner() && e.isAlive() && e.isPickable() && !e.isSpectator()) != null) return;
        shot.setPos(where);
        deflect(p, shot);
    }

    /** Рука с кунаем, которым он защищается, или null. */
    private static InteractionHand hand(ServerPlayer p) {
        if (p.isUsingItem()) return p.getUseItem().getItem() instanceof KunaiItem ? p.getUsedItemHand() : null;
        for (InteractionHand h : InteractionHand.values()) if (p.getItemInHand(h).getItem() instanceof KunaiItem) return h;
        return null;
    }

    private static boolean catchable(Projectile shot) {
        if (shot instanceof AbstractArrow arrow) return !((ArrowAccessor) arrow).chakrajutsu$inGround() && !arrow.isNoPhysics();
        return shot instanceof Snowball || shot instanceof ThrownEgg;
    }

    /** В стойке и смотрит навстречу снаряду. Пока заносит руку для броска или складывает печати, отбить нечем. */
    private static boolean parries(ServerPlayer p, Vec3 way) {
        CastState st = p.getData(ModAttachments.CAST);
        if (st.throwAt != 0 || st.handMode != HandPosePayload.NONE || hand(p) == null) return false;
        long now = p.level().getGameTime();
        if (now >= st.parryUntil || !p.isUsingItem() && now >= st.parryFrom + KunaiItem.PARRY_TICKS) return false;
        double flat = way.horizontalDistance();
        if (flat < FLAT * way.length() || flat < 1.0E-4) return false;
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        return -(way.x * look.x + way.z * look.z) / flat >= CONE;
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        Projectile shot = event.getProjectile();
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof ServerPlayer p)) return;
        if (!catchable(shot) || !parries(p, shot.getDeltaMovement())) return;
        event.setCanceled(true);
        deflect(p, shot);
    }

    private static void deflect(ServerPlayer p, Projectile shot) {
        Vec3 flight = shot.getDeltaMovement();
        boolean heavy = shot instanceof ThrownTrident;
        shot.deflect((projectile, by, random) -> {
            Vec3 v = heavy ? flight.scale(-0.1) : p.getLookAngle().scale(Math.max(SLOWEST, flight.length() * KEEP));
            projectile.setDeltaMovement(v);
            projectile.setYRot((float) (Mth.atan2(v.x, v.z) * Mth.RAD_TO_DEG));
            projectile.setXRot((float) (Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG));
            projectile.yRotO = projectile.getYRot();
            projectile.xRotO = projectile.getXRot();
            projectile.hasImpulse = true;
        }, p, heavy ? shot.getOwner() : p, true);

        Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(0.8));
        p.serverLevel().sendParticles(ParticleTypes.CRIT, at.x, at.y - 0.3, at.z, 10, 0.15, 0.15, 0.15, 0.25);
        p.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y - 0.3, at.z, 12, 0.1, 0.1, 0.1, 0.35);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35f, 2f);
        p.getData(ModAttachments.CHAKRA).trainShuriken(LEARN);
        InteractionHand hand = hand(p);
        if (hand != null) p.swing(hand, true);
    }

    private KunaiParry() {}
}
