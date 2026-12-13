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

        boolean can = p.onGround() && !p.isInWater() && !p.isPassenger() && ClientMovement.wallSide() < 0 && !ClientMovement.onWater()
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
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2 - 62;
        line(g, mc, x, y, t, 0, "journal.chakrajutsu.volume", Rank.forVolume(ClientState.spiritMax));
        line(g, mc, x, y, t, 1, "journal.chakrajutsu.control", Rank.forControl(ClientState.control));
        line(g, mc, x, y, t, 2, "journal.chakrajutsu.meditation", Rank.forMeditation(ClientState.meditation));
        line(g, mc, x, y, t, 3, "journal.chakrajutsu.hand_focus", Rank.forHandFocus(ClientState.handFocus));
        line(g, mc, x, y, t, 4, "journal.chakrajutsu.agility", Rank.forAgility(ClientState.agility));
        if (ClientState.training != null) {
            line(g, mc, x, y, t, 5, ClientState.training.displayName(),
                    Rank.forJutsu(ClientState.count(ClientState.training), ClientState.training.requiredUses()));
        }
    }

    private static void line(GuiGraphics g, Minecraft mc, int cx, int y, float t, int i, String key, Rank rank) {
        line(g, mc, cx, y, t, i, Component.translatable(key), rank);
    }

    /** Строки проступают одна за другой и чуть дышат. */
    private static void line(GuiGraphics g, Minecraft mc, int cx, int y, float t, int i, Component name, Rank rank) {
        float a = Math.max(0f, Math.min(1f, (t - i * 0.35f) / 0.8f));
        if (a <= 0.05f) return;
        a *= 0.82f + 0.18f * (float) Math.sin(t * 1.4 - i * 0.5);
        int alpha = Math.max(5, (int) (a * 255)) << 24;
        Integer c = rank.color.getColor();
        int ty = y + i * 12 + Math.round((1f - Math.min(1f, a)) * 3);
        int gap = 5;
        Component word = Component.translatable(rank.key());
        g.drawString(mc.font, name, cx - gap - mc.font.width(name), ty, alpha | 0xC8DCEB);
        g.drawString(mc.font, word, cx + gap, ty, alpha | (c == null ? 0xFFFFFF : c));
    }

    private Lotus() {}
}