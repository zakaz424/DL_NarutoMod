package net.chakrajutsu.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Меню мода, вкладка «Экран»: вид печатей (все двенадцать сразу видны ниже) и какие подсказки показывать. */
final class ViewScreen extends ModMenuScreen {
    private static final int ICON = 32, STEP = 44;

    ViewScreen(Screen parent) {
        super(parent, Tab.VIEW);
    }

    @Override
    void fill(int x, int y) {
        addRenderableWidget(CycleButton.builder(SealIcons.Style::getTranslatedName).withValues(SealIcons.Style.values()).withInitialValue(ClientConfig.sealStyle())
                .withTooltip(v -> Tooltip.create(Component.translatable("config.chakrajutsu.seal_style.tooltip")))
                .create(x + 12, y + 8, W / 2 - 14, 18, Component.translatable("config.chakrajutsu.seal_style"), (b, v) -> ClientConfig.sealStyle(v)));
        addRenderableWidget(CycleButton.builder(SealHands.Look::getTranslatedName).withValues(SealHands.Look.values()).withInitialValue(ClientConfig.sealArms())
                .withTooltip(v -> Tooltip.create(Component.translatable("config.chakrajutsu.seal_arms.tooltip")))
                .create(x + 2 + W / 2, y + 8, W / 2 - 14, 18, Component.translatable("config.chakrajutsu.seal_arms"), (b, v) -> ClientConfig.sealArms(v)));
        rows.clear();
        listX = x;
        listY = y + LIST_TOP;
        ClientConfig.Switch[] all = ClientConfig.Switch.values();
        for (int i = 0; i < all.length; i++) {
            ClientConfig.Switch s = all[i];
            row(CycleButton.onOffBuilder(s.on()).withTooltip(v -> Tooltip.create(Component.translatable(s.key() + ".tooltip")))
                    .create(x + 12 + i % 2 * (W / 2 - 10), listY, W / 2 - 14, 18, Component.translatable(s.key()), (b, v) -> s.set(v)));
        }
        int i = all.length;
        Distance d = new Distance(x + 12 + i % 2 * (W / 2 - 10), listY, W / 2 - 14);
        d.setTooltip(Tooltip.create(Component.translatable("config.chakrajutsu.shoulder_dist.tooltip")));
        row(d);
        i++;
        Flip f = new Flip(x + 12 + i % 2 * (W / 2 - 10), listY, W / 2 - 14);
        f.setTooltip(Tooltip.create(Component.translatable("config.chakrajutsu.flip_speed.tooltip")));
        row(f);
        layout();
    }

    // ---- Список выключателей прокручивается колесом мыши: на листе помещается SHOWN рядов по два (0.9.1.9).
    static final int LIST_TOP = 100, ROW = 21, SHOWN = 4;
    private final java.util.List<net.minecraft.client.gui.components.AbstractWidget> rows = new java.util.ArrayList<>();
    private int scroll, listX, listY;

    private void row(net.minecraft.client.gui.components.AbstractWidget w) {
        rows.add(w);
        addRenderableWidget(w);
    }

    private int maxScroll() {
        return Math.max(0, (rows.size() + 1) / 2 - SHOWN);
    }

    private void layout() {
        scroll = net.minecraft.util.Mth.clamp(scroll, 0, maxScroll());
        for (int k = 0; k < rows.size(); k++) {
            int r = k / 2 - scroll;
            var w = rows.get(k);
            w.setY(listY + r * ROW);
            w.visible = r >= 0 && r < SHOWN;
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy != 0 && maxScroll() > 0 && mx >= listX && mx < listX + W && my >= listY - 4 && my < listY + SHOWN * ROW) {
            scroll -= (int) Math.signum(sy);
            layout();
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    /** Ползунок скорости переворота камеры на стене (0.9.1.8): 25–300%, шаг 5%. */
    static final class Flip extends net.minecraft.client.gui.components.AbstractSliderButton {
        Flip(int x, int y, int w) {
            super(x, y, w, 18, Component.empty(), (ClientConfig.flipSpeed() - ClientConfig.FLIP_MIN) / (double) (ClientConfig.FLIP_MAX - ClientConfig.FLIP_MIN));
            updateMessage();
        }

        int now() {
            return Math.round((float) net.minecraft.util.Mth.lerp(value, ClientConfig.FLIP_MIN, ClientConfig.FLIP_MAX) / 5f) * 5;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("config.chakrajutsu.flip_speed", now() + "%"));
        }

        @Override
        protected void applyValue() {
            ClientConfig.flipSpeed(now());
        }
    }

    /** Ползунок дальности камеры из-за плеча (0.9.1.6): запоминается в chakrajutsu-client.toml. */
    static final class Distance extends net.minecraft.client.gui.components.AbstractSliderButton {
        Distance(int x, int y, int w) {
            super(x, y, w, 18, Component.empty(), (ClientConfig.shoulderDistance() - ClientConfig.SHOULDER_DIST_MIN) / (ClientConfig.SHOULDER_DIST_MAX - ClientConfig.SHOULDER_DIST_MIN));
            updateMessage();
        }

        double now() {
            return Math.round(net.minecraft.util.Mth.lerp(value, ClientConfig.SHOULDER_DIST_MIN, ClientConfig.SHOULDER_DIST_MAX) * 10) / 10.0;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("config.chakrajutsu.shoulder_dist", String.format(java.util.Locale.ROOT, "%.1f", now())));
        }

        @Override
        protected void applyValue() {
            ClientConfig.shoulderDistance(now());
        }
    }

    @Override
    void paint(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        int max = maxScroll();
        if (max > 0) { // полоса прокрутки справа от списка
            int top = y + LIST_TOP, h = SHOWN * ROW - 3, thumb = Math.max(10, h * SHOWN / (SHOWN + max)), at = top + (h - thumb) * scroll / max;
            g.fill(x + W - 6, top, x + W - 4, top + h, 0x30201A14);
            g.fill(x + W - 6, at, x + W - 4, at + thumb, FADED);
        }
        for (int i = 0; i < 12; i++) {
            SealIcons.draw(g, i, x + W / 2f + (i % 6 - 2.5f) * STEP, y + 46 + i / 6 * 34, ICON);
        }
    }
}