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
    private static final int RIGHT = 14;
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
        wall(g, x + KeyIcon.width(key) + 3, y, turn(mc.player.getYRot(), side), shown * 0.9f);
    }

    /** Где стена относительно взгляда: 0 впереди, 1 справа, 2 сзади, 3 слева, 4 — потолок. */
    static int turn(float yaw, int side) {
        if (side > 3) return 4;
        return Math.round(Mth.wrapDegrees(Direction.from2DDataValue(side).toYRot() - yaw) / 90f) & 3;
    }

    /** Стенка (полоса) и уголок к ней; 9×9 точек. */
    private static void wall(GuiGraphics g, int x, int y, int turn, float alpha) {
        int c = SpeedLines.argb(alpha, 0x9FE2FF), w = SpeedLines.argb(alpha, 0xE6F4FC);
        y += 2;
        for (int i = 0; i < 3; i++) for (int s = -1; s <= 1; s += 2) { // уголок остриём вверх: (4 ± i, 4 + i)
            int[] d = at(4 + s * i, 4 + i, turn);
            if (i > 0 || s > 0) g.fill(x + d[0], y + d[1], x + d[0] + 1, y + d[1] + 1, c);
            d = at(4 + s * i, 5 + i, turn);
            if (i > 0 || s > 0) g.fill(x + d[0], y + d[1], x + d[0] + 1, y + d[1] + 1, c);
        }
        for (int i = 0; i < 9; i++) for (int t = 0; t < 2; t++) {
            int[] d = at(i, t, turn);
            g.fill(x + d[0], y + d[1], x + d[0] + 1, y + d[1] + 1, w);
        }
    }

    private static int[] at(int x, int y, int turn) {
        return switch (turn) {
            case 1 -> new int[]{8 - y, x};
            case 2 -> new int[]{8 - x, 8 - y};
            case 3 -> new int[]{y, 8 - x};
            default -> new int[]{x, y};
        };
    }

    private ShiftHint() {}
}