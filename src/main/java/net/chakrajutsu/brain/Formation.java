package net.chakrajutsu.brain;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Место в строю — отдельная сменная часть: мозг спрашивает, где стоять, а не решает сам. */
public interface Formation {
    Vec3 place(LivingEntity leader, int slot, int slots);

    /** Старая: полукольцо за спиной ведущего, радиус растёт с числом (когда «Охрана» выключена в настройках). */
    Formation RING = (leader, slot, slots) -> {
        double r = 1.8 + 0.25 * slots;
        double a = Math.toRadians(leader.getYRot() + 90 + 180.0 * (slot + 0.5) / Math.max(1, slots));
        return leader.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
    };

    /** Охрана: перед ведущим просвет (градусы) — прямо по взгляду никто не встаёт, прицел не упирается в своего клона. */
    static final double FRONT_GAP = 70;

    /** Охрана (0.9.1.6): кольцо вокруг ведущего со всех сторон, первые — по бокам впереди; прямо перед ним просвет FRONT_GAP. */
    static Vec3 around(LivingEntity leader, int slot, int slots, double r) {
        int n = Math.max(1, slots);
        // Места парами: правый-передний и левый-передний, дальше к спине; при нечётном числе последний — ровно за спиной.
        boolean odd = n % 2 == 1, behind = odd && n >= 3 && slot == n - 1;
        double step = n == 1 ? 0 : odd ? (180 - FRONT_GAP / 2) / ((n - 1) / 2) : (360 - FRONT_GAP) / (n - 1);
        double off = n == 1 ? 90 : behind ? 180 : FRONT_GAP / 2 + step * (slot / 2);
        double side = slot % 2 == 0 ? 1 : -1;
        double a = Math.toRadians(leader.getYRot() + 90 + side * off);
        return leader.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
    }

    /**
     * Окружение с просветом: клоны стоят ровно по дуге вокруг цели, а со стороны ведущего (from) оставлен просвет gap градусов,
     * чтобы строй не закрывал ему цель. sway — лёгкое покачивание вдоль дуги (градусы), чтобы стоящие не замирали.
     */
    static Vec3 arc(LivingEntity target, Vec3 from, int slot, int slots, double r, double gap, double sway) {
        double base = Math.toDegrees(Math.atan2(from.z - target.getZ(), from.x - target.getX()));
        double a = Math.toRadians(base + gap / 2 + (360.0 - gap) * (slot + 0.5) / Math.max(1, slots) + sway);
        return target.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
    }

    /**
     * Клин (0.9.1.8): углом впереди ведущего, парами справа и слева, каждый ряд дальше и шире. Ближние стоят не уже FRONT_GAP/2 от взгляда —
     * прицел и броски свободны.
     */
    public static Vec3 wedge(LivingEntity leader, int slot, int slots) {
        int row = slot / 2 + 1;
        double side = slot % 2 == 0 ? 1 : -1, fwd = 1.0 + 1.1 * row, lat = 1.2 * row + 0.4;
        Vec3 f = Vec3.directionFromRotation(0, leader.getYRot()), r = new Vec3(-f.z, 0, f.x);
        return leader.position().add(f.scale(fwd)).add(r.scale(side * lat));
    }

    /** Цепь: ровная линия поперёк взгляда ведущего, по обе стороны от него, шаг step. */
    public static Vec3 chain(LivingEntity leader, int slot, int slots, double step) {
        int k = slot / 2 + 1;
        double side = slot % 2 == 0 ? 1 : -1;
        Vec3 f = Vec3.directionFromRotation(0, leader.getYRot()), r = new Vec3(-f.z, 0, f.x);
        return leader.position().add(r.scale(side * step * k));
    }

    /** Рассредоточиться: ровно по кругу вокруг ведущего, соседи в gap блоков друг от друга (радиус не больше 12). */
    public static Vec3 scatter(LivingEntity leader, int slot, int slots, double gap) {
        int n = Math.max(1, slots);
        double r = n == 1 ? gap / 2 : Math.max(gap / 2, Math.min(12, gap / 2 / Math.sin(Math.PI / n)));
        double a = Math.toRadians(leader.getYRot() + 90 + 360.0 * slot / n);
        return leader.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
    }

