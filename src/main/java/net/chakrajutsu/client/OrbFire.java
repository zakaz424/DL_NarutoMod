package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Шар чакры горит, пока чакра тратится: вокруг пляшут синие языки пламени, внутри всё кипит, сам шар ярче и дрожит.
 * Сила огня — от скорости траты; перестал тратить — за полсекунды гаснет. Ни чисел, ни полос.
 */
final class OrbFire {
    private static float heat, want, lastSpirit = -1f;
    private static long lastFrame, hotUntil;

    /** Обновляет жар по трате синей чакры; возвращает 0…1. */
    static float update() {
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float s = ClientState.spirit;
        if (lastSpirit >= 0 && s < lastSpirit - 0.05f) {
            want = Math.min(1f, 0.5f + (lastSpirit - s) * 0.12f);
            hotUntil = now + 450;
        }
        lastSpirit = s;
        if (now > hotUntil) want = 0f;
        heat += (want - heat) * Math.min(1f, dt * (want > heat ? 10f : 4f));
        return heat < 0.01f ? 0f : heat;
    }

    /** Дрожь шара в пикселях. */
    static float shake(int axis) {
        return heat < 0.15f ? 0f : heat * 0.8f * (float) Math.sin(Util.getMillis() / 23.0 + axis * 2.1);
    }

    private static float noise(double a, double t) {
        double v = Math.sin(a * 3 + t * 5.1) + Math.sin(a * 5 - t * 7.3 + 1.7) * 0.8 + Math.sin(a * 11 + t * 11.9 + 4.2) * 0.6;
        return (float) (0.5 + v / 4.8);
    }

    /** Языки пламени — позади шара. */
    static void flames(GuiGraphics g, float cx, float cy, float r) {
        if (heat <= 0f) return;
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        double t = Util.getMillis() / 1000.0;
        layer(vc, m, cx, cy, r, t, 15f, 3.6f, SpeedLines.argb(0.42f * heat, 0x1B4FE0));
        layer(vc, m, cx, cy, r, t * 1.15 + 3, 10f, 2.7f, SpeedLines.argb(0.62f * heat, 0x3FA4FF));
        layer(vc, m, cx, cy, r, t * 1.3 + 7, 5.5f, 1.8f, SpeedLines.argb(0.85f * heat, 0xD6F5FF));
        g.flush();
    }

    private static void layer(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, double t, float length, float width, int color) {
        int tongues = 34;
        for (int i = 0; i < tongues; i++) {
            double a = i * Math.PI * 2 / tongues;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            float up = 0.45f + 0.55f * Math.max(0f, -s); // сверху языки длиннее — огонь тянется вверх
            float len = length * heat * up * noise(a, t);
            float bx = cx + c * (r - 2.5f), by = cy + s * (r - 2.5f);
            // Кончик отгибается вверх.
            float tx = cx + c * (r + len * 0.75f), ty = cy + s * (r + len * 0.75f) - len * 0.6f;
            SpeedLines.wedge(vc, m, tx, ty, bx, by, -s, c, width, color);
        }
    }

    /** Кипение внутри шара — поверх него. */
    static void boil(GuiGraphics g, float cx, float cy, float r) {
        if (heat <= 0f) return;
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        double t = Util.getMillis() / 1000.0;
        for (int i = 0; i < 18; i++) {
            double seed = i * 0.6180339887;
            double rise = (t * (0.7 + (i % 5) * 0.16) + seed * 7) % 1.0;
            float x = (float) ((seed * 13.37 % 1.0) * 2 - 1) * r * 0.8f + (float) Math.sin(t * 6 + i) * 1.2f;
            float y = r * (float) (0.85 - 1.7 * rise);
            if (x * x + y * y > r * r * 0.72f) continue;
            float size = (1f + (i % 3) * 0.5f) * (float) Math.sin(Math.PI * rise);
            int color = SpeedLines.argb(0.7f * heat * (float) Math.sin(Math.PI * rise), i % 3 == 0 ? 0xFFFFFF : 0x9FE2FF);
            InfuseMarkers.quad(vc, m, cx + x - size, cy + y - size, cx + x + size, cy + y - size, cx + x + size, cy + y + size, cx + x - size, cy + y + size,
                    color, color, color, color);
        }
        g.flush();
    }

    private OrbFire() {}
}