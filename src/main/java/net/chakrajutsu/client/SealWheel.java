package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.Jutsu;
import net.chakrajutsu.network.SealSequencePayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Радиальное колесо 12 печатей — слой интерфейса, а не экран: пока держишь клавишу колеса, игрок свободно
 * ходит, бегает, прыгает и вливает чакру. Курсор не освобождается: камера на время удержания замирает,
 * а движение мыши двигает «виртуальный курсор» от центра колеса. Наводишь на печать и держишь,
 * пока она не сложится (время зависит от привычки руки к этой печати). Или зажимаешь клавишу печати (1…=).
 * Отпустил клавишу колеса — последовательность уходит на сервер. ПКМ — закрыть колесо, сложив печать концентрации.
 * В режиме обучения следующая нужная печать подсвечивается, а неверная не складывается.
 */
public final class SealWheel {
    private static final int SEALS = HandSeal.values().length;
    /** Сектор печати: от внутреннего круга до внешнего края (в долях радиуса). Что нарисовано — то и нажимается. */
    private static final float INNER = 0.30f, OUTER = 1.22f, LABEL = 0.80f;
    /** Фон сектора плавно сходит на нет за краем колеса, чтобы не было резкого обода. */
    private static final float FADE = 1.45f;
    /** Курсор у самой границы не дёргает выбор: печать отпускается, только когда он зашёл в соседнюю на столько радиан. */
    private static final double STICKY = Math.toRadians(1);
    private static final long ERROR_FLASH_MS = 400;
    /** Насколько далеко за кольцо может уйти виртуальный курсор (в долях радиуса). */
    private static final double CURSOR_LIMIT = 1.15;

    private static boolean active;
    private static final List<HandSeal> sequence = new ArrayList<>();
    private static int hovered = -1, locked = -1, errorSeal = -1;
    private static long hoverStart, errorAt;
    private static SpeedLines speedLines;
    /** Положение мыши (в пикселях окна) в момент, принятый за центр колеса. */
    private static double originX, originY;
    /** Виртуальный курсор в нормированных координатах эллипса (0,0 — центр, 1 — кольцо). */
    private static double vx, vy;

    public static boolean active() {
        return active;
    }

    /** Последняя сложенная печать (для позы рук) или -1. */
    public static int lastSeal() {
        return sequence.isEmpty() ? -1 : sequence.get(sequence.size() - 1).ordinal();
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        active = true;
        sequence.clear();
        hovered = locked = errorSeal = -1;
        originX = mc.mouseHandler.xpos();
        originY = mc.mouseHandler.ypos();
        vx = vy = 0;
        speedLines = new SpeedLines(SEALS, Util.getMillis());
    }

    /** Закрыть колесо и отправить сложенные печати. */
    public static void finish() {
        if (!active) return;
        active = false;
        if (!sequence.isEmpty()) PacketDistributor.sendToServer(SealSequencePayload.of(sequence));
        sequence.clear();
    }

    /** Закрыть без отправки (выход из мира). */
    public static void cancel() {
        active = false;
        sequence.clear();
    }

    /** Колесо почти круглое: шире высоты не больше чем в 1,45 раза, на любом экране. */
    private static int radiusX(int width, int height) {
        return (int) Math.min(width / 2.0 * 0.75, radiusY(height) * 1.45);
    }

    private static int radiusY(int height) {
        return (int) (height / 2.0 * 0.79);
    }

    /** Двигает виртуальный курсор по накопленному смещению мыши. */
    private static void updateCursor(Minecraft mc, int width, int height) {
        double scale = mc.getWindow().getGuiScale();
        double rx = radiusX(width, height), ry = radiusY(height);
        double nx = (mc.mouseHandler.xpos() - originX) / scale / rx;
        double ny = (mc.mouseHandler.ypos() - originY) / scale / ry;
        double r = Math.sqrt(nx * nx + ny * ny);
        if (r > CURSOR_LIMIT) {
            // Упёрся в край: центр «подтягивается», чтобы движение назад сразу работало.
            double k = CURSOR_LIMIT / r;
            nx *= k;
            ny *= k;
            originX = mc.mouseHandler.xpos() - nx * rx * scale;
            originY = mc.mouseHandler.ypos() - ny * ry * scale;
        }
        vx = nx;
        vy = ny;
    }

    private static int sealAtCursor() {
        double r = Math.sqrt(vx * vx + vy * vy);
        int current = hovered;
        if (r < (current >= 0 ? INNER - 0.04 : INNER)) return -1; // круг в центре — ничего не выбрано
        double step = Math.PI * 2 / SEALS;
        double angle = Math.atan2(vy, vx) + Math.PI / 2 + step / 2; // 0 = верх
        if (current >= 0) {
            double off = Math.abs(Math.IEEEremainder(angle - step / 2 - current * step, Math.PI * 2));
            if (off < step / 2 + STICKY) return current;
        }
        angle = (angle % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2);
        return (int) (angle / step) % SEALS;
    }

