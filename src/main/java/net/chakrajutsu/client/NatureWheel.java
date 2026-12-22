package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.network.NaturePayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Колесо стихий на левом Alt (План 0.9.0, этап 7): природу чакры выбираешь до того, как вливать чакру. Держишь Alt — колесо, ведёшь мышью,
 * отпускаешь — выбрано. Пять стихий по кругу (каждая сильнее следующей), в центре — обычная чакра. Закрытые стихии тусклые, навёл на
 * закрытую — красная, не выбирается. Выбранная обведена зелёным кольцом. Как и колесо печатей — слой интерфейса: камера стоит, мышь
 * водит виртуальный курсор, ходить можно. Пока выбор ни на что не влияет (что стихия меняет в технике и оружии — потом).
 */
public final class NatureWheel {
    /** Пять стихий по кругу, начиная сверху, по часовой: огонь, ветер, молния, земля, вода. */
    private static final Nature[] AROUND = {Nature.FIRE, Nature.WIND, Nature.LIGHTNING, Nature.EARTH, Nature.WATER};
    /** Радиус круга стихий и метки в пикселях интерфейса; ближе CENTER (доля радиуса) к середине — обычная чакра. */
    private static final float RADIUS = 58f, MARK = 12f, HEX = 24f, CENTER = 0.45f, CURSOR_LIMIT = 1.3f;

    private static boolean active;
    private static long openedAt;
    private static double originX, originY, vx, vy;
    private static Nature hovered = Nature.NONE;

    public static boolean active() {
        return active;
    }

    static void open() {
        Minecraft mc = Minecraft.getInstance();
        active = true;
        openedAt = Util.getMillis();
        originX = mc.mouseHandler.xpos();
        originY = mc.mouseHandler.ypos();
        vx = vy = 0;
        hovered = Nature.selected(ClientState.nature);
    }

    /** Отпустил Alt: открытая стихия выбирается, закрытая — нет. */
    static void finish() {
        if (!active) return;
        active = false;
        if (Nature.isOpen(Nature.open(ClientState.nature), hovered) && hovered != Nature.selected(ClientState.nature)) {
            PacketDistributor.sendToServer(new NaturePayload(hovered.ordinal()));
            ClientState.nature = Nature.choose(ClientState.nature, hovered); // сразу, не дожидаясь сервера
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.3f));
        }
    }

    /** Закрыть без выбора: с Alt зажали клавишу чакры — чакра идёт в глаза, как раньше. */
    static void cancel() {
        active = false;
    }

    private static void updateCursor(Minecraft mc) {
        double scale = mc.getWindow().getGuiScale();
        double nx = (mc.mouseHandler.xpos() - originX) / scale / RADIUS, ny = (mc.mouseHandler.ypos() - originY) / scale / RADIUS;
        double r = Math.sqrt(nx * nx + ny * ny);
        if (r > CURSOR_LIMIT) {
            double k = CURSOR_LIMIT / r;
            nx *= k;
            ny *= k;
            originX = mc.mouseHandler.xpos() - nx * RADIUS * scale;
            originY = mc.mouseHandler.ypos() - ny * RADIUS * scale;
        }
        vx = nx;
        vy = ny;
        if (r < CENTER) {
            hovered = Nature.NONE;
            return;
        }
        double step = Math.PI * 2 / AROUND.length, angle = Math.atan2(vy, vx) + Math.PI / 2 + step / 2;
        angle = (angle % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2);
        hovered = AROUND[(int) (angle / step) % AROUND.length];
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.options.hideGui) return;
        updateCursor(mc);
        long now = Util.getMillis();
        float appear = HudStyle.pop(now - openedAt), cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        int open = Nature.open(ClientState.nature);
        Nature selected = Nature.selected(ClientState.nature);
        // Шестиугольники с иероглифами (хозяин 22.12): 気 обычная чакра, 火 огонь, 風 ветер, 雷 молния, 土 земля, 水 вода — свой цвет у каждой.
        for (int i = -1; i < AROUND.length; i++) {
            Nature n = i < 0 ? Nature.NONE : AROUND[i];
            double a = -Math.PI / 2 + i * Math.PI * 2 / AROUND.length;
            float x = i < 0 ? cx : cx + (float) Math.cos(a) * RADIUS, y = i < 0 ? cy : cy + (float) Math.sin(a) * RADIUS;
            boolean free = Nature.isOpen(open, n), hover = n == hovered;
            float size = HEX * (hover ? 1.15f : 1f);
            HudStyle.image(g, hex(n), x - size / 2f, y - size / 2f, size, size, appear * (free ? 0.95f : 0.35f), false);
        }
        g.flush();
        var ink = HudStyle.on(g);
        for (int i = -1; i < AROUND.length; i++) {
            Nature n = i < 0 ? Nature.NONE : AROUND[i];
            double a = -Math.PI / 2 + i * Math.PI * 2 / AROUND.length;
            float x = i < 0 ? cx : cx + (float) Math.cos(a) * RADIUS, y = i < 0 ? cy : cy + (float) Math.sin(a) * RADIUS;
            boolean free = Nature.isOpen(open, n);
            if (n == hovered) HudStyle.ring(ink, x, y, HEX * 1.25f, HudStyle.rgb(free ? HudStyle.AMBER : HudStyle.RED), 0.85f * appear);
            if (n == selected) HudStyle.ring(ink, x, y, HEX * 1.45f, HudStyle.rgb(HudStyle.GREEN), 0.9f * appear);
        }
        g.flush();
        // Подписи — под метками, у центра тоже.
        for (int i = -1; i < AROUND.length; i++) {
            Nature n = i < 0 ? Nature.NONE : AROUND[i];
            double a = -Math.PI / 2 + i * Math.PI * 2 / AROUND.length;
            float x = i < 0 ? cx : cx + (float) Math.cos(a) * RADIUS, y = (i < 0 ? cy : cy + (float) Math.sin(a) * RADIUS) + MARK + 4f;
            boolean free = Nature.isOpen(open, n);
            HudStyle.label(g, mc.font, n.displayName(), x, y, n == hovered ? HudStyle.TEXT_GOLD : HudStyle.TEXT, appear * (free ? 1f : 0.45f), now - openedAt);
        }
        HudStyle.label(g, mc.font, Component.translatable("hud.chakrajutsu.nature"), cx, cy - RADIUS - MARK - 22f, HudStyle.TEXT_CHAKRA, appear, now - openedAt);
        // Виртуальный курсор.
        HudStyle.point(ink, cx + (float) vx * RADIUS, cy + (float) vy * RADIUS, 2.5f, HudStyle.rgb(HudStyle.CHAKRA_LIGHT), -1, 0f, 0.8f * appear, false);
        g.flush();
    }

    private static final net.minecraft.resources.ResourceLocation[] HEXES = new net.minecraft.resources.ResourceLocation[Nature.values().length];

    /** Текстура шестиугольника стихии (textures/gui/nature/<id>.png, 32×32, иероглиф нарисован пикселями — шрифт игры CJK может не знать). */
    static net.minecraft.resources.ResourceLocation hex(Nature n) {
        if (HEXES[n.ordinal()] == null) HEXES[n.ordinal()] = net.chakrajutsu.ChakraJutsuMod.id("textures/gui/nature/" + n.id() + ".png");
        return HEXES[n.ordinal()];
    }

    private NatureWheel() {}
}
