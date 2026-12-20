package net.chakrajutsu.chakra;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Полёт в темпе после нажатия: персонаж не зависает, а долетает до опоры чуть медленнее, касается её и только тогда отскакивает. Путь тот же,
 * которым он летел, поэтому мимо блока, от которого отскакивает, не пронесётся. У противника и на стене — не висит, а плывёт и понемногу оседает.
 */
public final class TempoFlight {
    /** До опоры летит на столько тиков дольше, чем летел бы (это время на выбор направления), но не меньше и не больше этого. */
    private static final int SLOWER = 2, LEAST = 3, MOST = 8;
    /** Столько тиков скользит по опоре, которой уже коснулся. Не коснулся за LATE тиков сверх расчёта — отскока нет. */
    public static final int TOUCHED = 3, LATE = 3;
    /** До стены, мимо которой пролетает: столько тиков, отсюда достаёт (блоки от тела) и на столько назад ещё подтянется. */
    public static final int WALL_TIME = 4;
    public static final double WALL_REACH = 1.1, WALL_BACK = 2.5;
    /** Целится чуть вглубь опоры, чтобы коснуться её наверняка. */
    private static final double INTO = 0.25;
    /** Плывёт у противника или по стене: тяготение слабее, по горизонтали — по инерции, большая скорость гаснет быстрее. */
    private static final double GRAVITY = 0.3, KEEP = 0.92, FAST = 0.6, KEEP_FAST = 0.78, SINK = 0.06, RISE = 0.25;

    /** За сколько тиков долетит до опоры, до которой оставалось landing тиков. */
    public static int time(int landing) {
        return Mth.clamp(landing + SLOWER, LEAST, MOST);
    }

    /** Точка опоры hit с нормалью normal: куда лететь, чтобы её коснуться. */
    public static Vec3 aim(Vec3 hit, Vec3 normal) {
        return hit.subtract(normal.scale(INTO));
    }

    /** Скорость на следующий тик: ровно, без остановок, к target за left тиков. */
    public static Vec3 steer(Vec3 pos, Vec3 target, int left) {
        return target.subtract(pos).scale(1.0 / Math.max(1, left));
    }

    /**
     * Стена сбоку (нормаль out): куда лететь, чтобы её коснуться, сохранив сколько можно скорости v вдоль неё. last — где стена ещё была рядом:
     * чуть проскочил — подтянется назад. null — уже не достать.
     */
    public static Vec3 wall(Entity e, Vec3 v, Vec3 out, Vec3 last) {
        Vec3 along = v.subtract(out.scale(v.dot(out))).scale(0.5 * WALL_TIME), in = out.scale(-WALL_REACH);
        for (double f = 1; f >= 0; f -= 0.125) {
            Vec3 by = along.scale(f);
            if (near(e, by, out)) return e.position().add(by).add(in);
        }
        Vec3 back = last.subtract(e.position());
        back = back.subtract(out.scale(back.dot(out)));
        return back.length() <= WALL_BACK && near(e, back, out) ? e.position().add(back).add(in) : null;
    }

    /** Сдвинувшись на by, тело достанет до стены. */
    private static boolean near(Entity e, Vec3 by, Vec3 out) {
        var box = e.getBoundingBox().deflate(0.01).move(by);
        // Нижняя ступенька под ногами — не стена.
        box = box.setMinY(box.minY + 0.5);
        return e.level().noCollision(e, box) && !e.level().noCollision(e, box.expandTowards(out.scale(-WALL_REACH)));
    }

    /** Начинает плыть: скорость v без той части, что направлена в опору (нормаль out, может быть null). */
    public static Vec3 start(Vec3 v, Vec3 out) {
        if (out != null && v.dot(out) < 0) v = v.subtract(out.scale(v.dot(out)));
        return new Vec3(v.x, Mth.clamp(v.y, -SINK, RISE), v.z);
    }

    public static Vec3 drift(Vec3 v) {
        double h = v.horizontalDistance(), k = h > FAST ? Math.max(FAST / h, KEEP_FAST) : KEEP;
        return new Vec3(v.x * k, (v.y - Limbs.GRAVITY * GRAVITY) * Limbs.DRAG, v.z * k);
    }

    private TempoFlight() {}
}