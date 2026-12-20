package net.chakrajutsu.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Limbs;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Индикатор духовной и телесной энергии — шар инь-ян в пиксельном стиле Minecraft на белой подложке.
 * Наполненность показывается только прозрачностью половин: ни чисел, ни полос.
 * Рядом — схема тела по Стиву: ноги и руки светятся синим по мере накопленной в них чакры. Заряжено оружие в руке — рядом с
 * ней его значок, он наполняется синим снизу вверх.
 * Стоит по центру между левым краем экрана и хотбаром.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ChakraHud {
    private static final ResourceLocation BACK = ChakraJutsuMod.id("textures/gui/chakra_back.png");
    private static final ResourceLocation SPIRIT = ChakraJutsuMod.id("textures/gui/chakra_spirit.png");
    private static final ResourceLocation BODY = ChakraJutsuMod.id("textures/gui/chakra_body.png");
    /** Текстура рисуется пиксель в пиксель интерфейса — как сердечки и голод. */
    private static final int SIZE = 46;
    /** Схема тела: 16×32 пикселя (как развёртка Стива спереди) и зазор от шара. */
    private static final int FIG_W = 16, FIG_H = 32, GAP = 5;
    /** Оттенки частей схемы: голова, туловище, руки, ноги — разные, чтобы фигура читалась. */
    private static final int[] SHADE = {0xFFA0A0A0, 0xFF707070, 0xFF606060, 0xFF606060, 0xFF505050, 0xFF484848};
    /** Даже пустая половина чуть видна, чтобы игрок понимал, где индикатор. */
    private static final float MIN_ALPHA = 0.06f;

    private static final HudStyle.Filled ORB_FULL = new HudStyle.Filled(), WEAPON_FULL = new HudStyle.Filled();
    private static final HudStyle.Filled[] PART_FULL = new HudStyle.Filled[6];

    static {
        for (int i = 0; i < PART_FULL.length; i++) PART_FULL[i] = new HudStyle.Filled();
    }

    private static Object named;
    private static long namedAt;

    /** Плавное изменение, чтобы индикаторы не «мигали» на синхронизациях. */
    private static float shownSpirit = 1f, shownBody = 1f, shownLegs, shownTorso, shownArms, shownWeapon, shownEyes;

    @SubscribeEvent
    public static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ChakraJutsuMod.id("speed"), SpeedVignette::render);
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ChakraJutsuMod.id("tension"), TensionVignette::render);
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ChakraJutsuMod.id("infuse_flash"), InfuseMarkers::renderVignette);
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ChakraJutsuMod.id("shield"), ShieldAura::renderEdges);
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ChakraJutsuMod.id("condition"), ConditionOverlay::render);
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ChakraJutsuMod.id("rhythm"), Rhythm::render);
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ChakraJutsuMod.id("aim_marks"), AimMarks::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("air_dash"), AirDash::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("shift_hint"), ShiftHint::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("portion"), Portion::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("duel"), Duel::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("eyes_hint"), EnemyGlow::render);
        event.registerAbove(VanillaGuiLayers.HOTBAR, ChakraJutsuMod.id("chakra"), ChakraHud::render);
        event.registerAboveAll(ChakraJutsuMod.id("lotus"), Lotus::render);
        event.registerAboveAll(ChakraJutsuMod.id("seal_wheel"), SealWheel::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (ClientState.hudOff || mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        int w = g.guiWidth(), h = g.guiHeight();

        float spirit = ClientState.spiritMax > 0 ? ClientState.spirit / ClientState.spiritMax : 0f;
        float body = ClientState.bodyMax > 0 ? ClientState.body / ClientState.bodyMax : 0f;
        shownSpirit += (spirit - shownSpirit) * 0.15f;
        shownBody += (body - shownBody) * 0.15f;
        shownLegs += (ClientState.legs / Limbs.legCapacity(ClientState.control) - shownLegs) * 0.2f;
        shownTorso += (ClientState.torso / Limbs.capacity(ClientState.control) - shownTorso) * 0.2f;
        // Руки на схеме светятся от чакры в ладони (печать концентрации чакры в руке).
        shownArms += (ClientState.hand / Limbs.capacity(ClientState.control) - shownArms) * 0.2f;

        shownWeapon += (ClientState.weapon / Limbs.capacity(ClientState.control) - shownWeapon) * 0.2f;
        shownEyes += (ClientState.eyes / Limbs.capacity(ClientState.control) - shownEyes) * 0.2f;

        int hotbarLeft = w / 2 - 91;
        int groupW = SIZE + GAP + FIG_W + 2;
        int x = Math.max(2, hotbarLeft / 2 - groupW / 2);
        int y = h - SIZE - 3;

        float heat = OrbFire.update();
        float ocx = x + SIZE / 2f + OrbFire.shake(0), ocy = y + SIZE / 2f + OrbFire.shake(1);
        long now = net.minecraft.Util.getMillis();
        HudStyle.sprite(g, HudStyle.GLOW, ocx, ocy, SIZE * 2.1f, SIZE * 2.1f, 0f, HudStyle.rgb(HudStyle.CHAKRA), 0.1f + 0.2f * shownSpirit + 0.5f * heat);
        g.flush();
        OrbFire.flames(g, ocx, ocy, SIZE / 2f);
        g.pose().pushPose();
        g.pose().translate(OrbFire.shake(0), OrbFire.shake(1), 0f);
        draw(g, BACK, x, y, 1f, false);
        draw(g, SPIRIT, x, y, MIN_ALPHA + (1f - MIN_ALPHA) * shownSpirit, false);
        draw(g, BODY, x, y, MIN_ALPHA + (1f - MIN_ALPHA) * shownBody, false);
        if (heat > 0f) {
            // Горит — половина чакры светится ярче (сложение цветов).
            draw(g, SPIRIT, x, y, heat * (0.55f + 0.25f * (float) Math.sin(net.minecraft.Util.getMillis() / 70.0)), true);
        }
        g.pose().popPose();
        OrbFire.boil(g, ocx, ocy, SIZE / 2f);
        // Рамка и вспышка: чакра восстановилась целиком или вложенного хватило на технику.
        float flash = Math.max(HudStyle.flash(ORB_FULL.see(spirit >= 0.995f, now), now), HudStyle.flash(ClientState.thresholdAt, now));
        HudStyle.roundFrame(g, ocx, ocy, SIZE / 2f, flash);
        InfuseMarkers.renderOverflow(g, x + SIZE / 2f, y + SIZE / 2f, SIZE / 2f);

        drawFigure(g, x + SIZE + GAP + 1, y + SIZE - FIG_H - 2, shownLegs, shownTorso, shownArms, shownEyes);
        drawWeapon(g, net.chakrajutsu.jutsu.HandStrike.weapon(mc.player), x + SIZE + GAP + FIG_W + 5, y + SIZE - FIG_H + 4);

        // Название сложенной техники держится, пока техника не применена.
        if (ClientState.concentration && !Lotus.active()) { // в лотосе надписи сбоку (Lotus)
            HudStyle.label(g, mc.font, net.minecraft.network.chat.Component.translatable("screen.chakrajutsu.concentration"), w / 2f, h - 97, HudStyle.TEXT_CHAKRA, 1f, HudStyle.POP_MS);
        }
        if (named != ClientState.prepared) {
            named = ClientState.prepared;
            namedAt = now;
        }
        if (ClientState.prepared != null) {
            HudStyle.label(g, mc.font, ClientState.prepared.displayName(), w / 2f, h - 81, ClientState.infusing ? HudStyle.TEXT_CHAKRA : HudStyle.TEXT_GOLD, 1f, now - namedAt);
        }
    }

    /** Значок заряженного оружия у руки схемы: тусклый, а снизу вверх, сколько в нём чакры, — синий и яркий. Не заряжено — его нет. */
    private static void drawWeapon(GuiGraphics g, ItemStack weapon, int x, int y) {
        float f = Math.min(1f, shownWeapon);
        if (weapon.isEmpty() || f < 0.02f) return;
        int top = y + 16 - Math.max(2, Math.round(16 * f));
        long now = net.minecraft.Util.getMillis();
        HudStyle.cell(g, x - 1, y - 1, 18, 18, f, 1f, f > 0.97f, HudStyle.CHAKRA, HudStyle.CHAKRA_LOW, WEAPON_FULL.see(f > 0.97f, now), now, true, 0.8f);
        g.setColor(0.35f, 0.35f, 0.4f, 1f);
        g.renderFakeItem(weapon, x, y);
        g.flush();
        g.enableScissor(x, top, x + 16, y + 16);
        g.setColor(0.5f, 0.85f, 1.6f, 1f);
        g.renderFakeItem(weapon, x, y);
        g.flush();
        g.disableScissor();
        g.setColor(1f, 1f, 1f, 1f);
    }

    /** Стив спереди: голова 8×8, туловище 8×12, руки и ноги 4×12. Заряженные части светятся синим: туловище — защита. */
    static void drawFigure(GuiGraphics g, int ox, int oy, float legs, float torso, float arms, float eyes) {
        float[] fill = {0f, torso, arms, arms, legs, legs};
        int[][] parts = {
                {4, 0, 8, 8},    // голова
                {4, 8, 8, 12},   // туловище
                {0, 8, 4, 12},   // левая рука
                {12, 8, 4, 12},  // правая рука
                {4, 20, 4, 12},  // левая нога
                {8, 20, 4, 12},  // правая нога
        };
        long now = net.minecraft.Util.getMillis();
        HudStyle.Ink ink = HudStyle.on(g);
        // Свечение вокруг заряженных частей тела.
        for (int i = 1; i < 6; i++) {
            int[] p = parts[i];
            ink.put(HudStyle.GLOW, ox + p[0] + p[2] / 2f, oy + p[1] + p[3] / 2f, p[2] + 14, p[3] + 14, 0f, HudStyle.rgb(HudStyle.CHAKRA), 0.6f * Math.min(1f, fill[i]));
        }
        // Одна рамка на всю фигуру: сначала кайма всех частей, потом их светлые кромки.
        for (int[] p : parts) g.fill(ox + p[0] - 2, oy + p[1] - 2, ox + p[0] + p[2] + 2, oy + p[1] + p[3] + 2, SpeedLines.argb(0.45f, 0x06070C));
        for (int[] p : new int[][]{parts[0], parts[2], parts[3]}) g.fill(ox + p[0], oy + p[1] - 1, ox + p[0] + p[2], oy + p[1], SpeedLines.argb(0.45f, 0xE8F0FF));
        for (int i = 0; i < parts.length; i++) {
            int[] p = parts[i];
            int x0 = ox + p[0], y0 = oy + p[1], x1 = x0 + p[2], y1 = y0 + p[3];
            g.fillGradient(x0, y0, x1, y1, SHADE[i], SpeedLines.argb(1f, SHADE[i] >> 1 & 0x7F7F7F));
            // Раны (тайдзюцу) краснеют; полностью красную часть не зарядить.
            float wound = Math.min(1f, ClientState.wounds[i]);
            if (wound > 0.02f) g.fillGradient(x0, y0, x1, y1, SpeedLines.argb(0.25f + 0.75f * wound, HudStyle.RED), SpeedLines.argb(0.25f + 0.75f * wound, HudStyle.RED_LOW));
            float f = Math.min(1f, fill[i]);
            boolean full = f > 0.97f;
            float flash = HudStyle.flash(PART_FULL[i].see(full, now), now);
            if (f >= 0.02f) {
                // Чакра заполняет часть снизу вверх и светит каналом по центру.
                int high = Math.max(1, Math.round(p[3] * f));
                HudStyle.fill(g, x0, y1 - high, p[2], high, 1f, full, HudStyle.CHAKRA, HudStyle.CHAKRA_LOW, true, full ? 1f : 1.2f + 0.3f * f);
                int cx = x0 + p[2] / 2 - (i == 2 || i == 4 ? 0 : 1);
                g.fill(cx, y1 - high, cx + (i == 1 ? 2 : 1), y1, SpeedLines.argb(Math.min(1f, 0.4f + f), HudStyle.CHAKRA_LIGHT));
            }
            if (flash > 0f) g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, SpeedLines.argb(0.7f * flash, 0xFFFFFF));
        }
        // Глаза — чтобы голова читалась как голова; с чакрой в них светятся.
        for (int x : new int[]{ox + 6, ox + 9}) {
            g.fill(x, oy + 4, x + 1, oy + 5, 0xFF141418);
            if (eyes < 0.02f) continue;
            float f = Math.min(1f, eyes);
            g.fill(x - 1, oy + 3, x + 2, oy + 6, SpeedLines.argb(0.2f + 0.5f * f, 0x2F7FEF));
            g.fill(x, oy + 4, x + 1, oy + 5, SpeedLines.argb(0.5f + 0.5f * f, 0xBFEFFF));
        }
    }

    private static void draw(GuiGraphics g, ResourceLocation tex, int x, int y, float alpha, boolean light) {
        HudStyle.image(g, tex, x, y, SIZE, SIZE, alpha, light);
    }

    private ChakraHud() {}
}
