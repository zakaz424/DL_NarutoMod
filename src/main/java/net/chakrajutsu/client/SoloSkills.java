package net.chakrajutsu.client;

import net.minecraft.client.Minecraft;
import net.chakrajutsu.jutsu.HandSeal;

/** Клиентская часть навыков одиночных печатей: рывки, импульс Птицы, слух Зайца (что видно и двигается у себя). */
final class SoloSkills {
    static void start(Minecraft mc, HandSeal seal, int extra) {
        if (seal == HandSeal.TIGER) {
            dash(mc, extra / 100.0, net.chakrajutsu.chakra.ServerConfig.soloTigerTicks());
            boostUntil = net.minecraft.Util.getMillis() + dashTicks * 50L + (long) (net.chakrajutsu.chakra.ServerConfig.soloTigerBoostSeconds() * 1000);
        }
        if (seal == HandSeal.BOAR) dash(mc, extra / 100.0, BOAR_TICKS);
        // start+
    }

    static void tick(Minecraft mc) {
        if (mc.player == null) { boostUntil = 0; return; }
        if (dashLeft > 0) {
            dashLeft--;
            mc.player.setDeltaMovement(dashDir.scale(dashSpeed));
            mc.player.hurtMarked = true;
            dashStop = dashLeft == 0;
        } else if (dashStop) {
            // Рывок кончился — гасим разгон, иначе по инерции уезжает ещё на пару блоков сверх заданного (было 8 вместо 6).
            dashStop = false;
            var v = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(0, Math.min(0, v.y), 0);
        }
        if (SoloSeal.on(HandSeal.HARE) && mc.player.tickCount % 6 == 0) hear(mc, SoloSeal.extra(HandSeal.HARE) / 1000, SoloSeal.extra(HandSeal.HARE) % 1000);
        // ctick+
    }

    /** Таран Кабана: столько тиков с ровной скоростью по взгляду (у Тигра — tigerDashTicks, вдвое быстрее: автор 25.12). */
    private static final int BOAR_TICKS = 8;
    private static int dashLeft, dashTicks = BOAR_TICKS;
    /** До какого мига (мс) следующий прыжок или рывок на чакре усилен рывком Тигра. */
    private static long boostUntil;

    /** Ждёт ли усиленный прыжок после Тигра (значок горит). */
    static boolean tigerBoost() {
        return boostUntil > net.minecraft.Util.getMillis();
    }

    /** Прыжок или рывок на чакре: во сколько раз сильнее (после Тигра — один раз, потом 1). */
    public static double takeTigerBoost() {
        if (!tigerBoost() || dashLeft > 0) return 1.0;
        boostUntil = 0;
        return 1.0 + net.chakrajutsu.chakra.ServerConfig.soloTigerBoost();
    }
    private static boolean dashStop;
    private static net.minecraft.world.phys.Vec3 dashDir = net.minecraft.world.phys.Vec3.ZERO;
    private static double dashSpeed;

    private static void dash(Minecraft mc, double blocks, int ticks) {
        if (mc.player == null || blocks <= 0) return;
        var look = mc.player.getLookAngle();
        // Вниз круто не уходит: рывок стелется над землёй, вверх — по взгляду.
        dashDir = new net.minecraft.world.phys.Vec3(look.x, Math.max(-0.2, look.y), look.z).normalize();
        dashTicks = Math.max(1, ticks);
        dashSpeed = blocks / dashTicks;
        dashLeft = dashTicks;
    }

    /** Спрятан ли от импульса Птицы (одиночная Крыса). */
    static boolean hiddenFromPulse(net.minecraft.world.entity.LivingEntity e) {
        return e instanceof net.minecraft.world.entity.player.Player pl && (ClientState.body(pl.getId()) & net.chakrajutsu.network.BodyStatePayload.HIDDEN) != 0;
    }

    /** Ближе этого шаги и так слышны: Заяц добавляет только дальние. */
    private static final double HARE_NEAR = 14;

    /** Слух одиночного Зайца: шаги идущих впереди (в конусе) слышны издалека, с их стороны, тише с расстоянием. */
    /** Чьи шаги Заяц сделал слышными в последний раз (для проверки). */
    static final java.util.List<Integer> heard = new java.util.ArrayList<>();

    private static void hear(Minecraft mc, int range, int cone) {
        heard.clear();
        var eye = mc.player.getEyePosition();
        var look = mc.player.getLookAngle();
        double cos = Math.cos(Math.toRadians(cone / 2.0));
        for (var e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, mc.player.getBoundingBox().inflate(range), x -> x != mc.player)) {
            var to = e.position().subtract(eye);
            double dist = to.length();
            if (dist < HARE_NEAR || dist > range || to.normalize().dot(look) < cos) continue;
            // Чужие сущности на клиенте двигаются интерполяцией, их скорость почти всегда ноль: идёт ли — по сдвигу за тик.
            double moved = (e.getX() - e.xo) * (e.getX() - e.xo) + (e.getZ() - e.zo) * (e.getZ() - e.zo);
            // onGround у чужих на клиенте приходит не всегда — стоит ли на опоре, смотрим по блоку под ногами.
            boolean standing = !e.level().getBlockState(net.minecraft.core.BlockPos.containing(e.getX(), e.getY() - 0.1, e.getZ())).getCollisionShape(e.level(), e.blockPosition().below()).isEmpty();
            if (!standing || moved < 0.0004 || hiddenFromPulse(e)) continue;
            heard.add(e.getId());
            var below = e.level().getBlockState(e.blockPosition().below());
            var at = eye.add(to.normalize().scale(6)); // звук со стороны идущего
            float vol = (float) (0.12 + 0.4 * (1 - dist / range));
            mc.level.playLocalSound(at.x, at.y, at.z, below.getSoundType().getStepSound(), net.minecraft.sounds.SoundSource.NEUTRAL, vol, 0.9f, false);
        }
    }

    private SoloSkills() {}
}