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
    private static final float RADIUS = 58f, MARK = 12f, HEX = 24f, CENTER = 0.45f, CURSOR_LIMIT = 1.9f; // 1.9: мышь дотягивается до слияний (флик и его порог прежние)
    /**
     * Выбранная стихия видна сразу (автор 30.12): невыбранные HEX_OFF и прозрачность ALPHA_OFF, выбранная HEX_ON, белая шестиугольная рамка
     * и свечение цвета стихии; закрытые ещё тусклее (ALPHA_CLOSED) и с замком.
     */
    static final float HEX_OFF = 22f, HEX_ON = 34f, ALPHA_OFF = 0.75f, ALPHA_ON = 0.95f, ALPHA_CLOSED = 0.45f;
    /** Слияния (данные, NatureFusion.Fusion): раскладку внешнего круга выбирает автор, пока они не рисуются. */
    static final net.chakrajutsu.chakra.NatureFusion.Fusion[] FUSIONS = net.chakrajutsu.chakra.NatureFusion.Fusion.values();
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
        if (!Nature.isOpen(Nature.open(ClientState.nature), hovered) && PaperTrain.choose(hovered)) return; // закрытая с бумагой — цель тренировки, для техник остаётся закрытой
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
            if (PaperTrain.wants() && !Nature.isOpen(Nature.open(ClientState.nature), f)) {
                hovered = f; // с бумагой в руке закрытую можно выбрать — только для тренировки (0.9.1.10)
                flicked = true;
            } else if (!flicked && !Nature.isOpen(Nature.open(ClientState.nature), f) && refused != f) {
                refused = f;
                refusedAt = Util.getMillis();
            }
            if (Nature.isOpen(Nature.open(ClientState.nature), f)) {
                hovered = f;
                flicked = true;
            }
        }
        if (!flicked) hovered = refused != Nature.NONE ? Nature.selected(ClientState.nature) : Nature.NONE; // что выберется при отпускании
        // Предел курсора — в размерах нарисованного колеса (с 0.9.1.10 оно крупнее), чтобы мышь дотягивалась до слияний при любом размере.
        double unit = RADIUS * scale * wheelScale;
        double rx = (mc.mouseHandler.xpos() - originX) / unit, ry = (mc.mouseHandler.ypos() - originY) / unit;
        double rr = Math.sqrt(rx * rx + ry * ry);
        if (rr > CURSOR_LIMIT) {
            originX = mc.mouseHandler.xpos() - rx * CURSOR_LIMIT / rr * unit;
            originY = mc.mouseHandler.ypos() - ry * CURSOR_LIMIT / rr * unit;
        }
        vx = vy = 0;
    }

    // ---- Внешний круг слияний, линии и стрелки силы (автор 30.12; макет nature-wheel-2). Всё в точках интерфейса.
    /** Слияния: радиус круга, размер, размер под мышью, прозрачность в покое и когда наведено на другое, замок в правом нижнем углу. */
    static final float F_RADIUS = 104f, F_SIZE = 20f, F_HOVER = 24f, F_ALPHA = 0.75f, F_ALPHA_DIM = 0.5f, F_LOCK = 7f;
    /** Угол слияния по часовой от верха, градусы (как в данных; новое слияние без угла не рисуется). */
    static final java.util.Map<net.chakrajutsu.chakra.NatureFusion.Fusion, Float> F_ANGLE = new java.util.EnumMap<>(net.chakrajutsu.chakra.NatureFusion.Fusion.class);
    static {
        F_ANGLE.put(net.chakrajutsu.chakra.NatureFusion.Fusion.ICE, 0f);
        F_ANGLE.put(net.chakrajutsu.chakra.NatureFusion.Fusion.SCORCH, 36f);
        F_ANGLE.put(net.chakrajutsu.chakra.NatureFusion.Fusion.DUST, 72f);
        F_ANGLE.put(net.chakrajutsu.chakra.NatureFusion.Fusion.SWIFT, 108f);
        F_ANGLE.put(net.chakrajutsu.chakra.NatureFusion.Fusion.MAGNET, 144f);
        F_ANGLE.put(net.chakrajutsu.chakra.NatureFusion.Fusion.EXPLOSION, 180f);
        F_ANGLE.put(net.chakrajutsu.chakra.NatureFusion.Fusion.STORM, 216f);
        F_ANGLE.put(net.chakrajutsu.chakra.NatureFusion.Fusion.WOOD, 252f);
        F_ANGLE.put(net.chakrajutsu.chakra.NatureFusion.Fusion.LAVA, 288f);
        F_ANGLE.put(net.chakrajutsu.chakra.NatureFusion.Fusion.BOIL, 324f);
    }
    /** Линии слияний: толщина, отступ от центра слияния и от центра стихии, прозрачность в покое, у наведённого и у остальных при наведении. */
    static final float LINE_W = 1f, LINE_FROM = 11f, LINE_TO = 13f, LINE_ALPHA = 0.75f, LINE_HOVER = 1f, LINE_OTHER = 0.18f;
    /** Стрелки силы: цвет, контур, прозрачность, толщина, остриё (длина, ширина), отступы от центров (у выбранной — свои). */
    static final int ARROW_COLOR = 0xFFD666, ARROW_EDGE = 0x0A0A0E;
    static final float ARROW_ALPHA = 0.82f, ARROW_W = 2f, HEAD_LEN = 7f, HEAD_W = 8f, ARROW_FROM = 15f, ARROW_TO = 14f, ARROW_FROM_ON = 21f, ARROW_TO_ON = 20f;
    /** Подписи Воды и Ветра — над шестиугольником: верх текста на LABEL_UP выше центра, сдвиг LABEL_OUT наружу. */
    static final float LABEL_UP = 23f, LABEL_OUT = 4f;
    /** Сколько места нужно колесу от центра до края подписей; не помещается — уменьшается целиком. */
    static final float NEEDS = 140f;

    /** Цвет линии к стихии (макет). */
    static float[] lineColor(Nature n) {
        return HudStyle.rgb(switch (n) {
            case FIRE -> 0xFF6A2A;
            case WIND -> 0x7EE08A;
            case LIGHTNING -> 0x96D7FF;
            case EARTH -> 0xC89132;
            case WATER -> 0x407CFF;
            default -> 0xC8CCD4;
        });
    }

    private static float[] at(Nature n, float cx, float cy) {
        if (n == Nature.NONE) return new float[]{cx, cy};
        int i = java.util.Arrays.asList(AROUND).indexOf(n);
        double a = -Math.PI / 2 + i * Math.PI * 2 / AROUND.length;
        return new float[]{cx + (float) Math.cos(a) * RADIUS, cy + (float) Math.sin(a) * RADIUS};
    }

    private static float[] fusionAt(net.chakrajutsu.chakra.NatureFusion.Fusion f, float cx, float cy) {
        double a = Math.toRadians(F_ANGLE.get(f) - 90.0);
        return new float[]{cx + (float) Math.cos(a) * F_RADIUS, cy + (float) Math.sin(a) * F_RADIUS};
    }

    /** Курсор в кольце основных стихий (не в центре и не дальше их круга): ближайшая по углу. Для подписи закрытых; выбор это не меняет. */
    private static Nature pointedBase(Minecraft mc) {
        double scale = mc.getWindow().getGuiScale();
        double dx = (mc.mouseHandler.xpos() - originX) / scale / wheelScale, dy = (mc.mouseHandler.ypos() - originY) / scale / wheelScale, r = Math.sqrt(dx * dx + dy * dy);
        if (r < RADIUS * 0.5 || r >= RADIUS + HEX_OFF) return Nature.NONE;
        double ang = Math.toDegrees(Math.atan2(dy, dx)) + 90.0;
        Nature best = Nature.NONE;
        double bestD = 999;
        for (int i = 0; i < AROUND.length; i++) {
            double d = Math.abs(net.minecraft.util.Mth.wrapDegrees(ang - i * 360.0 / AROUND.length));
            if (d < bestD) { bestD = d; best = AROUND[i]; }
        }
        return best;
    }

    /** Наведено на слияние: курсор дальше круга основных, ближайшее по углу. Выбор это не меняет. */
    private static net.chakrajutsu.chakra.NatureFusion.Fusion hoveredFusion(Minecraft mc) {
        double scale = mc.getWindow().getGuiScale();
        double dx = (mc.mouseHandler.xpos() - originX) / scale / wheelScale, dy = (mc.mouseHandler.ypos() - originY) / scale / wheelScale;
        if (Math.sqrt(dx * dx + dy * dy) < RADIUS + HEX_OFF) return null;
        double ang = Math.toDegrees(Math.atan2(dy, dx)) + 90.0;
        net.chakrajutsu.chakra.NatureFusion.Fusion best = null;
        double bestD = 999;
        for (var e : F_ANGLE.entrySet()) {
            double d = Math.abs(net.minecraft.util.Mth.wrapDegrees(ang - e.getValue()));
            if (d < bestD) { bestD = d; best = e.getKey(); }
        }
        return bestD < 25 ? best : null;
    }

    /**
     * Колесо крупнее (автор 31.12: «окно стихий сильно маленькое»): всё в BIG раз, слияния — 32 точки интерфейса, один к одному с картинкой 32×32
     * (F_SIZE 20 × 1,6); радиусы, линии, стрелки, отступы и подписи в той же пропорции, раскладка прежняя.
     */
    static final float BIG = 1.6f;
    /** Во сколько раз колесо увеличено в этом кадре: BIG, а где с подписями не помещается (маленькое окно, крупный масштаб интерфейса) — меньше. */
    private static float wheelScale = BIG;

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.options.hideGui) return;
        wheelScale = Math.min(BIG, (Math.min(g.guiWidth(), g.guiHeight()) / 2f - 4f) / NEEDS);
        updateCursor(mc);
        long now = Util.getMillis();
        float appear = HudStyle.pop(now - openedAt), cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0f);
        g.pose().scale(wheelScale, wheelScale, 1f);
        g.pose().translate(-cx, -cy, 0f);
        int open = Nature.open(ClientState.nature);
        Nature selected = Nature.selected(ClientState.nature);
        var fHover = hoveredFusion(mc);
        // Слой 1: линии слияний к стихиям, из которых они сложены.
        if (ClientConfig.Switch.NATURE_LINES.on()) {
            for (var f : FUSIONS) {
                if (!F_ANGLE.containsKey(f)) continue;
                float[] p = fusionAt(f, cx, cy);
                float alpha = fHover == null ? LINE_ALPHA : f == fHover ? LINE_HOVER : LINE_OTHER;
                for (Nature n : f.from) {
                    float[] q = at(n, cx, cy);
                    float dx = q[0] - p[0], dy = q[1] - p[1], len = (float) Math.sqrt(dx * dx + dy * dy);
                    if (len < LINE_FROM + LINE_TO) continue;
                    float ux = dx / len, uy = dy / len;
                    HudStyle.line(g, p[0] + ux * LINE_FROM, p[1] + uy * LINE_FROM, q[0] - ux * LINE_TO, q[1] - uy * LINE_TO, LINE_W, lineColor(n), alpha * appear, 0f);
                }
            }
            g.flush();
        }
        // Слой 2: стрелки силы между соседними основными — остриё к той, которую побеждает (Nature.beats, как в бою).
        if (ClientConfig.Switch.NATURE_ARROWS.on()) {
            for (Nature n : AROUND) for (Nature m : AROUND) {
                if (!n.beats(m)) continue;
                float[] p = at(n, cx, cy), q = at(m, cx, cy);
                float dx = q[0] - p[0], dy = q[1] - p[1], len = (float) Math.sqrt(dx * dx + dy * dy), ux = dx / len, uy = dy / len;
                float from = n == selected ? ARROW_FROM_ON : ARROW_FROM, to = m == selected ? ARROW_TO_ON : ARROW_TO;
                HudStyle.arrowLine(g, p[0] + ux * from, p[1] + uy * from, q[0] - ux * to, q[1] - uy * to, ARROW_W, HEAD_LEN, HEAD_W, HudStyle.rgb(ARROW_COLOR), HudStyle.rgb(ARROW_EDGE), ARROW_ALPHA * appear);
            }
            g.flush();
        }
        // Слой 3: шестиугольники. Основные (хозяин 22.12): 気 обычная чакра, 火 огонь, 風 ветер, 雷 молния, 土 земля, 水 вода — свой цвет у каждой.
        for (int i = -1; i < AROUND.length; i++) {
            Nature n = i < 0 ? Nature.NONE : AROUND[i];
            float[] p = at(n, cx, cy);
            float x = p[0], y = p[1];
            boolean free = Nature.isOpen(open, n), hover = n == hovered, on = n == selected;
            float size = (on ? HEX_ON : HEX_OFF) * (hover && !on ? 1.12f : 1f);
            if (on) HudStyle.on(g).put(HudStyle.GLOW, x, y, HEX_ON * 2.2f, tint(n), 0.55f * appear);
            HudStyle.image(g, hex(n), x - size / 2f, y - size / 2f, size, size, appear * (on ? ALPHA_ON : free ? ALPHA_OFF : ALPHA_CLOSED), false);
        }
        // Слияния: видны всем, заперты; под мышью — крупнее и ярче.
        for (var f : FUSIONS) {
            if (!F_ANGLE.containsKey(f)) continue;
            float[] p = fusionAt(f, cx, cy);
            float size = f == fHover ? F_HOVER : F_SIZE, alpha = f == fHover ? 1f : fHover == null ? F_ALPHA : F_ALPHA_DIM;
            HudStyle.image(g, fusionHex(f), p[0] - size / 2f, p[1] - size / 2f, size, size, alpha * appear, false);
        }
        g.flush();
        var ink = HudStyle.on(g);
        for (int i = -1; i < AROUND.length; i++) {
            Nature n = i < 0 ? Nature.NONE : AROUND[i];
            float[] p = at(n, cx, cy);
            if (n == hovered && (flicked || refused == Nature.NONE)) HudStyle.ring(ink, p[0], p[1], HEX * 1.25f, HudStyle.rgb(HudStyle.AMBER), 0.85f * appear); // выберется при отпускании, центр тоже
            if (n == refused && Util.getMillis() - refusedAt < 450) HudStyle.ring(ink, p[0], p[1], HEX * 1.25f, HudStyle.rgb(HudStyle.RED), 0.9f * appear);
        }
        g.flush();
        // Выбранная — белая шестиугольная рамка; закрытые основные и все слияния — замок.
        for (int i = -1; i < AROUND.length; i++) {
            Nature n = i < 0 ? Nature.NONE : AROUND[i];
            float[] p = at(n, cx, cy);
            if (n == selected) HudStyle.hexFrame(g, p[0], p[1], HEX_ON / 2f + 1.5f, new float[]{1f, 1f, 1f}, 0.9f * appear, 1.5f);
            else if (!Nature.isOpen(open, n)) HudStyle.lock(g, p[0] + HEX_OFF / 2f - F_LOCK / 2f, p[1] + HEX_OFF / 2f - F_LOCK / 2f, 0.85f * appear); // в углу, как у слияний: иероглиф виден
        }
        for (var f : FUSIONS) {
            if (!F_ANGLE.containsKey(f)) continue;
            float[] p = fusionAt(f, cx, cy);
            float size = f == fHover ? F_HOVER : F_SIZE;
            HudStyle.lock(g, p[0] + size / 2f - F_LOCK / 2f, p[1] + size / 2f - F_LOCK / 2f, (f == fHover ? 1f : 0.8f) * appear);
        }
        g.flush();
        // Подписи поверх линий: Вода и Ветер над шестиугольником, остальные снизу. Постоянно — только у открытых (автор 30.12), закрытая — при наведении.
        Nature pointed = pointedBase(mc);
        for (int i = -1; i < AROUND.length; i++) {
            Nature n = i < 0 ? Nature.NONE : AROUND[i];
            if (!Nature.isOpen(open, n) && n != pointed && n != refused) continue;
            float[] p = at(n, cx, cy);
            float x = p[0], y;
            if (n == Nature.WATER || n == Nature.WIND) {
                y = p[1] - LABEL_UP - (n == selected ? (HEX_ON - HEX_OFF) / 2f : 0f);
                x += Math.signum(p[0] - cx) * LABEL_OUT;
            } else y = p[1] + (n == selected ? HEX_ON : HEX_OFF) / 2f + 4f;
            boolean free = Nature.isOpen(open, n);
            HudStyle.label(g, mc.font, n.displayName(), x, y, n == hovered ? HudStyle.TEXT_GOLD : HudStyle.TEXT, appear * (free ? 1f : 0.45f), now - openedAt);
        }
        if (fHover != null) {
            float[] p = fusionAt(fHover, cx, cy);
            boolean top = p[1] < cy - RADIUS * 0.5f;
            HudStyle.label(g, mc.font, Component.translatable("hud.chakrajutsu.fusion.later", Component.translatable("fusion.chakrajutsu." + fHover.id())),
                    p[0], top ? p[1] - F_HOVER / 2f - 4f - HudStyle.LABEL_H : p[1] + F_HOVER / 2f + 4f, HudStyle.TEXT_GOLD, appear, now - openedAt);
        }
        HudStyle.label(g, mc.font, Component.translatable("hud.chakrajutsu.nature"), cx, cy - F_RADIUS - F_SIZE / 2f - 6f - HudStyle.LABEL_H, HudStyle.TEXT_CHAKRA, appear, now - openedAt);
        // Тянулся к закрытой: подсказка, как свою стихию узнать (листик чакры, 0.9.1.7).
        if (refused != Nature.NONE && now - refusedAt < 2500)
            HudStyle.label(g, mc.font, Component.translatable("hud.chakrajutsu.nature.closed"), cx, cy + F_RADIUS + F_SIZE / 2f + 6f, HudStyle.TEXT, appear, now - refusedAt);
        g.flush();
        g.pose().popPose();
    }

    private static final java.util.Map<net.chakrajutsu.chakra.NatureFusion.Fusion, net.minecraft.resources.ResourceLocation> FUSION_HEX = new java.util.EnumMap<>(net.chakrajutsu.chakra.NatureFusion.Fusion.class);

    /** Картинка слияния: textures/gui/nature/<id>.png, 32×32. */
    static net.minecraft.resources.ResourceLocation fusionHex(net.chakrajutsu.chakra.NatureFusion.Fusion f) {
        return FUSION_HEX.computeIfAbsent(f, k -> net.chakrajutsu.ChakraJutsuMod.id("textures/gui/nature/" + k.id() + ".png"));
    }

    /** Цвет стихии для свечения выбранной (как у её шестиугольника). */
    static float[] tint(Nature n) {
        return HudStyle.rgb(switch (n) {
            case FIRE -> 0xFF6A2A;
            case WIND -> 0x7EE08A;
            case LIGHTNING -> 0x96D7FF;
            case EARTH -> 0xC89132;
            case WATER -> 0x407CFF;
            default -> HudStyle.CHAKRA;
        });
    }

    private static final net.minecraft.resources.ResourceLocation[] HEXES = new net.minecraft.resources.ResourceLocation[Nature.values().length];

    /** Текстура шестиугольника стихии (textures/gui/nature/<id>.png, 32×32, иероглиф нарисован пикселями — шрифт игры CJK может не знать). */
    static net.minecraft.resources.ResourceLocation hex(Nature n) {
        if (HEXES[n.ordinal()] == null) HEXES[n.ordinal()] = net.chakrajutsu.ChakraJutsuMod.id("textures/gui/nature/" + n.id() + ".png");
        return HEXES[n.ordinal()];
    }

    private NatureWheel() {}
}
