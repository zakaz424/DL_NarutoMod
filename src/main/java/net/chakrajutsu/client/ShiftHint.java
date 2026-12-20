package net.chakrajutsu.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

/**
 * Значок у прицела после рывка в воздухе: Shift сейчас притянет к ближайшей стене, даже если на неё не смотришь. Справа от перекрестья — клавиша
 * (как назначена), рядом — стенка и уголок в ту сторону, где она.
 */
final class ShiftHint {
    private static final int RIGHT = 24;
    private static float shown;
    private static int side = -1;

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || ClientState.hudOff) {
            shown = 0f;
            return;
        }
        int now = ClientMovement.grabHint();
        if (now >= 0) side = now;
        shown = Mth.clamp(shown + (now >= 0 ? 0.35f : -0.25f) * delta.getRealtimeDeltaTicks(), 0f, 1f);
        if (shown < 0.05f) return;
        var key = mc.options.keyShift;
        int x = g.guiWidth() / 2 + RIGHT, y = g.guiHeight() / 2 - KeyIcon.HEIGHT / 2;
        KeyIcon.draw(g, key, x, y, shown * 0.9f);
        wall(g, x + KeyIcon.width(key) + 10, y + KeyIcon.HEIGHT / 2f, turn(mc.player.getYRot(), side), shown * 0.95f);
    }

    /** Где стена относительно взгляда: 0 впереди, 1 справа, 2 сзади, 3 слева, 4 — потолок. */
    static int turn(float yaw, int side) {
        if (side > 3) return 4;
        return Math.round(Mth.wrapDegrees(Direction.from2DDataValue(side).toYRot() - yaw) / 90f) & 3;
    }

    /** Полоса стены и стрелка к ней вокруг (x, y); потолок — прямая стрелка вверх. */
    static void wall(GuiGraphics g, float x, float y, int turn, float alpha) {
        float rot = (float) Math.PI / 2 * ((turn & 3) - 1);
        float dx = Mth.cos(rot), dy = Mth.sin(rot);
        HudStyle.Ink ink = HudStyle.on(g);
        float[] c = HudStyle.mix(HudStyle.rgb(HudStyle.CHAKRA), HudStyle.WHITE, 0.45f);
        HudStyle.ribbon(ink, new float[]{x + dx * 6 - dy * 6, y + dy * 6 + dx * 6}, new float[]{x + dx * 6 + dy * 6, y + dy * 6 - dx * 6}, 4f, HudStyle.rgb(HudStyle.TEXT), alpha, true);
        if (turn == 4) ink.put(HudStyle.UP, x, y + 1.5f, 10f, c, alpha);
        else HudStyle.arrow(ink, x - dx, y - dy, 11f, rot, c, alpha, true);
        g.flush();
    }

    private ShiftHint() {}
}