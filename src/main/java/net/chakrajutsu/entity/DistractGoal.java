package net.chakrajutsu.entity;

import java.util.EnumSet;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;

/**
 * Двойник отвлекает: кружит вокруг ближайшего противника хозяина, подскакивает и замахивается (удара нет — он пустой),
 * сманивает на себя мобов, которые охотятся за хозяином. Противника нет — бегает возле хозяина.
 */
final class DistractGoal extends Goal {
    /** Как далеко от хозяина ищет противника и как далеко сам от него отходит (блоки). */
    private static final double SEEK = 16, LEASH = 22;
    /** Круг вокруг противника и вокруг хозяина (блоки). */
    private static final double RING_MIN = 1.8, RING_MAX = 3.6, HOME_MIN = 2, HOME_MAX = 5;
    /** Удар хозяина или по хозяину помнит столько тиков. */
    private static final int MEMORY = 200;
    /** Раз в секунду моб рядом, нацеленный на хозяина, с такой вероятностью переключается на двойника. */
    private static final float LURE = 0.2f;
    private static final double LURE_RANGE = 10;

    private final CloneEntity clone;
    private Player owner;
    private LivingEntity enemy;
    private double angle;
    private int turn = 1, seek, lure, step, swing, hop;

    DistractGoal(CloneEntity clone) {
        this.clone = clone;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        owner = clone.ownerId().map(clone.level()::getPlayerByUUID).orElse(null);
        return owner != null && owner.isAlive() && !owner.isSpectator();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        var random = clone.getRandom();
        angle = random.nextDouble() * Math.PI * 2;
        turn = random.nextBoolean() ? 1 : -1;
        swing = 10 + random.nextInt(15);
        hop = 20 + random.nextInt(40);
        // Двойники не думают в один тик и не двигаются в ногу.
        seek = random.nextInt(10);
        lure = random.nextInt(20);
    }

    @Override
    public void stop() {
        enemy = null;
        clone.getNavigation().stop();
    }

    @Override
    public void tick() {
        var random = clone.getRandom();
        if (--seek <= 0 || enemy != null && !fits(enemy)) {
            seek = 10;
            enemy = findEnemy();
        }
        if (--lure <= 0) {
            lure = 20;
            lure();
        }
        LivingEntity around = enemy != null ? enemy : owner;
        clone.getLookControl().setLookAt(enemy != null ? enemy : owner, 30f, 30f);
        if (--step <= 0) {
            step = enemy != null ? 6 + random.nextInt(6) : 15 + random.nextInt(30);
            if (random.nextInt(5) == 0) turn = -turn;
            angle += turn * (enemy != null ? 0.6 + random.nextDouble() * 0.5 : 0.8 + random.nextDouble() * 1.6);
            double ring = (enemy != null ? Mth.lerp(random.nextDouble(), RING_MIN, RING_MAX) + enemy.getBbWidth() / 2
                    : Mth.lerp(random.nextDouble(), HOME_MIN, HOME_MAX));
            Vec3 to = around.position().add(Math.cos(angle) * ring, 0, Math.sin(angle) * ring);
            boolean far = clone.distanceToSqr(around) > 64;
            clone.getNavigation().moveTo(to.x, to.y, to.z, far ? 1.6 : enemy != null ? 1.35 : 1.1);
        }
        if (--hop <= 0) {
            hop = 25 + random.nextInt(enemy != null ? 35 : 90);
            if (clone.onGround()) clone.getJumpControl().jump();
        }
        // Ложный замах: рука бьёт, урона нет. Пока хозяин складывает печати, руки заняты тем же.
        if (--swing <= 0) {
            swing = 12 + random.nextInt(25);
            if (enemy != null && !ownerBusy() && clone.distanceTo(enemy) < enemy.getBbWidth() / 2 + 3.2) clone.swing(InteractionHand.MAIN_HAND);
        }
    }

    private boolean ownerBusy() {
        CastState st = owner.getData(ModAttachments.CAST);
        return st.infusing || st.handMode != net.chakrajutsu.network.HandPosePayload.NONE;
    }

    /** С кем дерётся хозяин: кто ударил его, кого ударил он, кто за ним охотится, иначе ближайший враждебный моб на виду. */
    private LivingEntity findEnemy() {
        int now = owner.tickCount;
        LivingEntity by = owner.getLastHurtByMob(), hit = owner.getLastHurtMob();
        if (by != null && now - owner.getLastHurtByMobTimestamp() < MEMORY && fits(by)) return by;
        if (hit != null && now - owner.getLastHurtMobTimestamp() < MEMORY && fits(hit)) return hit;
        LivingEntity best = null;
        double nearest = Double.MAX_VALUE;
        for (Mob mob : clone.level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(SEEK), this::fits)) {
            boolean hunts = mob.getTarget() == owner || ours(mob.getTarget());
            if (!hunts && !(mob instanceof Enemy && owner.hasLineOfSight(mob))) continue;
            double dist = mob.distanceToSqr(owner) * (hunts ? 0.25 : 1);
            if (dist < nearest) {
                nearest = dist;
                best = mob;
            }
        }
        return best;
    }

    private boolean fits(LivingEntity e) {
        return e != owner && e.isAlive() && !e.isSpectator() && !ours(e) && e.level() == clone.level() && e.distanceToSqr(owner) < LEASH * LEASH;
    }

    private boolean ours(LivingEntity e) {
        return e instanceof CloneEntity c && c.ownerId().equals(clone.ownerId());
    }

    private void lure() {
        for (Mob mob : clone.level().getEntitiesOfClass(Mob.class, clone.getBoundingBox().inflate(LURE_RANGE), m -> m.getTarget() == owner)) {
            if (clone.getRandom().nextFloat() < LURE && mob.canAttack(clone)) mob.setTarget(clone);
        }
    }
}
