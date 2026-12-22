package net.chakrajutsu.client;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Меню мода: лист бумаги с вкладками — клан, экран, кровь, клавиши, а в лотосе ещё и изученные техники. Открывается своей клавишей (K),
 * из списка модов (Настройки) и кнопкой в «Настройках» игры; без мира вкладок клана и техник нет.
 */
public abstract class ModMenuScreen extends Screen {
    enum Tab {
        CLAN, VIEW, BLOOD, GENOME, KEYS, TECHNIQUES;

        Component title() {
            return Component.translatable("screen.chakrajutsu.menu." + name().toLowerCase(Locale.ROOT));
        }

        boolean shown() {
            return switch (this) {
                case CLAN -> Minecraft.getInstance().getConnection() != null;
                case TECHNIQUES -> Lotus.active();
                case GENOME -> GenomeScreen.IN_MENU && Minecraft.getInstance().getConnection() != null;
                default -> true;
            };
        }
    }

    static final int W = 300, H = 190, TAB = 18;
    static final int PAPER = 0xF0E8DCC0, INK = 0xFF1E1A16, FADED = 0xFF8A7C68;

    final Screen parent;
    private final Tab tab;

    ModMenuScreen(Screen parent, Tab tab) {
        super(Component.translatable("screen.chakrajutsu.menu"));
        this.parent = parent;
        this.tab = tab;
    }

    /** Клавиша меню: в лотосе — изученные техники, иначе — та вкладка, что была открыта в прошлый раз. */
    static void open() {
        show(Lotus.active() ? Tab.TECHNIQUES : last, null);
    }

    private static Tab last = Tab.CLAN;

    static void show(Tab tab, Screen parent) {
        Minecraft.getInstance().setScreen(of(tab.shown() ? tab : Tab.VIEW, parent));
        if (tab == Tab.CLAN && tab.shown()) ClanScreen.ask();
    }

    static Screen of(Tab tab, Screen parent) {
        if (tab != Tab.TECHNIQUES && tab != Tab.KEYS) last = tab;
        return switch (tab) {
            case CLAN -> new ClanScreen(parent);
            case VIEW -> new ViewScreen(parent);
            case BLOOD -> new BloodScreen(parent);
            case GENOME -> new GenomeScreen(parent);
            case KEYS -> new ModKeysScreen(new ViewScreen(parent));
            case TECHNIQUES -> new TechniquesScreen(parent);
        };
    }

    final int left() {
        return (width - W) / 2;
    }

    final int top() {
        return (height - H + TAB) / 2;
    }

    @Override
    protected final void init() {
        java.util.List<Tab> tabs = java.util.Arrays.stream(Tab.values()).filter(t -> t.shown() || t == tab).toList();
        int w = W / tabs.size();
        for (int i = 0; i < tabs.size(); i++) {
            Tab t = tabs.get(i);
            Button b = Button.builder(t.title(), x -> {
                if (t == Tab.KEYS) minecraft.setScreen(new ModKeysScreen(this)); // из окна клавиш — назад на эту же вкладку
                else show(t, parent);
            }).bounds(left() + i * w, top() - TAB - 1, i == tabs.size() - 1 ? W - i * w : w, TAB).build();
            b.active = t != tab;
            addRenderableWidget(b);
        }
        fill(left(), top());
    }

    /** Содержимое вкладки; (x, y) — угол листа. */
    abstract void fill(int x, int y);

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        // Та же клавиша закрывает меню — если сейчас не набирают текст.
        if (!(getFocused() instanceof EditBox) && ClientSetup.CLAN.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public final void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int x = left(), y = top();
        g.fill(x - 1, y - 1, x + W + 1, y + H + 1, INK);
        g.fill(x, y, x + W, y + H, PAPER);
        paint(g, x, y, mouseX, mouseY);
    }

    /** Что нарисовано на листе под кнопками. */
    abstract void paint(GuiGraphics g, int x, int y, int mouseX, int mouseY);

    final void head(GuiGraphics g, Component text, int x, int y) {
        g.drawString(font, text, x + (W - font.width(text)) / 2, y + 9, INK, false);
        g.fill(x + 20, y + 20, x + W - 20, y + 21, 0x60201A14);
    }
}