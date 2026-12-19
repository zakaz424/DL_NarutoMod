package net.chakrajutsu.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

/**
 * Контур противника, до которого достанет рывок с ударом (ЛКМ): видит только сам игрок, рисует ванильное свечение (миксины).
 * Пока складывает печати — того, к кому унесёт Ctrl+прыжок (TargetDash.sealTarget).
 * Мешает лишь то, что в глазах нет чакры, — контур тусклый, а под прицелом подсказка, чем её набрать (можно выключить, ClientConfig).
 */
public final class EnemyGlow {
    private static final int COLOR = 0x58B4FF, DIM = 0x3A4A58;
    /** Подсказка проявляется не сразу: прицел просто скользнул — не мелькает. */
    private static final float WAIT = 6f, SHOW = 6f;
    private static float shown;

    public static boolean lit(Entity e) {
        return e != null && (e == Rhythm.prey() || e == Rhythm.unseen() || e == TargetDash.sealTarget()) && e.isAlive();
    }

    public static int color(Entity e) {
        return e == Rhythm.prey() || e == TargetDash.sealTarget() && TargetDash.eyes() ? COLOR : DIM;
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || Rhythm.unseen() == null || TargetDash.eyes() || ClientSetup.EYES.isDown()) {
            shown = 0f;
            return;
        }
        shown = Math.min(WAIT + SHOW, shown + delta.getGameTimeDeltaTicks());
        int alpha = (int) (200 * (shown - WAIT) / SHOW);
        if (alpha < 8 || mc.options.hideGui) return;
        Component text = Component.translatable("hint.chakrajutsu.eyes", ClientSetup.EYES.getTranslatedKeyMessage(), ClientSetup.CHAKRA_INFUSE.getTranslatedKeyMessage());
        g.drawCenteredString(mc.font, text, g.guiWidth() / 2, g.guiHeight() / 2 + 14, alpha << 24 | 0x9FB8C8);
    }

    private EnemyGlow() {}
}