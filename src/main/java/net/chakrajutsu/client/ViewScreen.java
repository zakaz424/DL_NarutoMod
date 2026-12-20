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
                .create(x + 12, y + 8, W - 24, 18, Component.translatable("config.chakrajutsu.seal_style"), (b, v) -> ClientConfig.sealStyle(v)));
        ClientConfig.Switch[] all = ClientConfig.Switch.values();
        for (int i = 0; i < all.length; i++) {
            ClientConfig.Switch s = all[i];
            addRenderableWidget(CycleButton.onOffBuilder(s.on()).withTooltip(v -> Tooltip.create(Component.translatable(s.key() + ".tooltip")))
                    .create(x + 12 + i % 2 * (W / 2 - 10), y + 100 + i / 2 * 21, W / 2 - 14, 18, Component.translatable(s.key()), (b, v) -> s.set(v)));
        }
    }

    @Override
    void paint(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        for (int i = 0; i < 12; i++) {
            SealIcons.draw(g, i, x + W / 2f + (i % 6 - 2.5f) * STEP, y + 46 + i / 6 * 34, ICON);
        }
    }
}