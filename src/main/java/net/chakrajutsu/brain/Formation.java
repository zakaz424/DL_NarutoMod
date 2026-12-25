package net.chakrajutsu.brain;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Место в строю — отдельная сменная часть: мозг спрашивает, где стоять, а не решает сам. Формации хозяин ещё обсуждает. */
public interface Formation {
    Vec3 place(LivingEntity leader, int slot, int slots);

    /** Пока единственная: полукольцо за спиной ведущего, радиус растёт с числом. */
    Formation RING = (leader, slot, slots) -> {
        double r = 1.8 + 0.25 * slots;
        double a = Math.toRadians(leader.getYRot() + 90 + 180.0 * (slot + 0.5) / Math.max(1, slots));
        return leader.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
    };
}