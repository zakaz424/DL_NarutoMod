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
    private static final int BOX_W = 60, BOX_H = 20;
    private static final long ERROR_FLASH_MS = 400;
    /** Насколько далеко за кольцо может уйти виртуальный курсор (в долях радиуса). */
    private static final double CURSOR_LIMIT = 1.15;

    private static boolean active;
    private static final List<HandSeal> sequence = new ArrayList<>();
    private static int hovered = -1, locked = -1, errorSeal = -1, inspected = -1;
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

    private static int radiusX(int width) {
        return (int) (width / 2.0 * 0.75);
    }

    private static int radiusY(int height) {
        return (int) (height / 2.0 * 0.75);
    }

    /** Двигает виртуальный курсор по накопленному смещению мыши. */
    private static void updateCursor(Minecraft mc, int width, int height) {
        double scale = mc.getWindow().getGuiScale();
        double rx = radiusX(width), ry = radiusY(height);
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
        if (vx * vx + vy * vy < 0.3 * 0.3) return -1; // мёртвая зона в центре
        double step = Math.PI * 2 / SEALS;
        double angle = Math.atan2(vy, vx) + Math.PI / 2 + step / 2; // 0 = верх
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
        if (training == null) return null;
        List<Set<HandSeal>> seq = training.sequence();
        return sequence.size() < seq.size() ? seq.get(sequence.size()) : Set.of();
    }

    private static void updateHover(Minecraft mc) {
        int key = keyboardSeal();
        // Пока руки сложены в печать концентрации (медитация), печати не складываются — наведение показывает их ранг.
        inspected = ClientState.concentration ? (key >= 0 ? key : sealAtCursor()) : -1;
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
        int cx = width / 2, cy = height / 2, rx = radiusX(width), ry = radiusY(height);
        long time = Util.getMillis();
        Set<HandSeal> expected = expected();
        float pulse = 0.5f + 0.5f * (float) Math.sin(time / 150.0);

        speedLines.render(g, cx, cy, rx, ry, BOX_W / 2f, BOX_H / 2f, time);

        for (int i = 0; i < SEALS; i++) {
            HandSeal seal = HandSeal.values()[i];
            double angle = -Math.PI / 2 + i * Math.PI * 2 / SEALS;
            int x = cx + (int) (Math.cos(angle) * rx) - BOX_W / 2;
            int y = cy + (int) (Math.sin(angle) * ry) - BOX_H / 2;
            boolean isHover = i == hovered || i == inspected;
            boolean isHint = expected != null && expected.contains(seal);
            boolean isError = i == errorSeal && time - errorAt < ERROR_FLASH_MS;

            int bg = isError ? 0xC0801010 : isHover ? 0xC0603010 : 0x90000000;
            int outline = isError ? 0xFFFF4040 : isHover ? 0xFFFFA040 : 0x60FFFFFF;
            if (isHint && !isHover && !isError) {
                int a = 0x60 + (int) (0x9F * pulse);
                outline = (a << 24) | 0x60FF80;
                bg = 0x90103010;
            }
            g.fill(x, y, x + BOX_W, y + BOX_H, bg);
            g.renderOutline(x, y, BOX_W, BOX_H, outline);
            if (isHint) g.renderOutline(x - 1, y - 1, BOX_W + 2, BOX_H + 2, outline);
            if (isHover && i != locked) {
                float p = Math.min(1f, (time - hoverStart) / (float) ClientState.holdMs(seal));
                g.fill(x + 1, y + BOX_H - 3, x + 1 + (int) ((BOX_W - 2) * p), y + BOX_H - 1, 0xFFFFC060);
            }
            g.drawCenteredString(font, seal.displayName(), x + BOX_W / 2, y + 6, 0xFFFFFFFF);
        }

        // Медитация: ранг печати под курсором словом.
        if (inspected >= 0) {
            HandSeal s = HandSeal.values()[inspected];
            int uses = inspected < ClientState.sealUses.length ? ClientState.sealUses[inspected] : 0;
            net.chakrajutsu.chakra.Rank rank = net.chakrajutsu.chakra.Rank.forSeal(uses);
            Component label = Component.empty().append(s.displayName()).append(" — ")
                    .append(rank.text().withStyle(rank.color));
            int lw = font.width(label) / 2 + 4;
            g.fill(cx - lw, cy - 27, cx + lw, cy - 13, 0xC0001030);
            g.drawCenteredString(font, label, cx, cy - 24, 0xFFFFFFFF);
        }

        // Виртуальный курсор.
        int mx = cx + (int) (vx * rx), my = cy + (int) (vy * ry);
        g.fill(mx - 3, my, mx + 4, my + 1, 0xC0FFFFFF);
        g.fill(mx, my - 3, mx + 1, my + 4, 0xC0FFFFFF);

        if (ClientState.training != null) {
            int tw = font.width(ClientState.training.displayName()) / 2 + 4;
            g.fill(cx - tw, cy - 11, cx + tw, cy + 3, 0xB0000000);
            g.drawCenteredString(font, ClientState.training.displayName(), cx, cy - 8, 0xFF9FE8A0);
        }

        if (!sequence.isEmpty()) {
            MutableComponent line = Component.empty();
            for (int i = 0; i < sequence.size(); i++) {
                if (i > 0) line.append(" · ");
                line.append(sequence.get(i).displayName());
            }
            int lw = font.width(line) / 2 + 4;
            g.fill(cx - lw, cy + 5, cx + lw, cy + 19, 0xB0000000);
            g.drawCenteredString(font, line, cx, cy + 8, 0xFFFFE0A0);
        }
    }

    private SealWheel() {}
}
