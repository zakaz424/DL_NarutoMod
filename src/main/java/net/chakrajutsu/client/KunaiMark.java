package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.jutsu.Mobility;
import net.chakrajutsu.jutsu.Targeting;

/**
 * Воткнутый кунай — цель рывка, чей бы он ни был: смотришь на него, и рывок приводит на свободное место рядом (AimJump).
 * Остаток чакры в кунае тянет к себе: рывок к такому намного дальше. Сам кунай рывок не подбирает.
 */
final class KunaiMark {
    /** Во сколько раз дальше рывок к кунаю с самым ярким следом чакры (сверх обычной дальности); насколько ниже ног он может быть. */
    private static final double PULL = 2, DROP = 6;
    /** Ближе этого рваться незачем. На сколько блоков и градусов мимо куная может смотреть прицел. */
    private static final double NEAREST = 2.5, AIM = 0.45, AIM_ANGLE = Math.toRadians(1.2);
    /** Где встать: на таком расстоянии от куная, сперва со своей стороны; пол ищется не глубже DEEP под ним. */
    private static final double BESIDE = 0.9, DEEP = 4;
    private static final float[] AROUND = {0, 45, -45, 90, -90, 135, -135, 180};

    /** Во сколько раз дальше можно рвануть к этому кунаю. */
    static double pull(ThrownKunai kunai) {
        return 1 + PULL * kunai.residue();
    }

    /** Воткнутые кунаи под прицелом, ближние к его середине — раньше; reach — обычная дальность рывка. */
    static List<ThrownKunai> aimed(LocalPlayer p, double reach) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        List<ThrownKunai> found = new ArrayList<>();
        double far = reach * (1 + PULL) * 1.15 + 2;
        for (ThrownKunai k : p.level().getEntitiesOfClass(ThrownKunai.class, new AABB(eye, eye.add(look.scale(far))).inflate(2), ThrownKunai::stuck)) {
            double dist = center(k).distanceTo(eye), reached = k.position().distanceTo(p.position());
            if (reached < NEAREST || reached > reach * pull(k) * 1.15 + BESIDE || k.getY() - p.getY() < -DROP * pull(k)) continue;
            if (off(k, eye, look) > AIM + dist * Math.tan(AIM_ANGLE) || !seen(p, eye, k)) continue;
            found.add(k);
        }
        found.sort(Comparator.comparingDouble(k -> off(k, eye, look)));
        return found;
    }

    private static Vec3 center(ThrownKunai k) {
        return k.position().add(0, 0.2, 0);
    }

    /** На сколько блоков луч взгляда проходит мимо куная. */
    private static double off(ThrownKunai k, Vec3 eye, Vec3 look) {
        Vec3 to = center(k).subtract(eye);
        double along = to.dot(look);
        return along <= 0 ? Double.MAX_VALUE : to.subtract(look.scale(along)).length();
    }

    /** На виду, а заряженный с чакрой в глазах — и сквозь стену (пролететь к нему всё равно должно быть где). */
    private static boolean seen(LocalPlayer p, Vec3 eye, ThrownKunai k) {
        if (k.residue() > 0f && ClientState.eyes >= Mobility.EYES_MIN) return true;
        HitResult hit = p.level().clip(new ClipContext(eye, center(k), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(center(k)) < 0.5 * 0.5;
    }

    /** Отсюда к этому кунаю ещё достал бы рывок с обычной порцией полных ног: ближе этого его чакру видно всегда. */
    static double reach(LocalPlayer p, ThrownKunai k) {
        return ClientMovement.dashReach(p, net.chakrajutsu.chakra.Limbs.capacity(ClientState.control)) * pull(k) * 1.15 + BESIDE;
    }

    /** Торчит из стены выше пола на столько — сперва встаёт на сам кунай, а не под ним. */
    private static final double HIGH = 1.5;
    private static final double OUT = 0.3;

    /** Куда встать: на пол рядом с кунаем, а если он торчит высоко в стене — на него самого, спиной к стене. Пусто — негде. */
    static List<Vec3> spots(LocalPlayer p, ThrownKunai k) {
        List<Vec3> floor = floor(p, k), top = on(p, k);
        if (top.isEmpty()) return floor;
        floor.removeIf(v -> k.getY() - v.y > HIGH);
        floor.addAll(top);
        return floor;
    }

    /** Стоя на кунае: у самой стены, из которой он торчит. */
    private static List<Vec3> on(LocalPlayer p, ThrownKunai k) {
        List<Vec3> out = new ArrayList<>();
        if (!k.inWall()) return out;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            Vec3 feet = k.position().add(d.getStepX() * OUT, ThrownKunai.TOP, d.getStepZ() * OUT);
            AABB body = p.getDimensions(Pose.STANDING).makeBoundingBox(feet).move(0, 0.01, 0);
            if (p.level().noBlockCollision(p, body)) out.add(feet);
        }
        return out;
    }

    /** На полу: где свободно и не горит, не в воде. */
    private static List<Vec3> floor(LocalPlayer p, ThrownKunai k) {
        Vec3 side = p.position().subtract(k.position()).multiply(1, 0, 1);
        side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize().scale(BESIDE);
        List<Vec3> spots = new ArrayList<>();
        for (float turn : AROUND) {
            Vec3 from = k.position().add(side.yRot((float) Math.toRadians(turn))).add(0, 0.5, 0);
            var hit = p.level().clip(new ClipContext(from, from.add(0, -DEEP - 0.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() != HitResult.Type.BLOCK || hit.isInside() || hit.getDirection() != Direction.UP) continue;
            Vec3 feet = hit.getLocation();
            AABB body = p.getDimensions(Pose.STANDING).makeBoundingBox(feet).move(0, 0.01, 0);
            if (!p.level().noCollision(p, body) || Targeting.burns(p, feet) || !p.level().getFluidState(BlockPos.containing(feet)).isEmpty()) continue;
            spots.add(feet);
        }
        return spots;
    }

    private KunaiMark() {}
}
