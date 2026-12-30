package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.network.BodyStatePayload;

/**
 * Медитация в позе лотоса. Печать концентрации сложена (ПКМ в колесе) + Shift — персонаж садится и сидит,
 * пока не нажата клавиша движения: шаг, прыжок или Shift ещё раз (0.9.1.6; прежде сбивали и удар, использование, вливание).
 * Печать при этом держится сама. Из обморока сесть в лотос можно сразу, по Shift. Сидя игрок «смотрит внутрь себя»:
 * проступают его ранги — словами, без чисел. Колесо печатей (V) работает и показывает ранги печатей.
 */
public final class Lotus {
    private static boolean active;
    private static long since;
    private static boolean shiftWas, useWas, attackWas;
    /** ЛКМ съел интерфейс медитации (стрелки вида куная, схема тела): этот клик не выводит из медитации, пока кнопку не отпустят (автор 25.12). */
    private static boolean eaten;

    static boolean active() {
        return active;
    }

    static void stop() {
        active = false;
    }

    /** Раз в тик, до разбора остальных клавиш. */
    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        cursor(mc);
        boolean shift = mc.screen == null && mc.options.keyShift.isDown();
        boolean use = mc.screen == null && ClientSetup.isHeld(mc.options.keyUse);
        boolean attack = mc.screen == null && ClientSetup.isHeld(mc.options.keyAttack);
        boolean shiftPress = shift && !shiftWas, usePress = use && !useWas, attackPress = attack && !attackWas;
        if (eaten) { attackPress = false; if (!attack) eaten = false; }
        shiftWas = shift;
        useWas = use;
        attackWas = attack;

