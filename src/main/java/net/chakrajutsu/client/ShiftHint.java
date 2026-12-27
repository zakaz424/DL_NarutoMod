package net.chakrajutsu.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.chakrajutsu.chakra.WallState;

/**
 * Значок у прицела в полёте: Shift сейчас притянет к стене, низу или верху блока — во всех случаях, когда он и правда это сделает
 * (ClientMovement.grabHint), даже если на блок не смотришь. Справа от перекрестья — бледное название клавиши (как назначена), рядом — черта
 * стены и уголок в ту сторону, где она.
 */
final class ShiftHint {
    private static final int RIGHT = 14;
    /** Бледнее прицела: видно, но не отвлекает. */
    private static final float QUIET = 0.42f;
    private static float shown;
    private static int side = -1;

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || ClientState.hudOff || !ClientConfig.Switch.SHIFT_HINT.on() || MoveCues.owns()) { // значки движений рисуют это сами
            shown = 0f;
            return;
        }
        boolean wall = ClientMovement.wallGrabTarget(mc.player) != null; // на стене: Shift + ПКМ по её блоку — зацеп
        int now = wall ? ClientMovement.wallSide() : ClientMovement.grabHint();
        if (now >= 0) side = now;
        if (wall) {
            shown = Mth.clamp(shown + 0.35f * delta.getRealtimeDeltaTicks(), 0f, 1f);
            int x = g.guiWidth() / 2 + RIGHT, y = g.guiHeight() / 2 - KeyIcon.HEIGHT / 2;
            KeyIcon.quiet(g, mc.options.keyShift, x, y, shown * QUIET);
            int x2 = x + KeyIcon.quietWidth(mc.options.keyShift) + 3;
            KeyIcon.quiet(g, mc.options.keyUse, x2, y, shown * QUIET);
            wall(g, x2 + KeyIcon.quietWidth(mc.options.keyUse) + 4, y + 2, turn(mc.player.getYRot(), side), shown * QUIET);
            return;
        }
        shown = Mth.clamp(shown + (now >= 0 ? 0.35f : -0.25f) * delta.getRealtimeDeltaTicks(), 0f, 1f);
        if (shown < 0.05f) return;
        var key = mc.options.keyShift;
        draw(g, key, g.guiWidth() / 2 + RIGHT, g.guiHeight() / 2 - KeyIcon.HEIGHT / 2, turn(mc.player.getYRot(), side), shown);
    }

    static void draw(GuiGraphics g, net.minecraft.client.KeyMapping key, int x, int y, int turn, float shown) {
        KeyIcon.quiet(g, key, x, y, shown * QUIET);
        wall(g, x + KeyIcon.quietWidth(key) + 4, y + 2, turn, shown * QUIET);
    }

    /** Для MoveCues: черта стены и уголок в ту сторону, где зацепит Shift. */
    static void corner(GuiGraphics g, net.minecraft.world.entity.player.Player p, int x, int y, float alpha) {
        int now = ClientMovement.grabHint();
        if (now >= 0) side = now;
        wall(g, x, y, turn(p.getYRot(), side), alpha);
    }

    /** Для MoveCues: на стене Shift + ПКМ — зацеп за её блок, той же строкой, что была здесь. */
    static void wallRow(GuiGraphics g, net.minecraft.world.entity.player.Player p, int x, int y, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        int ws = ClientMovement.wallSide();
        if (ws >= 0) side = ws;
        KeyIcon.quiet(g, mc.options.keyShift, x, y, alpha);
        int x2 = x + KeyIcon.quietWidth(mc.options.keyShift) + 3;
        KeyIcon.quiet(g, mc.options.keyUse, x2, y, alpha);
        wall(g, x2 + KeyIcon.quietWidth(mc.options.keyUse) + 4, y + 2, turn(p.getYRot(), side), alpha);
    }

    /** Где стена относительно взгляда: 0 впереди, 1 справа, 2 сзади, 3 слева, 4 — потолок (или низ блока), 5 — верх блока внизу. */
    static int turn(float yaw, int side) {
        if (side > 3) return side == WallState.CEILING ? 4 : 5;
        return Math.round(Mth.wrapDegrees(Direction.from2DDataValue(side).toYRot() - yaw) / 90f) & 3;
    }

    /** Черта стены и уголок к ней в квадрате 7×7 точек с углом в (x, y); у потолка черта сверху, у верха блока — снизу. */
    static void wall(GuiGraphics g, int x, int y, int turn, float alpha) {
        int c = SpeedLines.argb(alpha, 0xD8E8F4);
        int way = turn == 4 ? 0 : turn == 5 ? 2 : turn;
        for (int i = 0; i < 7; i++) dot(g, x, y, i, 0, way, c);
        for (int i = 0; i < 3; i++) {
            dot(g, x, y, 3 - i, 3 + i, way, c);
            if (i > 0) dot(g, x, y, 3 + i, 3 + i, way, c);
        }
    }

    private static void dot(GuiGraphics g, int x, int y, int a, int b, int way, int color) {
        int dx = way == 0 ? a : way == 1 ? 6 - b : way == 2 ? 6 - a : b, dy = way == 0 ? b : way == 1 ? a : way == 2 ? 6 - b : 6 - a;
        g.fill(x + dx, y + dy, x + dx + 1, y + dy + 1, color);
    }

    private ShiftHint() {}
}