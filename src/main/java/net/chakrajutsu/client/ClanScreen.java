package net.chakrajutsu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.chakrajutsu.jutsu.Clans;
import net.chakrajutsu.network.ClanActionPayload;
import net.chakrajutsu.network.ClanPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/** Меню клана, пока черновое: слева кто в клане, справа кого можно позвать; без клана — создать свой или принять приглашение. */
public class ClanScreen extends Screen {
    private static final int W = 260, H = 190, ROWS = 7, ROW = 18;
    private static final int PAPER = 0xF0E8DCC0, INK = 0xFF1E1A16, FADED = 0xFF8A7C68;

    private static ClanPayload clan = ClanPayload.NONE;
    private String typed = "";
    /** С какого из свободных игроков показан список справа и с какого члена — слева. */
    private int from;

    public ClanScreen() {
        super(Component.translatable("screen.chakrajutsu.clan"));
    }

    static void open() {
        Minecraft.getInstance().setScreen(new ClanScreen());
        act(ClanActionPayload.ASK, "");
    }

    /** Пришёл новый список с сервера. */
    public static void set(ClanPayload payload) {
        clan = payload;
        if (Minecraft.getInstance().screen instanceof ClanScreen s) s.rebuildWidgets();
    }

    static void reset() {
        clan = ClanPayload.NONE;
    }

    private static void act(int kind, String text) {
        PacketDistributor.sendToServer(new ClanActionPayload(kind, text));
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    @Override
    protected void init() {
        int x = left(), y = top();
        if (clan.name().isEmpty()) {
            EditBox box = new EditBox(font, x + 20, y + 50, W - 110, 18, Component.translatable("screen.chakrajutsu.clan.name"));
            box.setMaxLength(Clans.NAME_MAX);
            box.setValue(typed);
            box.setResponder(s -> typed = s);
            addRenderableWidget(box);
            addRenderableWidget(Button.builder(Component.translatable("screen.chakrajutsu.clan.create"), b -> act(ClanActionPayload.CREATE, typed))
                    .bounds(x + W - 84, y + 50, 64, 18).build());
            if (!clan.invite().isEmpty()) {
                addRenderableWidget(Button.builder(Component.translatable("screen.chakrajutsu.clan.accept"), b -> act(ClanActionPayload.ACCEPT, ""))
                        .bounds(x + 20, y + 116, 80, 18).build());
                addRenderableWidget(Button.builder(Component.translatable("screen.chakrajutsu.clan.decline"), b -> act(ClanActionPayload.DECLINE, ""))
                        .bounds(x + 106, y + 116, 80, 18).build());
            }
            return;
        }
        from = Math.max(0, Math.min(from, longest() - ROWS));
        for (int i = 0; i < ROWS && from + i < clan.free().size(); i++) {
            String name = clan.free().get(from + i);
            addRenderableWidget(Button.builder(Component.literal("+ " + name), b -> act(ClanActionPayload.INVITE, name))
                    .bounds(x + W / 2 + 6, y + 42 + i * ROW, W / 2 - 20, 16).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("screen.chakrajutsu.clan.leave"), b -> act(ClanActionPayload.LEAVE, ""))
                .bounds(x + 14, y + H - 24, 80, 16).build());
    }

    private static int longest() {
        return Math.max(clan.free().size(), clan.members().size());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (clan.name().isEmpty() || longest() <= ROWS) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        from = Math.max(0, Math.min(longest() - ROWS, from - (int) Math.signum(scrollY)));
        rebuildWidgets();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        // Та же клавиша закрывает меню — если сейчас не набирают название.
        if (!(getFocused() instanceof EditBox) && ClientSetup.CLAN.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int x = left(), y = top();
        g.fill(x - 1, y - 1, x + W + 1, y + H + 1, INK);
        g.fill(x, y, x + W, y + H, PAPER);
        boolean none = clan.name().isEmpty();
        Component head = none ? title : Component.literal(clan.name());
        g.drawString(font, head, x + (W - font.width(head)) / 2, y + 10, INK, false);
        g.fill(x + 20, y + 22, x + W - 20, y + 23, 0x60201A14);
        if (none) {
            g.drawString(font, Component.translatable("screen.chakrajutsu.clan.none"), x + 20, y + 34, INK, false);
            if (!clan.invite().isEmpty()) {
                g.drawString(font, Component.translatable("screen.chakrajutsu.clan.invited", clan.invite()), x + 20, y + 100, INK, false);
            }
            return;
        }
        g.drawString(font, Component.translatable("screen.chakrajutsu.clan.members"), x + 14, y + 28, FADED, false);
        g.drawString(font, Component.translatable("screen.chakrajutsu.clan.invite"), x + W / 2 + 6, y + 28, FADED, false);
        for (int i = 0; i < ROWS && from + i < clan.members().size(); i++) {
            ClanPayload.Member m = clan.members().get(from + i);
            g.drawString(font, m.name(), x + 16, y + 46 + i * ROW, m.online() ? INK : FADED, false);
        }
        if (clan.free().isEmpty()) g.drawString(font, Component.translatable("screen.chakrajutsu.clan.nobody"), x + W / 2 + 8, y + 46, FADED, false);
    }
}