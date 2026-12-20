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
 * пока не нажата любая другая кнопка: движение, прыжок, Shift ещё раз, удар, использование, вливание.
 * Печать при этом держится сама. Из обморока сесть в лотос можно сразу, по Shift. Сидя игрок «смотрит внутрь себя»:
 * проступают его ранги — словами, без чисел. Колесо печатей (V) работает и показывает ранги печатей.
 */
public final class Lotus {
    private static boolean active;
    private static long since;
    private static boolean shiftWas, useWas, attackWas;

    static boolean active() {
        return active;
    }

    static void stop() {
        active = false;
    }

    /** Раз в тик, до разбора остальных клавиш. */
    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        boolean shift = mc.screen == null && mc.options.keyShift.isDown();
        boolean use = mc.screen == null && ClientSetup.isHeld(mc.options.keyUse);
        boolean attack = mc.screen == null && ClientSetup.isHeld(mc.options.keyAttack);
        boolean shiftPress = shift && !shiftWas, usePress = use && !useWas, attackPress = attack && !attackWas;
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
                ClientState.concentration = true;
                p.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.6f, 0.8f);
                p.playSound(SoundEvents.BREEZE_INHALE, 0.25f, 0.6f);
            }
            return;
        }
        ClientState.concentration = true;
        boolean wheel = SealWheel.active();
        if (!can || shiftPress || !wheel && (usePress || attackPress) || ClientSetup.CHAKRA_INFUSE.isDown() || ClientSetup.CHAKRA_TECHNIQUE.isDown()) leave(p);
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
        line(g, mc, x, y, t, 0, "journal.chakrajutsu.volume", Rank.forVolume(ClientState.spiritMax));
        line(g, mc, x, y, t, 1, "journal.chakrajutsu.control", Rank.forControl(ClientState.control));
        line(g, mc, x, y, t, 2, "journal.chakrajutsu.meditation", Rank.forMeditation(ClientState.meditation));
        line(g, mc, x, y, t, 3, "journal.chakrajutsu.hand_focus", Rank.forHandFocus(ClientState.handFocus));
        line(g, mc, x, y, t, 4, "journal.chakrajutsu.agility", Rank.forAgility(ClientState.agility));
        line(g, mc, x, y, t, 5, "journal.chakrajutsu.speed", Rank.forSpeed(ClientState.speed));
        line(g, mc, x, y, t, 6, "journal.chakrajutsu.strength", Rank.forStrength(ClientState.strength));
        line(g, mc, x, y, t, 7, "journal.chakrajutsu.shuriken", Rank.forShuriken(ClientState.shuriken));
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

    private static float seen(float t, int i) {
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