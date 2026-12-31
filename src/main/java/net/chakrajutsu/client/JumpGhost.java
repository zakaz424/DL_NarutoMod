package net.chakrajutsu.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Призрачное перекрестье: с зажатым Shift или Ctrl показывает, куда персонаж сейчас прыгнет (ClientMovement.ghost) — с учётом порции чакры,
 * разгона и препятствий. Выходит из прицела, плавно едет к месту приземления и наводится на него; отпустил клавишу — возвращается и гаснет.
 * Обычный прицел остаётся на месте. Место за краем экрана — перекрестье у края, в ту же сторону. Встать там не на что (прыжок на месте вверх,
 * под дальней точкой пусто) — вместо перекрестья четыре уголка.
 */
final class JumpGhost {
    /** Столько миллисекунд едет от прицела до места и обратно. */
    private static final float OUT_MS = 220f, BACK_MS = 140f;
    private static final float ALPHA = 0.38f;
    /** В Бьякугане мир серый и прицел терялся (автор 31.12): там он голубоватый и плотнее; без Бьякугана прежний. */
    static final int COLOR = 0xDCEEFF, COLOR_BYAKUGAN = 0x6EC8FF;
    static final float ALPHA_BYAKUGAN = 0.7f;

    private static float way;
    private static Vec3 spot;
    /** Там есть на что встать. */
    private static boolean ground = true;

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        // Без заряженной Птицы в стойке призрачного прицела нет (хозяин 22.12).
        if (mc.player == null || mc.options.hideGui || ClientState.hudOff || !ClientConfig.Switch.JUMP_GHOST.on() || !StanceMove.bird()) {
            way = 0f;
            spot = null;
            return;
        }
        var end = ClientMovement.ghost();
        Vec3 to = end == null ? null : end.at();
        if (end != null) ground = end.ground();
        float ms = delta.getRealtimeDeltaTicks() * 50f;
        // Точка пересчитывается раз в тик и скачет от блока к блоку — перекрестье догоняет её плавно.
        if (to != null) spot = spot == null ? to : spot.lerp(to, 1f - (float) Math.exp(-ms / 45f));
        way = Mth.clamp(way + (to != null ? ms / OUT_MS : -ms / BACK_MS), 0f, 1f);
        if (way <= 0f) spot = null;
        if (spot == null) return;
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        float[] at = HudStyle.screen(spot.add(0, 0.05, 0), 0.3f);
        float k = way * way * (3f - 2f * way);
        draw(g, Mth.lerp(k, cx, at[0]), Mth.lerp(k, cy, at[1]), way, ground);
    }

    /** way 0…1 — сколько проехал: в пути концы шире, у места сходятся к точке. */
    static void draw(GuiGraphics g, float x, float y, float way, boolean ground) {
        boolean eyes = ByakuganView.active();
        float a = (eyes ? ALPHA_BYAKUGAN : ALPHA) * Math.min(1f, way * 3f);
        if (a < 0.02f) return;
        int c = SpeedLines.argb(a, eyes ? COLOR_BYAKUGAN : COLOR), gap = 2 + Math.round(3f * (1f - way)), len = 4;
        g.pose().pushPose();
        g.pose().translate(Math.round(x), Math.round(y), 0f);
        if (!ground) { // в воздухе: четыре уголка
            int r = gap + 3;
            for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) {
                int px = sx * r, py = sy * r;
                g.fill(Math.min(px, px - sx * 3), py, Math.max(px, px - sx * 3) + 1, py + 1, c);
                int from = py - sy, to = py - sy * 3;
                g.fill(px, Math.min(from, to), px + 1, Math.max(from, to) + 1, c);
            }
            g.pose().popPose();
            return;
        }
        g.fill(-gap - len, 0, -gap, 1, c);
        g.fill(gap + 1, 0, gap + 1 + len, 1, c);
        g.fill(0, -gap - len, 1, -gap, c);
        g.fill(0, gap + 1, 1, gap + 1 + len, c);
        if (way >= 1f) g.fill(0, 0, 1, 1, c);
        g.pose().popPose();
    }

    private JumpGhost() {}
}
