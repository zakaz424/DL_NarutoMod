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

    private static final HudStyle.Filled ORB_FULL = new HudStyle.Filled();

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
        // Слои с текстом — над всеми виньетками (хозяин 25.12): registerAbove(CAMERA_OVERLAYS) кладёт каждый следующий слой НИЖЕ прежних,
        // и затемнение бега закрывало надписи /dev chakra, гонки и меток.
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("kunai_sight"), KunaiSight::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("aim_marks"), AimMarks::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("target_flash"), TargetFlash::render);
        event.registerAboveAll(ChakraJutsuMod.id("course"), CourseHud::render);
        event.registerAboveAll(ChakraJutsuMod.id("world_labels"), WorldLabels::render);
        event.registerAboveAll(ChakraJutsuMod.id("dev_chakra"), DevChakraHud::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("air_dash"), AirDash::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("shift_hint"), ShiftHint::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("jump_ghost"), JumpGhost::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("portion"), Portion::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("clone_icons"), CloneIcons::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("duel"), Duel::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ChakraJutsuMod.id("eyes_hint"), EnemyGlow::render);
        event.registerAbove(VanillaGuiLayers.HOTBAR, ChakraJutsuMod.id("chakra"), ChakraHud::render);
        event.registerAbove(ChakraJutsuMod.id("chakra"), ChakraJutsuMod.id("solo_seals"), SoloHud::render);
        event.registerAbove(VanillaGuiLayers.HOTBAR, ChakraJutsuMod.id("teeth"), TeethSlot::renderHotbar);
        event.registerAboveAll(ChakraJutsuMod.id("lotus"), Lotus::render);
        event.registerAboveAll(ChakraJutsuMod.id("seal_wheel"), SealWheel::render);
        event.registerAboveAll(ChakraJutsuMod.id("nature_wheel"), NatureWheel::render);
        event.registerAboveAll(ChakraJutsuMod.id("clone_wheel"), CloneWheel::render);
        event.registerAboveAll(ChakraJutsuMod.id("move_cues"), MoveCues::render);
    }

    /** Где схема тела на экране в этом кадре (в медитации ЛКМ по ней открывает справку, Lotus). */
    static boolean schemeOn;
    static int schemeX, schemeY, schemeW, schemeH;

    private static void scheme(int x, int y, int w, int h) {
        schemeOn = true;
        schemeX = x;
        schemeY = y;
        schemeW = w;
        schemeH = h;
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        schemeOn = false;
        if (ClientState.hudOff || mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        int w = g.guiWidth(), h = g.guiHeight();

        float spirit = ClientState.spiritMax > 0 ? ClientState.spirit / ClientState.spiritMax : 0f;
        float body = ClientState.bodyMax > 0 ? ClientState.body / ClientState.bodyMax : 0f;
        shownSpirit += (spirit - shownSpirit) * 0.15f;
        shownBody += (body - shownBody) * 0.15f;
        shownLegs += (Math.min(1f, ClientState.legs / Limbs.legCapacity(ClientState.control)) - shownLegs) * 0.2f;
        shownTorso += (ClientState.torso / Limbs.hold(ClientState.control) - shownTorso) * 0.2f;
        // Руки на схеме светятся от чакры в ладони (печать концентрации чакры в руке).
        shownArms += (ClientState.hand / Limbs.hold(ClientState.control) - shownArms) * 0.2f;

        shownWeapon += (ClientState.weapon / Limbs.hold(ClientState.control) - shownWeapon) * 0.2f;
        shownEyes += (ClientState.eyes / (Limbs.eyeCapacity(ClientState.control, ClientState.art(net.chakrajutsu.chakra.Art.SENSING)) * Limbs.eyeBoost(EyeGlow.selfKind())) - shownEyes) * 0.2f;

        int hotbarLeft = w / 2 - 91;
        boolean old = ClientConfig.Switch.OLD_FIGURE.on(); // прежний человечек вместо схемы 12 точек
        int groupW = SIZE + GAP + (old ? FIG_W : SCH_W) + 2;
        int x = Math.max(2, hotbarLeft / 2 - groupW / 2);
        int y = h - SIZE - 3;

        shownMix += ((mixing ? 1f : 0f) - shownMix) * 0.12f;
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
        if (shownMix > 0.02f) {
            // Чакра собирается: инь и ян сливаются — половины по очереди вспыхивают.
            float wave = (float) Math.sin(now / 160.0);
            draw(g, SPIRIT, x, y, shownMix * (0.25f + 0.2f * wave), true);
            draw(g, BODY, x, y, shownMix * (0.25f - 0.2f * wave), true);
        }
        if (heat > 0f) {
            // Горит — половина чакры светится ярче (сложение цветов).
            draw(g, SPIRIT, x, y, heat * (0.55f + 0.25f * (float) Math.sin(net.minecraft.Util.getMillis() / 70.0)), true);
        }
        g.pose().popPose();
        OrbFire.boil(g, ocx, ocy, SIZE / 2f);
        if (shownMix > 0.02f) HudStyle.sprite(g, HudStyle.GLOW, ocx, ocy, SIZE * 0.7f, SIZE * 0.7f, 0f, HudStyle.rgb(HudStyle.CHAKRA_LIGHT), 0.35f * shownMix);
        // Рамка и вспышка: чакра восстановилась целиком или вложенного хватило на технику.
        float flash = Math.max(HudStyle.flash(ORB_FULL.see(spirit >= 0.995f, now), now), HudStyle.flash(ClientState.thresholdAt, now));
        HudStyle.roundFrame(g, ocx, ocy, SIZE / 2f, flash);
        InfuseMarkers.renderOverflow(g, x + SIZE / 2f, y + SIZE / 2f, SIZE / 2f);

        if (old) {
            drawFigure(g, x + SIZE + GAP + 1, y + SIZE - FIG_H - 2, shownLegs, shownTorso, shownArms, shownEyes, QuickFlicker.warning(now));
            scheme(x + SIZE + GAP + 1, y + SIZE - FIG_H - 2, FIG_W, FIG_H);
            drawWeapon(g, net.chakrajutsu.jutsu.HandStrike.weapon(mc.player), x + SIZE + GAP + FIG_W + 5, y + SIZE - FIG_H + 4);
        } else {
            boolean rising = false;
            for (int i = 0; i < 12; i++) {
                float d = ClientState.pointFill[i] - lastFill[i];
                lastFill[i] = ClientState.pointFill[i];
                flow[i] = d > 0.0005f ? 1f : flow[i] * 0.9f; // точка наполняется — по линии к ней бежит чакра
                // Точка тратит: разом (рывок, шуншин, удар) — вспышка, понемногу (бег, стены, вода, щит) — ровный пульс.
                spend[i] = d < -0.03f ? 1f : d < -0.0005f ? Math.max(spend[i] * 0.9f, 0.55f) : spend[i] * 0.88f;
                rising |= d > 0.0005f;
                shownPoints[i] += (ClientState.pointFill[i] - shownPoints[i]) * 0.2f;
            }
            mixing = rising || ClientState.infusing;
            if (ClientState.ramPumping) back[net.chakrajutsu.jutsu.HandSeal.RAM.ordinal()] = 1f;
            for (int i = 0; i < 12; i++) if (i != net.chakrajutsu.jutsu.HandSeal.RAM.ordinal() || !ClientState.ramPumping) back[i] *= 0.9f;
            if (ClientConfig.Switch.CHAKRA_LINES.on()) {
                drawFlow(g, ocx, ocy, SIZE / 2f, x + SIZE + GAP + 1, y + SIZE - SCH_H - 1, flow, now, false);
                drawFlow(g, ocx, ocy, SIZE / 2f, x + SIZE + GAP + 1, y + SIZE - SCH_H - 1, back, now, true); // Баран качает обратно в шар
            }
            if (ClientState.overload) { // перегруз: схема дрожит
                g.pose().pushPose();
                g.pose().translate((float) Math.sin(now / 23.0) * 1.2f, (float) Math.cos(now / 31.0) * 1.2f, 0f);
            }
            scheme(x + SIZE + GAP + 1, y + SIZE - SCH_H - 1, SCH_W, SCH_H);
            drawPoints(g, x + SIZE + GAP + 1, y + SIZE - SCH_H - 1, shownPoints, ClientState.pointWounds, stanceMask(), ClientState.dodgeReady, QuickFlicker.warning(now), spend, now);
            if (ClientState.overload) g.pose().popPose();
            drawWeapon(g, net.chakrajutsu.jutsu.HandStrike.weapon(mc.player), x + SIZE + GAP + SCH_W + 4, y + SIZE - SCH_H + 6);
        }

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
        g.fill(x - 1, top - 1, x + 17, y + 17, SpeedLines.argb(0.15f + 0.25f * f, HudStyle.CHAKRA));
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

    /**
     * Стив спереди: голова 8×8, туловище 8×12, руки и ноги 4×12. Заряженные части светятся синим: туловище — защита.
     * refused 0…1 — ноги сейчас мигают красным: чакры в них не хватает на мерцание двойным нажатием.
     */
    static void drawFigure(GuiGraphics g, int ox, int oy, float legs, float torso, float arms, float eyes, float refused) {
        float[] fill = {0f, torso, arms, arms, legs, legs};
        int[][] parts = {
                {4, 0, 8, 8},    // голова
                {4, 8, 8, 12},   // туловище
                {0, 8, 4, 12},   // левая рука
                {12, 8, 4, 12},  // правая рука
                {4, 20, 4, 12},  // левая нога
                {8, 20, 4, 12},  // правая нога
        };
        // Свечение вокруг заряженных частей тела.
        for (int i = 1; i < 6; i++) {
            float f = Math.min(1f, fill[i]);
            if (f < 0.02f) continue;
            int[] p = parts[i];
            g.fill(ox + p[0] - 2, oy + p[1] - 2, ox + p[0] + p[2] + 2, oy + p[1] + p[3] + 2, SpeedLines.argb(0.35f * f, 0x3FA9FF));
        }
        for (int[] p : parts) g.fill(ox + p[0] - 1, oy + p[1] - 1, ox + p[0] + p[2] + 1, oy + p[1] + p[3] + 1, 0xFF141418);
        for (int i = 0; i < parts.length; i++) {
            int[] p = parts[i];
            int x0 = ox + p[0], y0 = oy + p[1], x1 = x0 + p[2], y1 = y0 + p[3];
            g.fill(x0, y0, x1, y1, SHADE[i]);
            // Раны (тайдзюцу) краснеют; полностью красную часть не зарядить.
            float wound = Math.min(1f, ClientState.wounds[i]);
            if (wound > 0.02f) g.fill(x0, y0, x1, y1, SpeedLines.argb(0.25f + 0.75f * wound, 0xD01414));
            float f = Math.min(1f, fill[i]);
            if (f >= 0.02f) {
                // Чакра заполняет часть снизу вверх и светит каналом по центру.
                int high = Math.max(1, Math.round(p[3] * f));
                g.fill(x0, y1 - high, x1, y1, SpeedLines.argb(0.55f + 0.45f * f, 0x2F7FEF));
                int cx = x0 + p[2] / 2 - (i == 2 || i == 4 ? 0 : 1);
                g.fill(cx, y1 - high, cx + (i == 1 ? 2 : 1), y1, SpeedLines.argb(Math.min(1f, 0.4f + f), 0xBFEFFF));
            }
            if (i >= 4 && refused > 0.02f) g.fill(x0, y0, x1, y1, SpeedLines.argb(Math.min(1f, refused), HudStyle.RED));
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

    private static final float[] shownPoints = new float[12], lastFill = new float[12], flow = new float[12], spend = new float[12], back = new float[12];
    private static float shownMix;
    private static boolean mixing;

    /** Линии чакры от шара к точкам стойки, пока точки наполняются: бледная нить и бегущие по ней от шара искры (у парных — к обеим сторонам). */
    static void drawFlow(GuiGraphics g, float ocx, float ocy, float r, int ox, int oy, float[] flow, long now) {
        drawFlow(g, ocx, ocy, r, ox, oy, flow, now, false);
    }

    static void drawFlow(GuiGraphics g, float ocx, float ocy, float r, int ox, int oy, float[] flow, long now, boolean toOrb) {
        for (net.chakrajutsu.jutsu.HandSeal s : net.chakrajutsu.jutsu.HandSeal.values()) {
            int i = s.ordinal();
            float a = flow[i];
            if (a <= 0.03f) continue;
            float[] at = net.chakrajutsu.chakra.StancePoints.AT[i];
            int cy = oy + Math.round((2f - at[1]) * PER_BLOCK), dx = Math.round(at[0] * PER_BLOCK);
            for (int side : dx == 0 ? new int[]{0} : new int[]{-1, 1}) {
                float tx = ox + SCH_W / 2f + side * dx, ty = cy;
                float vx = tx - ocx, vy = ty - ocy, len = (float) Math.sqrt(vx * vx + vy * vy);
                if (len < r + 2f) continue;
                float ux = vx / len, uy = vy / len, sx = ocx + ux * r, sy = ocy + uy * r, run = len - r;
                for (int k = 0; k < (int) run; k += 2) { // нить — пунктир
                    int px = Math.round(sx + ux * k), py = Math.round(sy + uy * k);
                    g.fill(px, py, px + 1, py + 1, SpeedLines.argb(0.22f * a * (0.6f + 0.4f * k / run), HudStyle.CHAKRA_LIGHT));
                }
                for (int n = 0; n < 3; n++) { // искры от шара к точке
                    float q = ((now + i * 97L) % 600L) / 600f + n / 3f;
                    q -= (float) Math.floor(q);
                    if (toOrb) q = 1f - q; // обратно: от точки к шару
                    int px = Math.round(sx + ux * run * q), py = Math.round(sy + uy * run * q);
                    g.fill(px, py, px + 1, py + 1, SpeedLines.argb(0.85f * a, HudStyle.CHAKRA_LIGHT));
                }
            }
        }
    }

    /** Какие печати в стойке (бит на HandSeal.ordinal). */
    private static int stanceMask() {
        int m = 0;
        for (int id : ClientState.stance) if (id >= 0 && id < 12) m |= 1 << id;
        return m;
    }

    /** Схема 12 точек: силуэт 20 × 40 (20 точек интерфейса на блок, как StancePoints.AT), рядом с шаром. */
    private static final int SCH_W = 20, SCH_H = 40, PER_BLOCK = 20;

    /**
     * 12 точек стойки на силуэте (План 0.9.0) — вместо прежнего человечка: яркость — заряд, краснота — рана. Точка в стойке — тёмное гнездо,
     * заряд светит в нём; вне стойки и без заряда — едва видна. Парные (уши, плечи, ладони, бёдра, стопы) — две точки. Бык — позвоночник,
     * он сзади: кольцо вокруг Барана. Уклонение Змеи готово — под стопами светлая черта. refused — Тигру (ногам) не хватает на мерцание: мигает красным.
     */
    /** Когда Птице последний раз не хватило на рывок к врагу (TargetDash): её значок мигает красным REFUSE_MS. */
    private static long birdRefusedAt;

    static void refuse(net.chakrajutsu.jutsu.HandSeal s) {
        if (s == net.chakrajutsu.jutsu.HandSeal.BIRD) birdRefusedAt = net.minecraft.Util.getMillis();
    }

    /** Когда печать последний раз сложили: её точка на схеме мигает белым (хозяин 01.01: прежде всего в интерфейсе). Зовёт тот, кто складывает печати. */
    private static final long[] sealedAt = new long[12];

    static void sealed(net.chakrajutsu.jutsu.HandSeal s) {
        sealedAt[s.ordinal()] = net.minecraft.Util.getMillis();
    }

    static void drawPoints(GuiGraphics g, int ox, int oy, float[] fill, float[] wounds, int stance, boolean dodge, float refused) {
        drawPoints(g, ox, oy, fill, wounds, stance, dodge, refused, null, 0L);
    }

    /** Квадрат чакры со стороной side×SQUARE с серединой в (cx, cy): рисуется в дробных точках, чтобы рос плавно. */
    private static void square(GuiGraphics g, float cx, float cy, float side, int argb) {
        if (side <= 0.05f) return;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0f);
        g.pose().scale(side / 2f, side / 2f, 1f);
        g.fill(-1, -1, 1, 1, argb);
        g.pose().popPose();
    }

    /** Доля стороны квадрата чакры в точке: 1 — во всю рамку, с Access.HAND_SHROUD_ON заряда. */
    static float full(float f) {
        return (float) Math.min(1.0, Math.sqrt(Math.max(0f, f) / net.chakrajutsu.chakra.Access.HAND_SHROUD_ON));
    }

    /** Сторона чёрного квадрата точки; чакра в нём растёт от середины к краям. */
    private static final int SQUARE = 3;

    static void drawPoints(GuiGraphics g, int ox, int oy, float[] fill, float[] wounds, int stance, boolean dodge, float refused, float[] spend, long now) {
        // Силуэт: тихий, без украшений — голова, туловище, руки, ноги.
        int[][] parts = {{5, 0, 10, 10}, {5, 10, 10, 15}, {0, 10, 5, 15}, {15, 10, 5, 15}, {5, 25, 5, 15}, {10, 25, 5, 15}};
        for (int[] p : parts) g.fill(ox + p[0] - 1, oy + p[1] - 1, ox + p[0] + p[2] + 1, oy + p[1] + p[3] + 1, 0x70000000);
        for (int[] p : parts) g.fill(ox + p[0], oy + p[1], ox + p[0] + p[2], oy + p[1] + p[3], 0x8C2A2E38);
        for (net.chakrajutsu.jutsu.HandSeal s : net.chakrajutsu.jutsu.HandSeal.values()) {
            int i = s.ordinal();
            float[] at = net.chakrajutsu.chakra.StancePoints.AT[i];
            float f = Math.max(0f, Math.min(1f, fill[i])), w = Math.max(0f, Math.min(1f, wounds[i]));
            boolean lit = (stance & 1 << i) != 0 || f > 0.02f; // в стойке или заряжена (старые клавиши: ноги, туловище, ладонь, глаза)
            int cy = oy + Math.round((2f - at[1]) * PER_BLOCK);
            int dx = Math.round(at[0] * PER_BLOCK);
            for (int side : dx == 0 ? new int[]{0} : new int[]{-1, 1}) {
                int cx = ox + SCH_W / 2 + side * dx - (side < 0 ? 1 : 0);
                if (s == net.chakrajutsu.jutsu.HandSeal.OX) { // кольцо сзади вокруг Барана
                    int c = SpeedLines.argb(lit ? 0.45f + 0.5f * f : 0.18f, w > 0.02f ? HudStyle.RED : f > 0.02f ? HudStyle.CHAKRA_LIGHT : 0x9AA4B4);
                    g.fill(cx - 3, cy - 3, cx + 3, cy - 2, c);
                    g.fill(cx - 3, cy + 2, cx + 3, cy + 3, c);
                    g.fill(cx - 3, cy - 2, cx - 2, cy + 2, c);
                    g.fill(cx + 2, cy - 2, cx + 3, cy + 2, c);
                    continue;
                }
                int h = SQUARE / 2, x0 = cx - h, y0 = cy - h;
                float mx = cx + 0.5f, my = cy + 0.5f;
                if (!lit) {
                    g.fill(cx, cy, cx + 1, cy + 1, SpeedLines.argb(w > 0.02f ? 0.6f : 0.3f, w > 0.02f ? HudStyle.RED : 0x9AA4B4));
                    continue;
                }
                g.fill(x0, y0, x0 + SQUARE, y0 + SQUARE, 0xE80C0C10);
                // Сколько чакры — по размеру: квадрат растёт от середины к краям (не по прозрачности).
                // Квадрат дорастает до всей рамки (чёрного края не видно) ровно с той доли, с которой на руке загорается покров (Access.HAND_SHROUD_ON),
                // дальше держит размер; полная точка — светлая.
                if (f > 0.02f) square(g, mx, my, SQUARE * full(f), SpeedLines.argb(0.95f, f >= 0.99f ? HudStyle.CHAKRA_LIGHT : HudStyle.CHAKRA));
                if (w > 0.02f) square(g, mx, my, SQUARE * (float) Math.sqrt(w), SpeedLines.argb(0.85f, HudStyle.RED)); // рана — красный квадрат поверх
                float sp = spend == null ? 0f : spend[i];
                if (sp > 0.03f) {
                    // Тратит: край пульсирует, наружу отлетают пиксели (обратное наполнению, где линии втекают).
                    float pulse = sp * (0.55f + 0.45f * (float) Math.sin(now / 70.0 + i));
                    int edge = SpeedLines.argb(Math.min(1f, pulse), HudStyle.CHAKRA_LIGHT);
                    g.fill(x0 - 1, y0 - 1, x0 + SQUARE + 1, y0, edge);
                    g.fill(x0 - 1, y0 + SQUARE, x0 + SQUARE + 1, y0 + SQUARE + 1, edge);
                    g.fill(x0 - 1, y0, x0, y0 + SQUARE, edge);
                    g.fill(x0 + SQUARE, y0, x0 + SQUARE + 1, y0 + SQUARE, edge);
                    float run = ((now + i * 53L) % 360L) / 360f;
                    int out = Math.round(h + 1 + run * 3);
                    int dot = SpeedLines.argb(sp * (1f - run), HudStyle.CHAKRA_LIGHT);
                    int[][] dirs = {{1, -1}, {-1, -1}, {1, 1}, {-1, 1}};
                    for (int[] dxy : dirs) g.fill(cx + dxy[0] * out, cy + dxy[1] * out, cx + dxy[0] * out + 1, cy + dxy[1] * out + 1, dot);
                }
                if (refused > 0.02f && s == net.chakrajutsu.jutsu.HandSeal.TIGER) g.fill(x0, y0, x0 + SQUARE, y0 + SQUARE, SpeedLines.argb(Math.min(1f, refused), HudStyle.RED));
                if (s == net.chakrajutsu.jutsu.HandSeal.BIRD && now > 0 && now - birdRefusedAt < HudStyle.REFUSE_MS) // Птице не хватает на рывок к врагу
                    g.fill(x0, y0, x0 + SQUARE, y0 + SQUARE, SpeedLines.argb((now - birdRefusedAt) / 75 % 2 == 0 ? 0.9f : 0.3f, HudStyle.RED));
                if (dodge && s == net.chakrajutsu.jutsu.HandSeal.SNAKE) g.fill(x0, y0 + SQUARE + 1, x0 + SQUARE, y0 + SQUARE + 2, SpeedLines.argb(0.85f, HudStyle.CHAKRA_LIGHT));
            }
        }
        if (now > 0) for (int i = 0; i < 12; i++) { // вспышки сложенных печатей поверх всех точек
            float[] at = net.chakrajutsu.chakra.StancePoints.AT[i];
            int cy = oy + Math.round((2f - at[1]) * PER_BLOCK), dx = Math.round(at[0] * PER_BLOCK);
            for (int side : dx == 0 ? new int[]{0} : new int[]{-1, 1})
                SchemeBlink.draw(g::fill, ox + SCH_W / 2 + side * dx - (side < 0 ? 1 : 0), cy, i == net.chakrajutsu.jutsu.HandSeal.OX.ordinal(), (now - sealedAt[i]) / 1000.0);
        }
    }
    private static void draw(GuiGraphics g, ResourceLocation tex, int x, int y, float alpha, boolean light) {
        HudStyle.image(g, tex, x, y, SIZE, SIZE, alpha, light);
    }

    private ChakraHud() {}
}
