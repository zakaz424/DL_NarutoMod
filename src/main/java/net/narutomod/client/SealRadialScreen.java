package net.narutomod.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.narutomod.jutsu.HandSeal;
import net.narutomod.jutsu.Jutsu;
import net.narutomod.network.SealSequencePayload;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Радиальное меню 12 печатей.
 * Держишь клавишу меню, наводишь мышь на печать и держишь её там, пока печать не сложится
 * (время удержания зависит от того, насколько рука привыкла к этой печати).
 * Отпускаешь клавишу — последовательность уходит на сервер.
 * Пока меню открыто, игрок может ходить, прыгать и уворачиваться.
 * В режиме обучения по свитку следующая нужная печать подсвечивается, а неверная не складывается —
 * можно продолжить с места ошибки.
 */
public class SealRadialScreen extends Screen {
    private static final int SEALS = HandSeal.values().length;
    private static final int BOX_W = 60, BOX_H = 20;
    private static final long ERROR_FLASH_MS = 400;

    private final List<HandSeal> sequence = new ArrayList<>();
    private int hovered = -1;
    private long hoverStart;
    /** Печать, которая только что сложилась (или отвергнута): чтобы повторить, надо увести курсор и вернуться. */
    private int locked = -1;
    private int errorSeal = -1;
    private long errorAt;
    private boolean finished;
    /** Манга-штриховка: разделители секторов и обрамление колеса (статичная). */
    private final SpeedLines speedLines = new SpeedLines(SEALS, Util.getMillis());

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
        if (!isHeld(ClientSetup.SEAL_MENU)) {
            finish();
            return;
        }
        // Мобильность: клавиши движения работают и при открытом меню.
        Options o = minecraft.options;
        for (KeyMapping k : new KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keySprint, o.keyShift}) {
            k.setDown(isHeld(k));
        }
        // ПКМ — экономная печать концентрации: держится, пока зажата.
        ClientState.concentration = GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
    }

    private boolean isHeld(KeyMapping mapping) {
        return ClientSetup.isHeld(mapping);
    }

    /** Печать, клавиша которой сейчас зажата (печати с клавиатуры), или -1. */
    private int keyboardSeal() {
        for (int i = 0; i < SEALS; i++) {
            if (isHeld(ClientSetup.SEAL_KEYS[i])) return i;
        }
        return -1;
    }

    @Override
    public void removed() {
        ClientState.concentration = false;
        super.removed();
    }
    private void finish() {
        if (finished) return;
        finished = true;
        if (!sequence.isEmpty()) PacketDistributor.sendToServer(SealSequencePayload.of(sequence));
        onClose();
    }

    /** Кнопки печатей — на 3/4 расстояния от центра до края экрана (по ширине и по высоте: колесо — эллипс). */
    private int radiusX() {
        return (int) (width / 2.0 * 0.75);
    }

    private int radiusY() {
        return (int) (height / 2.0 * 0.75);
    }

    private int sealAt(int mouseX, int mouseY) {
        // Нормированные координаты эллипса: колесо становится кругом радиуса 1.
        double dx = (mouseX - width / 2.0) / radiusX(), dy = (mouseY - height / 2.0) / radiusY();
        if (dx * dx + dy * dy < 0.3 * 0.3) return -1; // мёртвая зона в центре
        double step = Math.PI * 2 / SEALS;
        double angle = Math.atan2(dy, dx) + Math.PI / 2 + step / 2; // 0 = верх
        angle = (angle % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2);
        return (int) (angle / step) % SEALS;
    }

    /** Какие печати допустимы следующим шагом тренируемой техники (null — подсказок нет). */
    private Set<HandSeal> expected() {
        Jutsu training = ClientState.training;
        if (training == null) return null;
        List<Set<HandSeal>> seq = training.sequence();
        return sequence.size() < seq.size() ? seq.get(sequence.size()) : Set.of();
    }

    private void updateHover(int mouseX, int mouseY) {
        int key = keyboardSeal();
        // Пока руки сложены в печать концентрации, другие печати не складываются.
        int now = ClientState.concentration ? -1 : key >= 0 ? key : sealAt(mouseX, mouseY);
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
            // Обучение: неверная печать не складывается, продолжаешь с того же места.
            errorSeal = hovered;
            errorAt = time;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f));
            return;
        }
        sequence.add(seal);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.6f));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        updateHover(mouseX, mouseY);

        int cx = width / 2, cy = height / 2, rx = radiusX(), ry = radiusY();
        long time = Util.getMillis();
        Set<HandSeal> expected = expected();
        float pulse = 0.5f + 0.5f * (float) Math.sin(time / 150.0);

        speedLines.render(g, cx, cy, rx, ry, BOX_W / 2f, BOX_H / 2f, time);

        for (int i = 0; i < SEALS; i++) {
            HandSeal seal = HandSeal.values()[i];
            double angle = -Math.PI / 2 + i * Math.PI * 2 / SEALS;
            int x = cx + (int) (Math.cos(angle) * rx) - BOX_W / 2;
            int y = cy + (int) (Math.sin(angle) * ry) - BOX_H / 2;
            boolean isHover = i == hovered;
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

        if (ClientState.concentration) {
            Component c = Component.translatable("screen.narutomod.concentration");
            int cw = font.width(c) / 2 + 4;
            g.fill(cx - cw, cy - 27, cx + cw, cy - 13, 0xB0001030);
            g.drawCenteredString(font, c, cx, cy - 24, 0xFF9FD8FF);
        }

        // В центре — тренируемая техника (при обучении по свитку).
        if (ClientState.training != null) {
            int tw = font.width(ClientState.training.displayName()) / 2 + 4;
            g.fill(cx - tw, cy - 11, cx + tw, cy + 3, 0xB0000000);
            g.drawCenteredString(font, ClientState.training.displayName(), cx, cy - 8, 0xFF9FE8A0);
        }

        // Уже сложенные печати — в чистом центре колеса, без подсказок, какая техника выйдет.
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

}
