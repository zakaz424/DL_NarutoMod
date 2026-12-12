package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Состояние тела на экране без цифр: слабость (чакра иссякла) — темнеет по краям и чуть пульсирует в такт сердцу,
 * обморок — в глазах почти темно, веки тяжело приподнимаются.
 */
public final class ConditionOverlay {
    private static float weak, faint;
    private static long last;

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            weak = faint = 0f;
            return;
        }
        long now = Util.getMillis();
        float dt = last == 0 ? 0f : Math.min(0.1f, (now - last) / 1000f);
        last = now;
        weak += ((ClientState.weak ? 1f : 0f) - weak) * Math.min(1f, dt * 2.5f);
        faint += ((ClientState.faint ? 1f : 0f) - faint) * Math.min(1f, dt * 4f);
        if (weak < 0.01f && faint < 0.01f) return;

        int w = g.guiWidth(), h = g.guiHeight();
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        if (weak >= 0.01f) {
            float beat = 0.5f + 0.5f * (float) Math.sin(now / 380.0);
            fill(vc, m, 0, 0, w, h, SpeedLines.argb(0.16f * weak, 0x000008));
            float bx = w * (0.30f + 0.05f * beat), by = h * (0.34f + 0.05f * beat);
            int edge = SpeedLines.argb(0.72f * weak, 0x000008), clear = SpeedLines.argb(0f, 0x000008);
            InfuseMarkers.quad(vc, m, 0, 0, w, 0, w, by, 0, by, edge, edge, clear, clear);
            InfuseMarkers.quad(vc, m, 0, h - by, w, h - by, w, h, 0, h, clear, clear, edge, edge);
            InfuseMarkers.quad(vc, m, 0, 0, bx, 0, bx, h, 0, h, edge, clear, clear, edge);
            InfuseMarkers.quad(vc, m, w - bx, 0, w, 0, w, h, w - bx, h, clear, edge, edge, clear);
        }
        if (faint >= 0.01f) {
            // Веки: сверху и снизу; иногда чуть приоткрываются.
            float open = 0.10f + 0.10f * (float) Math.max(0.0, Math.sin(now / 900.0));
            float lid = h * 0.5f * faint * (1f - open);
            int black = SpeedLines.argb(Math.min(1f, faint * 1.1f), 0x000000);
            int soft = SpeedLines.argb(0.55f * faint, 0x000000);
            fill(vc, m, 0, 0, w, lid, black);
            fill(vc, m, 0, h - lid, w, h, black);
            fill(vc, m, 0, lid, w, h - lid, soft);
        }
        g.flush();
    }

    private static void fill(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int color) {
        InfuseMarkers.quad(vc, m, x0, y0, x1, y0, x1, y1, x0, y1, color, color, color, color);
    }

    private ConditionOverlay() {}
}