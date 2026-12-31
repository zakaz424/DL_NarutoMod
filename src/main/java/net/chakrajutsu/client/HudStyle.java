package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Общий вид всего интерфейса мода (вырос из индикатора тайдзюцу 0.8.6): полупрозрачные ячейки в тёмной рамке со светлой кромкой, заливка
 * градиентом, белая вспышка, когда набралось, красное мигание при отказе, метки со свечением и сжимающимся кругом. Цвет всегда значит одно и
 * то же, чисел нет. Новый элемент интерфейса собирается из этих кусков.
 */
final class HudStyle {
    // ------------------------------------------------------------------ цвета: что они значат

    /** Опасность, чужая атака, отказ. */
    static final int RED = 0xFF4040, RED_LOW = 0x8A1818;
    /** Чакра и всё, что ею делается: порция, рывки, заряд. */
    static final int CHAKRA = 0x3FA9FF, CHAKRA_LOW = 0x174A94, CHAKRA_LIGHT = 0xBFEFFF;
    /** Особый приём: подброс, апперкот, воздушная серия. */
    static final int VIOLET = 0xC070FF, VIOLET_LOW = 0x6A3A90;
    /** Складывается, копится, сильное. */
    static final int AMBER = 0xFFB040, AMBER_LOW = 0x9A5210;
    /** Верно, своё. */
    static final int GREEN = 0x60FF80, GREEN_LOW = 0x1C6A30;
    static final int TEXT = 0xE6F4FC, TEXT_GOLD = 0xFFE0A0, TEXT_CHAKRA = 0x9FD8FF;
    private static final int FRAME_DARK = 0x06070C, RIM = 0xE8F0FF, BOTTOM = 0x0C1018;

    static final float[] GOLD = {1f, 0.82f, 0.25f}, WHITE = {1f, 1f, 1f};

    static float[] rgb(int c) {
        return new float[]{(c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f};
    }

    static float[] mix(float[] c, float[] d, float f) {
        return new float[]{Mth.lerp(f, c[0], d[0]), Mth.lerp(f, c[1], d[1]), Mth.lerp(f, c[2], d[2])};
    }

    static float[] dark(float[] c) {
        return new float[]{c[0] * 0.22f, c[1] * 0.22f, c[2] * 0.22f};
    }

    // ------------------------------------------------------------------ движение

    static final long FLASH_MS = 300, POP_MS = 120, REFUSE_MS = 450;

    /** Появление: 0,6 → 1,05 → 1 за POP_MS. */
    static float pop(long age) {
        if (age >= POP_MS) return 1f;
        float f = Math.max(0, age) / (float) POP_MS;
        return f < 0.7f ? Mth.lerp(f / 0.7f, 0.6f, 1.05f) : Mth.lerp((f - 0.7f) / 0.3f, 1.05f, 1f);
    }

    /** Вспышка, начатая в at: 1 → 0 за FLASH_MS. */
    static float flash(long at, long now) {
        return at <= 0 || now - at >= FLASH_MS || now < at ? 0f : 1f - (now - at) / (float) FLASH_MS;
    }

    /** Мигание отказа до мига until: сейчас горит. */
    static boolean refusing(long until, long now) {
        return now < until && (until - now) / 90 % 2 == 0;
    }

    /** Следит, когда показатель дошёл до полного: миг последнего наполнения — для вспышки. */
    static final class Filled {
        private boolean was = true;
        private long at;

        long see(boolean full, long now) {
            if (full && !was) at = now;
            was = full;
            return at;
        }
    }

    // ------------------------------------------------------------------ ячейки и плашки

    /** Рамка ячейки: тёмная кайма, светлая кромка сверху, тень снизу. */
    static void frame(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, SpeedLines.argb(0.55f * alpha, FRAME_DARK));
        g.fill(x - 1, y - 1, x + w + 1, y, SpeedLines.argb(0.45f * alpha, RIM));
        g.fill(x - 1, y + h, x + w + 1, y + h + 1, SpeedLines.argb(0.35f * alpha, 0x000000));
    }

