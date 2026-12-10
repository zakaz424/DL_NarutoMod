package net.narutomod.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Маркеры наполнения без цифр.
 * <ul>
 *   <li>Порог техники пройден (она сработает) — короткая лёгкая сине-белая виньетка по краям экрана (~0,4 с).</li>
 *   <li>Упёрся в максимум по контролю — чакра «вытекает» из шара-индикатора: синие струйки разлетаются в стороны.</li>
 * </ul>
 * Звуки играет сервер (их слышно и рядом).
 */
public final class InfuseMarkers {
    private static final long FLASH_MS = 400;
    private static final int TINT = 0xD8ECFF;

    /** Виньетка — слой над оверлеями камеры. */
    static void renderVignette(GuiGraphics g, DeltaTracker delta) {
        if (Minecraft.getInstance().player == null || ClientState.thresholdAt == 0) return;
        long age = Util.getMillis() - ClientState.thresholdAt;
        if (age < 0 || age > FLASH_MS) return;
        float t = age / (float) FLASH_MS;
        // Быстро вспыхивает и мягко гаснет.
        float alpha = 0.32f * (t < 0.15f ? t / 0.15f : (1f - t) / 0.85f * (1f - t) / 0.85f * 0.85f + 0.15f * (1f - t));
        int w = g.guiWidth(), h = g.guiHeight();
        int band = (int) (Math.min(w, h) * 0.22f);
        int edge = SpeedLines.argb(alpha, TINT), clear = SpeedLines.argb(0f, TINT);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        // Четыре полосы с градиентом от края к центру.
        quad(vc, m, 0, 0, w, 0, w, band, 0, band, edge, edge, clear, clear);
        quad(vc, m, 0, h - band, w, h - band, w, h, 0, h, clear, clear, edge, edge);
        quad(vc, m, 0, 0, band, 0, band, h, 0, h, edge, clear, clear, edge);
        quad(vc, m, w - band, 0, w, 0, w, h, w - band, h, clear, edge, edge, clear);
        g.flush();
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                             int c0, int c1, int c2, int c3) {
        vc.addVertex(m, x0, y0, 0).setColor(c0);
        vc.addVertex(m, x3, y3, 0).setColor(c3);
        vc.addVertex(m, x2, y2, 0).setColor(c2);
        vc.addVertex(m, x1, y1, 0).setColor(c1);
    }

    // ------------------------------------------------------------------ вытекание из шара

    /** {x, y, vx, vy, age, life} относительно центра шара, в пикселях интерфейса. */
    private static final List<float[]> DROPS = new ArrayList<>();
    private static final Random RND = new Random();
    private static long last;
    private static float spawn;

    /** Рисует струйки чакры, вытекающие из шара с центром (cx, cy) и радиусом r. */
    static void renderOverflow(GuiGraphics g, float cx, float cy, float r) {
        long now = Util.getMillis();
        float dt = last == 0 ? 0f : Math.min(0.1f, (now - last) / 1000f);
        last = now;
        if (ClientState.overflowing) {
            spawn += dt * 60f; // ~60 капель в секунду
            while (spawn >= 1f) {
                spawn -= 1f;
                double a = RND.nextDouble() * Math.PI * 2;
                float speed = 14f + RND.nextFloat() * 22f;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                DROPS.add(new float[]{c * r * 0.85f, s * r * 0.85f, c * speed, s * speed - 4f, 0f, 0.45f + RND.nextFloat() * 0.5f});
            }
        } else {
            spawn = 0f;
        }
        if (DROPS.isEmpty()) return;
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        for (Iterator<float[]> it = DROPS.iterator(); it.hasNext(); ) {
            float[] d = it.next();
            d[4] += dt;
            if (d[4] >= d[5]) {
                it.remove();
                continue;
            }
            d[0] += d[2] * dt;
            d[1] += d[3] * dt;
            d[2] *= 1f - 1.5f * dt;
            d[3] = d[3] * (1f - 1.5f * dt) - 10f * dt; // чуть «всплывают», как пар
            float life = 1f - d[4] / d[5];
            int color = SpeedLines.argb(0.9f * life, life > 0.5f ? 0xBFEFFF : 0x5FB8FF);
            float x = cx + d[0], y = cy + d[1];
            // Короткий штрих по направлению полёта — «струйка».
            float len = (float) Math.sqrt(d[2] * d[2] + d[3] * d[3]);
            float nx = len > 0.01f ? d[2] / len : 0f, ny = len > 0.01f ? d[3] / len : 1f;
            float tail = 2f + Math.min(4f, len * 0.1f);
            SpeedLines.wedge(vc, m, x - nx * tail, y - ny * tail, x, y, -ny, nx, 0.8f, color);
        }
        g.flush();
    }

    private InfuseMarkers() {}
}
