package net.chakrajutsu.chakra;

import java.util.List;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Уступ в блок высотой перед персонажем: запрыгнуть на него он должен всегда — и обычным прыжком, и на чакре. */
public final class Ledge {
    /** Выше обычный прыжок не берёт; дальше NEAR уступ ещё не «вплотную». */
    public static final double JUMPABLE = 1.2, NEAR = 0.5;
    private static final double STEP = 0.0625;

    /** Высота уступа вплотную по ходу way (0 — его нет, он выше прыжка или над ним нет места). */
    public static double ahead(Entity e, AABB box, Vec3 way) {
        Vec3 flat = new Vec3(way.x, 0, way.z);
        if (flat.lengthSqr() < 1.0E-6) return 0;
        flat = flat.normalize();
        Vec3 x = new Vec3(flat.x, 0, 0), z = new Vec3(0, 0, flat.z);
        // Наискосок в угол ямы: скользит вдоль одной из стен, поэтому смотрит и каждую сторону отдельно.
        for (Vec3 d : Math.abs(flat.x) > Math.abs(flat.z) ? new Vec3[]{flat, x, z} : new Vec3[]{flat, z, x}) {
            if (d.lengthSqr() < 0.1) continue;
            double h = height(e, box, d.normalize().scale(NEAR));
            if (h > 0) return h;
        }
        return 0;
    }

    private static double height(Entity e, AABB box, Vec3 move) {
        if (clear(e, box, move)) return 0;
        for (double r = STEP; r <= JUMPABLE; r += STEP) {
            AABB up = box.move(0, r, 0);
            if (!e.level().noCollision(e, up.deflate(0.001))) return 0; // головой в потолок
            if (clear(e, up, move)) return r;
        }
        return 0;
    }

    /** Свободен ли путь: ящик box проходит сдвиг целиком. */
    public static boolean clear(Entity e, AABB box, Vec3 move) {
        return e.level().noCollision(e, box.deflate(0.001)) && Entity.collideBoundingBox(e, move, box, e.level(), List.of()).distanceToSqr(move) < 1.0E-6;
    }

    /**
     * На сколько приподнять ящик, чтобы со скоростью v переступить ступеньки на пути следующего тика: на каждом куске пути не выше step,
     * всего не выше most. Дальше по пути стена — переступает то, что перед ней. 0 — поднимать незачем или некуда.
     */
    public static double step(Entity e, AABB box, Vec3 v, double step, double most) {
        double len = v.horizontalDistance();
        if (len < 1.0E-3) return 0;
        // Сначала движение по вертикали — как в самой игре.
        double dy = Entity.collideBoundingBox(e, new Vec3(0, v.y, 0), box, e.level(), List.of()).y;
        Vec3 path = new Vec3(v.x, 0, v.z).scale((len + 0.1) / len);
        int n = (int) Math.ceil(path.length() / 0.8);
        Vec3 part = path.scale(1.0 / n);
        AABB at = box.move(0, dy, 0);
        double rise = 0;
        int passed = 0;
        for (; passed < n; passed++) {
            double r = 0;
            while (r <= step && !clear(e, at.move(0, r, 0), part)) r += 0.125;
            if (r > step || rise + r > most) break;
            rise += r;
            at = at.move(part.x, r, part.z);
        }
        if (rise <= 0) return 0;
        double lift = rise + Math.min(0, dy);
        AABB up = box.move(0, lift, 0);
        return e.level().noCollision(e, up.deflate(0.001)) && clear(e, up.move(0, Math.max(0, dy), 0), part.scale(passed)) ? lift : 0;
    }

    private Ledge() {}
}
