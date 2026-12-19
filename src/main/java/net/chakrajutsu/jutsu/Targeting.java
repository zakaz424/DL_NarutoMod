package net.chakrajutsu.jutsu;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.entity.CloneEntity;

/** Противник под прицелом и место рядом с ним. Общее для клиента (рывок, удар с налёта) и сервера (Шуншин, проверка удара). */
public final class Targeting {
    /** На сколько блоков от противника встаёт персонаж (от центра до центра); у крупных — не ближе ROOM от их бока. */
    public static final double GAP = 1.5, ROOM = 0.9;
    /** На сколько блоков мимо тела может смотреть прицел: на скорости точно не навести. */
    public static final double AIM = 0.35;
    /** Место занято — пробует соседние вокруг противника (градусы) и чуть выше или ниже. */
    private static final float[] AROUND = {0, 25, -25, 50, -50, 75, -75};
    private static final double[] LEVELS = {0, 0.5, 1, -0.5, -1};
    /** Ниже места не дальше этого должна быть опора, если противник сам стоит на земле. */
    private static final double FLOOR = 0.6;

    /** Можно ли на него нацелиться: живой игрок или моб, не зритель и не собственный клон. */
    public static boolean valid(Player p, Entity e) {
        return e instanceof LivingEntity && e != p && e.isAlive() && !e.isSpectator() && e.isPickable() && !(e instanceof ArmorStand)
                && !e.isPassengerOfSameVehicle(p) && !(e instanceof CloneEntity c && c.ownerId().map(p.getUUID()::equals).orElse(false));
    }

    /** Ближайший противник под прицелом не дальше range, которого видно, или null. */
    public static LivingEntity aimed(Player p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(range));
        LivingEntity best = null;
        double nearest = Double.MAX_VALUE;
        for (Entity e : p.level().getEntities(p, new AABB(eye, end).inflate(1 + AIM), e -> valid(p, e))) {
            AABB box = e.getBoundingBox().inflate(AIM);
            Vec3 at = box.contains(eye) ? eye : box.clip(eye, end).orElse(null);
            if (at == null || at.distanceToSqr(eye) >= nearest || !sees(p, (LivingEntity) e)) continue;
            nearest = at.distanceToSqr(eye);
            best = (LivingEntity) e;
        }
        return best;
    }

    /** Камера стоит (колесо печатей): на сколько градусов от взгляда ещё ищется противник. */
    public static final double CONE = 40;

    /** Ближайший к направлению взгляда противник не дальше range, которого видно, в пределах CONE, или null. Невидимок не выдаёт. */
    public static LivingEntity towards(Player p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity best = null;
        double top = Math.cos(Math.toRadians(CONE));
        for (Entity e : p.level().getEntities(p, new AABB(eye, eye).inflate(range), e -> valid(p, e) && !e.isInvisibleTo(p))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length(), cos = dist < 1.0E-3 ? 1 : to.dot(look) / dist;
            if (dist > range || cos < top || !sees(p, (LivingEntity) e)) continue;
            top = cos;
            best = (LivingEntity) e;
        }
        return best;
    }

    /** Проходит ли взгляд из from в to через туман (mist говорит, есть ли он в точке): и когда один из концов в нём. */
    public static boolean veiled(Vec3 from, Vec3 to, java.util.function.Predicate<Vec3> mist) {
        int n = Math.max(1, (int) Math.ceil(to.distanceTo(from)));
        for (int i = 0; i <= n; i++) if (mist.test(from.lerp(to, (double) i / n))) return true;
        return false;
    }

    /** Между игроком и противником нет блоков (до груди или до глаз). */
    public static boolean sees(Player p, LivingEntity e) {
        Vec3 eye = p.getEyePosition();
        return open(p, eye, e.getBoundingBox().getCenter()) || open(p, eye, e.getEyePosition());
    }

    private static boolean open(Player p, Vec3 from, Vec3 to) {
        return p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    /** На каком расстоянии от центра противника стоит персонаж. */
    public static double gap(LivingEntity e) {
        return Math.max(GAP, e.getBbWidth() / 2 + ROOM);
    }

    /**
     * Где встать рядом с противником (ступни): прямо перед его лицом или, behind, у него за спиной — считается от того,
     * куда он сам смотрит. Занято — чуть сбоку. null — встать негде.
     */
    public static Vec3 spot(Player p, LivingEntity e, boolean behind) {
        float yaw = e.getYHeadRot() + (behind ? 180f : 0f);
        Vec3 chest = e.getBoundingBox().getCenter();
        for (float turn : AROUND) {
            Vec3 at = e.position().add(Vec3.directionFromRotation(0, yaw + turn).scale(gap(e)));
            for (double up : LEVELS) {
                Vec3 feet = at.add(0, up, 0);
                AABB body = p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(feet).deflate(0.01);
                if (!p.level().noCollision(p, body) || burns(p, feet) || !open(p, feet.add(0, 1, 0), chest)) continue;
                if (e.onGround() && p.level().noCollision(p, body.move(0, -FLOOR, 0))) continue;
                return feet;
            }
        }
        return null;
    }

    /** Стоять здесь — гореть. */
    public static boolean burns(Player p, Vec3 feet) {
        for (double dy : new double[]{0.1, -0.5}) {
            var state = p.level().getBlockState(BlockPos.containing(feet.x, feet.y + dy, feet.z));
            if (state.is(BlockTags.FIRE) || state.getFluidState().is(FluidTags.LAVA)) return true;
        }
        return false;
    }

    /** Углы взгляда {yaw, pitch}, чтобы из точки eye смотреть в лицо противнику. */
    public static float[] face(Vec3 eye, LivingEntity e) {
        Vec3 to = e.getEyePosition().subtract(eye);
        return new float[]{(float) Math.toDegrees(Math.atan2(-to.x, to.z)),
                Mth.clamp((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())), -60f, 60f)};
    }

    private Targeting() {}
}
