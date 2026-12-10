package net.narutomod.chakra;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Хождение по стене как смена «низа» (идея — как в модах на смену гравитации, код свой):
 * пока игрок стоит на стене, его «низ» — в стену. Позиция (ступни) лежит на поверхности стены,
 * хитбокс повёрнут — 1,8 блока от стены наружу, 0,6 × 0,6 поперёк; глаза — в 1,62 от стены.
 * Сторона стены на сервере — в CastState (с клиента приходит в MovementStatePayload), на клиенте —
 * в CLIENT (свой игрок — из ClientMovement, другие — из BodyStatePayload).
 */
public final class WallState {
    public static final double EYE = 1.62, LENGTH = 1.8, HALF = 0.3;
    /**
     * Встал на стену с земли: ступни выше прежних на столько — тело ложится горизонтально на уровне прежних глаз,
     * камера по высоте почти не меняется, только поворачивается. Зацеп в воздухе — на уровне груди (AIR_RAISE).
     */
    public static final double RAISE = 1.5, AIR_RAISE = 0.9;
    /** На стене линия тела (глаза) не ближе этого к земле и не ближе CEIL_CLEAR к потолку. */
    public static final double GROUND_CLEAR = 1.4, CEIL_CLEAR = 1.0;
    /** Клиент: id игрока → сторона стены (Direction 2D). */
    public static final Map<Integer, Integer> CLIENT = new ConcurrentHashMap<>();

    public static int side(Entity e) {
        if (!(e instanceof Player p) || e.level() == null) return -1;
        if (e.level().isClientSide()) return CLIENT.getOrDefault(e.getId(), -1);
        if (!p.hasData(ModAttachments.CAST)) return -1;
        return p.getData(ModAttachments.CAST).wallSide - 1;
    }

    /** Нормаль стены наружу. */
    public static Vec3 out(int side) {
        Direction d = Direction.from2DDataValue(side);
        return new Vec3(-d.getStepX(), 0, -d.getStepZ());
    }

    public static AABB box(Vec3 feet, int side) {
        Vec3 n = out(side);
        double x0 = feet.x, x1 = feet.x + n.x * LENGTH, z0 = feet.z, z1 = feet.z + n.z * LENGTH;
        if (n.x == 0) { x0 = feet.x - HALF; x1 = feet.x + HALF; }
        if (n.z == 0) { z0 = feet.z - HALF; z1 = feet.z + HALF; }
        return new AABB(Math.min(x0, x1), feet.y - HALF, Math.min(z0, z1), Math.max(x0, x1), feet.y + HALF, Math.max(z0, z1));
    }

    public static Vec3 eye(Vec3 feet, int side) {
        return feet.add(out(side).scale(EYE));
    }

    /** Встал на стену: ступни переносятся на поверхность стены (центр был в 0,3 от неё). */
    public static Vec3 onWall(Vec3 pos, int side) {
        return onWall(pos, side, RAISE);
    }

    public static Vec3 onWall(Vec3 pos, int side, double raise) {
        return pos.add(out(side).scale(-HALF)).add(0, raise, 0);
    }

    /** Пространство под телом на стене до GROUND_CLEAR (от линии тела); чуть отодвинуто от самой стены. */
    public static AABB below(Vec3 feet, int side) {
        AABB b = box(feet, side).move(out(side).scale(0.01)).deflate(0.001);
        return new AABB(b.minX, feet.y - GROUND_CLEAR, b.minZ, b.maxX, b.minY, b.maxZ);
    }

    /** Тело на стене с запасом до земли и потолка (для входа и зацепа). */
    public static AABB clearance(Vec3 feet, int side) {
        AABB b = box(feet, side).move(out(side).scale(0.01)).deflate(0.001);
        return new AABB(b.minX, feet.y - GROUND_CLEAR, b.minZ, b.maxX, feet.y + CEIL_CLEAR, b.maxZ);
    }

    /** Сошёл со стены: обратно в обычную стойку у стены (чуть ниже, чтобы не задеть потолок). */
    public static Vec3 offWall(Vec3 pos, int side) {
        return pos.add(out(side).scale(HALF)).add(0, -0.3, 0);
    }

    private WallState() {}
}