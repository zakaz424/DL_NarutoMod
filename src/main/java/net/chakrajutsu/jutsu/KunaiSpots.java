package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.entity.ThrownKunai;

/** Где окажется тот, кто рванул к воткнутому кунаю (KunaiMark выбирает кунай, AimJump ведёт к нему). */
public final class KunaiSpots {
    /** Не встать на самом кунае — на таком расстоянии от него, сперва со своей стороны; пол ищется не глубже DEEP под ним. */
    public static final double BESIDE = 0.9;
    private static final double DEEP = 4;
    private static final float[] AROUND = {0, 45, -45, 90, -90, 135, -135, 180};

    /** Куда целятся: сам кунай, а не его острие. Там же стоит призрачный прицел. */
    public static Vec3 center(ThrownKunai k) {
        return k.position().add(0, 0.2, 0);
    }
    /** Пол, который ниже куная на столько, — уже не «у куная»: туда, только если больше некуда. */
    private static final double HIGH = 1.5;
    private static final double OUT = 0.3;

    /**
     * Куда встать, лучшее — раньше: торчит из стены — на него самого, спиной к стене; воткнут в пол — прямо туда; не встать там — на пол рядом;
     * торчит из потолка или под навесом — вплотную к нему в воздухе; дальше — на пол под ним. Пусто — негде.
     */
    public static List<Vec3> spots(Player p, ThrownKunai k) {
        List<Vec3> spots = on(p, k), floor = floor(p, k);
        for (Vec3 v : floor) if (k.getY() - v.y <= HIGH) spots.add(v);
        spots.addAll(by(p, k));
        for (Vec3 v : floor) if (k.getY() - v.y > HIGH) spots.add(v);
        return spots;
    }

    /** Вплотную к кунаю, хотя стоять там не на чем: головой под ним или сбоку от него. */
    private static List<Vec3> by(Player p, ThrownKunai k) {
        List<Vec3> out = new ArrayList<>();
        double tall = p.getDimensions(Pose.STANDING).height();
        for (double down : new double[]{tall + 0.1, tall * 0.8}) {
            for (int i = -1; i < 4; i++) {
                Direction d = i < 0 ? null : Direction.from2DDataValue(i);
                Vec3 feet = k.position().add(d == null ? 0 : d.getStepX() * OUT, -down, d == null ? 0 : d.getStepZ() * OUT);
                if (p.level().noBlockCollision(p, p.getDimensions(Pose.STANDING).makeBoundingBox(feet))) out.add(feet);
            }
        }
        return out;
    }

    /** Стоя на кунае: у самой стены, из которой он торчит. */
    private static List<Vec3> on(Player p, ThrownKunai k) {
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
    private static List<Vec3> floor(Player p, ThrownKunai k) {
        Vec3 side = p.position().subtract(k.position()).multiply(1, 0, 1);
        side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize().scale(BESIDE);
        List<Vec3> spots = new ArrayList<>();
        for (int i = -1; i < AROUND.length; i++) { // сперва сам кунай, потом вокруг него
            Vec3 from = k.position().add(i < 0 ? Vec3.ZERO : side.yRot((float) Math.toRadians(AROUND[i]))).add(0, 0.5, 0);
            var hit = p.level().clip(new ClipContext(from, from.add(0, -DEEP - 0.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() != HitResult.Type.BLOCK || hit.isInside() || hit.getDirection() != Direction.UP) continue;
            Vec3 feet = hit.getLocation();
            AABB body = p.getDimensions(Pose.STANDING).makeBoundingBox(feet).move(0, 0.01, 0);
            if (!p.level().noCollision(p, body) || Targeting.burns(p, feet) || !p.level().getFluidState(BlockPos.containing(feet)).isEmpty()) continue;
            spots.add(feet);
        }
        return spots;
    }

    private KunaiSpots() {}
}