        // На воде сидят на той же чакре в ступнях, что и стоят; на лаве — нет.
        boolean can = (ClientMovement.onWater() ? !ClientMovement.onLava() : p.onGround() && !p.isInWater()) && !p.isPassenger() && ClientMovement.wallSide() < 0
                && !ClientState.horror;
        if (!active) {
            if (shiftPress && can && (ClientState.concentration || ClientState.faint)) {
                active = true;
                since = Util.getMillis();
                guideOpen = false; // справка при новом входе закрыта: открывает ЛКМ по схеме тела (хозяин 25.12)
                soloOpen = false;
                ClientState.concentration = true;
                p.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.6f, 0.8f);
                p.playSound(SoundEvents.BREEZE_INHALE, 0.25f, 0.6f);
            }
            return;
        }
        ClientState.concentration = true;
        // 0.9.1.6 (хозяин 25.12): встаёт только от клавиш движения — шаг, прыжок, присесть (Shift) — по их привязке. ЛКМ, ПКМ, колесо мыши,
        // слоты, R, H, клики по меню вида куная и схеме тела медитацию не сбивают; урон и толчок прерывают по-прежнему (ClientEvents.onInterrupted).
        if (!can || shiftPress) leave(p);
    }

    private static void leave(LocalPlayer p) {
        active = false;
        ClientState.concentration = false;
        p.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.5f, 1.1f);
    }

    /** Ввод движения в лотосе: любая клавиша движения — встал; иначе персонаж неподвижен. */
    static boolean input(LocalPlayer p, Input in) {
        if (!active) return false;
        if (in.up || in.down || in.left || in.right || in.jumping) {
            leave(p);
            return false;
        }
        in.shiftKeyDown = false;
        return true;
    }

    /** Сидит ли в лотосе (свой — сразу, чужой — с сервера). */
    static boolean sitting(Player p) {
        return p == Minecraft.getInstance().player ? active : (ClientState.body(p.getId()) & BodyStatePayload.LOTUS) != 0;
    }

    // ------------------------------------------------------------------ ранги

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null || SealWheel.active() || mc.options.hideGui) return;
        float t = (Util.getMillis() - since) / 1000f - 1f;
        if (t <= 0) return;
        int x = g.guiWidth() - EDGE, rows = ClientState.training != null ? 9 : 8;
        // Низкий экран: строки теснее, чтобы столбик с заголовком поместился.
        row = Math.min(ROW, (g.guiHeight() - 2 * TITLE) / rows);
        int y = Math.max(TITLE, (g.guiHeight() - rows * row) / 2);
        if (!ClientState.hudOff) text(g, mc, x, y - TITLE, t, 0, Component.translatable("screen.chakrajutsu.concentration"), 0x9FD8FF);
        // Подписи медитации временные (хозяин 27.12: «пока подпиши их как объём инь и ян»), свои ключи — дневник не трогают.
        line(g, mc, x, y, t, 0, "lotus.chakrajutsu.yin_volume", Rank.forVolume(ClientState.spiritMax)); // инь — духовная (синяя)
        line(g, mc, x, y, t, 1, "lotus.chakrajutsu.yang_volume", Rank.forStrength(ClientState.strength)); // ян = телесная сила (0.9.1.8)
        line(g, mc, x, y, t, 2, "journal.chakrajutsu.control", Rank.forControl(ClientState.control));
        line(g, mc, x, y, t, 3, "journal.chakrajutsu.meditation", Rank.forMeditation(ClientState.meditation));
        line(g, mc, x, y, t, 4, "journal.chakrajutsu.hand_focus", Rank.forHandFocus(ClientState.handFocus));
        line(g, mc, x, y, t, 5, "journal.chakrajutsu.agility", Rank.forAgility(ClientState.agility));
        line(g, mc, x, y, t, 6, "journal.chakrajutsu.speed", Rank.forSpeed(ClientState.speed));
        line(g, mc, x, y, t, 7, "journal.chakrajutsu.shuriken", Rank.forShuriken(ClientState.shuriken));
        if (ClientConfig.Switch.SEAL_GUIDE.on() && guideOpen) guide(g, mc, t);
        if (ClientConfig.Switch.SEAL_GUIDE.on() && soloOpen) soloGuide(g, mc, t);
        if (!mc.mouseHandler.isMouseGrabbed() && ChakraHud.schemeOn) { // схема ждёт ЛКМ: при наведении подсвечена, рядом подсказка
            boolean over = overScheme(mc);
            HudStyle.frame(g, ChakraHud.schemeX - 2, ChakraHud.schemeY - 2, ChakraHud.schemeW + 4, ChakraHud.schemeH + 4, over || guideOpen ? 0.7f : 0.25f);
            if (over) HudStyle.label(g, mc.font, Component.translatable("hint.chakrajutsu.scheme_guide"), ChakraHud.schemeX + ChakraHud.schemeW + 6,
                    ChakraHud.schemeY + ChakraHud.schemeH / 2 - HudStyle.LABEL_H / 2 - 7, HudStyle.CHAKRA_LIGHT, 0.9f);
            int[] b = soloButton(mc);
            boolean onButton = overSoloButton(mc);
            HudStyle.label(g, mc.font, Component.translatable("hint.chakrajutsu.solo_button"), b[0], b[1], soloOpen ? HudStyle.AMBER : onButton ? HudStyle.CHAKRA_LIGHT : HudStyle.CHAKRA,
                    soloOpen || onButton ? 0.95f : 0.7f);
            skins(g, mc);
        }
        if (ClientState.training != null) {
            line(g, mc, x, y, t, 8, ClientState.training.displayName(),
                    Rank.forJutsu(ClientState.count(ClientState.training), ClientState.training.requiredUses()));
        }
    }

    /** Столбик у правого края, по центру высоты: отступ от края, высота строки (название и под ним ранг). */
    private static final int EDGE = 8, ROW = 24, TITLE = 16;
    private static int row = ROW;

    private static void line(GuiGraphics g, Minecraft mc, int right, int y, float t, int i, String key, Rank rank) {
        line(g, mc, right, y, t, i, Component.translatable(key), rank);
    }

    private static void line(GuiGraphics g, Minecraft mc, int right, int y, float t, int i, Component name, Rank rank) {
        Integer c = rank.color.getColor();
        int color = c == null ? 0xFFFFFF : c, next = Math.min(10, row - 11);
        Component level = Component.translatable(rank.key());
        float a = seen(t, i);
        if (a <= 0.05f) return;
        int w = Math.max(mc.font.width(name), mc.font.width(level)) + 4;
        HudStyle.panel(g, right - w, y + i * row - 1, w + 4, next + 9, -1, a);
        g.fill(right + 3, y + i * row - 1, right + 4, y + i * row + next + 8, SpeedLines.argb(0.9f * a, color));
        text(g, mc, right, y + i * row, t, i, name, 0xC8DCEB);
        text(g, mc, right, y + i * row + next, t, i, level, color);
    }

    /**
     * Справка для альфы и беты (флаг «Справка по печатям», ClientConfig.SEAL_GUIDE): у левого края — что каждая из 12 печатей даёт в стойке.
     * Временная: уберётся, когда это будет видно в игре иначе.
     */
    static void guide(GuiGraphics g, Minecraft mc, float t) {
        net.chakrajutsu.jutsu.HandSeal[] all = net.chakrajutsu.jutsu.HandSeal.values();
        int rowH = Math.max(11, Math.min(18, (g.guiHeight() - 2 * TITLE) / all.length)), icon = rowH - 3;
        int y0 = Math.max(TITLE, (g.guiHeight() - all.length * rowH) / 2), left = 6;
        float scale = rowH < 14 ? 0.75f : 1f;
        // Схема справа от строк, но левее столбика рангов (RANKS_W): не помещается — строки мельче.
        int widest = 0;
        for (net.chakrajutsu.jutsu.HandSeal s : all) widest = Math.max(widest, rowWidth(mc, s, icon));
        int room = g.guiWidth() - RANKS_W - SCHEME * 20 - 12 - left;
        if (widest * scale > room) scale = Math.max(0.5f, room / (float) widest);
        // Курсор (хозяин 23.12, 0.9.0.6): навёл на точку схемы — подсвечены она и её строка; навёл на строку — её точка.
        double mx = mc.mouseHandler.xpos() * g.guiWidth() / Math.max(1, mc.getWindow().getScreenWidth());
        double my = mc.mouseHandler.ypos() * g.guiHeight() / Math.max(1, mc.getWindow().getScreenHeight());
        boolean free = !mc.mouseHandler.isMouseGrabbed();
        int sx = left + Math.round(widest * scale) + 12, sy = (g.guiHeight() - SCHEME * 40) / 2;
        int hover = -1;
        if (free) {
            double best = 6;
            for (net.chakrajutsu.jutsu.HandSeal s : all) for (float[] p : pointsAt(s.ordinal(), sx, sy)) {
                double d = Math.hypot(mx - p[0], my - p[1]);
                if (d < best) { best = d; hover = s.ordinal(); }
            }
            if (hover < 0 && mx >= left && mx < sx - 6 && my >= y0 && my < y0 + all.length * rowH) hover = (int) ((my - y0) / rowH);
        }
        text(g, mc, left + mc.font.width(Component.translatable("guide.chakrajutsu.title")), y0 - TITLE, t, 0, Component.translatable("guide.chakrajutsu.title"), 0x9FD8FF);
        for (net.chakrajutsu.jutsu.HandSeal s : all) {
            int i = s.ordinal();
            float a = seen(t, i * 0.3f);
            if (a <= 0.05f) continue;
            int y = y0 + i * rowH;
            String id = s.name().toLowerCase(java.util.Locale.ROOT);
            Component name = Component.translatable("seal.chakrajutsu." + id);
            Component where = Component.translatable("guide.chakrajutsu." + id + ".point");
            Component what = Component.translatable("guide.chakrajutsu." + id);
            boolean lit = hover == i;
            if (lit) {
                int w = Math.round(rowWidth(mc, s, icon) * scale) + 6;
                HudStyle.panel(g, left - 3, y - 1, w, rowH, HudStyle.CHAKRA, a);
            }
            float dim = hover < 0 || lit ? 1f : 0.55f;
            SealIcons.draw(g, i, left + icon / 2f, y + rowH / 2f, icon);
            int alpha = Math.max(5, (int) (a * 230 * dim)) << 24;
            g.pose().pushPose();
            g.pose().translate(left + icon + 4, y + (rowH - 8 * scale) / 2f, 0);
            g.pose().scale(scale, scale, 1f);
            int x = 0;
            g.drawString(mc.font, name, x, 0, alpha | 0xFFD27A);
            x += mc.font.width(name) + 5;
            g.drawString(mc.font, where, x, 0, alpha | (lit ? HudStyle.CHAKRA_LIGHT & 0xFFFFFF : 0x9FD8FF));
            x += mc.font.width(where) + 8;
            g.drawString(mc.font, what, x, 0, alpha | 0xD8E2EE);
            g.pose().popPose();
        }
        // Схема тела с 12 точками, крупно, посередине: та же, что у шара, без заряда — только места.
        float a = seen(t, 1f);
        if (a <= 0.05f) return;
        float[] none = new float[12];
        g.pose().pushPose();
        g.pose().translate(sx, sy, 0);
        g.pose().scale(SCHEME, SCHEME, 1f);
        ChakraHud.drawPoints(g, 0, 0, none, none, (1 << 12) - 1, false, 0f);
        g.pose().popPose();
        if (hover >= 0) {
            int c = SpeedLines.argb(0.95f * a, HudStyle.CHAKRA_LIGHT);
            for (float[] p : pointsAt(hover, sx, sy)) {
                int px = Math.round(p[0]), py = Math.round(p[1]), r = 2 * SCHEME + 1;
                g.fill(px - r, py - r, px + r, py - r + 1, c);
                g.fill(px - r, py + r - 1, px + r, py + r, c);
                g.fill(px - r, py - r, px - r + 1, py + r, c);
                g.fill(px + r - 1, py - r, px + r, py + r, c);
            }
        }
    }

    /**
     * Справка по одиночным печатям (0.9.1.9, автор 27.12: «главное что б в моде можно было в медитации прочитать»): по кнопке у схемы тела.
     * У каждой из 12 — что даёт ЛКМ и её числа с сервера: цена, сколько действует, откат с освоением этой печати.
     */
    static void soloGuide(GuiGraphics g, Minecraft mc, float t) {
        net.chakrajutsu.jutsu.HandSeal[] all = net.chakrajutsu.jutsu.HandSeal.values();
        int rowH = Math.max(11, Math.min(18, (g.guiHeight() - 2 * TITLE) / all.length)), icon = rowH - 3;
        int y0 = Math.max(TITLE, (g.guiHeight() - all.length * rowH) / 2), left = 6;
        int widest = 0;
        for (net.chakrajutsu.jutsu.HandSeal s : all) widest = Math.max(widest, soloWidth(mc, s, icon));
        int room = g.guiWidth() - RANKS_W - left - 8;
        float scale = Math.min(rowH < 14 ? 0.75f : 1f, Math.max(0.5f, room / (float) widest));
        Component title = Component.translatable("guide.chakrajutsu.solo_title");
        text(g, mc, left + mc.font.width(title), y0 - TITLE, t, 0, title, 0x9FD8FF);
        for (net.chakrajutsu.jutsu.HandSeal s : all) {
            int i = s.ordinal();
            float a = seen(t, i * 0.3f);
            if (a <= 0.05f) continue;
            int y = y0 + i * rowH, alpha = Math.max(5, (int) (a * 230)) << 24;
            SealIcons.draw(g, i, left + icon / 2f, y + rowH / 2f, icon);
            g.pose().pushPose();
            g.pose().translate(left + icon + 4, y + (rowH - 8 * scale) / 2f, 0);
            g.pose().scale(scale, scale, 1f);
            Component name = Component.translatable("seal.chakrajutsu." + s.name().toLowerCase(java.util.Locale.ROOT));
            g.drawString(mc.font, name, 0, 0, alpha | 0xFFD27A);
            int x = mc.font.width(name) + 5;
            Component what = Component.translatable("solo.chakrajutsu." + s.name().toLowerCase(java.util.Locale.ROOT));
            g.drawString(mc.font, what, x, 0, alpha | 0xD8E2EE);
            x += mc.font.width(what) + 8;
            Component nums = soloNumbers(s);
            if (nums != null) g.drawString(mc.font, nums, x, 0, alpha | 0x9FD8FF);
            g.pose().popPose();
        }
    }

    /** «цена · сколько действует · откат» с сервера; откат — с освоением печати, как у сервера (SoloSeals.cooldownTicks). У Обезьяны — ничего. */
    static Component soloNumbers(net.chakrajutsu.jutsu.HandSeal s) {
        int i = s.ordinal();
        if (s == net.chakrajutsu.jutsu.HandSeal.MONKEY) return null;
        float cost = net.chakrajutsu.chakra.ServerConfig.soloCost(i), secs = net.chakrajutsu.chakra.ServerConfig.soloSeconds(i);
        int uses = i < ClientState.sealUses.length ? ClientState.sealUses[i] : 0;
        float share = Rank.forSeal(uses).ordinal() / (float) Rank.GOD.ordinal();
        float cd = net.chakrajutsu.chakra.ServerConfig.soloCooldown(i) * (1f - (1f - net.chakrajutsu.chakra.ServerConfig.soloGodCooldown()) * share);
        Component price = cost > 0f ? Component.translatable("guide.chakrajutsu.solo_cost", num(cost)) : Component.translatable("guide.chakrajutsu.solo_free");
        return secs > 0f ? Component.translatable("guide.chakrajutsu.solo_numbers", price, num(secs), num(cd))
                : Component.translatable("guide.chakrajutsu.solo_numbers_instant", price, num(cd));
    }

    /** Число без лишних знаков: 25, 2,5. */
    private static String num(float v) {
        float r = Math.round(v * 10f) / 10f;
        return r == Math.round(r) ? Integer.toString(Math.round(r)) : String.format(java.util.Locale.ROOT, "%.1f", r);
    }

    private static int soloWidth(Minecraft mc, net.chakrajutsu.jutsu.HandSeal s, int icon) {
        String id = s.name().toLowerCase(java.util.Locale.ROOT);
        Component nums = soloNumbers(s);
        return icon + 4 + mc.font.width(Component.translatable("seal.chakrajutsu." + id)) + 5 + mc.font.width(Component.translatable("solo.chakrajutsu." + id))
                + 8 + (nums == null ? 0 : mc.font.width(nums));
    }

    /** Кнопка «Одиночные печати» справа от схемы тела, у её нижнего края: x, y, ширина. */
    static int[] soloButton(Minecraft mc) {
        Component text = Component.translatable("hint.chakrajutsu.solo_button");
        return new int[]{ChakraHud.schemeX + ChakraHud.schemeW + 6, ChakraHud.schemeY + ChakraHud.schemeH - HudStyle.LABEL_H, HudStyle.labelWidth(mc.font, text)};
    }

    static boolean overSoloButton(Minecraft mc) {
        if (!ChakraHud.schemeOn) return false;
        var win = mc.getWindow();
        double mx = mc.mouseHandler.xpos() * win.getGuiScaledWidth() / win.getScreenWidth(), my = mc.mouseHandler.ypos() * win.getGuiScaledHeight() / win.getScreenHeight();
        int[] b = soloButton(mc);
        return mx >= b[0] && mx <= b[0] + b[2] && my >= b[1] && my <= b[1] + HudStyle.LABEL_H;
    }

    /** Ширина строки справки (до масштаба): значок, имя, место, что даёт. */
    private static int rowWidth(Minecraft mc, net.chakrajutsu.jutsu.HandSeal s, int icon) {
        String id = s.name().toLowerCase(java.util.Locale.ROOT);
        return icon + 4 + mc.font.width(Component.translatable("seal.chakrajutsu." + id)) + 5
                + mc.font.width(Component.translatable("guide.chakrajutsu." + id + ".point")) + 8 + mc.font.width(Component.translatable("guide.chakrajutsu." + id));
    }

    /** Место под столбик рангов у правого края. */
    private static final int RANKS_W = 130;

    /** Во сколько раз крупнее схема в справке, чем у шара. */
    private static final int SCHEME = 3;

    /** Где на экране точки печати (парные — две) на крупной схеме с левым верхним углом (sx, sy). Как ChakraHud.drawPoints. */
    private static float[][] pointsAt(int i, int sx, int sy) {
        float[] at = net.chakrajutsu.chakra.StancePoints.AT[i];
        float cy = Math.round((2f - at[1]) * 20) + 0.5f;
        int dx = Math.round(at[0] * 20);
        if (dx == 0) return new float[][]{{sx + (10 + 0.5f) * SCHEME, sy + cy * SCHEME}};
        return new float[][]{{sx + (10 - dx - 1 + 0.5f) * SCHEME, sy + cy * SCHEME}, {sx + (10 + dx + 0.5f) * SCHEME, sy + cy * SCHEME}};
    }

    /** Курсор, пока открыта справка в медитации: можно навестись на точку. Медитацию это не прерывает. */
    static void cursor(Minecraft mc) {
        boolean want = active && ClientConfig.Switch.SEAL_GUIDE.on() && mc.screen == null && !SealWheel.active() && !mc.options.hideGui
                && (Util.getMillis() - since) > 1500;
        if (want && mc.mouseHandler.isMouseGrabbed()) {
            mc.mouseHandler.releaseMouse();
            released = true;
        } else if (!want && released) {
            released = false;
            if (mc.screen == null && !mc.mouseHandler.isMouseGrabbed()) mc.mouseHandler.grabMouse();
        }
    }

    private static boolean released, guideOpen, soloOpen;

    /** Меню вида куная (0.9.1.5): над схемой тела «‹ имя ›», пока в ведущей руке кунай. Все скины открыты сразу. */
    private static int[] skinBox(Minecraft mc) {
        Component name = Component.translatable("skin.chakrajutsu.kunai." + net.chakrajutsu.item.KunaiLook.SKINS.get(net.chakrajutsu.item.KunaiLook.skin(mc.player.getMainHandItem())));
        // Ширина имени — по самому длинному виду: стрелки не прыгают из-под курсора, когда имя сменилось (автор 25.12: второй клик попадал мимо стрелки).
        int widest = 0;
        for (String s : net.chakrajutsu.item.KunaiLook.SKINS) widest = Math.max(widest, mc.font.width(Component.translatable("skin.chakrajutsu.kunai." + s)));
        int x = ChakraHud.schemeX - 2, y = ChakraHud.schemeY - HudStyle.LABEL_H - 16, mid = widest + 8;
        return new int[]{x, y, 10, mid, HudStyle.LABEL_H}; // левая стрелка x..x+10, имя, правая стрелка
    }

    private static void skins(GuiGraphics g, Minecraft mc) {
        if (!net.chakrajutsu.item.KunaiLook.skinnable(mc.player.getMainHandItem())) return;
        int[] b = skinBox(mc);
        int x = b[0], y = b[1], aw = b[2], mid = b[3], h = b[4];
        int over = overSkin(mc);
        Component name = Component.translatable("skin.chakrajutsu.kunai." + net.chakrajutsu.item.KunaiLook.SKINS.get(net.chakrajutsu.item.KunaiLook.skin(mc.player.getMainHandItem())));
        HudStyle.panel(g, x, y, aw + mid + aw, h, -1, 0.8f);
        HudStyle.frame(g, x, y, aw, h, over == -1 ? 0.8f : 0.35f);
        HudStyle.frame(g, x + aw + mid, y, aw, h, over == 1 ? 0.8f : 0.35f);
        g.drawString(mc.font, "‹", x + 3, y + 2, HudStyle.TEXT, false);
        g.drawString(mc.font, "›", x + aw + mid + 3, y + 2, HudStyle.TEXT, false);
        g.drawString(mc.font, name, x + aw + 4, y + 2, HudStyle.TEXT_CHAKRA, false);
        g.drawString(mc.font, Component.translatable("hint.chakrajutsu.kunai_skin"), x, y - 10, 0xA0C8DCEB, false);
    }

    /** −1 / 1 — курсор над левой / правой стрелкой меню вида, 0 — нет. */
    static int overSkin(Minecraft mc) {
        if (!ChakraHud.schemeOn || mc.player == null || !net.chakrajutsu.item.KunaiLook.skinnable(mc.player.getMainHandItem())) return 0;
        var win = mc.getWindow();
        double mx = mc.mouseHandler.xpos() * win.getGuiScaledWidth() / win.getScreenWidth(), my = mc.mouseHandler.ypos() * win.getGuiScaledHeight() / win.getScreenHeight();
        int[] b = skinBox(mc);
        if (my < b[1] || my > b[1] + b[4]) return 0;
        if (mx >= b[0] && mx <= b[0] + b[2]) return -1;
        if (mx >= b[0] + b[2] + b[3] && mx <= b[0] + b[2] + b[3] + b[2]) return 1;
        if (mx > b[0] + b[2] && mx < b[0] + b[2] + b[3]) return 2; // по имени: клик съедается, вид не меняется
        return 0;
    }

    /** Курсор над схемой тела. */
    static boolean overScheme(Minecraft mc) {
        if (!ChakraHud.schemeOn) return false;
        var win = mc.getWindow();
        double mx = mc.mouseHandler.xpos() * win.getGuiScaledWidth() / win.getScreenWidth(), my = mc.mouseHandler.ypos() * win.getGuiScaledHeight() / win.getScreenHeight();
        return mx >= ChakraHud.schemeX - 2 && mx <= ChakraHud.schemeX + ChakraHud.schemeW + 2 && my >= ChakraHud.schemeY - 2 && my <= ChakraHud.schemeY + ChakraHud.schemeH + 2;
    }

    /** ЛКМ в медитации со свободным курсором: по схеме — открыть или закрыть справку; клик не бьёт, не прерывает медитацию и не доходит до мира. */
    public static boolean click(int button, boolean press) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || !ClientConfig.Switch.SEAL_GUIDE.on() || mc.mouseHandler.isMouseGrabbed() || mc.screen != null || SealWheel.active() || button != 0) return false;
        int arrow = overSkin(mc);
        if (arrow != 0) { // вид куная: на сервер, он меняет предмет в руке
            if (press) eaten = true;
            if (press && arrow != 2) {
                int now = net.chakrajutsu.item.KunaiLook.skin(mc.player.getMainHandItem()) + arrow;
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new net.chakrajutsu.network.KunaiSkinPayload(now));
                net.chakrajutsu.item.KunaiLook.set(mc.player.getMainHandItem(), now); // сразу и у себя, сервер подтвердит
                mc.player.playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.4f, 1.4f);
            }
            return true;
        }
        if (overSoloButton(mc)) { // справка по одиночным; справка стойки при этом закрывается — не друг поверх друга
            if (press) {
                eaten = true;
                soloOpen = !soloOpen;
                if (soloOpen) guideOpen = false;
                mc.player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.5f, soloOpen ? 1.1f : 0.9f);
            }
            return true;
        }
        if (!overScheme(mc)) return false;
        if (press) {
            eaten = true;
            guideOpen = !guideOpen;
            if (guideOpen) soloOpen = false;
            mc.player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.5f, guideOpen ? 1.1f : 0.9f);
        }
        return true;
    }

    /** Для проверок без игры. */
    public static boolean soloOpen() {
        return soloOpen;
    }

    /** Для проверок без игры. */
    public static boolean guideOpen() {
        return guideOpen;
    }
    private static float seen(float t, int i) {
        return seen(t, (float) i);
    }

    private static float seen(float t, float i) {
        return Math.max(0f, Math.min(1f, (t - i * 0.35f) / 0.8f));
    }

    /** Строки проступают одна за другой и чуть дышат; прижаты к правому краю. */
    private static void text(GuiGraphics g, Minecraft mc, int right, int y, float t, int i, Component words, int color) {
        float a = seen(t, i);
        if (a <= 0.05f) return;
        a *= 0.82f + 0.18f * (float) Math.sin(t * 1.4 - i * 0.5);
        int alpha = Math.max(5, (int) (a * 255)) << 24;
        g.drawString(mc.font, words, right - mc.font.width(words), y + Math.round((1f - Math.min(1f, a)) * 3), alpha | color);
    }

    private Lotus() {}
}