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
            // Превращение видно сразу после свитка: здесь выбирают облик (0.9.1.9).
            if (ClientState.isUnlocked(j) && (j == Jutsu.TRANSFORM || Rank.forJutsu(ClientState.count(j), j.requiredUses()).ordinal() >= Rank.GENIN.ordinal())) out.add(j);
        }
        return out;
    }

    @Override
    void fill(int x, int y) {
        from = Math.max(0, Math.min(from, learned().size() - ROWS));
    }

    /** Облики Превращения: ячейки, нарисованные в этом кадре (для клика), и сдвиг полосы. */
    private final List<int[]> formCells = new ArrayList<>();
    private final List<String> formIds = new ArrayList<>();
    private final java.util.Map<String, net.minecraft.world.entity.LivingEntity> models = new java.util.HashMap<>();
    private int formFrom;
    private int[] formStrip;
    static final int FORM = 22;

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int i = 0; i < formCells.size(); i++) {
            int[] c = formCells.get(i);
            if (mouseX >= c[0] && mouseX < c[0] + FORM && mouseY >= c[1] && mouseY < c[1] + FORM) {
                TransformRender.chosen = formIds.get(i);
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new net.chakrajutsu.network.TransformFormsPayload(List.of(), formIds.get(i)));
                net.minecraft.client.Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (formStrip != null && mouseX >= formStrip[0] && mouseX < formStrip[2] && mouseY >= formStrip[1] && mouseY < formStrip[3]) {
            formFrom = Math.max(0, Math.min(TransformRender.killed.size() - 1, formFrom - (int) Math.signum(scrollY)));
            return true;
        }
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
        formCells.clear();
        formIds.clear();
        formStrip = null;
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
        // 0.9.1.10: как сделать технику, если по печатям не видно (Расенган без печатей, Чидори — стихия и удар): короткая строка в листе.
        String how = "screen.chakrajutsu.techniques.how." + j.key();
        if (net.minecraft.locale.Language.getInstance().has(how))
            g.drawWordWrap(font, Component.translatable(how), x, j.sequence().isEmpty() ? y + 14 : y + 12 + ICON + 2, W - 32, FADED);
        if (j == Jutsu.TRANSFORM) {
            Component f = forms(g, cx + 4, y + 12, x + W - 30, mouseX, mouseY);
            if (f != null) over = f;
        }
        return over;
    }

    /** Полоса обликов справа от печатей Превращения: маленькие модели убитых существ, выбранный в рамке. Колесо мыши листает. */
    private Component forms(GuiGraphics g, int x0, int y0, int x1, int mouseX, int mouseY) {
        List<String> all = TransformRender.killed;
        if (all.isEmpty()) {
            g.drawWordWrap(font, Component.translatable("screen.chakrajutsu.transform_empty"), x0, y0 + 4, x1 - x0, FADED);
            return null;
        }
        formStrip = new int[]{x0, y0, x1, y0 + FORM + 10};
        int fit = Math.max(1, (x1 - x0) / (FORM + 2));
        formFrom = Math.max(0, Math.min(formFrom, all.size() - fit));
        Component over = null;
        var mc = net.minecraft.client.Minecraft.getInstance();
        for (int i = 0; i < fit && formFrom + i < all.size(); i++) {
            String id = all.get(formFrom + i);
            int cx = x0 + i * (FORM + 2), cy = y0;
            boolean chosen = id.equals(TransformRender.chosen), hover = mouseX >= cx && mouseX < cx + FORM && mouseY >= cy && mouseY < cy + FORM;
            g.fill(cx, cy, cx + FORM, cy + FORM, chosen ? 0x50201A14 : hover ? 0x30201A14 : 0x18201A14);
            if (chosen) { g.fill(cx, cy, cx + FORM, cy + 1, INK); g.fill(cx, cy + FORM - 1, cx + FORM, cy + FORM, INK); g.fill(cx, cy, cx + 1, cy + FORM, INK); g.fill(cx + FORM - 1, cy, cx + FORM, cy + FORM, INK); }
            formCells.add(new int[]{cx, cy});
            formIds.add(id);
            var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(net.minecraft.resources.ResourceLocation.parse(id));
            var e = models.computeIfAbsent(id, k -> mc.level == null ? null : type.create(mc.level) instanceof net.minecraft.world.entity.LivingEntity l ? l : null);
            if (e != null) {
                try {
                    float size = Math.max(e.getBbHeight(), e.getBbWidth());
                    var pose = new org.joml.Quaternionf().rotateZ((float) Math.PI).rotateY((float) Math.toRadians(200));
                    g.enableScissor(cx, cy, cx + FORM, cy + FORM);
                    net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventory(g, cx + FORM / 2f, cy + FORM - 2, (FORM - 4) / size, new org.joml.Vector3f(), pose, null, e);
                    g.disableScissor();
                } catch (Throwable x) {
                    g.disableScissor();
                    models.put(id, null);
                }
            }
            if (hover) over = type.getDescription();
        }
        if (all.size() > fit) { // сколько ещё: точки под полосой
            for (int k = 0; k < all.size(); k++) g.fill(x0 + k * 3, y0 + FORM + 3, x0 + k * 3 + 2, y0 + FORM + 5, k >= formFrom && k < formFrom + fit ? INK : FADED);
        }
        // 0.9.1.10: раздел обликов заметен — рамка вокруг полосы и подпись тёмным, что сюда нажимают.
        int x2 = x0 + Math.min(fit, all.size()) * (FORM + 2) - 1;
        g.fill(x0 - 2, y0 - 2, x2 + 1, y0 - 1, FADED); g.fill(x0 - 2, y0 + FORM + 1, x2 + 1, y0 + FORM + 2, FADED);
        g.fill(x0 - 2, y0 - 2, x0 - 1, y0 + FORM + 2, FADED); g.fill(x2, y0 - 2, x2 + 1, y0 + FORM + 2, FADED);
        String name = TransformRender.chosen;
        if (!name.isEmpty()) {
            var t = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(net.minecraft.resources.ResourceLocation.parse(name));
            g.drawString(font, Component.translatable("screen.chakrajutsu.transform_chosen", t.getDescription()), x0, y0 + FORM + 8, INK, false);
        } else g.drawString(font, Component.translatable("screen.chakrajutsu.transform_pick"), x0, y0 + FORM + 8, INK, false);
        return over;
    }

    private static void arrow(GuiGraphics g, int x, int y) {
        for (int i = 0; i < 3; i++) g.fill(x + i, y - 2 + i, x + i + 1, y + 3 - i, FADED);
    }
}