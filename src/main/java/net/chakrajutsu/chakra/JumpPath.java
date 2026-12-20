package net.chakrajutsu.chakra;

import java.util.List;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Где окажутся ступни после прыжка или рывка на чакре: тот же полёт по тикам, что и настоящий (ClientMovement), — с толчком клавиш, разгоном,
 * ловкостью, скольжением по стенам, подъёмом над препятствиями и ступеньками. Обход препятствий у них общий (Ledge). Ничего не двигает — для
 * призрачного прицела (JumpGhost).
 */
public final class JumpPath {
    /** Дольше не считает; ниже места прыжка на столько блоков — тоже: там уже не видно, куда падает. */
    private static final int MOST = 160;
    private static final double DEEP = 32;
    /** Пологая дуга после рывка держится столько тиков (ClientMovement.tickDash); за столько тиков полёт набирает ступень разгона (Rhythm.grow). */
    private static final int GLIDE = 40, GROW = 14;
    /** Вернулся почти туда же, откуда прыгнул: прыжок просто вверх. */
    private static final double SAME = 0.7;

    /**
     * Условия полёта. keys — куда ведут зажатые клавиши (длина не больше 1, ZERO — отпущены); least, most, plain — границы скорости вперёд
     * (Limbs.airCruise); pace — во сколько раз быстрее падает от разгона; full — во сколько раз полёт сам разгонится; tempo — идёт темп;
     * shift — зажат Shift (препятствия не обходит); runs — бежит на чакре; sprint — бежит; lift — на сколько блоков ещё может подняться над препятствиями.
     */
    public record Rules(Vec3 keys, double least, double most, double plain, float speed, float agile, double pace, double full,
                        boolean tempo, boolean shift, boolean runs, boolean sprint, double lift) {
    }

    /** Куда прилетит; ground — там встанет, иначе это точка в воздухе: верх прыжка на месте или самая дальняя, а опоры под ней не видно. */
    public record End(Vec3 at, boolean ground) {
    }

    private static final class Flight {
        final Level level;
        final Entity who;
        final Rules r;
        final Vec3 from;
        AABB box;
        Vec3 at, v, top, far;
        boolean wall, roof, landed;
        double cruise, grown = 1, lift;
        int dashLeft, age;
        boolean glide;

        Flight(Level level, Entity who, Vec3 from, Rules r) {
            this.level = level;
            this.who = who;
            this.r = r;
            this.from = at = top = far = from;
            box = who.getDimensions(who.getPose()).makeBoundingBox(from);
            lift = r.lift;
        }

        void shift(Vec3 by) {
            at = at.add(by);
            box = box.move(by);
        }

        /** Движение одного тика, как в самой игре: толчок клавиш, столкновения, тяжесть и воздух. true — дальше считать незачем. */
        boolean travel() {
            boolean first = age++ == 0;
            Vec3 want = v.add(r.keys.scale((first ? Limbs.RUN_PUSH : Limbs.AIR_PUSH) / (r.sprint ? 1 : 1.3)));
            Vec3 real = Entity.collideBoundingBox(who, want, box, level, List.of());
            shift(real);
            boolean x = Math.abs(real.x - want.x) > 1.0E-5, z = Math.abs(real.z - want.z) > 1.0E-5;
            wall = x || z;
            roof = want.y > 0 && real.y < want.y - 1.0E-5;
            landed = want.y < 0 && real.y > want.y + 1.0E-5;
            if (at.y > top.y) top = at;
            if (at.y >= from.y) far = at;
            double keep = first ? Limbs.GROUND_KEEP : Limbs.AIR_KEEP;
            v = new Vec3(x ? 0 : want.x * keep, ((roof ? 0 : want.y) - Limbs.GRAVITY) * Limbs.DRAG, z ? 0 : want.z * keep);
            return landed || at.y < from.y - DEEP;
        }

        /** Rhythm.grow. */
        double grow() {
            double was = grown;
            if (was >= r.full) return 1;
            grown = Math.min(r.full, was + Access.airGrow(r.speed) * (r.full - 1) / GROW);
            return grown / was;
        }

        /** ClientMovement.tickCruise, agilityAir, fallFaster и clearPath — в том же порядке. */
        void after() {
            if (wall) cruise = 0;
            if (dashLeft <= 0 && cruise > 0) {
                double h = v.horizontalDistance(), keys = r.keys.length();
                if (h < 1.0E-3 || keys < 0.01 || r.keys.dot(v) / keys / h < -0.3) cruise = 0;
                else {
                    cruise = Limbs.airCruise(cruise * grow(), Access.airKeep(r.speed, v.y > 0), r.least, r.most, r.plain);
                    if (cruise > 0) v = new Vec3(v.x * cruise / h, v.y, v.z * cruise / h);
                }
            }
            if (dashLeft <= 0 && !glide && r.agile > 0) {
                double relief = Math.abs(v.y) < 0.15 ? 0.5 * r.agile : v.y < 0 ? 0.2 * r.agile : 0;
                v = new Vec3(v.x, Math.max(v.y + Limbs.GRAVITY * relief * Limbs.DRAG, -3.92 * (1 - 0.2 * r.agile)), v.z);
            }
            if (dashLeft <= 0 && r.pace > 1) v = new Vec3(v.x, Math.max(-3.9, v.y - Limbs.GRAVITY * (r.pace - 1) * Limbs.DRAG * (glide ? 0.55 : 1)), v.z);
            clearPath(false);
        }