    /** Заливка градиентом на долю part: снизу вверх (vertical) или слева направо; полная — ярче и с бликом. */
    static void fill(GuiGraphics g, int x, int y, int w, int h, float part, boolean full, int color, int low, boolean vertical, float alpha) {
        float a = (full ? 0.95f : 0.6f) * alpha;
        if (vertical) {
            int top = y + h - Math.round(h * part);
            if (top < y + h) g.fillGradient(x, top, x + w, y + h, SpeedLines.argb(a, color), SpeedLines.argb(a, low));
        } else {
            int right = x + Math.round(w * part);
            if (right > x) g.fillGradient(x, y, right, y + h, SpeedLines.argb(a, color), SpeedLines.argb(a, low));
        }
        if (full) g.fill(x, y, x + w, y + 1, SpeedLines.argb(0.5f * alpha, 0xFFFFFF));
    }

    /**
     * Ячейка-показатель: рамка, тёмное дно, заливка на part. cap — сколько вообще доступно (дальше затемнено), flash — когда вспыхнуть белым
     * (Filled.see или 0).
     */
    static void cell(GuiGraphics g, int x, int y, int w, int h, float part, float cap, boolean full, int color, int low, long flash, long now,
                     boolean vertical, float alpha) {
        frame(g, x, y, w, h, alpha);
        g.fill(x, y, x + w, y + h, SpeedLines.argb(0.6f * alpha, BOTTOM));
        fill(g, x, y, w, h, part, full, color, low, vertical, alpha);
        if (cap < 1f) {
            int off = SpeedLines.argb(0.75f * alpha, 0x030305);
            if (vertical) g.fill(x, y, x + w, y + h - Math.round(h * cap), off);
            else g.fill(x + Math.round(w * cap), y, x + w, y + h, off);
        }
        float f = flash(flash, now);
        if (f > 0f) g.fill(x - 2, y - 2, x + w + 2, y + h + 2, SpeedLines.argb(0.7f * f * alpha, 0xFFFFFF));
    }

    /** Красное мигание поверх ячейки, пока не пройдёт until. */
    static void refuse(GuiGraphics g, int x, int y, int w, int h, long until, long now) {
        if (refusing(until, now)) g.fill(x - 1, y - 1, x + w + 1, y + h + 1, SpeedLines.argb(0.85f, 0xFF3030));
    }

    /** Плашка под текст или значок; accent — цвет полоски слева (−1 — без неё). */
    static void panel(GuiGraphics g, int x, int y, int w, int h, int accent, float alpha) {
        frame(g, x, y, w, h, alpha);
        g.fillGradient(x, y, x + w, y + h, SpeedLines.argb(0.5f * alpha, 0x1A2230), SpeedLines.argb(0.62f * alpha, BOTTOM));
        if (accent != -1) g.fill(x, y, x + 1, y + h, SpeedLines.argb(0.9f * alpha, accent));
    }

    static final int LABEL_H = 11;

    static int labelWidth(Font font, Component text) {
        return font.width(text) + 7;
    }

    /** Подпись на плашке; x — левый край. Почти невидимую шрифт нарисовал бы непрозрачной — её нет вовсе. */
    static void label(GuiGraphics g, Font font, Component text, int x, int y, int color, float alpha) {
        if (alpha < 0.05f) return;
        panel(g, x, y, labelWidth(font, text), LABEL_H, color, alpha);
        g.drawString(font, text, x + 4, y + 2, SpeedLines.argb(alpha, color));
    }

    /** То же по центру cx, с появлением: age — сколько миллисекунд она уже видна. */
    static void label(GuiGraphics g, Font font, Component text, float cx, float y, int color, float alpha, long age) {
        float p = pop(age);
        g.pose().pushPose();
        g.pose().translate(Math.round(cx), Math.round(y + LABEL_H / 2f), 0f);
        if (p != 1f) g.pose().scale(p, p, 1f);
        label(g, font, text, -labelWidth(font, text) / 2, -LABEL_H / 2, color, alpha);
        g.pose().popPose();
    }

    /** Край экрана, залитый цветом: band — ширина в долях меньшей стороны. */
    static void vignette(GuiGraphics g, float band, int color, float alpha) {
        if (alpha < 0.01f) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float b = Math.min(w, h) * band;
        int edge = SpeedLines.argb(alpha, color), clear = SpeedLines.argb(0f, color);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        InfuseMarkers.quad(vc, m, 0, 0, w, 0, w, b, 0, b, edge, edge, clear, clear);
        InfuseMarkers.quad(vc, m, 0, h - b, w, h - b, w, h, 0, h, clear, clear, edge, edge);
        InfuseMarkers.quad(vc, m, 0, 0, b, 0, b, h, 0, h, edge, clear, clear, edge);
        InfuseMarkers.quad(vc, m, w - b, 0, w, 0, w, h, w - b, h, clear, edge, edge, clear);
        g.flush();
    }

