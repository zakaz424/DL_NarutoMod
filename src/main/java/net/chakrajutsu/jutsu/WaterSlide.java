package net.chakrajutsu.jutsu;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Подкат и слайд по воде на чакре (хозяин 23.12): сервер даёт звук, волну за спиной
 * рисует каждый клиент сам (client.WaterFx).
 */
final class WaterSlide {
    private WaterSlide() {}

    static void tick(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 v = p.getKnownMovement();
        double speed = v.horizontalDistance();
        if (speed < 0.05) return;
        double y = Math.floor(p.getY() + 0.01) + 0.95 >= p.getY() ? p.getY() + 0.05 : p.getY();
        float power = (float) Math.min(1.0, speed / 0.6);
        if (p.tickCount % 6 == 0) level.playSound(null, p.getX(), y, p.getZ(), SoundEvents.PLAYER_SWIM, SoundSource.PLAYERS, 0.35f + 0.3f * power, 1.3f);
    }
}
