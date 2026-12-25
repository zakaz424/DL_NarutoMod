package net.chakrajutsu.client;

import net.minecraft.client.Minecraft;
import net.chakrajutsu.jutsu.HandSeal;

/** Клиентская часть навыков одиночных печатей: рывки, импульс Птицы, слух Зайца (что видно и двигается у себя). */
final class SoloSkills {
    static void start(Minecraft mc, HandSeal seal, int extra) {
        if (seal == HandSeal.TIGER || seal == HandSeal.BOAR) dash(mc, extra / 100.0);
        // start+
    }

    static void tick(Minecraft mc) {
        if (mc.player == null) return;
        if (dashLeft > 0) {
            dashLeft--;
            mc.player.setDeltaMovement(dashDir.scale(dashSpeed));
            mc.player.hurtMarked = true;
        }
        // ctick+
    }

    /** Рывок Тигра и Кабана: столько тиков с ровной скоростью по взгляду. */
    private static final int DASH_TICKS = 8;
    private static int dashLeft;
    private static net.minecraft.world.phys.Vec3 dashDir = net.minecraft.world.phys.Vec3.ZERO;
    private static double dashSpeed;

    private static void dash(Minecraft mc, double blocks) {
        if (mc.player == null || blocks <= 0) return;
        var look = mc.player.getLookAngle();
        // Вниз круто не уходит: рывок стелется над землёй, вверх — по взгляду.
        dashDir = new net.minecraft.world.phys.Vec3(look.x, Math.max(-0.2, look.y), look.z).normalize();
        dashSpeed = blocks / DASH_TICKS;
        dashLeft = DASH_TICKS;
    }

    /** Спрятан ли от импульса Птицы (одиночная Крыса). */
    static boolean hiddenFromPulse(net.minecraft.world.entity.LivingEntity e) {
        return false;
    }

    private SoloSkills() {}
}