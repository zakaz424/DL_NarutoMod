package net.narutomod.client;

import java.util.Random;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Манга-штриховка напряжения для радиального меню печатей:
 * <ul>
 *   <li>вместо разделителей между печатями — пучок тонких клиньев вдоль каждой границы секторов,
 *       узких у внутреннего круга и расширяющихся наружу, разной длины, с лёгким разбросом угла;</li>
 *   <li>обрамление — кольцо таких же радиальных штрихов снаружи кнопок печатей.</li>
 * </ul>
 * Колесо — эллипс (радиусы rx, ry), углы считаются в его нормированных координатах.
 * Штриховка статичная: углы и длины генерируются один раз (фиксированный seed), от числа сложенных
 * печатей не зависят. При открытии меню штрихи коротко «вылетают» (~150 мс). Всё рисуется одним буфером.
 */
public final class SpeedLines {
    private static final long SEED = 0x4E415255L; // «NARU»
    private static final int PER_BOUNDARY = 9;
    private static final int RING = 150;
    private static final long APPEAR_MS = 150;

    private final int boundaries;
    private final float[] sepAngle, sepStart, sepEnd, sepWidth;
    private final float[] ringAngle, ringLength, ringWidth;
    private final long openedAt;

    public SpeedLines(int boundaries, long openedAt) {
        this.boundaries = boundaries;
        this.openedAt = openedAt;
        Random rnd = new Random(SEED);

        int n = boundaries * PER_BOUNDARY;
        sepAngle = new float[n];
        sepStart = new float[n];
        sepEnd = new float[n];
        sepWidth = new float[n];
        for (int i = 0; i < n; i++) {
            int k = i % PER_BOUNDARY;
            float spread = 0.012f + 0.045f * (k / (float) PER_BOUNDARY);
            sepAngle[i] = (float) (rnd.nextGaussian() * spread);
            sepStart[i] = 0.30f + rnd.nextFloat() * 0.30f; // доля радиуса колеса
            sepEnd[i] = 0.85f + rnd.nextFloat() * 0.30f;
            sepWidth[i] = 0.7f + rnd.nextFloat() * rnd.nextFloat() * 3.0f;
        }

        ringAngle = new float[RING];
        ringLength = new float[RING];
        ringWidth = new float[RING];
        for (int i = 0; i < RING; i++) {
            ringAngle[i] = (float) ((i + rnd.nextFloat()) / RING * Math.PI * 2);
            ringLength[i] = 8f + rnd.nextFloat() * rnd.nextFloat() * 38f;
            ringWidth[i] = 0.7f + rnd.nextFloat() * rnd.nextFloat() * 3.2f;
        }
    }

    /**
     * @param rx, ry радиусы эллипса колеса (центры кнопок)
     * @param boxHalfW, boxHalfH полуразмеры кнопки печати — кольцо обрамления начинается за ними
     */
    public void render(GuiGraphics g, float cx, float cy, float rx, float ry, float boxHalfW, float boxHalfH, long now) {
        float appear = Math.min(1f, (now - openedAt) / (float) APPEAR_MS);
        appear = 1f - (1f - appear) * (1f - appear); // ease-out

        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        int black = argb(0.8f, 0x050505);
        int white = argb(0.5f, 0xFFFFFF);
        double step = Math.PI * 2 / boundaries;

        // Разделители между печатями.
        for (int b = 0; b < boundaries; b++) {
            double base = -Math.PI / 2 + b * step + step / 2; // граница между печатями b и b+1
            for (int k = 0; k < PER_BOUNDARY; k++) {
                int i = b * PER_BOUNDARY + k;
                double a = base + sepAngle[i];
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                float f0 = sepStart[i];
                float f1 = f0 + (sepEnd[i] - f0) * appear;
                stroke(vc, m, cx + c * rx * f0, cy + s * ry * f0, cx + c * rx * f1, cy + s * ry * f1, sepWidth[i], black, white);
            }
        }

        // Обрамление: кольцо радиальных штрихов сразу за кнопками.
        for (int i = 0; i < RING; i++) {
            float c = (float) Math.cos(ringAngle[i]), s = (float) Math.sin(ringAngle[i]);
            float ex = cx + c * rx, ey = cy + s * ry;
            float dx = ex - cx, dy = ey - cy;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            dx /= len;
            dy /= len;
            float gap = Math.abs(c) * boxHalfW + Math.abs(s) * boxHalfH + 6f;
            float ix = ex + dx * gap, iy = ey + dy * gap;
            float l = ringLength[i] * appear;
            stroke(vc, m, ix, iy, ix + dx * l, iy + dy * l, ringWidth[i], black, white);
        }
        g.flush();
    }

    /** Штрих от (ix,iy) — острие — к (ox,oy) — широкий конец; белая кайма под чёрным клином. */
    private static void stroke(VertexConsumer vc, Matrix4f m, float ix, float iy, float ox, float oy,
                               float halfWidth, int black, int white) {
        float dx = ox - ix, dy = oy - iy;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 2f) return;
        dx /= len;
        dy /= len;
        float px = -dy, py = dx;
        wedge(vc, m, ix - dx * 1.5f, iy - dy * 1.5f, ox, oy, px, py, halfWidth + 1.0f, white);
        wedge(vc, m, ix, iy, ox, oy, px, py, halfWidth, black);
    }

    /** Клин: острие (tx,ty), широкий конец (ox,oy). Квад с совпадающими вершинами острия. */
    private static void wedge(VertexConsumer vc, Matrix4f m, float tx, float ty, float ox, float oy,
                              float px, float py, float halfWidth, int color) {
        float ax = ox - px * halfWidth, ay = oy - py * halfWidth;
        float bx = ox + px * halfWidth, by = oy + py * halfWidth;
        // Тот же обход вершин, что у GuiGraphics.fill, иначе квад отсечётся как «задняя грань».
        float cross = (ax - tx) * (by - ty) - (ay - ty) * (bx - tx);
        if (cross > 0) {
            float sx = ax, sy = ay;
            ax = bx; ay = by;
            bx = sx; by = sy;
        }
        vc.addVertex(m, tx, ty, 0).setColor(color);
        vc.addVertex(m, ax, ay, 0).setColor(color);
        vc.addVertex(m, bx, by, 0).setColor(color);
        vc.addVertex(m, tx, ty, 0).setColor(color);
    }

    private static int argb(float alpha, int rgb) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
