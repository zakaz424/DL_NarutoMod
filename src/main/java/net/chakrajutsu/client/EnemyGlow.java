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
        if (shown <= WAIT || mc.options.hideGui) return;
        Component text = Component.translatable("hint.chakrajutsu.eyes", ClientSetup.EYES.getTranslatedKeyMessage(), ClientSetup.CHAKRA_INFUSE.getTranslatedKeyMessage());
        HudStyle.label(g, mc.font, text, g.guiWidth() / 2f, g.guiHeight() / 2f + 14, HudStyle.TEXT_CHAKRA, 0.85f * (shown - WAIT) / SHOW, HudStyle.POP_MS);
    }

    private EnemyGlow() {}
}