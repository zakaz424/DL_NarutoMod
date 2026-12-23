package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.Jutsu;
import org.joml.Matrix4f;

/**
 * Дневник шиноби: страницы с рангами умений — только слова. Бумага с тонкой манга-штриховкой по краям.
 * Страницы: чакра (контроль, объём), 12 печатей, известные техники.
 */
public class JournalScreen extends Screen {
    private static final int W = 230, H = 190;
    static final int[] RANK_COLOR = {0xFF5A5A5A, 0xFF1E7A1E, 0xFF16707E, 0xFF2A3FA8, 0xFFA87000, 0xFF8A2A8A};
    private static final int INK = 0xFF1E1A16;

    private int page;
    private final List<List<Line>> pages = new ArrayList<>();

    private record Line(Component label, Rank rank) {}

    public JournalScreen() {
        super(Component.translatable("item.chakrajutsu.shinobi_journal"));
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new JournalScreen());
    }

    @Override
    protected void init() {
        pages.clear();
        List<Line> chakra = new ArrayList<>();
        chakra.add(new Line(Component.translatable("journal.chakrajutsu.control"), Rank.forControl(ClientState.control)));
        chakra.add(new Line(Component.translatable("journal.chakrajutsu.volume"), Rank.forVolume(ClientState.spiritMax)));
        chakra.add(new Line(Component.translatable("journal.chakrajutsu.body"), Rank.forVolume(ClientState.bodyMax))); // ян — телесная, рядом с инь
        chakra.add(new Line(Component.translatable("journal.chakrajutsu.meditation"), Rank.forMeditation(ClientState.meditation)));
        chakra.add(new Line(Component.translatable("journal.chakrajutsu.hand_focus"), Rank.forHandFocus(ClientState.handFocus)));
        chakra.add(new Line(Component.translatable("journal.chakrajutsu.agility"), Rank.forAgility(ClientState.agility)));
        chakra.add(new Line(Component.translatable("journal.chakrajutsu.speed"), Rank.forSpeed(ClientState.speed)));
        chakra.add(new Line(Component.translatable("journal.chakrajutsu.strength"), Rank.forStrength(ClientState.strength)));
        chakra.add(new Line(Component.translatable("journal.chakrajutsu.shuriken"), Rank.forShuriken(ClientState.shuriken)));
        pages.add(chakra);

        List<Line> arts = new ArrayList<>();
        for (net.chakrajutsu.chakra.Art a : net.chakrajutsu.chakra.Art.values()) {
            float v = a == net.chakrajutsu.chakra.Art.SHURIKENJUTSU ? ClientState.shuriken : ClientState.art(a);
            arts.add(new Line(a.title(), Rank.forControl(v)));
        }
        pages.add(arts);

        List<Line> seals = new ArrayList<>();
        for (HandSeal s : HandSeal.values()) {
            int uses = s.ordinal() < ClientState.sealUses.length ? ClientState.sealUses[s.ordinal()] : 0;
            seals.add(new Line(s.displayName(), Rank.forSeal(uses)));
        }
        pages.add(seals);

        List<Line> jutsu = new ArrayList<>();
        for (Jutsu j : Jutsu.values()) {
            if (ClientState.isUnlocked(j)) jutsu.add(new Line(j.displayName(), Rank.forJutsu(ClientState.count(j), j.requiredUses())));
        }
        pages.add(jutsu);
        page = Math.min(page, pages.size() - 1);

        int x = (width - W) / 2, y = (height - H) / 2;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> page = Math.max(0, page - 1))
                .bounds(x + 8, y + H - 24, 20, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> page = Math.min(pages.size() - 1, page + 1))
                .bounds(x + W - 28, y + H - 24, 20, 16).build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int x = (width - W) / 2, y = (height - H) / 2;
        // Кнопки рисует super.render поверх фона — фон рисуем в renderBackground.
        String[] titles = {"journal.chakrajutsu.page.chakra", "journal.chakrajutsu.page.arts", "journal.chakrajutsu.page.seals", "journal.chakrajutsu.page.jutsu"};
        Component title = Component.translatable(titles[page]);
        g.drawString(font, title, x + (W - font.width(title)) / 2, y + 12, INK, false);
        g.fill(x + 30, y + 24, x + W - 30, y + 25, 0x60201A14);

        List<Line> lines = pages.get(page);
        if (lines.isEmpty()) {
            Component none = Component.translatable("journal.chakrajutsu.no_jutsu");
            g.drawWordWrap(font, none, x + 20, y + 40, W - 40, 0xFF6A5A48);
            return;
        }
        boolean twoColumns = lines.size() > 8;
        int perColumn = twoColumns ? (lines.size() + 1) / 2 : lines.size();
        int colW = twoColumns ? (W - 30) / 2 : W - 40;
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            int col = i / perColumn, row = i % perColumn;
            int lx = x + 18 + col * (colW + 6), ly = y + 34 + row * (twoColumns ? 20 : 26);
            g.drawString(font, l.label(), lx, ly, INK, false);
            Component rank = l.rank().text();
            g.drawString(font, rank, lx + 6, ly + 9, RANK_COLOR[l.rank().ordinal()], false);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(x - 3, y - 3, x + W + 3, y + H + 3, 0xFF1E1A16);
        g.fill(x, y, x + W, y + H, 0xFFEFE6CC);
        g.fill(x + W - 6, y, x + W, y + H, 0xFFE0D4B4);
        strokes(g, x, y);
    }

    /** Тонкие манга-штрихи от краёв страницы внутрь (статичные). */
    private static void strokes(GuiGraphics g, int x, int y) {
        Random rnd = new Random(0x4A4F55L);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        int color = 0x50201A14;
        for (int i = 0; i < 70; i++) {
            int side = i % 4;
            float t = rnd.nextFloat(), len = 4 + rnd.nextFloat() * rnd.nextFloat() * 16, w = 0.4f + rnd.nextFloat() * 1.1f;
            float ex, ey, dx, dy;
            switch (side) {
                case 0 -> { ex = x + t * W; ey = y; dx = 0; dy = 1; }
                case 1 -> { ex = x + t * W; ey = y + H; dx = 0; dy = -1; }
                case 2 -> { ex = x; ey = y + t * H; dx = 1; dy = 0; }
                default -> { ex = x + W; ey = y + t * H; dx = -1; dy = 0; }
            }
            SpeedLines.wedge(vc, m, ex + dx * len, ey + dy * len, ex, ey, -dy, dx, w, color);
        }
        g.flush();
    }
}
