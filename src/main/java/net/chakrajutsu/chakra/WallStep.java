package net.chakrajutsu.chakra;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Ходьба по стене и потолку: где кончается грань и на какую соседнюю с неё переходят (ведёт своего игрока ClientMovement). */
public final class WallStep {
    /** Переход на грань side: ступни встают в feet (side −1 — верх блока); inner — упёрся в соседний блок, а не зашёл за край. */
    public record To(int side, Vec3 feet, boolean inner) {}

    /** Быстрее этого за тик край грани можно проскочить: последний шаг до него короче. */
    private static final double EDGE = 0.2;

    private static boolean solid(Entity e, BlockPos pos) {
        return !e.level().getBlockState(pos).getCollisionShape(e.level(), pos).isEmpty();
    }

    /** Есть ли твёрдая стена с этой стороны, если сдвинуться на by (стоя — у ног или головы, на стене — под ступнями). */
    public static boolean wallAt(Entity e, Direction d, Vec3 by, boolean onWall) {
        double[] heights = onWall ? new double[]{-0.25, 0.25} : new double[]{0.2, 1.2};
        for (double dy : heights) {
            if (solid(e, BlockPos.containing(e.getX() + by.x + d.getStepX() * 0.5, e.getY() + by.y + dy, e.getZ() + by.z + d.getStepZ() * 0.5))) return true;
        }
        return false;
    }

    /** Твёрдый ли блок прямо над точкой (ступнями на потолке). */
    public static boolean solidAbove(Entity e, Vec3 feet) {
        return solid(e, BlockPos.containing(feet.x, feet.y + 0.1, feet.z));
    }

    /** Есть ли потолок под ступнями (центр или любой край — как у обычного пола). */
    public static boolean ceilingAt(Entity e, Vec3 by) {
        Vec3 f = e.position().add(by);
        for (double dx : new double[]{0, -0.25, 0.25}) {
            for (double dz : new double[]{0, -0.25, 0.25}) if (solidAbove(e, f.add(dx, 0, dz))) return true;
        }
        return false;
    }

    /** Щель, в которую не поместиться, не шире этого от её края до края. */
    private static final double GAP = 1.1;

    private static boolean holds(Entity e, int side, Vec3 by) {
        return side == WallState.CEILING ? ceilingAt(e, by) : wallAt(e, WallState.into(side), by, true);
    }

    /** Под ступнями узкая ямка, а по обе стороны от неё — та же стена: её перешагивают. */
    public static boolean gap(Entity e, int side) {
        if (holds(e, side, Vec3.ZERO)) return false;
        Direction into = WallState.into(side);
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis == into.getAxis()) continue;
            Vec3 along = Vec3.ZERO.with(axis, 1);
            double less = reach(e, side, along.scale(-1)), more = reach(e, side, along);
            if (less + more <= GAP) return true;
        }
        return false;
    }

    private static double reach(Entity e, int side, Vec3 dir) {
        for (double d = 0.05; d <= GAP; d += 0.05) if (holds(e, side, dir.scale(d))) return d - 0.05;
        return GAP + 1;
    }

    /** Бежит быстро: у края грани шаг укорачивается, чтобы перейти на соседнюю, а не улететь мимо. */
    public static Vec3 upToEdge(Entity e, int side, Vec3 move) {
        if (!holds(e, side, Vec3.ZERO)) return move; // над ямкой край уже позади
        double len = move.length();
        for (double d = EDGE; d < len; d += EDGE / 2) {
            Vec3 at = move.scale(d / len);
            if (!holds(e, side, at)) return at;
        }
        return move;
    }

    /** Упёрся на стене в соседний блок сбоку: переход на его стену или null. */
    public static To inner(Entity e, int from, Vec3 move) {
        Vec3 flat = new Vec3(move.x, 0, move.z);
        if (flat.length() < 0.01) return null;
        Direction d = Direction.getNearest(flat.x, 0, flat.z);
        if (d.getAxis() == WallState.into(from).getAxis()
                || e.level().noCollision(e, e.getBoundingBox().deflate(0.01).move(d.getStepX() * 0.06, 0, d.getStepZ() * 0.06))) return null;
        int next = d.get2DDataValue();
        Vec3 feet = WallState.inner(e, e.position(), from, next);
        return feet == null || !WallState.fits(e, feet, next) ? null : new To(next, feet, true);
    }

    /** Грань from (−1 — верх блока) кончилась, а персонаж идёт дальше в сторону way: переход через край или null — на соседней грани нет места. */
    public static To edge(Entity e, int from, Vec3 way) {
        Direction in = from < 0 ? Direction.DOWN : WallState.into(from);
        double best = 2;
        for (int i = 0; i < 2; i++) {
            // Сначала сторона, куда идёт быстрее, потом другая (у угла блока).
            Direction to = null;
            double most = 0.01;
            for (Direction d : Direction.values()) {
                double v = way.x * d.getStepX() + way.y * d.getStepY() + way.z * d.getStepZ();
                if (d.getAxis() == in.getAxis() || v <= most || v >= best) continue;
                to = d;
                most = v;
            }
            if (to == null) return null;
            best = most;
            int side = to == Direction.UP ? -1 : to == Direction.DOWN ? WallState.CEILING : to.getOpposite().get2DDataValue();
            Vec3 feet = WallState.over(e, e.position(), from, side);
            boolean inner = feet == null;
            if (inner) feet = WallState.inner(e, e.position(), from, side);
            if (feet != null && WallState.fits(e, feet, side)) return new To(side, feet, inner);
        }
        return null;
    }

    private WallStep() {}
}
