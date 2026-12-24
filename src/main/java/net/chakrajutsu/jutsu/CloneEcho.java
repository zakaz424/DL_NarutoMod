package net.chakrajutsu.jutsu;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.entity.CloneEntity;

/**
 * Двойник — только картинка хозяина, поэтому всё, чем чакра хозяина видна со стороны, в тот же тик повторяется и у двойников:
 * искры заряда, свечение ладони и печатей, поток техники. Чакры, урона и давления за этим нет: чутьё и страх (Mobility.sense)
 * считают только игроков. Ауру щита двойнику рисует клиент (ShieldAura).
 */
final class CloneEcho {
    /**
     * Частицы у игрока и такие же, на том же месте относительно тела, у каждого его двойника. Параметры — как у sendParticles, а место и разброс — как
     * для стоящего на полу: на стене и потолке они поворачиваются вместе с телом, иначе «над ступнями» оказывалось бы сбоку вдоль стены.
     */
    static void particles(ServerPlayer p, ParticleOptions type, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        ServerLevel level = p.serverLevel();
        int side = net.chakrajutsu.chakra.WallState.side(p);
        Vec3 own = net.chakrajutsu.chakra.WallState.turn(new Vec3(x, y, z).subtract(p.position()), side).add(p.position());
        Vec3 wide = net.chakrajutsu.chakra.WallState.turn(new Vec3(dx, dy, dz), side);
        net.chakrajutsu.effect.Fx.send(level, type, own.x, own.y, own.z, count, count == 0 ? wide.x : Math.abs(wide.x), count == 0 ? wide.y : Math.abs(wide.y),
                count == 0 ? wide.z : Math.abs(wide.z), speed);
        for (CloneEntity clone : CloneEntity.of(p)) {
            // Двойник смотрит в свою сторону: место поворачивается вместе с ним.
            float turn = (float) Math.toRadians(p.yBodyRot - clone.yBodyRot);
            Vec3 at = new Vec3(x - p.getX(), y - p.getY(), z - p.getZ()).yRot(turn).add(clone.position());
            // count = 0: dx, dy, dz — не разброс, а направление полёта.
            Vec3 d = count == 0 ? new Vec3(dx, dy, dz).yRot(turn) : new Vec3(dx, dy, dz);
            net.chakrajutsu.effect.Fx.send(level, type, at.x, at.y, at.z, count, d.x, d.y, d.z, speed);
        }
    }

    /** Клочья чакры стягиваются к точке тела (Fx.gather); offset — от ног стоящего на полу, у двойников так же. */
    static void gather(ServerPlayer p, Vec3 offset, int count, double radius, double length, double seconds) {
        ServerLevel level = p.serverLevel();
        Vec3 own = net.chakrajutsu.chakra.WallState.turn(offset, net.chakrajutsu.chakra.WallState.side(p)).add(p.position());
        net.chakrajutsu.effect.Fx.gather(level, p, own.x, own.y, own.z, count, radius, length, seconds);
        for (CloneEntity clone : CloneEntity.of(p)) {
            Vec3 at = offset.yRot((float) Math.toRadians(p.yBodyRot - clone.yBodyRot)).add(clone.position());
            net.chakrajutsu.effect.Fx.gather(level, clone, at.x, at.y, at.z, count, radius, length, seconds);
        }
    }

    /** Чакра рвётся наружу от точки на высоте up (Fx.burst), у двойников так же. */
    static void burst(ServerPlayer p, double up, int count, double reach, double length) {
        Vec3 own = net.chakrajutsu.chakra.WallState.turn(new Vec3(0, up, 0), net.chakrajutsu.chakra.WallState.side(p)).add(p.position());
        net.chakrajutsu.effect.Fx.burst(p.serverLevel(), own.x, own.y, own.z, count, reach, length);
        for (CloneEntity clone : CloneEntity.of(p)) net.chakrajutsu.effect.Fx.burst(p.serverLevel(), clone.getX(), clone.getY() + up, clone.getZ(), count, reach, length);
    }

    /** Откуда и куда двойник «применяет» технику: рот на той же высоте, что у хозяина, взгляд — свой. */
    static Vec3 look(CloneEntity clone) {
        return clone.getViewVector(1f);
    }

    private CloneEcho() {}
}