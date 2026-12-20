package net.chakrajutsu.chakra;

import java.util.List;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Где окажутся ступни после прыжка или рывка на чакре: полёт по тикам с настоящими столкновениями, по тем же формулам, что и само движение
 * (Limbs.jumpReach, Limbs.dashReach, ClientMovement). Ничего не двигает — для призрачного прицела (JumpGhost).
 */
public final class JumpPath {
    /** Дольше не считает; ниже места прыжка на столько блоков — тоже: там уже не видно, куда падает. */
    private static final int MOST = 160;
    private static final double DEEP = 32;

    /** Пологая дуга после рывка держится столько тиков (ClientMovement.tickDash). */
    private static final int GLIDE = 40;

    /** Полёт: где сейчас, куда летит по горизонтали (единичный вектор), что задел. */
    private static final class Flight {
        final Level level;
        final Entity who;
        final double bottom;
        Vec3 at;
        boolean landed, wall, roof;

        Flight(Level level, Entity who, Vec3 from) {
            this.level = level;
            this.who = who;
            at = from;
            bottom = from.y - DEEP;
        }

        /** Один тик: true — приземлился или дальше считать незачем. */
        boolean move(Vec3 v) {
            Vec3 real = Entity.collideBoundingBox(who, v, who.getDimensions(Pose.STANDING).makeBoundingBox(at), level, List.of());
            at = at.add(real);
            wall |= Math.abs(real.x - v.x) > 1.0E-5 || Math.abs(real.z - v.z) > 1.0E-5;
            roof = v.y > 0 && real.y < v.y - 1.0E-5;
            landed = v.y < 0 && real.y > v.y + 1.0E-5;
            return landed || at.y < bottom;
        }
    }

    /** Ловкость у верхней точки и в падении держит в воздухе дольше (ClientMovement.agilityAir). */
    private static double fall(double up, float agile) {
        double next = (up - Limbs.GRAVITY) * Limbs.DRAG;
        return next + Limbs.GRAVITY * (Math.abs(next) < 0.15 ? 0.5 * agile : next < 0 ? 0.2 * agile : 0) * Limbs.DRAG;
    }

    /**
     * Прыжок: v — начальная скорость, cruise — скорость вперёд, которую держит полёт (0 — не держит), least и most — её границы; keys — зажата
     * клавиша движения.
     */
    public static Vec3 leap(Level level, Entity who, Vec3 from, Vec3 v, double cruise, double least, double most, float speed, float agile, boolean keys) {
        Flight f = new Flight(level, who, from);
        double h = v.horizontalDistance(), up = v.y;
        Vec3 dir = h < 1.0E-4 ? Vec3.ZERO : new Vec3(v.x / h, 0, v.z / h);
        for (int t = 0; t < MOST; t++) {
            double push = keys && cruise > 0 ? t == 0 ? Limbs.RUN_PUSH : Limbs.AIR_PUSH : 0;
            if (f.move(dir.scale(h + push).add(0, up, 0))) break;
            if (f.wall) h = cruise = 0;
            up = fall(f.roof ? 0 : up, agile);
            if (cruise > 0) cruise = Limbs.airCruise(cruise, Access.airKeep(speed, up > 0), least, most, 0);
            h = cruise > 0 ? cruise : h * Limbs.AIR_KEEP;
        }
        return f.at;
    }

    /** Рывок: dir — куда (подъём уже ослаблен), distance блоков за ticks тиков; keys — клавиша движения зажата, и после него несёт дальше по дуге. */
    public static Vec3 dash(Level level, Entity who, Vec3 from, Vec3 dir, double distance, int ticks, boolean keys, double most, double plain, float speed,
                            float agile) {
        Flight f = new Flight(level, who, from);
        Vec3 v = dir.scale(distance / ticks);
        for (int t = 0; t < ticks; t++) {
            boolean down = f.move(v);
            if (down) return f.at;
            if (f.wall || f.roof) break;
        }
        double h = v.horizontalDistance();
        Vec3 flat = h < 1.0E-4 ? Vec3.ZERO : new Vec3(v.x / h, 0, v.z / h);
        boolean glide = keys && !f.wall;
        double up, cruise = 0;
        if (glide) {
            h = cruise = Math.min(most, h);
            up = Math.min(0.32, v.y * 0.45);
        } else { // клавиши отпущены или упёрся — встал как вкопанный и падает
            h = f.wall ? 0 : h * 0.06;
            up = Math.min(0, v.y * 0.5);
        }
        for (int t = 0; t < MOST; t++) {
            if (f.move(flat.scale(h + (glide ? Limbs.AIR_PUSH : 0)).add(0, up, 0))) break;
            if (f.wall) {
                h = cruise = 0;
                glide = false;
            }
            if (f.roof) up = 0;
            up = glide && t < GLIDE ? (up - Limbs.GRAVITY * 0.55) * Limbs.DRAG : fall(up, agile);
            if (cruise > 0) cruise = Limbs.airCruise(cruise, Access.airKeep(speed, up > 0), 0, most, plain);
            h = cruise > 0 ? cruise : (h + (glide ? Limbs.AIR_PUSH : 0)) * (glide && t < GLIDE ? 0.97 : Limbs.AIR_KEEP);
        }
        return f.at;
    }

    private JumpPath() {}
}
