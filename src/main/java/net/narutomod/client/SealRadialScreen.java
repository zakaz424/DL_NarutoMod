package net.narutomod.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.narutomod.jutsu.HandSeal;
import net.narutomod.network.SealSequencePayload;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Радиальное меню 12 печатей.
 * Держишь клавишу меню, наводишь мышь на печать и держишь её там, пока печать не сложится.
 * Отпускаешь клавишу — последовательность уходит на сервер.
 */
public class SealRadialScreen extends Screen {
    /** Сколько держать курсор на печати. Позже будет зависеть от навыка печати. */
    public static final long HOLD_MS = 450;
    private static final int SEALS = HandSeal.values().length;
    private static final int BOX_W = 56, BOX_H = 18;

    private final List<HandSeal> sequence = new ArrayList<>();
    private int hovered = -1;
    private long hoverStart;
    /** Печать, которая только что сложилась: чтобы повторить её, надо увести курсор и вернуться. */
    private int locked = -1;
    private boolean finished;

    public SealRadialScreen() {
        super(Component.translatable("screen.narutomod.seals"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Без размытия и затемнения: мир остаётся видимым.
    }

    @Override
    public void tick() {
        super.tick();
        if (!isMenuKeyHeld()) finish();
    }

    private boolean isMenuKeyHeld() {
        long window = minecraft.getWindow().getWindow();
        InputConstants.Key key = ClientSetup.SEAL_MENU.getKey();
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return InputConstants.isKeyDown(window, key.getValue());
    }

    private void finish() {
        if (finished) return;
        finished = true;
        if (!sequence.isEmpty()) PacketDistributor.sendToServer(SealSequencePayload.of(sequence));
        onClose();
    }

    private int radius() {
        return Math.min(110, (int) (Math.min(width, height) * 0.36));
    }

    private int sealAt(int mouseX, int mouseY) {
        double dx = mouseX - width / 2.0, dy = mouseY - height / 2.0;
        if (dx * dx + dy * dy < 24 * 24) return -1; // мёртвая зона в центре
        double step = Math.PI * 2 / SEALS;
        double angle = Math.atan2(dy, dx) + Math.PI / 2 + step / 2; // 0 = верх
        angle = (angle % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2);
        return (int) (angle / step) % SEALS;
    }

    private void updateHover(int mouseX, int mouseY) {
        int now = sealAt(mouseX, mouseY);
        long time = Util.getMillis();
        if (now != hovered) {
            hovered = now;
            hoverStart = time;
            if (now != locked) locked = -1;
        }
        if (hovered >= 0 && hovered != locked && time - hoverStart >= HOLD_MS
                && sequence.size() < SealSequencePayload.MAX_SEALS) {
            sequence.add(HandSeal.values()[hovered]);
            locked = hovered;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.6f));
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        updateHover(mouseX, mouseY);

        int cx = width / 2, cy = height / 2, r = radius();
        long time = Util.getMillis();
        for (int i = 0; i < SEALS; i++) {
            double angle = -Math.PI / 2 + i * Math.PI * 2 / SEALS;
            int x = cx + (int) (Math.cos(angle) * r) - BOX_W / 2;
            int y = cy + (int) (Math.sin(angle) * r) - BOX_H / 2;
            boolean isHover = i == hovered;
            g.fill(x, y, x + BOX_W, y + BOX_H, isHover ? 0xC0603010 : 0x90000000);
            g.renderOutline(x, y, BOX_W, BOX_H, isHover ? 0xFFFFA040 : 0x60FFFFFF);
            if (isHover && i != locked) {
                float p = Math.min(1f, (time - hoverStart) / (float) HOLD_MS);
                g.fill(x + 1, y + BOX_H - 3, x + 1 + (int) ((BOX_W - 2) * p), y + BOX_H - 1, 0xFFFFC060);
            }
            g.drawCenteredString(font, HandSeal.values()[i].displayName(), x + BOX_W / 2, y + 5, 0xFFFFFFFF);
        }

        // Уже сложенные печати — снизу, без подсказок, какая техника выйдет.
        if (!sequence.isEmpty()) {
            MutableComponent line = Component.empty();
            for (int i = 0; i < sequence.size(); i++) {
                if (i > 0) line.append(" · ");
                line.append(sequence.get(i).displayName());
            }
            g.drawCenteredString(font, line, cx, cy + r + BOX_H + 6, 0xFFFFE0A0);
        }
    }
}
