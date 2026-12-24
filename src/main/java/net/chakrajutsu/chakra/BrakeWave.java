package net.chakrajutsu.chakra;

import net.minecraft.world.phys.Vec3;

/**
 * Волна при резкой остановке на воде на предельной скорости (хозяин и художник 24.12, 0.9.0.10): отталкивает тех, кто впереди, без урона.
 * Область — как у рисунка (client.WaterShapes.surge): вперёд до REACH блоков, вбок до SIDE, по высоте до HIGH от воды.
 */
public final class BrakeWave {
    public static final double REACH = 9, SIDE = 2.2, HIGH = 2.5;
    /** Не чаще раза в столько тиков (как и рисунок). */
    public static final int COOLDOWN = 40;

    private BrakeWave() {}

    /** Сколько вперёд по волне стоит target (0…REACH), или −1, если волна его не задевает. dx, dz — единичное направление бега. */
    public static double along(Vec3 from, double dx, double dz, Vec3 target) {
        Vec3 d = target.subtract(from);
        double ahead = d.x * dx + d.z * dz, side = Math.abs(d.x * dz - d.z * dx);
        return ahead < 0 || ahead > REACH || side > SIDE || Math.abs(d.y) > HIGH ? -1 : ahead;
    }

    /** Толчок на таком расстоянии: у самого игрока сила push, у края волны — половина; чуть вверх, чтобы оторвало от воды. */
    public static Vec3 push(double ahead, double dx, double dz, double push) {
        double k = push * (1 - 0.5 * Math.min(1, ahead / REACH));
        return new Vec3(dx * k, 0.25 * Math.min(1, push), dz * k);
    }
}