package net.chakrajutsu.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ModAttachments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

/**
 * Отбивание кунаем: пока открыто окно после нажатия ПКМ, кунай, стрела, снежок или яйцо, летящие спереди, уходят туда,
 * куда смотрит игрок. Трезубец тяжёлый — просто падает, и хозяин у него остаётся прежний.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class KunaiParry {
    /** Доля скорости снаряда после отбивания и наименьшая скорость. */
    private static final double KEEP = 0.8, SLOWEST = 0.8;

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        Projectile shot = event.getProjectile();
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof ServerPlayer p)) return;
        if (!(shot instanceof AbstractArrow || shot instanceof Snowball || shot instanceof ThrownEgg)) return;
        if (p.level().getGameTime() >= p.getData(ModAttachments.CAST).parryUntil) return;
        InteractionHand hand = p.getMainHandItem().getItem() instanceof KunaiItem ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (!(p.getItemInHand(hand).getItem() instanceof KunaiItem)) return;
        Vec3 flight = shot.getDeltaMovement();
        if (flight.dot(p.getLookAngle()) >= 0) return; // летит в спину

        event.setCanceled(true);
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
        p.serverLevel().sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 10, 0.15, 0.15, 0.15, 0.25);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35f, 2f);
        p.swing(hand, true);
    }

    private KunaiParry() {}
}
