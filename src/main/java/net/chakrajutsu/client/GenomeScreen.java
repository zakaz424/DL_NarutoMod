package net.chakrajutsu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.chakrajutsu.chakra.Genome;
import net.chakrajutsu.network.GenomePayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Геном (chakra.Genome). При первом входе — экран выбора: отмечаешь до Genome.PREFERRED_MAX предпочтительных (у них выше шанс), «Готово» —
 * сервер бросает выпадение. Потом здесь видно, какие выпали. Метки — куски HudStyle: янтарная — отмечен сейчас, зелёная — активен, тусклая — выключен.
 * Вкладка в меню K — временно (хозяин: «в будущем уберём»): IN_MENU = false прячет её, экран при первом входе остаётся.
 */
public final class GenomeScreen extends ModMenuScreen {
    /** Показывать ли геном вкладкой в меню K. */
    static final boolean IN_MENU = true;
    private static final int COL = 142, ROW = 16;
    /** Отметки на экране выбора (ещё не отправлены). */
    private static int marked;
    /** Главный отмеченный (шанс ×2, остальные ×1,5): первая отметка; сняли его — главным становится первый из оставшихся. -1 — нет. */
    private static int main = -1;
    /** Экран выбора за этот вход уже открывался сам. */
    private static boolean offered;
    /** Геномы, которые сейчас не выпадают (заглушки): на экране выбора их не отметить. */
    private static int banned;

    GenomeScreen(Screen parent) {
        super(parent, Tab.GENOME);
    }

    /** С сервера пришло состояние генома. */
    public static void received(GenomePayload p) {
        ClientState.genomeActive = p.active();
        ClientState.genomePreferred = p.preferred() & 0xFFFF;
        banned = p.preferred() >>> 16;
        ClientState.genomeDrawn = p.drawn();
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof GenomeScreen s) s.rebuildWidgets();
    }

    /** Каждый тик: геном ещё не выпал и экранов нет — один раз за вход открыть выбор. */
    static void maybeOpen(Minecraft mc) {
        if (ClientState.genomeDrawn || offered || mc.screen != null || mc.player == null) return;
        offered = true;
        marked = 0;
        main = -1;
        mc.setScreen(new GenomeScreen(null));
    }

    static void reset() {
        offered = false;
        marked = 0;
        ClientState.genomeActive = ClientState.genomePreferred = 0;
        ClientState.genomeDrawn = true;
    }

    @Override
    void fill(int x, int y) {
        Genome.Kind[] kinds = Genome.Kind.values();
        for (int i = 0; i < kinds.length; i++) {
            Genome.Kind k = kinds[i];
            // Пары рядом: слева геном, справа его зеркало; отметить можно только одну сторону пары.
            int bx = x + 22 + (i / Genome.PAIRS) * (COL + 8), by = y + 26 + (i % Genome.PAIRS) * ROW;
            Button b = Button.builder(Component.translatable("genome.chakrajutsu." + k.id() + ".short"), btn -> {
                        if ((marked & k.bit()) != 0) {
                            marked &= ~k.bit();
                            if (main == k.ordinal()) main = Genome.firstMarked(marked);
                        } else if (Integer.bitCount(marked) < Genome.PREFERRED_MAX && (marked & k.mirror().bit()) == 0) {
                            marked |= k.bit();
                            if (main < 0) main = k.ordinal();
                        }
                        rebuildWidgets();
                    }).bounds(bx, by, COL - 18, ROW - 2)
                    .tooltip(Tooltip.create(k.displayName())).build();
            b.active = !ClientState.genomeDrawn && (banned & k.bit()) == 0 && ((marked & k.bit()) != 0
                    || Integer.bitCount(marked) < Genome.PREFERRED_MAX && (marked & k.mirror().bit()) == 0);
            if ((banned & k.bit()) != 0) b.setTooltip(Tooltip.create(Component.translatable("screen.chakrajutsu.genome.stub")));
            addRenderableWidget(b);
        }
        if (!ClientState.genomeDrawn) addRenderableWidget(Button.builder(Component.translatable("screen.chakrajutsu.genome.done"), btn -> {
            PacketDistributor.sendToServer(new GenomePayload(main + 1, marked, false));
            onClose();
        }).bounds(x + W / 2 - 60, y + 26 + Genome.PAIRS * ROW + 4, 120, 16).build());
    }

    @Override
    void paint(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        boolean choosing = !ClientState.genomeDrawn;
        Component head = choosing ? Component.translatable("screen.chakrajutsu.genome.choose", Genome.PREFERRED_MAX) : Component.translatable("screen.chakrajutsu.genome.result");
        g.drawString(font, head, x + 12, y + 10, INK, false);
        var ink = HudStyle.on(g);
        Genome.Kind[] kinds = Genome.Kind.values();
        for (int i = 0; i < kinds.length; i++) {
            Genome.Kind k = kinds[i];
            float px = x + 13 + (i / Genome.PAIRS) * (COL + 8), py = y + 33 + (i % Genome.PAIRS) * ROW;
            boolean on = choosing ? (marked & k.bit()) != 0 : (ClientState.genomeActive & k.bit()) != 0;
            int color = choosing ? (on ? HudStyle.AMBER : HudStyle.CHAKRA) : (on ? HudStyle.GREEN : HudStyle.CHAKRA);
            HudStyle.point(ink, px, py, 4.5f, HudStyle.rgb(color), -1, 0f, on ? 0.95f : 0.35f, false);
            if (choosing && on && k.ordinal() == main) HudStyle.ring(ink, px, py, 7f, HudStyle.rgb(HudStyle.AMBER), 0.9f); // главный: шанс ×2
        }
        g.flush();
        if (choosing) g.drawString(font, Component.translatable("screen.chakrajutsu.genome.hint"), x + 12, y + 26 + Genome.PAIRS * ROW + 23, FADED, false);
        else g.drawString(font, Component.translatable("screen.chakrajutsu.genome.legend"), x + 12, y + 26 + Genome.PAIRS * ROW + 4, FADED, false);
    }
}
