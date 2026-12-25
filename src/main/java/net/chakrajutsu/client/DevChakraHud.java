package net.chakrajutsu.client;

import java.util.List;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Дев-показ чакры (/dev chakra): строки от сервера (DevChakraPayload) в левом верхнем углу; вместе с /dev sense. Только для разработки. */
public final class DevChakraHud {
    private static List<String> lines = List.of();

    private DevChakraHud() {}

    public static void set(List<String> l) {
        lines = l;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (lines.isEmpty() || mc.options.hideGui || mc.player == null) return;
        int y = 4, w = 0;
        for (String s : lines) w = Math.max(w, mc.font.width(s));
        g.fill(2, 2, 8 + w, 6 + lines.size() * 10, 0x90000000);
        for (String s : lines) {
            g.drawString(mc.font, s, 5, y, s.startsWith("○") ? 0xFF9AA4B4 : 0xFFE8F4FF, false);
            y += 10;
        }
    }

    /** Вышел из мира — показ гаснет (сервер всё равно перестанет слать). */
    public static void clear() {
        lines = List.of();
    }
}