    /** Рамка круглого показателя радиуса r: тёмная кайма и светлая кромка сверху; flash 0…1 — белая вспышка. */
    static void roundFrame(GuiGraphics g, float cx, float cy, float r, float flash) {
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        int n = 40, dark = SpeedLines.argb(0.55f, FRAME_DARK), white = SpeedLines.argb(0.7f * flash, 0xFFFFFF);
        for (int i = 0; i < n; i++) {
            double a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            SealWheel.band(vc, m, cx, cy, 1, 1, a0, a1, r, r + 2.5f, dark, dark);
            float up = (float) -Math.sin((a0 + a1) / 2);
            if (up > 0f) {
                int rim = SpeedLines.argb(0.6f * up, RIM);
                SealWheel.band(vc, m, cx, cy, 1, 1, a0, a1, r + 0.4f, r + 1.4f, rim, rim);
            }
            if (flash > 0f) SealWheel.band(vc, m, cx, cy, 1, 1, a0, a1, 0f, r + 2.5f, white, white);
        }
        g.flush();
    }

    // ------------------------------------------------------------------ метки

    static final int FILL = 0, FRAME = 1, GLOW = 2, APPROACH = 3, RIBBON = 4, ARROW = 5, SHARD = 6, CRACK = 7, FIST = 8, KUNAI = 9, UP = 10, STAR = 11;
    static final String[] NAMES = {"fill", "frame", "glow", "approach", "ribbon", "arrow", "shard", "crack", "icon_fist", "icon_kunai", "icon_up", "icon_star"};
    private static final RenderType[] TYPES = new RenderType[NAMES.length];

    private static RenderType type(int tex) {
        if (TYPES[tex] == null) TYPES[tex] = create(ChakraJutsuMod.id("textures/misc/duel_" + NAMES[tex] + ".png"), false);
        return TYPES[tex];
    }