    /** Можно ли тут стоять: под ногами крепкая опора без жидкости, на месте ступней и головы пусто, без воды, лавы и огня. */
    public static boolean standable(net.minecraft.world.level.Level lv, net.minecraft.core.BlockPos f) {
        net.minecraft.core.BlockPos down = f.below();
        if (!lv.getBlockState(down).isFaceSturdy(lv, down, net.minecraft.core.Direction.UP) || !lv.getFluidState(down).isEmpty()) return false;
        for (net.minecraft.core.BlockPos q : new net.minecraft.core.BlockPos[] {f, f.above()}) {
            var st = lv.getBlockState(q);
            if (!st.getCollisionShape(lv, q).isEmpty() || !lv.getFluidState(q).isEmpty() || st.is(net.minecraft.tags.BlockTags.FIRE)) return false;
        }
        return true;
    }

    /** Ближайшее безопасное место к want (в стене, над обрывом, в воде и лаве не стоят): до 3 блоков вбок и 3 по высоте; нет — fallback. */
    public static Vec3 safe(net.minecraft.world.level.Level lv, Vec3 want, Vec3 fallback) {
        net.minecraft.core.BlockPos base = net.minecraft.core.BlockPos.containing(want);
        int[] dys = {0, 1, -1, 2, -2, 3, -3};
        for (int r = 0; r <= 3; r++) {
            Vec3 best = null;
            double bd = Double.MAX_VALUE;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                for (int dy : dys) {
                    net.minecraft.core.BlockPos f = base.offset(dx, dy, dz);
                    if (!standable(lv, f)) continue;
                    Vec3 at = r == 0 ? new Vec3(want.x, f.getY(), want.z) : Vec3.atBottomCenterOf(f);
                    double d = at.distanceToSqr(want);
                    if (d < bd) { bd = d; best = at; }
                    break;
                }
            }
            if (best != null) return best;
        }
        return fallback;
    }

    /**
     * Укрытие для засады: место, где можно стоять, рядом с ним на высоте головы присевшего что-то твёрдое или листва (куст, стена, дерево),
     * и враг (если известен) его не видит. Ищется сеткой через 2 блока в радиусе r от center; занятые другими (taken) — не ближе 1,5 блока.
     * Ближайшее к from; нет — null.
     */
    public static Vec3 cover(net.minecraft.world.level.Level lv, Vec3 center, Vec3 from, LivingEntity enemy, double r, java.util.List<Vec3> taken) {
        net.minecraft.core.BlockPos c = net.minecraft.core.BlockPos.containing(center);
        int big = (int) r;
        int[] dys = {0, 1, -1, 2, -2, 3, -3};
        Vec3 best = null;
        double bd = Double.MAX_VALUE;
        for (int dx = -big; dx <= big; dx += 2) for (int dz = -big; dz <= big; dz += 2) {
            if (dx * dx + dz * dz > r * r) continue;
            for (int dy : dys) {
                net.minecraft.core.BlockPos f = c.offset(dx, dy, dz);
                if (!standable(lv, f)) continue;
                Vec3 at = Vec3.atBottomCenterOf(f);
                boolean free = true;
                for (Vec3 t : taken) if (t.distanceToSqr(at) < 2.25) { free = false; break; }
                if (free && sheltered(lv, f) && (enemy == null || !seen(lv, enemy, at))) {
                    double d = at.distanceToSqr(from);
                    if (d < bd) { bd = d; best = at; }
                }
                break;
            }
        }
        return best;
    }

    private static boolean sheltered(net.minecraft.world.level.Level lv, net.minecraft.core.BlockPos f) {
        net.minecraft.core.BlockPos head = f.above();
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            net.minecraft.core.BlockPos q = head.relative(d);
            var st = lv.getBlockState(q);
            if (!st.getCollisionShape(lv, q).isEmpty() || st.is(net.minecraft.tags.BlockTags.LEAVES)) return true;
        }
        return false;
    }

    private static boolean seen(net.minecraft.world.level.Level lv, LivingEntity enemy, Vec3 at) {
        var hit = lv.clip(new net.minecraft.world.level.ClipContext(enemy.getEyePosition(), at.add(0, 1.0, 0),
                net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, enemy));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** Окружение: ровный круг вокруг цели; turn — поворот круга (градусы), чтобы стоящие не замирали. */
    static Vec3 circle(LivingEntity target, int slot, int slots, double r, double turn) {
        double a = Math.toRadians(turn + 360.0 * slot / Math.max(1, slots));
        return target.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
    }
}
