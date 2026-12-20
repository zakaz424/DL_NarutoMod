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
 * любой опоре — земле, воде, стене, зацепе. Остаток — ячейки под прицелом. Отскоки в темпе, рывок к блоку по Shift
 * и рывок с ударом сюда не входят.
 */
final class AirDash {
    private static final int DOT = 3, STEP = 8, BELOW = 18;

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
            p.level().addParticle(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.POOF, at.x + v.x * 2, at.y + v.y * 2, at.z + v.z * 2, v.x, v.y, v.z);
        }
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || Minecraft.getInstance().options.hideGui || ClientState.hudOff) return;
        int all = Limbs.airDashes(ClientState.agility);
        boolean want = all > 0 && !SealWheel.active() && !p.onGround() && !ClientMovement.held() && (ClientEvents.charging() || ClientMovement.chakraFlight(p));
        shown += ((want ? 1f : 0f) - shown) * 0.2f;
        if (shown < 0.03f || all <= 0) return;
        long now = net.minecraft.Util.getMillis();
        draw(g, g.guiWidth() / 2, g.guiHeight() / 2 + BELOW, left(), all, shown, FULL.see(left() >= all, now), now);
    }

    private static final HudStyle.Filled FULL = new HudStyle.Filled();

    static void draw(GuiGraphics g, int cx, int y, int left, int all, float alpha, long flash, long now) {
        int x = cx - ((all - 1) * STEP + DOT) / 2;
        for (int i = 0; i < all; i++) {
            HudStyle.cell(g, x + i * STEP, y, DOT, DOT, i < left ? 1f : 0f, 1f, i < left, HudStyle.CHAKRA, HudStyle.CHAKRA_LOW, flash, now, true, alpha * 0.8f);
        }
    }

    private AirDash() {}
}
