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

    /** Охрана (0.9.1.6): кольцо вокруг ведущего со всех сторон, первые — по бокам впереди. */
    static Vec3 around(LivingEntity leader, int slot, int slots, double r) {
        double a = Math.toRadians(leader.getYRot() + 90 + 45 + 360.0 * slot / Math.max(1, slots));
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
