package net.chakrajutsu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.chakrajutsu.course.Course;
import net.chakrajutsu.course.Gate;
import net.chakrajutsu.network.CoursePayloads;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Окно ворот трассы (ПКМ по блоку старта, отметки или финиша): в творческом — ширина (1–32) и высота (1–16) зоны, у старта ещё имя трассы;
 * у старта и финиша — таблица рекордов.
 */
public final class CourseScreen extends Screen {
    private static final int W = 260;
    private final CoursePayloads.Info info;
    private int width0, height0;
    private EditBox nameBox;

    private CourseScreen(CoursePayloads.Info info) {
        super(Component.translatable("screen.chakrajutsu.course." + kindName(info.kind())));
        this.info = info;
        this.width0 = info.width();
        this.height0 = info.height();
    }

    public static void open(CoursePayloads.Info info) {
        Minecraft.getInstance().setScreen(new CourseScreen(info));
    }

    private static String kindName(int kind) {
        return kind == 0 ? "start" : kind == 1 ? "checkpoint" : "finish";
    }

    private int left() {
        return (width - W) / 2;
    }

    @Override
    protected void init() {
        int x = left(), y = 40;
        if (info.editable()) {
            if (info.kind() == 0) {
                nameBox = new EditBox(font, x, y, W, 18, Component.translatable("screen.chakrajutsu.course.name"));
                nameBox.setMaxLength(32);
                nameBox.setValue(info.name());
                addRenderableWidget(nameBox);
                y += 24;
            }
            addRenderableWidget(new Size(x, y, W, true));
            addRenderableWidget(new Size(x, y + 24, W, false));
            y += 52;
        }
        addRenderableWidget(Button.builder(info.editable() ? CommonComponents.GUI_DONE : CommonComponents.GUI_BACK, b -> onClose()).bounds(width / 2 - 50, height - 30, 100, 20).build());
    }

    @Override
    public void onClose() {
        if (info.editable()) PacketDistributor.sendToServer(new CoursePayloads.Edit(info.pos(), width0, height0, nameBox == null ? "" : nameBox.getValue()));
        super.onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int x = left();
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        if (!info.name().isEmpty() && (nameBox == null)) g.drawCenteredString(font, Component.literal(info.name()), width / 2, 26, HudStyle.TEXT_GOLD);
        if (info.name().isEmpty()) g.drawCenteredString(font, Component.translatable("screen.chakrajutsu.course.unlinked"), width / 2, 26, HudStyle.RED);
        if (info.kind() == 1) return; // у отметки рекордов нет
        int y = info.editable() ? (info.kind() == 0 ? 124 : 100) : 44;
        g.drawString(font, Component.translatable("screen.chakrajutsu.course.records"), x, y, HudStyle.TEXT_CHAKRA);
        y += 12;
        if (info.rows().isEmpty()) g.drawString(font, Component.translatable("command.chakrajutsu.course.empty"), x, y, 0x909090);
        int place = 0;
        for (String row : info.rows()) {
            int tab = row.lastIndexOf('\t');
            if (tab < 0 || y > height - 50) break;
            String who = row.substring(0, tab);
            int ticks = Integer.parseInt(row.substring(tab + 1));
            g.drawString(font, (++place) + ". " + who, x, y, place == 1 ? HudStyle.TEXT_GOLD : HudStyle.TEXT);
            String t = Course.time(ticks);
            g.drawString(font, t, x + W - font.width(t), y, place == 1 ? HudStyle.TEXT_GOLD : HudStyle.TEXT);
            y += 11;
        }
        if (info.best() >= 0) g.drawString(font, Component.translatable("hud.chakrajutsu.course.best", Course.time(info.best())), x, y + 6, HudStyle.GREEN);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Ползунок ширины или высоты ворот. */
    private final class Size extends AbstractSliderButton {
        private final boolean wide;

        Size(int x, int y, int w, boolean wide) {
            super(x, y, w, 20, Component.empty(), wide ? (width0 - Gate.WIDTH_MIN) / (double) (Gate.WIDTH_MAX - Gate.WIDTH_MIN)
                    : (height0 - Gate.HEIGHT_MIN) / (double) (Gate.HEIGHT_MAX - Gate.HEIGHT_MIN));
            this.wide = wide;
            updateMessage();
        }

        private int now() {
            return wide ? Mth.floor(Mth.lerp(value, Gate.WIDTH_MIN, Gate.WIDTH_MAX) + 0.5) : Mth.floor(Mth.lerp(value, Gate.HEIGHT_MIN, Gate.HEIGHT_MAX) + 0.5);
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable(wide ? "screen.chakrajutsu.course.width" : "screen.chakrajutsu.course.height", now()));
        }

        @Override
        protected void applyValue() {
            if (wide) width0 = now();
            else height0 = now();
        }
    }
}