    private static RenderType create(net.minecraft.resources.ResourceLocation tex, boolean add) {
        return RenderType.create("chakrajutsu_hud" + (add ? "_add" : ""), DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536,
                    false, true, RenderType.CompositeState.builder()
                            .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                            .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                            .setTransparencyState(add ? RenderStateShard.LIGHTNING_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    }

    private static final java.util.Map<net.minecraft.resources.ResourceLocation, RenderType[]> IMAGES = new java.util.HashMap<>();

    /** Целая картинка с левым верхним углом в (x, y); add — цвета складываются с тем, что под ней (светится). */
    static void image(GuiGraphics g, net.minecraft.resources.ResourceLocation tex, float x, float y, float w, float h, float alpha, boolean add) {
        RenderType type = IMAGES.computeIfAbsent(tex, t -> new RenderType[]{create(t, false), create(t, true)})[add ? 1 : 0];
        quad(g.bufferSource().getBuffer(type), g.pose().last().pose(), x + w / 2f, y + h / 2f, w, h, 0f, WHITE, alpha);
    }

    /**
     * Шестиугольная рамка (вершина сверху, как у шестиугольников стихий) радиусом r до вершины, толщиной width; под ней тёмная кайма.
     */
    static void hexFrame(GuiGraphics g, float cx, float cy, float r, float[] c, float alpha, float width) {
        var vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        for (int pass = 0; pass < 2; pass++) {
            float wd = pass == 0 ? width + 2f : width, a = pass == 0 ? alpha * 0.7f : alpha;
            float[] col = pass == 0 ? new float[]{0.02f, 0.03f, 0.05f} : c;
            for (int i = 0; i < 6; i++) {
                double a0 = -Math.PI / 2 + i * Math.PI / 3, a1 = a0 + Math.PI / 3;
                float x0 = cx + (float) Math.cos(a0) * r, y0 = cy + (float) Math.sin(a0) * r, x1 = cx + (float) Math.cos(a1) * r, y1 = cy + (float) Math.sin(a1) * r;
                float dx = x1 - x0, dy = y1 - y0, len = Mth.sqrt(dx * dx + dy * dy), nx = -dy / len * wd / 2f, ny = dx / len * wd / 2f;
                float ex = dx / len * wd / 2f, ey = dy / len * wd / 2f; // чуть за вершину, чтобы углы были закрыты
                int argb = ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | ((int) (col[0] * 255) << 16) | ((int) (col[1] * 255) << 8) | (int) (col[2] * 255);
                poly(vc, m, argb, x0 - ex + nx, y0 - ey + ny, x0 - ex - nx, y0 - ey - ny, x1 + ex - nx, y1 + ey - ny, x1 + ex + nx, y1 + ey + ny);
            }
        }
    }

    private static int argb(float[] c, float a) {
        return ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | ((int) (c[0] * 255) << 16) | ((int) (c[1] * 255) << 8) | (int) (c[2] * 255);
    }

    /** Отрезок толщиной width; edge > 0 — сначала тёмная кайма шире на 2·edge. */
    static void line(GuiGraphics g, float x0, float y0, float x1, float y1, float width, float[] c, float alpha, float edge) {
        var vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        float dx = x1 - x0, dy = y1 - y0, len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.01f) return;
        float nx = -dy / len * width / 2f, ny = dx / len * width / 2f;
        int col = argb(c, alpha);
        poly(vc, m, col, x0 + nx, y0 + ny, x0 - nx, y0 - ny, x1 - nx, y1 - ny, x1 + nx, y1 + ny);
    }

    /** Треугольник (как четырёхугольник с повтором вершины). */
    private static void tri(VertexConsumer vc, Matrix4f m, float ax, float ay, float bx, float by, float cx, float cy, int col) {
        poly(vc, m, col, ax, ay, bx, by, cx, cy, cx, cy);
    }

    /** Четырёхугольник в обе стороны обхода: какая сторона ни отсекается, он виден. */
    private static void poly(VertexConsumer vc, Matrix4f m, int col, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy) {
        vc.addVertex(m, ax, ay, 0f).setColor(col);
        vc.addVertex(m, bx, by, 0f).setColor(col);
        vc.addVertex(m, cx, cy, 0f).setColor(col);
        vc.addVertex(m, dx, dy, 0f).setColor(col);
        vc.addVertex(m, dx, dy, 0f).setColor(col);
        vc.addVertex(m, cx, cy, 0f).setColor(col);
        vc.addVertex(m, bx, by, 0f).setColor(col);
        vc.addVertex(m, ax, ay, 0f).setColor(col);
    }

    /** Стрелка от (x0, y0) остриём в (x1, y1): древко width, остриё длиной headLen и шириной headW; под ней тёмный контур в точку. */
    static void arrowLine(GuiGraphics g, float x0, float y0, float x1, float y1, float width, float headLen, float headW, float[] c, float[] edge, float alpha) {
        var vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        float dx = x1 - x0, dy = y1 - y0, len = Mth.sqrt(dx * dx + dy * dy);
        if (len < headLen + 1f) return;
        float ux = dx / len, uy = dy / len, px = -uy, py = ux;
        for (int pass = 0; pass < 2; pass++) {
            float e = pass == 0 ? 1f : 0f;
            int col = pass == 0 ? argb(edge, alpha * 0.85f) : argb(c, alpha);
            float bx = x1 - ux * headLen, by = y1 - uy * headLen, hw = width / 2f + e;
            float sx = x0 - ux * e, sy = y0 - uy * e;
            poly(vc, m, col, sx + px * hw, sy + py * hw, sx - px * hw, sy - py * hw, bx - px * hw, by - py * hw, bx + px * hw, by + py * hw);
            float w2 = headW / 2f + e * 1.6f, tx = x1 + ux * e * 1.6f, ty = y1 + uy * e * 1.6f, bbx = bx - ux * e, bby = by - uy * e;
            tri(vc, m, tx, ty, bbx + px * w2, bby + py * w2, bbx - px * w2, bby - py * w2, col);
        }
    }

    /** Маленький замок с тёмной каймой: серединой в (cx, cy), высотой около 8 точек. */
    static void lock(GuiGraphics g, float cx, float cy, float alpha) {
        int x = Math.round(cx) - 3, y = Math.round(cy) - 4, a = (int) (Mth.clamp(alpha, 0f, 1f) * 255) << 24;
        int dark = a | 0x05080c, light = a | 0xd8dde6;
        g.fill(x - 1, y + 3, x + 7, y + 10, dark); // кайма корпуса
        g.fill(x, y - 1, x + 6, y + 4, dark);       // кайма дужки
        g.fill(x + 1, y, x + 5, y + 1, light);      // дужка сверху
        g.fill(x + 1, y, x + 2, y + 4, light);
        g.fill(x + 4, y, x + 5, y + 4, light);
        g.fill(x, y + 4, x + 6, y + 9, light);      // корпус
        g.fill(x + 2, y + 5, x + 4, y + 7, dark);   // скважина
    }

    /** Куда ложатся картинки меток: сразу на экран (on) или в список до конца кадра (Duel). */
    interface Ink {
        void put(int tex, float x, float y, float w, float h, float rot, float[] c, float a);

        default void put(int tex, float x, float y, float size, float[] c, float a) {
            put(tex, x, y, size, size, 0f, c, a);
        }
    }

    static Ink on(GuiGraphics g) {
        return (tex, x, y, w, h, rot, c, a) -> sprite(g, tex, x, y, w, h, rot, c, a);
    }

    /** Картинка с серединой в (x, y), повёрнутая на rot радиан. */
    static void sprite(GuiGraphics g, int tex, float x, float y, float w, float h, float rot, float[] c, float a) {
        if (a <= 0.01f) return;
        quad(g.bufferSource().getBuffer(type(tex)), g.pose().last().pose(), x, y, w, h, rot, c, a);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x, float y, float w, float h, float rot, float[] c, float a) {
        float cos = Mth.cos(rot), sin = Mth.sin(rot);
        for (int i = 0; i < 4; i++) {
            float u = i == 0 || i == 1 ? 0f : 1f, v = i == 0 || i == 3 ? 0f : 1f, px = (u - 0.5f) * w, py = (v - 0.5f) * h;
            vc.addVertex(m, x + px * cos - py * sin, y + px * sin + py * cos, 0f).setUv(u, v).setColor(c[0], c[1], c[2], Mth.clamp(a, 0f, 1f));
        }
    }

    /** Лента от a до b шириной w; glow — со свечением. */
    static void ribbon(Ink ink, float[] a, float[] b, float w, float[] c, float alpha, boolean glow) {
        float dx = b[0] - a[0], dy = b[1] - a[1], len = (float) Math.hypot(dx, dy), rot = (float) Math.atan2(dy, dx);
        if (len < 0.5f) return;
        float mx = (a[0] + b[0]) / 2f, my = (a[1] + b[1]) / 2f;
        if (glow) ink.put(RIBBON, mx, my, len + w, w * 2.4f, rot, c, alpha * 0.22f);
        ink.put(RIBBON, mx, my, len, w, rot, c, alpha);
    }

    /** Точка-метка: свечение, заливка, рамка, значок (−1 — без него), сжимающийся круг (left — доля оставшегося времени). */
    static void point(Ink ink, float x, float y, float rad, float[] c, int icon, float left, float alpha, boolean approach) {
        ink.put(GLOW, x, y, rad * 3.2f, c, alpha * (0.25f + 0.25f * (1f - left)));
        ink.put(FILL, x, y, rad * 2f, c, alpha * 0.82f);
        ink.put(FRAME, x, y, rad * 2f, mix(c, WHITE, 0.55f), alpha);
        if (icon >= 0) ink.put(icon, x, y, rad * 1.15f, dark(c), alpha * 0.9f);
        if (approach) approach(ink, x, y, rad, c, left, alpha);
    }

    private static final float[] CURSOR_DARK = {0.04f, 0.05f, 0.08f};

    /**
     * Курсор в колесе: белая середина, тёмный контур и цветное кольцо (accent: что под курсором).
     * Читается на снегу (тёмный контур), ночью (белое) и поверх ярких печатей (цветное кольцо между ними).
     */
    static void cursor(Ink ink, float x, float y, float rad, float[] accent, float alpha) {
        ink.put(FILL, x, y, rad * 2f + 4f, CURSOR_DARK, alpha * 0.85f);
        ink.put(FILL, x, y, rad * 2f + 1.5f, accent, alpha);
        ink.put(FILL, x, y, rad * 1.25f, WHITE, alpha);
        ink.put(APPROACH, x, y, rad * 2f + 4f, CURSOR_DARK, alpha * 0.9f);
    }
    /** Круг сжимается к радиусу rad, пока left идёт от 1 к 0, и белеет. */
    static void approach(Ink ink, float x, float y, float rad, float[] c, float left, float alpha) {
        ring(ink, x, y, rad * 2f * (1f + 2.2f * left), mix(c, WHITE, 1f - left), alpha * (0.35f + 0.65f * (1f - left)));
    }

    /** Тонкий круг с тёмной каймой — без неё светлый на снегу пропал бы. */
    static void ring(Ink ink, float x, float y, float size, float[] c, float alpha) {
        ink.put(APPROACH, x, y, size + 2f, dark(c), alpha * 0.55f);
        ink.put(APPROACH, x, y, size - 1.5f, dark(c), alpha * 0.35f);
        ink.put(APPROACH, x, y, size, c, alpha);
    }

    /** Стрелка остриём по rot (0 — вправо), со свечением. */
    static void arrow(Ink ink, float x, float y, float size, float rot, float[] c, float alpha, boolean glow) {
        if (glow) ink.put(GLOW, x, y, size * 1.7f, c, alpha * 0.45f);
        ink.put(ARROW, x, y, size, size, rot, c, alpha);
    }

    // ------------------------------------------------------------------ место мира на экране

    private static final Matrix4f toScreen = new Matrix4f();
    private static Vec3 hudCam = Vec3.ZERO, hudUp = new Vec3(0, 1, 0);
    /** Отступ от края экрана для прижатых меток; радиус метки на экране — в этих пределах. */
    private static final float EDGE = 12f, MIN_R = 1.5f, MAX_R = 48f;

    /** Запоминает, как мир ложится на экран в этот кадр. */
    static void capture(Matrix4f projection, Matrix4f view, Vec3 cam, Vec3 up) {
        toScreen.set(projection).mul(view);
        hudCam = cam;
        hudUp = up;
    }

    /** Точка мира на экране (пиксели интерфейса), прижатая к краю, и радиус кружка size блоков там: {x, y, r}. */
    static float[] screen(Vec3 at, float size) {
        Minecraft mc = Minecraft.getInstance();
        float gw = mc.getWindow().getGuiScaledWidth(), gh = mc.getWindow().getGuiScaledHeight(), cx = gw / 2f, cy = gh / 2f;
        float[] p = project(at, gw, gh), q = project(at.add(hudUp.scale(size)), gw, gh);
        float r = p[2] > 0f && q[2] > 0f ? Mth.clamp((float) Math.hypot(q[0] - p[0], q[1] - p[1]), MIN_R, MAX_R) : 3f;
        float dx = p[0] - cx, dy = p[1] - cy;
        boolean behind = p[2] <= 0f;
        if (behind && Math.abs(dx) + Math.abs(dy) < 1f) dy = 1f; // ровно за спиной — вниз
        float sx = Math.abs(dx) < 1.0E-3f ? Float.MAX_VALUE : (cx - EDGE) / Math.abs(dx), sy = Math.abs(dy) < 1.0E-3f ? Float.MAX_VALUE : (cy - EDGE) / Math.abs(dy);
        float s = Math.min(sx, sy);
        if (behind || s < 1f) { // за краем или за спиной — на краю, в ту же сторону
            p[0] = cx + dx * s;
            p[1] = cy + dy * s;
        }
        return new float[]{p[0], p[1], r};
    }

    /** {x, y, 1 — перед камерой или −1 — за спиной}. */
    private static float[] project(Vec3 at, float gw, float gh) {
        Vector4f v = new Vector4f((float) (at.x - hudCam.x), (float) (at.y - hudCam.y), (float) (at.z - hudCam.z), 1f);
        toScreen.transform(v);
        float w = Math.abs(v.w) < 1.0E-4f ? 1.0E-4f : Math.abs(v.w);
        float nx = v.x / w, ny = v.y / w; // делит на |w|: за спиной сторона (лево/право, верх/низ) остаётся верной
        return new float[]{(nx * 0.5f + 0.5f) * gw, (0.5f - ny * 0.5f) * gh, v.w > 0f ? 1f : -1f};
    }

    private HudStyle() {}
    // ------------------------------------------------------------------ ванильный крестик

    public static final net.minecraft.resources.ResourceLocation VANILLA_CROSSHAIR = net.minecraft.resources.ResourceLocation.withDefaultNamespace("hud/crosshair");

    /**
     * Ванильный рисунок поверх картинки так же, как у Gui.renderCrosshair: цвет инвертирует то, что под ним (виден и на снегу, и в пещере).
     * Только для того, что должно выглядеть ровно как ванильный крестик (метка вида из-за плеча, 0.9.1.7). RenderSystem — только здесь.
     */
    public static void inverted(GuiGraphics g, Runnable draw) {
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.blendFuncSeparate(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR, com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO);
        draw.run();
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    /** Ванильный крестик 15×15 с центром в (x, y), как в Gui.renderCrosshair. */
    public static void vanillaCrosshair(GuiGraphics g, float x, float y) {
        g.blitSprite(VANILLA_CROSSHAIR, Math.round(x) - 7, Math.round(y) - 7, 15, 15);
    }
}