package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.Jutsu;

/** Меню мода в лотосе: техники, освоенные хотя бы до Генина, и их печати по порядку — картинками того вида, что выбран в настройках. */
final class TechniquesScreen extends ModMenuScreen {
    static final int ROWS = 3, ROW = 54;
    private static final int ICON = 32, STEP = 36;
    private int from;

    TechniquesScreen(Screen parent) {
        super(parent, Tab.TECHNIQUES);
    }

    /** Что уже помнит наизусть: изучено и освоено до метки Генина. */
    static List<Jutsu> learned() {
        List<Jutsu> out = new ArrayList<>();
        for (Jutsu j : Jutsu.values()) {
            if (ClientState.isUnlocked(j) && Rank.forJutsu(ClientState.count(j), j.requiredUses()).ordinal() >= Rank.GENIN.ordinal()) out.add(j);
        }
        return out;
    }

    @Override
    void fill(int x, int y) {
        from = Math.max(0, Math.min(from, learned().size() - ROWS));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        from = Math.max(0, Math.min(learned().size() - ROWS, from - (int) Math.signum(scrollY)));
        return true;
    }

    @Override
    void paint(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        head(g, Component.translatable("screen.chakrajutsu.menu.techniques"), x, y);
        List<Jutsu> all = learned();
        if (all.isEmpty()) {
            g.drawWordWrap(font, Component.translatable("screen.chakrajutsu.menu.no_techniques"), x + 24, y + 36, W - 48, FADED);
            return;
        }
        Component hint = null;
        for (int i = 0; i < ROWS && from + i < all.size(); i++) {
            Component over = row(g, all.get(from + i), x + 14, y + 26 + i * ROW, mouseX, mouseY);
            if (over != null) hint = over;
        }
        if (all.size() > ROWS) { // полоска прокрутки
            int h = ROWS * ROW - 6, part = Math.max(10, h * ROWS / all.size()), at = (h - part) * from / (all.size() - ROWS);
            g.fill(x + W - 8, y + 26, x + W - 6, y + 26 + h, 0x30201A14);
            g.fill(x + W - 8, y + 26 + at, x + W - 6, y + 26 + at + part, 0x90201A14);
        }
        if (hint != null) setTooltipForNextRenderPass(hint);
    }

    /** Название, метка и печати слева направо; вместо одной печати можно другую — обе через черту. Возвращает название печати под курсором. */
    private Component row(GuiGraphics g, Jutsu j, int x, int y, int mouseX, int mouseY) {
        Rank rank = Rank.forJutsu(ClientState.count(j), j.requiredUses());
        g.drawString(font, Component.literal(j.rankLetter() + "  ").append(j.displayName()), x, y, INK, false); // 0.9.1.9: буква ранга
        Component mark = rank.text();
        g.drawString(font, mark, x + W - 32 - font.width(mark), y, JournalScreen.RANK_COLOR[rank.ordinal()], false);
        Component over = null;
        // 0.9.1.9: длинная цепочка (Чидори, 11 печатей) сжимается, чтобы уместиться в лист.
        int icons = 0;
        for (var step : j.sequence()) icons += step.size();
        int step = Math.min(STEP, (W - 30) / Math.max(1, icons)), icon = Math.min(ICON, step - 4);
        int cx = x + icon / 2, cy = y + 12 + ICON / 2;
        for (int s = 0; s < j.sequence().size(); s++) {
            if (s > 0) arrow(g, cx - step / 2 - 2, cy);
            boolean second = false;
            for (HandSeal seal : j.sequence().get(s)) {
                if (second) {
                    g.fill(cx - step / 2, cy - 8, cx - step / 2 + 1, cy + 8, FADED);
                }
                second = true;
                SealIcons.draw(g, seal.ordinal(), cx, cy, icon);
                if (Math.abs(mouseX - cx) <= icon / 2 && Math.abs(mouseY - cy) <= icon / 2) over = seal.displayName();
                cx += step;
            }
        }
        return over;
    }

    private static void arrow(GuiGraphics g, int x, int y) {
        for (int i = 0; i < 3; i++) g.fill(x + i, y - 2 + i, x + i + 1, y + 3 - i, FADED);
    }
}