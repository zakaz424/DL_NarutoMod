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

    /** Окружение: ровный круг вокруг цели; turn — поворот круга (градусы), чтобы стоящие не замирали. */
    static Vec3 circle(LivingEntity target, int slot, int slots, double r, double turn) {
        double a = Math.toRadians(turn + 360.0 * slot / Math.max(1, slots));
        return target.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
    }
}
