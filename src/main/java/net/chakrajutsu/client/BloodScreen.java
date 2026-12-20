package net.chakrajutsu.client;

import java.util.function.Consumer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.chakrajutsu.jutsu.BloodColors;

/** Меню мода, вкладка «Кровь»: своя и чужая, рядом — капля выбранного цвета; для своего цвета — поле RRGGBB. */
final class BloodScreen extends ModMenuScreen {
    private static final int ROW = 52;

    BloodScreen(Screen parent) {
        super(parent, Tab.BLOOD);
    }

    @Override
    void fill(int x, int y) {
        row(x, y + 14, "my_blood", ClientConfig.myPreset(), ClientConfig.myHex(), ClientConfig::myPreset, ClientConfig::myHex);
        row(x, y + 14 + ROW, "enemy_blood", ClientConfig.enemyPreset(), ClientConfig.enemyHex(), ClientConfig::enemyPreset, ClientConfig::enemyHex);
        addRenderableWidget(CycleButton.onOffBuilder(ClientConfig.theirBlood()).withTooltip(v -> Tooltip.create(Component.translatable("config.chakrajutsu.their_blood.tooltip")))
                .create(x + 12, y + 14 + 2 * ROW, W - 24, 18, Component.translatable("config.chakrajutsu.their_blood"), (b, v) -> ClientConfig.theirBlood(v)));
    }

    private void row(int x, int y, String key, BloodColor.Preset now, String hex, Consumer<BloodColor.Preset> pick, Consumer<String> typed) {
        addRenderableWidget(CycleButton.builder(BloodColor.Preset::getTranslatedName).withValues(BloodColor.Preset.values()).withInitialValue(now)
                .withTooltip(v -> Tooltip.create(Component.translatable("config.chakrajutsu." + key + ".tooltip")))
                .create(x + 12, y, W - 56, 18, Component.translatable("config.chakrajutsu." + key), (b, v) -> {
                    pick.accept(v);
                    if ((v == BloodColor.Preset.CUSTOM) != (now == BloodColor.Preset.CUSTOM)) rebuildWidgets(); // появляется или прячется поле цвета
                }));
        if (now != BloodColor.Preset.CUSTOM) return;
        EditBox box = new EditBox(font, x + W - 124, y + 22, 80, 16, Component.translatable("config.chakrajutsu." + key + "_hex"));
        box.setMaxLength(7);
        box.setValue(hex);
        box.setResponder(s -> {
            boolean fine = BloodColor.hex(s);
            box.setTextColor(fine ? 0xE0E0E0 : 0xFF6060);
            if (fine) typed.accept(s);
        });
        addRenderableWidget(box);
    }

    @Override
    void paint(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        drop(g, x + W - 34, y + 12, ClientConfig.myBlood());
        drop(g, x + W - 34, y + 12 + ROW, ClientConfig.enemyBlood());
        if (ClientConfig.myPreset() == BloodColor.Preset.CUSTOM) g.drawString(font, Component.translatable("config.chakrajutsu.my_blood_hex"), x + 14, y + 40, FADED, false);
        if (ClientConfig.enemyPreset() == BloodColor.Preset.CUSTOM) g.drawString(font, Component.translatable("config.chakrajutsu.enemy_blood_hex"), x + 14, y + 40 + ROW, FADED, false);
    }

    /** Капля 16×22 в тёмной рамке; крови нет — пустая, перечёркнутая. */
    static void drop(GuiGraphics g, int x, int y, int rgb) {
        g.fill(x - 1, y - 1, x + 23, y + 23, INK);
        g.fill(x, y, x + 22, y + 22, 0xFFF6EEDA);
        if (rgb == BloodColors.NONE) {
            for (int i = 3; i < 19; i++) g.fill(x + i, y + 21 - i, x + i + 1, y + 22 - i, FADED);
            return;
        }
        int[] half = {0, 1, 1, 2, 2, 3, 4, 4, 5, 5, 6, 6, 6, 6, 5, 4, 2};
        for (int i = 0; i < half.length; i++) g.fill(x + 10 - half[i], y + 2 + i, x + 12 + half[i], y + 3 + i, 0xFF000000 | rgb);
        g.fill(x + 7, y + 12, x + 8, y + 15, 0x60FFFFFF);
    }
}