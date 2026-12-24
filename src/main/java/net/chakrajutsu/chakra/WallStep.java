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

    /**
     * Стоит у края грани, где перейти некуда (0.9.0.10). Хитбокс ещё касается грани — прижиматься к ней, как раньше (null).
     * Уже не касается (перешагнул край: у угла потолка хозяин уходил на 0,35 за кромку) — вернуться на грань: шаг обратно вдоль неё.
     * Раньше прижим к потолку, которого над головой уже нет, тянул вверх 0,02 за тик без конца — персонаж улетал в небо.
     * Возвращает скорость; Vec3.ZERO — грани рядом нет вовсе, надо сойти с неё.
     */
    public static Vec3 backOnto(Entity e, int side) {
        return backOnto(e, side, e.getBoundingBox());
    }

    /** То же с заданным хитбоксом (для теста: повёрнутый хитбокс стоящего на грани). */
    public static Vec3 backOnto(Entity e, int side, net.minecraft.world.phys.AABB box) {
        Vec3 out = WallState.out(side);
        if (!e.level().noCollision(e, box.move(out.scale(-TOUCH)))) return null;
        Vec3 best = Vec3.ZERO;
        double bestFar = Double.MAX_VALUE;
        for (Direction d : Direction.values()) {
            Vec3 step = Vec3.atLowerCornerOf(d.getNormal());
            if (Math.abs(step.dot(out)) > 0.5) continue; // только вдоль грани
            for (double far = 0.1; far <= BACK_REACH + 1.0E-6 && far < bestFar; far += 0.1) {
                if (!holds(e, side, step.scale(far))) continue;
                bestFar = far;
                best = step.scale(BACK_SPEED);
                break;
            }
        }
        return best;
    }

    /**
     * Шаг у края, пока хитбокс касается грани (0.9.0.12): весь шаг, если после него касание остаётся; иначе та его составляющая по оси,
     * что касание сохраняет (скольжение вдоль края); ни одна — стоит. Так с края можно уйти обратно на грань или вдоль неё.
     */
    public static Vec3 whileTouching(Entity e, int side, Vec3 move) {
        return whileTouching(e, side, move, e.getBoundingBox());
    }

    /** То же с заданным хитбоксом (для теста). */
    public static Vec3 whileTouching(Entity e, int side, Vec3 move, net.minecraft.world.phys.AABB box) {
        if (move.lengthSqr() < 1.0E-8) return Vec3.ZERO;
        if (touches(e, side, box, move)) return move;
        Vec3 best = Vec3.ZERO;
        for (Direction.Axis axis : Direction.Axis.values()) {
            Vec3 part = Vec3.ZERO.with(axis, move.get(axis));
            if (part.lengthSqr() > best.lengthSqr() && touches(e, side, box, part)) best = part;
        }
        return best;
    }

    private static boolean touches(Entity e, int side, net.minecraft.world.phys.AABB box, Vec3 by) {
        return !e.level().noCollision(e, box.move(by).move(WallState.out(side).scale(-TOUCH)));
    }

    /** Насколько вдавить хитбокс в грань, проверяя касание; как далеко искать грань, чтобы вернуться; скорость возврата за тик. */
    static final double TOUCH = 0.06, BACK_REACH = 0.6, BACK_SPEED = 0.1;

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

    /**
     * Потолок: шаг, после которого под ступнями ничего не останется, а перейти через край некуда (на боковой грани нет места, неровный край
     * кроны), укорачивается — упирается в край, как присед на краю блока, и скользит вдоль него. Узкую ямку впереди по-прежнему
     * перешагивает, а где край ведёт на боковую грань — идёт на неё (ClientMovement.turnEdge).
     */
    public static Vec3 keepOn(Entity e, Vec3 move) {
        return keepOn(e, WallState.CEILING, move);
    }

    /**
     * То же для любой грани (стена или потолок, хозяин 23.12): со стены уходят только по пробелу. Шаг за край, где перейти некуда,
     * укорачивается — упирается, как присед на краю блока, и скользит вдоль края.
     */
    public static Vec3 keepOn(Entity e, int side, Vec3 move) {
        if (move.lengthSqr() < 1.0E-6 || holds(e, side, move) || !holds(e, side, Vec3.ZERO)) return move;
        double len = move.length();
        Vec3 dir = move.scale(1 / len);
        for (double d = len; d <= len + GAP; d += 0.05) if (holds(e, side, dir.scale(d))) return move; // ямка — перешагнёт
        if (edgeFrom(e, side, move)) return move;
        Vec3 along = null;
        for (Direction.Axis axis : Direction.Axis.values()) {
            Vec3 part = Vec3.ZERO.with(axis, move.get(axis));
            if (Math.abs(move.get(axis)) > 1.0E-3 && holds(e, side, part) && (along == null || part.lengthSqr() > along.lengthSqr())) along = part;
        }
        if (along != null) return along;
        double lo = 0, hi = 1;
        for (int i = 0; i < 8; i++) {
            double mid = (lo + hi) / 2;
            if (holds(e, side, move.scale(mid))) lo = mid;
            else hi = mid;
        }
        return move.scale(lo);
    }

    /** Найдётся ли переход через край потолка, если шагнуть на by (сам шаг не делается). */
    public static boolean edgeFrom(Entity e, Vec3 by) {
        return edgeFrom(e, WallState.CEILING, by);
    }

    /** Найдётся ли переход через край грани side, если шагнуть на by (сам шаг не делается). */
    public static boolean edgeFrom(Entity e, int side, Vec3 by) {
        double x = e.getX(), y = e.getY(), z = e.getZ();
        e.setPos(x + by.x, y + by.y, z + by.z);
        try {
            return edge(e, side, by) != null;
        } finally {
            e.setPos(x, y, z);
        }
    }

    /**
     * Плоскости у угла (нумерация хозяина, 0.9.0.1): 1 — потолок, 2 — стена перед тобой (бежишь вверх), 3 — пол, 4 — соседняя боковая стена.
     * Со стены 2 на стену 4 переходит, только если путь заметно отклонён вбок от «вверх по стене»: не меньше wallTurnAngle (по умолчанию 60°).
     * Раньше хватало малейшей боковой составляющей — и, чуть повернув взгляд, игрок случайно уходил на 4.
     */
    public static boolean turnsAside(Vec3 move) {
        double side = Math.sqrt(move.x * move.x + move.z * move.z), up = Math.abs(move.y);
        return Math.toDegrees(Math.atan2(side, up)) >= net.chakrajutsu.chakra.ServerConfig.wallTurnAngle();
    }

    /**
     * Со стены на потолок (с 4 или 2 на 1) — только если путь заметно идёт вверх: не меньше wallTurnAngle от горизонтали, как порог 2 → 4 (хозяин 23.12, 0.9.0.7).
     * Бег вдоль стены с Ctrl чуть приподнимает путь, и раньше под потолком персонаж сам лез на него.
     */
    public static boolean climbsUp(Vec3 move) {
        double side = Math.sqrt(move.x * move.x + move.z * move.z);
        return move.y > 0 && Math.toDegrees(Math.atan2(move.y, side)) >= net.chakrajutsu.chakra.ServerConfig.wallTurnAngle();
    }

    /** Упёрся на стене в соседний блок сбоку: переход на его стену или null. */
    public static To inner(Entity e, int from, Vec3 move) {
        Vec3 flat = new Vec3(move.x, 0, move.z);
        if (flat.length() < 0.01) return null;
        Direction d = Direction.getNearest(flat.x, 0, flat.z);
        if (d.getAxis() == WallState.into(from).getAxis()
                || from >= 0 && from < 4 && !turnsAside(move)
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
