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

    // ------------------------------------------------------------------ полёт на чакре: им пользуются и сам полёт (ClientMovement), и прицел (JumpPath)

    /** Ступенька, которую полёт переступает: за раз и всего за тик; медленнее STEP_FROM (блоков в тик) — не переступает. */
    public static final double STEP_UP = 1.0625, STEP_MOST = 2.2, STEP_FROM = 0.15;
    /** Полёт огибает препятствие впереди: на сколько тиков смотреть, какой высоты оно может быть, с какой скоростью подняться; медленнее LIFT_FROM — нет. */
    private static final int LOOK_AHEAD = 8;
    public static final double LIFT_HEIGHT = 3.25, LIFT_FROM = 0.4;
    private static final double LIFT_SPEED = 0.9;
    /** С какого подъёма (доля длины) рывок — вверх: вплотную к стене он летит вдоль неё. */
    public static final double RISING = 0.2;
    private static final double STRAIGHT_UP = 0.65;
    /** На сколько сдвинуться вбок, чтобы не зацепить головой угол блока; какой высоты проход над головой ищет. */
    private static final double NUDGE = 0.35, NUDGE_UP = 1.5;

    /**
     * Полёт просчитывается на несколько тиков вперёд. Впереди невысокое препятствие, а приземлиться до него не успеть — с какой скоростью
     * подниматься сейчас, чтобы пройти над ним; 0 — незачем или это стена. dashLeft — сколько тиков ещё летит рывком, g — тяжесть.
     */
    public static double lift(Entity e, AABB start, Vec3 v, int dashLeft, double g) {
        int n = (int) Math.ceil(v.horizontalDistance() / 0.8);
        Vec3 part = new Vec3(v.x / n, 0, v.z / n);
        AABB at = start;
        double vy = v.y;
        for (int k = 1; k <= LOOK_AHEAD; k++) {
            double dy = Entity.collideBoundingBox(e, new Vec3(0, vy, 0), at, e.level(), List.of()).y;
            if (vy < 0 && dy > vy + 1.0E-4) return 0; // раньше приземлится
            at = at.move(0, dy, 0);
            for (int i = 0; i < n; i++) {
                if (!clear(e, at, part)) {
                    double r = 0.125;
                    while (r <= LIFT_HEIGHT && !clear(e, at.move(0, r, 0), part)) r += 0.125;
                    double rise = at.minY + r - start.minY + 0.1;
                    return r > LIFT_HEIGHT || rise > LIFT_HEIGHT ? 0 : Math.min(LIFT_SPEED, rise / k);
                }
                at = at.move(part);
            }
            if (k >= dashLeft) vy = (vy - g * 0.55) * Limbs.DRAG;
        }
        return 0;
    }

    /** Стены вплотную, в которые направлен рывок вверх: скорость в них уходит в подъём. Таких нет — то же самое d. */
    public static Vec3 alongWall(Entity e, AABB box, Vec3 d) {
        if (d.y < RISING) return d;
        double into = 0;
        for (Vec3 side : new Vec3[]{new Vec3(Math.signum(d.x), 0, 0), new Vec3(0, 0, Math.signum(d.z))}) {
            double v = d.dot(side);
            if (v < 0.01 || e.level().noCollision(e, box.deflate(0.001).move(side.scale(0.15)))) continue;
            into += v * v;
        }
        return into <= 0 ? d : new Vec3(d.x, Math.max(d.y, Math.min(STRAIGHT_UP, Math.sqrt(d.y * d.y + into * STRAIGHT_UP * STRAIGHT_UP))), d.z);
    }

    /**
     * Рывок со скоростью v задел стену или потолок: вдоль стены летит дальше вверх, под потолком — с той же скоростью вперёд. Новая скорость
     * или null — упёрся. stops — в темпе: не скользит, от стены отскакивают.
     */
    public static Vec3 skims(Vec3 v, boolean wall, boolean roof, boolean stops) {
        if (stops || v.y <= 0) return null;
        if (roof) {
            double h = v.horizontalDistance();
            return h < 0.2 || wall ? null : new Vec3(v.x, 0, v.z).scale(v.length() / h);
        }
        return v.y >= RISING * v.length() ? v : null;
    }

    /**
     * Рывок или прыжок на чакре вверх задел стену боком (0.9.1.7, автор: «делаю прыжок в стену, будто бьюсь головой об потолок»): убрать
     * только скорость В стену, вверх и вдоль неё лететь дальше. Какая ось упёрлась — пробуем сдвинуть ящик на чуть-чуть по каждой.
     * null — не понять, во что упёрся (обе оси свободны), или скорость не вверх: решает прежнее правило.
     */
    public static final double SLIDE_PROBE = 0.06, SLIDE_MIN_UP = 0.05;

    public static Vec3 slide(Entity e, AABB box, Vec3 v) {
        if (v.y <= SLIDE_MIN_UP) return null;
        double x = v.x, z = v.z;
        boolean bx = Math.abs(x) > 1.0E-4 && !e.level().noCollision(e, box.move(Math.signum(x) * SLIDE_PROBE, 0, 0));
        boolean bz = Math.abs(z) > 1.0E-4 && !e.level().noCollision(e, box.move(0, 0, Math.signum(z) * SLIDE_PROBE));
        if (!bx && !bz) return null;
        return new Vec3(bx ? 0 : x, v.y, bz ? 0 : z);
    }
    /** Сколько свободно над головой, но не больше most. */
    public static double headroom(Entity e, AABB box, double most) {
        return Entity.collideBoundingBox(e, new Vec3(0, most, 0), box.deflate(0.001), e.level(), List.of()).y;
    }

    /** Прыгает вверх, а над краем макушки угол блока: на сколько отступить из-под него (ZERO — незачем или некуда). */
    public static Vec3 corner(Entity e, AABB box) {
        if (headroom(e, box, NUDGE_UP) > NUDGE_UP - 0.01) return Vec3.ZERO;
        for (double r = 0.05; r <= NUDGE; r += 0.05) {
            for (int k = 0; k < 8; k++) {
                Vec3 by = new Vec3(Math.signum(Math.round(Math.cos(k * Math.PI / 4) * 10)) * r, 0, Math.signum(Math.round(Math.sin(k * Math.PI / 4) * 10)) * r);
                if (clear(e, box, by) && e.level().noCollision(e, box.deflate(0.001).move(by).expandTowards(0, NUDGE_UP, 0))) return by;
            }
        }
        return Vec3.ZERO;
    }

    /** По пути над головой блок: летит под ним — ниже, зато на ту же длину и с той же скоростью. */
    public static Vec3 underRoof(Entity e, AABB box, Vec3 d, double distance, int ticks) {
        for (int pass = 0; pass < 3 && d.y > 0.01 && d.horizontalDistance() > 0.1; pass++) {
            Vec3 step = d.scale(distance / ticks);
            AABB start = box.deflate(0.001), at = start;
            double rise = -1;
            for (int k = 0; k < ticks; k++) {
                double up = Entity.collideBoundingBox(e, new Vec3(0, step.y, 0), at, e.level(), List.of()).y;
                at = at.move(0, up, 0);
                if (up < step.y - 1.0E-4) {
                    rise = Math.max(0, at.minY - start.minY - 0.05);
                    break;
                }
                at = at.move(Entity.collideBoundingBox(e, new Vec3(step.x, 0, step.z), at, e.level(), List.of()));
            }
            if (rise < 0) return d;
            double y = Math.min(d.y, rise / distance), h = Math.sqrt(Math.max(0, d.lengthSqr() - y * y)) / d.horizontalDistance();
            d = new Vec3(d.x * h, y, d.z * h);
        }
        return d;
    }

    private Ledge() {}
}
