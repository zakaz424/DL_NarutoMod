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
 * сманивает на себя мобов, которые охотятся за хозяином. Противника нет — обходит хозяина кругом и сторожит: смотрит наружу, каждый двойник в свою сторону, и никогда на самого хозяина.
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
    /** Сторожит: насколько взгляд гуляет в стороны от «наружу» и ближе какого угла к хозяину не поворачивается (градусы). */
    private static final float GLANCE = 60, OFF_OWNER = 60;
    /** Появившись, столько тиков смотрит туда же, куда хозяин: не отличить, кто настоящий. */
    private static final int SAME_LOOK = 25;

    private final CloneEntity clone;
    private Player owner;
    private LivingEntity enemy;
    private double angle;
    private double home;
    private float glance, nod;
    private int turn = 1, seek, lure, step, swing, hop, look, age;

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
        Vec3 from = clone.position().subtract(owner.position());
        angle = from.horizontalDistance() < 0.3 ? random.nextDouble() * Math.PI * 2 : Math.atan2(from.z, from.x);
        home = Mth.lerp(random.nextDouble(), HOME_MIN, HOME_MAX);
        step = SAME_LOOK / 2 + random.nextInt(SAME_LOOK);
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
        age++;
        if (enemy != null) clone.getLookControl().setLookAt(enemy, 30f, 30f);
        else watch();
        if (--step <= 0) {
            step = enemy != null ? 6 + random.nextInt(6) : 15 + random.nextInt(30);
            if (random.nextInt(5) == 0) turn = -turn;
            // Возле хозяина идёт по кругу, а не через середину: иначе бежал бы лицом к нему.
            angle += turn * (enemy != null ? 0.6 + random.nextDouble() * 0.5 : 0.4 + random.nextDouble() * 0.6);
            home = Mth.clamp(home + random.nextDouble() - 0.5, HOME_MIN, HOME_MAX);
            double ring = enemy != null ? Mth.lerp(random.nextDouble(), RING_MIN, RING_MAX) + enemy.getBbWidth() / 2 : home;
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

    /** Противника нет: взгляд наружу, от хозяина. Только что появился или хозяин складывает печати — туда же, куда он. */
    private void watch() {
        var random = clone.getRandom();
        if (--look <= 0) {
            look = 30 + random.nextInt(60);
            glance = (random.nextFloat() * 2 - 1) * GLANCE;
            nod = (random.nextFloat() * 2 - 1) * 0.12f;
        }
        Vec3 his = Vec3.directionFromRotation(0, owner.getYHeadRot());
        Vec3 out = new Vec3(clone.getX() - owner.getX(), 0, clone.getZ() - owner.getZ());
        out = out.length() < 0.3 ? his : out.normalize();
        boolean same = age < SAME_LOOK || ownerBusy();
        Vec3 way = same ? his : out.yRot(glance * Mth.DEG_TO_RAD);
        // Хозяин на пути взгляда — глаза уходят мимо него, в ту же сторону.
        Vec3 to = out.scale(-1);
        if (way.dot(to) > Math.cos(OFF_OWNER * Mth.DEG_TO_RAD)) way = to.yRot((to.z * way.x - to.x * way.z >= 0 ? 1 : -1) * OFF_OWNER * Mth.DEG_TO_RAD);
        double up = same ? owner.getLookAngle().y : nod;
        Vec3 eye = clone.getEyePosition();
        clone.getLookControl().setLookAt(eye.x + way.x * 8, eye.y + up * 8, eye.z + way.z * 8, 12f, 20f);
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
