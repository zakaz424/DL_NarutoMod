package net.chakrajutsu.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Инерция: разогнался на чакре быстрее FROM — касание земли не тормозит, несёт дальше, пока скорость не съест трение.
 * Встать раньше можно рывком вниз (ClientMovement.onChargeRelease; без чакры в ногах — с уроном), клавишей «назад» (S) с чакрой в ногах
 * (короткое скольжение) или о стену: там окно отскока, а не оттолкнулся — урон (Rhythm.crash). Медленнее FROM всё как было.
 * Перекат (Shift у самой земли) и подкат тоже несут дальше отсюда же (roll).
 */
final class Momentum {
    /** 120% скорости, с которой начинается темп (блоков в тик). */
    static final double FROM = 1.2 * Rhythm.TEMPO_IMPACT;
    /** С какой скоростью несёт по земле; почти отвесное падение (меньше DRIFT вбок) не несёт. */
    private static final double START_MIN = 0.75, START_MAX = 1.2, DRIFT = 0.2;
    /** Сколько скорости остаётся за тик: на земле, в воздухе (сорвался с края), когда тормозит «назад». Тише END — обычный шаг. */
    private static final double FRICTION = 0.94, AIR = 0.985, BRAKE = 0.7, END = 0.3;
    /** Как сильно клавиши поворачивают (за тик). */
    private static final double STEER = 0.08;
    /** Удар о стену тише этого — просто упёрся; задел её вскользь (доля скорости в стену меньше GLANCE) — скользит вдоль. */
    private static final double CRASH_MIN = 0.8, GLANCE = 0.5;
    /** Чакра ног на торможение клавишей «назад». */
    static final float BRAKE_COST = 4f;
    /** Перекат несёт не тише этого. */
    private static final double ROLL_MIN = 0.45;

    /** Перекат: несёт по dir со скоростью speed, как после быстрого приземления. */
    static void roll(Vec3 dir, double speed) {
        Momentum.dir = dir;
        Momentum.speed = Mth.clamp(speed, ROLL_MIN, START_MAX);
        braking = false;
        on = true;
    }

    private static double speed;
    private static Vec3 dir = Vec3.ZERO;
    private static boolean on = true, braking;

    static boolean active() {
        return speed > 0;
    }

    static void stop() {
        speed = 0;
        braking = false;
    }

    /** Рывок ещё летит: приземлением считается его конец. */
    static void flying() {
        stop();
        on = false;
    }

    /** Занят другим движением (держится, отскакивает, плывёт). */
    static void busy(boolean grounded) {
        stop();
        on = grounded;
    }

    /**
     * planned — скорость перед этим тиком (удар о землю её уже погасил), pace — скорость темпа или 0;
     * carries — летел на чакре и не рывком вниз и не точно на цель: такое приземление не останавливает.
     */
    static void tick(LocalPlayer p, Vec3 planned, double pace, boolean carries, boolean grounded, float legs) {
        boolean landed = grounded && !on;
        on = grounded;
        if (landed && speed <= 0 && carries && planned.horizontalDistance() >= DRIFT && Math.max(planned.length(), pace) >= FROM) {
            speed = Mth.clamp(planned.horizontalDistance(), START_MIN, START_MAX);
            dir = new Vec3(planned.x, 0, planned.z).normalize();
        }
        if (speed <= 0) return;
        Vec3 wall = p.horizontalCollision ? ClientMovement.wallHit(p, dir.scale(speed)) : null;
        if (wall != null) {
            double into = -dir.dot(wall);
            if (into >= GLANCE) {
                double hit = speed;
                stop();
                if (hit >= CRASH_MIN) Rhythm.crash(p, wall, hit);
                return;
            }
            dir = dir.add(wall.scale(into)).normalize();
            speed *= Math.sqrt(1 - into * into);
        }
        // Тормозит клавиша «назад» (S), а не Shift: Shift у самой земли — перекат, он скорость сохраняет.
        if (grounded && ClientMovement.inputForward() < 0 && (braking || legs >= BRAKE_COST)) {
            if (!braking) ClientMovement.brake(p, BRAKE_COST);
            braking = true;
        } else braking = false;
        speed *= braking ? BRAKE : grounded ? FRICTION : AIR;
        Vec3 v = p.getDeltaMovement();
        if (speed < END) {
            if (braking) {
                p.setDeltaMovement(0, v.y, 0);
                Rhythm.stop();
            }
            stop();
            return;
        }
        steer(p);
        p.setDeltaMovement(dir.x * speed, v.y, dir.z * speed);
        if (grounded && braking) dust(p); // без торможения пыль летит за ним сама (SpeedDust)
    }

    /** Клавишами можно чуть повернуть, но не развернуться и не остановиться. */
    private static void steer(LocalPlayer p) {
        float f = ClientMovement.inputForward(), s = ClientMovement.inputStrafe();
        if (f == 0 && s == 0) return;
        double yaw = Math.toRadians(p.getYRot()), sin = Math.sin(yaw), cos = Math.cos(yaw);
        Vec3 want = new Vec3(s * cos - f * sin, 0, f * cos + s * sin).normalize();
        if (want.dot(dir) > -0.3) dir = dir.add(want.scale(STEER)).normalize();
    }

    private static void dust(LocalPlayer p) {
        BlockState ground = p.level().getBlockState(BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ()));
        if (ground.isAir() || !ground.getFluidState().isEmpty()) return;
        for (int i = 0; i < 6; i++) {
            net.chakrajutsu.effect.Fx.add(p.level(), new BlockParticleOption(ParticleTypes.BLOCK, ground), p.getX() + (p.getRandom().nextDouble() - 0.5) * 0.5,
                    p.getY() + 0.1, p.getZ() + (p.getRandom().nextDouble() - 0.5) * 0.5, -dir.x * 0.1, 0.08, -dir.z * 0.1);
        }
        if (p.tickCount % 4 == 0) p.playSound(ground.getSoundType().getStepSound(), 0.5f, 0.8f);
    }

    private Momentum() {}
}
