package net.chakrajutsu.jutsu;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Подкат и слайд по воде на чакре (хозяин 23.12): за игроком расходятся две волны клином, из-под ног брызги веером.
 * Сила — от скорости. Сервер рассылает частицы всем, кто рядом.
 */
final class WaterSlide {
    private WaterSlide() {}

    static void tick(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 v = p.getKnownMovement();
        double speed = v.horizontalDistance();
        if (speed < 0.05) return;
        Vec3 dir = new Vec3(v.x, 0, v.z).normalize(), side = new Vec3(-dir.z, 0, dir.x);
        double y = Math.floor(p.getY() + 0.01) + 0.95 >= p.getY() ? p.getY() + 0.05 : p.getY();
        float power = (float) Math.min(1.0, speed / 0.6);
        // Две волны клином: точки по обе стороны, отходящие назад и в стороны.
        for (int i = 1; i <= 3; i++) {
            Vec3 back = dir.scale(-0.45 * i);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 at = p.position().add(back).add(side.scale(s * 0.35 * i));
                net.chakrajutsu.effect.Fx.send(level, ParticleTypes.SPLASH, at.x, y, at.z, 2 + (int) (4 * power), 0.08, 0.02, 0.08, 0.05);
                net.chakrajutsu.effect.Fx.send(level, ParticleTypes.BUBBLE_POP, at.x, y, at.z, 1, 0.05, 0.0, 0.05, 0.0);
            }
        }
        // Брызги веером из-под ног.
        for (int k = -2; k <= 2; k++) {
            Vec3 fan = dir.scale(-0.6).add(side.scale(k * 0.35)).normalize();
            net.chakrajutsu.effect.Fx.send(level, ParticleTypes.FALLING_WATER, p.getX(), y + 0.1, p.getZ(), 0, fan.x, 0.6 + 0.2 * power, fan.z, 0.25 + 0.25 * power);
        }
        if (p.tickCount % 6 == 0) level.playSound(null, p.getX(), y, p.getZ(), SoundEvents.PLAYER_SWIM, SoundSource.PLAYERS, 0.35f + 0.3f * power, 1.3f);
    }
}
