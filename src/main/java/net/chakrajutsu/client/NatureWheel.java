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
 * Колесо стихий на левом Alt (План 0.9.0, этап 7): природу чакры выбираешь до того, как вливать чакру. Флик-меню (хозяин 23.12): зажал Alt,
 * коротко дёрнул мышью в сторону стихии, отпустил — выбрана стихия по направлению рывка (NatureWheelFlick), точно наводить не надо. Сдвиг
 * меньше порога — обычная чакра (центр, хозяин 23.12); флик к закрытой мигает красным и выбор не меняет. Ушёл из окна (Alt+Tab) — выбор
 * не меняется. Пять стихий по кругу, сверху по часовой (каждая сильнее следующей), обычная чакра — в центре.
 * Выбранная обведена зелёным, та, куда флик, — янтарным. Камера, пока колесо открыто, стоит; ходить можно.
 */
public final class NatureWheel {
    /** Пять стихий по кругу, начиная сверху, по часовой: огонь, ветер, молния, земля, вода. */
    private static final Nature[] AROUND = {Nature.FIRE, Nature.WIND, Nature.LIGHTNING, Nature.EARTH, Nature.WATER};
    /** Радиус круга стихий и метки в пикселях интерфейса; ближе CENTER (доля радиуса) к середине — обычная чакра. */
    private static final float RADIUS = 58f, MARK = 12f, HEX = 24f, CENTER = 0.45f, CURSOR_LIMIT = 1.3f;
    /** Красное мигание отказа. */
    private static long refusedAt;
    private static Nature refused = Nature.NONE;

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
        hovered = Nature.NONE;
        flicked = false;
        refused = Nature.NONE;
        away = false;
    }

    /** Пока колесо открыто, окно теряло фокус (Alt+Tab): отпускание Alt тогда ничего не выбирает. */
    private static boolean away;

    private static boolean flicked;

    /** Куда указывает флик со сдвигом (dx, dy) в пикселях экрана: null — сдвиг меньше NatureWheelFlick.FLICK. Сверху по часовой, как AROUND. */
    static Nature flick(double dx, double dy) {
        return NatureWheelFlick.at(dx, dy);
    }

    /** Отпустил Alt: открытая стихия выбирается, закрытая — нет. */
    static void finish() {
        if (!active) return;
        active = false;
        // Отпустил без флика — обычная чакра; флик был только к закрытой или окно теряло фокус — выбор прежний.
        if (away || !Minecraft.getInstance().isWindowActive() || !flicked && refused != Nature.NONE) return;
        if (!flicked) hovered = Nature.NONE;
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
        if (!mc.isWindowActive()) away = true;
        double scale = mc.getWindow().getGuiScale();
        // Флик: направление по накопленному сдвигу мыши от места, где открыл. Набрал порог — стихия выбрана, дальше мышь можно не вести.
        Nature f = flick(mc.mouseHandler.xpos() - originX, mc.mouseHandler.ypos() - originY);
        if (f != null) {
            if (!flicked && !Nature.isOpen(Nature.open(ClientState.nature), f) && refused != f) {
                refused = f;
                refusedAt = Util.getMillis();
            }
            if (Nature.isOpen(Nature.open(ClientState.nature), f)) {
                hovered = f;
                flicked = true;
            }
        }
        if (!flicked) hovered = refused != Nature.NONE ? Nature.selected(ClientState.nature) : Nature.NONE; // что выберется при отпускании
        double rx = (mc.mouseHandler.xpos() - originX) / scale / RADIUS, ry = (mc.mouseHandler.ypos() - originY) / scale / RADIUS;
        double rr = Math.sqrt(rx * rx + ry * ry);
        if (rr > CURSOR_LIMIT) {
            originX = mc.mouseHandler.xpos() - rx * CURSOR_LIMIT / rr * RADIUS * scale;
            originY = mc.mouseHandler.ypos() - ry * CURSOR_LIMIT / rr * RADIUS * scale;
        }
        vx = vy = 0;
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
            if (n == hovered && (flicked || refused == Nature.NONE)) HudStyle.ring(ink, x, y, HEX * 1.25f, HudStyle.rgb(HudStyle.AMBER), 0.85f * appear); // выберется при отпускании, центр тоже
            if (n == refused && Util.getMillis() - refusedAt < 450) HudStyle.ring(ink, x, y, HEX * 1.25f, HudStyle.rgb(HudStyle.RED), 0.9f * appear);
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
        // Тянулся к закрытой: подсказка, как свою стихию узнать (листик чакры, 0.9.1.7).
        if (refused != Nature.NONE && now - refusedAt < 2500)
            HudStyle.label(g, mc.font, Component.translatable("hud.chakrajutsu.nature.closed"), cx, cy + RADIUS + MARK + 22f, HudStyle.TEXT, appear, now - refusedAt);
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
