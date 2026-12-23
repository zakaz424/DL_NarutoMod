package net.chakrajutsu.chakra;

import net.minecraft.world.phys.Vec3;

/**
 * Прыжок из подката (хозяин 23.12, 0.9.0.7): во время подката и ещё slideJumpTicks после него обычный прыжок выше (slideJumpHigher по высоте)
 * и дальше (slideJumpFarther по скорости вперёд). Вперёд не быстрее самого быстрого подката: цепочка подкатов не разгоняет без конца.
 */
public final class SlideJump {
    /** Скорость прыжка v (уже с толчком прыжка) после прибавки; most — предел скорости вперёд (самый быстрый подкат). */
    public static Vec3 boost(Vec3 v, double most) {
        double up = v.y > 0 ? v.y * Math.sqrt(1.0 + ServerConfig.slideJumpHigher()) : v.y; // высота растёт как квадрат скорости вверх
        double h = v.horizontalDistance(), want = h * (1.0 + ServerConfig.slideJumpFarther());
        double k = h < 1.0E-6 ? 1.0 : Math.min(want, Math.max(h, most)) / h;
        return new Vec3(v.x * k, up, v.z * k);
    }

    private SlideJump() {}
}