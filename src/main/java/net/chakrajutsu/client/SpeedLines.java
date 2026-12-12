package net.chakrajutsu.client;

import java.util.Random;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Разделители между печатями в колесе: на каждой границе секторов — узкий пучок длинных манга-клиньев,
 * острых у внутреннего круга и расширяющихся наружу, за край колеса. Колесо — эллипс (радиусы rx, ry),
 * углы считаются в его нормированных координатах, как и выбор печати. Штрихи статичные (фиксированный seed),
 * при открытии коротко «вылетают» (~150 мс).
 */
public final class SpeedLines {
    private static final long SEED = 0x4E415255L;
    private static final int PER_BOUNDARY = 6;
    private static final long APPEAR_MS = 150;

    private final int boundaries;
    private final float[] sepAngle, sepStart, sepEnd, sepWidth;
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
            boolean main = i % PER_BOUNDARY == 0; // главный клин — точно по границе, во всю длину
            sepAngle[i] = main ? 0f : (float) (rnd.nextGaussian() * 0.016);
            sepStart[i] = main ? 0.30f : 0.36f + rnd.nextFloat() * 0.35f; // доля радиуса колеса
            sepEnd[i] = main ? 1.55f : 1.22f + rnd.nextFloat() * 0.35f;
            sepWidth[i] = main ? 2.2f : 0.6f + rnd.nextFloat() * 1.2f;
        }
    }

    /** Появление 0…1 после открытия колеса. */
    float appear(long now) {
        float t = Math.min(1f, (now - openedAt) / (float) APPEAR_MS);
        return 1f - (1f - t) * (1f - t); // ease-out
    }

    public void render(GuiGraphics g, float cx, float cy, float rx, float ry, long now) {
        float appear = appear(now);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        int black = argb(0.85f, 0x050505);
        int white = argb(0.5f, 0xFFFFFF);
        double step = Math.PI * 2 / boundaries;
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
    static void wedge(VertexConsumer vc, Matrix4f m, float tx, float ty, float ox, float oy,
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

    static int argb(float alpha, int rgb) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