    private static int keyboardSeal() {
        for (int i = 0; i < SEALS; i++) {
            if (ClientSetup.isHeld(ClientSetup.SEAL_KEYS[i])) return i;
        }
        return -1;
    }

    private static Set<HandSeal> expected() {
        Jutsu training = ClientState.training;
        if (training == null || ClientState.concentration) return null;
        List<Set<HandSeal>> seq = training.sequence();
        return sequence.size() < seq.size() ? seq.get(sequence.size()) : Set.of();
    }

    private static void updateHover(Minecraft mc) {
        int key = keyboardSeal();
        // Пока руки сложены в печать концентрации (медитация), печати не складываются: колесо показывает владение ими.
        int now = ClientState.concentration ? -1 : key >= 0 ? key : sealAtCursor();
        long time = Util.getMillis();
        if (now != hovered) {
            hovered = now;
            hoverStart = time;
            if (now != locked) locked = -1;
        }
        if (hovered < 0 || hovered == locked || sequence.size() >= SealSequencePayload.MAX_SEALS) return;
        HandSeal seal = HandSeal.values()[hovered];
        if (time - hoverStart < ClientState.holdMs(seal)) return;

        locked = hovered;
        Set<HandSeal> expected = expected();
        if (expected != null && !expected.contains(seal)) {
            errorSeal = hovered;
            errorAt = time;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f));
            return;
        }
        sequence.add(seal);
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.6f));
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        int width = g.guiWidth(), height = g.guiHeight();
        updateCursor(mc, width, height);
        updateHover(mc);

        Font font = mc.font;
        int cx = width / 2, cy = height / 2, rx = radiusX(width, height), ry = radiusY(height);
        long time = Util.getMillis();
        Set<HandSeal> expected = expected();
        float pulse = 0.5f + 0.5f * (float) Math.sin(time / 150.0);

        // Манга-штрихи — по краю экрана, в колесе остаются только разделители.
        TensionVignette.strokes(g, 0.4f * speedLines.appear(time), 0f);

        for (int i = 0; i < SEALS; i++) {
            HandSeal seal = HandSeal.values()[i];
            double angle = -Math.PI / 2 + i * Math.PI * 2 / SEALS;
            boolean isHover = i == hovered;
            boolean isHint = expected != null && expected.contains(seal);
            boolean isError = i == errorSeal && time - errorAt < ERROR_FLASH_MS;

            // Плотность — у внешнего края; к центру фон тает, взгляд собирается в середине.
            int bg = isError ? 0x90A01818 : isHover ? 0x58C87828 : 0x48000000;
            if (isHint && !isHover && !isError) bg = ((0x40 + (int) (0x38 * pulse)) << 24) | 0x1C6A30;
            focusSector(g, cx, cy, rx, ry, angle, OUTER, bg, true);
            if (ClientState.concentration) {
                // Медитация: сектор налит цветом ранга настолько, насколько печать уже своя.
                float own = Math.min(1f, net.chakrajutsu.chakra.Rank.sealScale(uses(i)) / net.chakrajutsu.chakra.Rank.SANNIN.ordinal());
                int color = rankColor(uses(i)), edge = 0xD0000000 | color;
                float end = INNER + (OUTER - INNER) * own;
                focusSector(g, cx, cy, rx, ry, angle, end, 0x80000000 | color, false);
                sector(g, cx, cy, rx, ry, angle, Math.max(INNER, end - 0.02f), end, edge);
            }
            if (isHover && i == hovered && i != locked) {
                // Печать складывается: сектор наливается от центра к краю.
                float p = Math.min(1f, (time - hoverStart) / (float) ClientState.holdMs(seal));
                focusSector(g, cx, cy, rx, ry, angle, INNER + (OUTER - INNER) * p, 0x70FFB040, false);
            }
            if (isHint || isHover || isError) {
                int rim = isError ? 0xFFFF4040 : isHover ? 0xA0FFA040 : 0xC060FF80;
                sector(g, cx, cy, rx, ry, angle, OUTER - 0.025f, OUTER, rim);
            }
        }
        speedLines.render(g, cx, cy, rx, ry, time);
        for (int i = 0; i < SEALS; i++) {
            double angle = -Math.PI / 2 + i * Math.PI * 2 / SEALS;
            g.drawCenteredString(font, HandSeal.values()[i].displayName(), cx + (int) Math.round(Math.cos(angle) * rx * LABEL),
                    cy + (int) Math.round(Math.sin(angle) * ry * LABEL) - (ClientState.concentration ? 9 : 4), 0xFFFFFFFF);
            if (ClientState.concentration) {
                g.drawCenteredString(font, net.chakrajutsu.chakra.Rank.forSeal(uses(i)).text(), cx + (int) Math.round(Math.cos(angle) * rx * LABEL),
                        cy + (int) Math.round(Math.sin(angle) * ry * LABEL) + 2, 0xFF000000 | rankColor(uses(i)));
            }
        }

        // Виртуальный курсор.
        if (!ClientState.concentration) {
            int mx = cx + (int) (vx * rx), my = cy + (int) (vy * ry);
            g.fill(mx - 3, my, mx + 4, my + 1, 0xC0FFFFFF);
            g.fill(mx, my - 3, mx + 1, my + 4, 0xC0FFFFFF);
        }

        // От первого лица подписи в центре колеса; от третьего в центре лицо персонажа — они уходят в левый верхний угол.
        boolean first = mc.options.getCameraType().isFirstPerson();
        if (ClientState.training != null && !ClientState.concentration) {
            label(g, font, ClientState.training.displayName(), cx, cy - 11, first, 1, 0xB0000000, 0xFF9FE8A0);
        }
        if (first && !sequence.isEmpty()) {
            MutableComponent line = Component.empty();
            for (int i = 0; i < sequence.size(); i++) {
                if (i > 0) line.append(" · ");
                line.append(sequence.get(i).displayName());
            }
            label(g, font, line, cx, cy + 5, true, 0, 0xB0000000, 0xFFFFE0A0);
        } else {
            // Столбиком: длинная цепочка не дотягивается до колеса.
            for (int i = 0; i < sequence.size(); i++) label(g, font, sequence.get(i).displayName(), cx, 0, false, 2 + i, 0xB0000000, 0xFFFFE0A0);
        }
    }

    private static int uses(int seal) {
        return seal < ClientState.sealUses.length ? ClientState.sealUses[seal] : 0;
    }

    private static int rankColor(int uses) {
        Integer color = net.chakrajutsu.chakra.Rank.forSeal(uses).color.getColor();
        return color == null ? 0xFFFFFF : color;
    }

    /** Подпись на тёмной плашке: по центру (cx, y) или строкой row в левом верхнем углу. */
    private static void label(GuiGraphics g, Font font, Component text, int cx, int y, boolean centered, int row, int bg, int color) {
        int tw = font.width(text);
        int x0 = centered ? cx - tw / 2 - 4 : 6, y0 = centered ? y : 6 + row * 15;
        g.fill(x0, y0, x0 + tw + 8, y0 + 14, bg);
        g.drawString(font, text, x0 + 4, y0 + 3, color);
    }

    /** Фон сектора до доли радиуса end: у центра прозрачный, к внешнему краю плотнее; fade — мягко погасить за краем. */
    private static void focusSector(GuiGraphics g, float cx, float cy, float rx, float ry, double angle, float end, int color, boolean fade) {
        var vc = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        var m = g.pose().last().pose();
        double half = Math.PI / SEALS;
        int n = 8, rings = 6;
        for (int k = 0; k < n; k++) {
            double a0 = angle - half + 2 * half * k / n, a1 = angle - half + 2 * half * (k + 1) / n;
            for (int r = 0; r < rings; r++) {
                float f0 = INNER + (end - INNER) * r / rings, f1 = INNER + (end - INNER) * (r + 1) / rings;
                band(vc, m, cx, cy, rx, ry, a0, a1, f0, f1, focusColor(color, f0), focusColor(color, f1));
            }
            if (fade) band(vc, m, cx, cy, rx, ry, a0, a1, end, FADE, color, color & 0xFFFFFF);
        }
        g.flush();
    }

    private static int focusColor(int color, float f) {
        float t = Math.max(0f, Math.min(1f, (f - INNER) / (OUTER - INNER)));
        return (int) ((color >>> 24) * Math.pow(t, 1.5)) << 24 | color & 0xFFFFFF;
    }

    /** Закрасить сектор печати (углы — в тех же координатах эллипса, что и выбор курсором). */
    private static void sector(GuiGraphics g, float cx, float cy, float rx, float ry, double angle, float f0, float f1, int color) {
        if (f1 <= f0) return;
        var vc = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        var m = g.pose().last().pose();
        double half = Math.PI / SEALS;
        int n = 8;
        for (int k = 0; k < n; k++) {
            band(vc, m, cx, cy, rx, ry, angle - half + 2 * half * k / n, angle - half + 2 * half * (k + 1) / n, f0, f1, color, color);
        }
        g.flush();
    }

    /** Кусок кольца эллипса между углами a0…a1 и долями радиуса f0…f1. */
    static void band(com.mojang.blaze3d.vertex.VertexConsumer vc, org.joml.Matrix4f m, float cx, float cy, float rx, float ry,
                     double a0, double a1, float f0, float f1, int inner, int outer) {
        float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
        // Обход вершин — как у GuiGraphics.fill (иначе квад отсечётся).
        vc.addVertex(m, cx + c0 * rx * f0, cy + s0 * ry * f0, 0).setColor(inner);
        vc.addVertex(m, cx + c1 * rx * f0, cy + s1 * ry * f0, 0).setColor(inner);
        vc.addVertex(m, cx + c1 * rx * f1, cy + s1 * ry * f1, 0).setColor(outer);
        vc.addVertex(m, cx + c0 * rx * f1, cy + s0 * ry * f1, 0).setColor(outer);
    }

    private SealWheel() {}
}
