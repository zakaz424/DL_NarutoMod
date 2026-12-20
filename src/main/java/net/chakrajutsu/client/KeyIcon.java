package net.chakrajutsu.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** Клавиша, нарисованная как на клавиатуре (колпачок с подписью) или мышь с подсвеченной кнопкой — по тому, что назначено сейчас. */
final class KeyIcon {
    static final int HEIGHT = 13;

    /** Короткая подпись: вместо «Левый Shift» — «Shift». */
    static String label(KeyMapping key) {
        InputConstants.Key k = key.getKey();
        if (k.getType() == InputConstants.Type.KEYSYM) switch (k.getValue()) {
            case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT: return "Shift";
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL: return "Ctrl";
            case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT: return "Alt";
            default: break;
        }
        return key.getTranslatedKeyMessage().getString();
    }

    private static boolean mouse(KeyMapping key) {
        return key.getKey().getType() == InputConstants.Type.MOUSE && key.getKey().getValue() <= 2;
    }

    static int width(KeyMapping key) {
        return mouse(key) ? 10 : Math.max(13, Minecraft.getInstance().font.width(label(key)) + 7);
    }

    /** x, y — левый верхний угол. */
    static void draw(GuiGraphics g, KeyMapping key, int x, int y, float alpha) {
        if (alpha < 0.05f) return;
        int w = width(key);
        cap(g, x, y, w, HEIGHT, alpha);
        if (mouse(key)) {
            int b = key.getKey().getValue(), low = SpeedLines.argb(alpha * 0.8f, 0x7E93A3);
            int x0 = b == 0 ? x + 1 : b == 1 ? x + 5 : x + 4, x1 = b == 0 ? x + 5 : b == 1 ? x + 9 : x + 6;
            g.fillGradient(x0, y + 1, x1, y + 6, SpeedLines.argb(alpha, HudStyle.CHAKRA_LIGHT), SpeedLines.argb(alpha, HudStyle.CHAKRA));
            g.fill(x + 1, y + 6, x + w - 1, y + 7, low);
            if (b != 2) g.fill(x + (b == 0 ? 5 : 4), y + 1, x + (b == 0 ? 6 : 5), y + 6, low);
            return;
        }
        var font = Minecraft.getInstance().font;
        String s = label(key);
        g.drawString(font, s, x + (w - font.width(s) + 1) / 2, y + 2, SpeedLines.argb(Math.max(alpha, 0.1f), 0xF2FAFF), false);
    }

    /** У прицела: одна бледная подпись без колпачка, чтобы не спорила с прицелом; мышь — тот же рисунок, но бледный. */
    static void quiet(GuiGraphics g, KeyMapping key, int x, int y, float alpha) {
        if (mouse(key)) draw(g, key, x, y, alpha * 0.8f);
        else if (alpha > 0.05f) g.drawString(Minecraft.getInstance().font, label(key), x, y + 2, SpeedLines.argb(alpha, 0xD8E8F4), false);
    }

    static int quietWidth(KeyMapping key) {
        return mouse(key) ? width(key) : Minecraft.getInstance().font.width(label(key));
    }

    /** Колпачок: рамка и кромка общего вида, нижний край толще — как у настоящей клавиши. */
    private static void cap(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        g.fill(x, y, x + w, y + h, SpeedLines.argb(alpha * 0.6f, 0x06070C));
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 2, SpeedLines.argb(alpha * 0.85f, 0x34445A), SpeedLines.argb(alpha * 0.85f, 0x182230));
        g.fill(x + 1, y, x + w - 1, y + 1, SpeedLines.argb(alpha * 0.75f, 0xE8F0FF));
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, SpeedLines.argb(alpha * 0.8f, 0x7E93A3));
    }

    private KeyIcon() {}
}