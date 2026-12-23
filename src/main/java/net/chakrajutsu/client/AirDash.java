package net.chakrajutsu.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.Limbs;

/**
 * Рывки отпусканием клавиши чакры в воздухе: их столько, сколько даёт ловкость (Limbs.airDashes), и все возвращаются на
 * любой опоре — земле, воде, стене, зацепе. Остаток — мелкие бледные точки под прицелом. Отскоки в темпе, рывок к блоку по Shift
 * и рывок с ударом сюда не входят.
 */
final class AirDash {
    private static final int DOT = 2, STEP = 5, BELOW = 18, COLOR = 0xBFEFFF;

    private static int used;
    private static float shown;

    static int left() {
        return Math.max(0, Limbs.airDashes(ClientState.agility) - used);
    }

    static void spend() {
        used++;
    }

    /** Который рывок подряд без опоры только что сделан (1…5). */
    static int number() {
        return Math.max(1, Math.min(5, used));
    }

    /** В этом полёте уже был рывок в воздухе. */
    static boolean used() {
        return used > 0;
    }

    static void restore() {
        used = 0;
    }

    /** Облачко, от которого отталкивается: позади и под ногами, клубы летят против рывка. */
    static void puff(LocalPlayer p, Vec3 dir) {
        Vec3 at = p.position().add(0, 0.35, 0).subtract(dir.scale(0.6));
        for (int i = 0; i < 14; i++) {
            Vec3 v = dir.scale(-0.08).add((p.getRandom().nextDouble() - 0.5) * 0.14, (p.getRandom().nextDouble() - 0.5) * 0.14, (p.getRandom().nextDouble() - 0.5) * 0.14);
            net.chakrajutsu.effect.Fx.add(p.level(), i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.POOF, at.x + v.x * 2, at.y + v.y * 2, at.z + v.z * 2, v.x, v.y, v.z);
        }
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || Minecraft.getInstance().options.hideGui || ClientState.hudOff) return;
        int all = Limbs.airDashes(ClientState.agility);
        boolean want = all > 0 && ClientConfig.Switch.AIR_DASHES.on() && !SealWheel.active() && !p.onGround() && !ClientMovement.onWater() && !ClientMovement.held() && (ClientEvents.charging() || ClientMovement.chakraFlight(p));
        shown += ((want ? 1f : 0f) - shown) * 0.2f;
        if (shown < 0.03f || all <= 0) return;
        draw(g, g.guiWidth() / 2, g.guiHeight() / 2 + BELOW, shownLeft(left(), ClientState.legacyKeys || StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.TIGER)), all, shown);
    }

    /** Сколько точек рывков рисовать полными: без заряженного Тигра рывков в воздухе нет — все пустые (хозяин 23.12, 0.9.0.8). */
    static int shownLeft(int left, boolean tiger) {
        return tiger ? left : 0;
    }

    static void draw(GuiGraphics g, int cx, int y, int left, int all, float alpha) {
        int x = cx - ((all - 1) * STEP + DOT) / 2;
        for (int i = 0; i < all; i++) {
            g.fill(x + i * STEP, y, x + i * STEP + DOT, y + DOT, SpeedLines.argb(alpha * (i < left ? 0.5f : 0.12f), COLOR));
        }
    }

    private AirDash() {}
}