        /** grounded — ещё не оторвался от земли. */
        void clearPath(boolean grounded) {
            if (r.shift || !r.tempo && !r.runs && dashLeft <= 0 && !glide) return;
            if (lift > 0 && v.horizontalDistance() >= Ledge.LIFT_FROM) {
                double need = Ledge.lift(who, box, v, dashLeft, Limbs.GRAVITY);
                if (need > 0 && need > v.y) {
                    lift -= need - Math.max(0, v.y);
                    v = new Vec3(v.x, need, v.z);
                }
            }
            if (grounded && v.y <= 0 || v.horizontalDistance() < Ledge.STEP_FROM) return;
            double up = Ledge.step(who, box, v, Ledge.STEP_UP, Ledge.STEP_MOST);
            if (up <= 0) return;
            shift(new Vec3(0, up, 0));
            if (v.y < 0) v = new Vec3(v.x, 0, v.z);
        }

        End end() {
            if (!landed) return new End(far, false);
            boolean same = at.subtract(from).horizontalDistance() < SAME && Math.abs(at.y - from.y) < SAME && top.y - from.y > 1;
            return same ? new End(top, false) : new End(at, true);
        }
    }

    /** Прыжок: v — начальная скорость, cruise — скорость вперёд, которую держит полёт (0 — не держит). */
    public static End leap(Level level, Entity who, Vec3 from, Vec3 v, double cruise, Rules r) {
        Flight f = new Flight(level, who, from, r);
        f.v = v;
        f.cruise = cruise;
        while (f.age < MOST && !f.travel()) f.after();
        return f.end();
    }

    /** Рывок: dir — куда (подъём уже ослаблен), distance блоков за ticks тиков; клавиша движения зажата — после него несёт дальше по дуге. */
    public static End dash(Level level, Entity who, Vec3 from, Vec3 dir, double distance, int ticks, Rules r) {
        Flight f = new Flight(level, who, from, r);
        if (dir.y >= Ledge.RISING) f.shift(Ledge.corner(who, f.box));
        Vec3 d = Ledge.underRoof(who, f.box, dir, distance, ticks), along = Ledge.alongWall(who, f.box, d);
        boolean skim = along != d, keys = r.keys.lengthSqr() > 1.0E-4;
        Vec3 dash = along.scale(distance / ticks);
        f.v = dash;
        f.dashLeft = ticks;
        f.clearPath(true);
        int glided = 0;
        while (f.age < MOST && !f.travel()) {
            if (f.dashLeft > 0) {
                boolean blocked = f.wall || f.roof && Math.abs(dash.y) > 0.3;
                if (blocked) {
                    Vec3 on = Ledge.skims(dash, f.wall, f.roof, r.tempo && !skim);
                    if (on != null) {
                        dash = on;
                        blocked = false;
                    }
                }
                if (!blocked) dash = dash.scale(f.grow());
                if (--f.dashLeft > 0 && !blocked) f.v = dash;
                else {
                    f.dashLeft = 0;
                    if (blocked || !keys) { // клавиши отпущены или упёрся — встал как вкопанный и падает; уступ в блок — запрыгивает
                        f.v = new Vec3(dash.x * 0.06, Math.min(0, dash.y * 0.5), dash.z * 0.06);
                        if (blocked && f.wall && !r.shift && !r.tempo && keys && Ledge.ahead(who, f.box, r.keys) > 0) f.v = new Vec3(0, Limbs.VANILLA_JUMP, 0);
                    } else {
                        double h = dash.horizontalDistance(), k = h < 1.0E-4 ? 0 : Math.min(r.most, h) / h;
                        f.cruise = h * k;
                        f.v = new Vec3(dash.x * k, Math.max(-1.2, Math.min(0.32, dash.y * 0.45)), dash.z * k);
                        f.glide = true;
                    }
                }
            } else if (f.glide) {
                if (f.wall || ++glided > GLIDE) f.glide = false;
                else {
                    double keep = f.v.horizontalDistance() < 0.8 ? 0.97 / 0.91 : 1;
                    f.v = new Vec3(f.v.x * keep, f.v.y + Limbs.GRAVITY * 0.45 * Limbs.DRAG, f.v.z * keep);
                }
            }
            f.after();
        }
        return f.end();
    }

    private JumpPath() {}
}
