package net.chakrajutsu.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Призрачное перекрестье: с зажатым Shift или Ctrl показывает, куда персонаж сейчас прыгнет (ClientMovement.ghost) — с учётом порции чакры,
 * разгона и препятствий. Выходит из прицела, плавно едет к месту приземления и наводится на него; отпустил клавишу — возвращается и гаснет.
 * Обычный прицел остаётся на месте. Место за краем экрана — перекрестье у края, в ту же сторону.
 */
final class JumpGhost {
    /** Столько миллисекунд едет от прицела до места и обратно. */
    private static final float OUT_MS = 220f, BACK_MS = 140f;
    private static final float ALPHA = 0.38f;

    private static float way;
    private static Vec3 spot;

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || ClientState.hudOff || !ClientConfig.Switch.JUMP_GHOST.on()) {
            way = 0f;
            spot = null;
            return;
        }
        Vec3 to = ClientMovement.ghost();
        float ms = delta.getRealtimeDeltaTicks() * 50f;
        // Точка пересчитывается раз в тик и скачет от блока к блоку — перекрестье догоняет её плавно.
        if (to != null) spot = spot == null ? to : spot.lerp(to, 1f - (float) Math.exp(-ms / 45f));
        way = Mth.clamp(way + (to != null ? ms / OUT_MS : -ms / BACK_MS), 0f, 1f);
        if (way <= 0f) spot = null;
        if (spot == null) return;
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        float[] at = HudStyle.screen(spot.add(0, 0.05, 0), 0.3f);
        float k = way * way * (3f - 2f * way);
        draw(g, Mth.lerp(k, cx, at[0]), Mth.lerp(k, cy, at[1]), way);
    }

    /** way 0…1 — сколько проехал: в пути концы шире, у места сходятся к точке. */
    static void draw(GuiGraphics g, float x, float y, float way) {
        float a = ALPHA * Math.min(1f, way * 3f);
        if (a < 0.02f) return;
        int c = SpeedLines.argb(a, 0xDCEEFF), gap = 2 + Math.round(3f * (1f - way)), len = 4;
        g.pose().pushPose();
        g.pose().translate(Math.round(x), Math.round(y), 0f);
        g.fill(-gap - len, 0, -gap, 1, c);
        g.fill(gap + 1, 0, gap + 1 + len, 1, c);
        g.fill(0, -gap - len, 1, -gap, c);
        g.fill(0, gap + 1, 1, gap + 1 + len, c);
        if (way >= 1f) g.fill(0, 0, 1, 1, c);
        g.pose().popPose();
    }

    private JumpGhost() {}
}
