package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.Limbs;
import org.joml.Matrix4f;

/**
 * Ритм: разогнался рывком или прыжком с быстрого бега — сразу после приземления ЛКМ отскакивает дальше без чакры,
 * сохраняя 95% скорости. С зажатой R отскок идёт на чакре ног и не слабее прошлого. Остановился, врезался
 * или опоздал — ритм сбит. Окно видно: перед землёй к прицелу сходятся две дуги, в окно по краям экрана — виньетка.
 */
public final class Rhythm {
    static final double KEEP = 0.95;
    /** Окно после приземления (тики) и с какого разгона (блоков за прыжок) ритма уже нет. */
    private static final int WINDOW = 8;
    private static final double MIN_DISTANCE = 3.5;
    /** Быстрее обычного спринта (0,28 блока/тик) — с такого бега прыжок начинает ритм. */
    private static final double RUN_SPEED = 0.34;
    /** За сколько тиков до земли показывать сходящиеся дуги. */
    private static final int LEAD = 12;

    private static double distance;
    private static int ticks, airTicks, groundTicks, window;
    /** Сколько тиков до земли (прогноз), −1 — не скоро. */
    private static int landing = -1;
    /** ЛКМ сделала отскок: пока её не отпустят, она не бьёт и не копает. */
    private static boolean swallow;
    private static long hopAt;
    private static float shownVignette, shownLead;

    /** Рывок или отскок: с этой длины и длительности считается следующий. */
    static void start(double dist, int dashTicks) {
        distance = dist;
        ticks = dashTicks;
        airTicks = groundTicks = window = 0;
        landing = -1;
    }

    static void stop() {
        distance = 0;
        window = 0;
        landing = -1;
    }

    /** Обычный прыжок с быстрого бега тоже задаёт ритм: прыжок примерно на 11 тиков полёта. */
    static void onPlainJump(LocalPlayer p) {
        double v = p.getDeltaMovement().horizontalDistance();
        if (!p.isSprinting() || v < RUN_SPEED) {
            stop();
            return;
        }
        double dist = Math.min(9, v * 11);
        start(dist, Limbs.dashTicksFor(dist));
    }

    static void tick(LocalPlayer p, boolean grounded, boolean held, boolean dashing) {
        if (!Minecraft.getInstance().options.keyAttack.isDown()) swallow = false;
        if (distance <= 0) return;
        boolean hit = p.horizontalCollision && !p.minorHorizontalCollision && !grounded;
        if (held || hit || p.isInWater() || p.isInLava() || p.isFallFlying() || ClientState.horror) {
            stop();
            return;
        }
        if (!grounded) {
            airTicks++;
            groundTicks = window = 0;
            landing = p.getDeltaMovement().y < 0.15 && !dashing ? predict(p) : -1;
            return;
        }
        landing = -1;
        if (dashing) return;
        groundTicks++;
        if (airTicks >= 2) {
            airTicks = 0;
            if (distance * KEEP < MIN_DISTANCE || !moving()) {
                stop(); // разгон иссяк или игрок остановился
                return;
            }
            window = WINDOW;
            p.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.35f, 1.5f);
        } else if (window > 0) {
            if (--window == 0) stop();
        } else if (groundTicks > 4) {
            stop();
        }
    }

    private static boolean moving() {
        return ClientMovement.inputForward() != 0 || ClientMovement.inputStrafe() != 0;
    }

    /** Прогноз: через сколько тиков ступни коснутся земли (или воды, по которой можно идти). */
    private static int predict(LocalPlayer p) {
        Vec3 pos = p.position(), v = p.getDeltaMovement();
        for (int i = 1; i <= LEAD; i++) {
            Vec3 next = pos.add(v);
            HitResult hit = p.level().clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER,
                    p.isInWater() ? ClipContext.Fluid.NONE : ClipContext.Fluid.ANY, p));
            if (hit.getType() != HitResult.Type.MISS) return i;
            pos = next;
            v = new Vec3(v.x, (v.y - p.getGravity() * 0.8) * Limbs.DRAG, v.z);
        }
        return -1;
    }

    /** Окно открыто и ЛКМ сейчас — отскок, а не удар. */
    static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        return window > 0 && moving() && mc.screen == null && !SealWheel.active() && !ClientState.handFocusing
                && !ClientState.sustaining && !ClientState.faint && !Lotus.active();
    }

    /** Нажатие ЛКМ: в окне — отскок. Вызывается до ванильной обработки клавиш. */
    static void onClientTickPre(Minecraft mc) {
        if (mc.player == null || !ready()) return;
        KeyMapping attack = mc.options.keyAttack;
        if (!attack.consumeClick()) return;
        while (attack.consumeClick()) { }
        swallow = attack.isDown();
        window = 0;
        hopAt = Util.getMillis();
        ClientMovement.hop(mc.player, distance * KEEP, ticks, distance);
    }

    static boolean swallowing() {
        return swallow;
    }

    /** Виньетка в окно нажатия и сходящиеся к прицелу дуги перед приземлением. */
    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        boolean open = ready();
        float part = delta.getGameTimeDeltaPartialTick(false);
        // Окно: виньетка вспыхивает сразу и сжимается к краю, пока время уходит.
        float left = open ? Math.max(0f, (window - part) / WINDOW) : 0f;
        float want = open ? 0.35f + 0.65f * left : 0f;
        shownVignette = want > shownVignette ? want : shownVignette + (want - shownVignette) * 0.25f;
        int w = g.guiWidth(), h = g.guiHeight();
        Matrix4f m = g.pose().last().pose();
        if (shownVignette > 0.02f) {
            int band = (int) (Math.min(w, h) * (0.10f + 0.20f * shownVignette));
            int edge = SpeedLines.argb(0.30f + 0.45f * shownVignette, 0x58B4FF), clear = SpeedLines.argb(0f, 0x58B4FF);
            VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
            InfuseMarkers.quad(vc, m, 0, 0, w, 0, w, band, 0, band, edge, edge, clear, clear);
            InfuseMarkers.quad(vc, m, 0, h - band, w, h - band, w, h, 0, h, clear, clear, edge, edge);
            InfuseMarkers.quad(vc, m, 0, 0, band, 0, band, h, 0, h, edge, clear, clear, edge);
            InfuseMarkers.quad(vc, m, w - band, 0, w, 0, w, h, w - band, h, clear, edge, edge, clear);
            g.flush();
        }
        // Дуги: чем ближе земля, тем ближе к прицелу; сомкнулись — жми.
        boolean lead = landing > 0 && distance * KEEP >= MIN_DISTANCE && moving() && !SealWheel.active();
        float hop = (Util.getMillis() - hopAt) / 220f;
        float target = open ? 1f : lead ? 0.75f : 0f;
        shownLead += (target - shownLead) * 0.35f;
        if (shownLead > 0.03f || hop < 1f) {
            float gap = open ? 9f : lead ? 9f + 34f * Math.max(0f, landing - part) / LEAD : 9f + 20f * Math.min(1f, hop);
            float a = hop < 1f && !open && !lead ? 1f - hop : shownLead;
            int color = SpeedLines.argb(a, open ? 0xFFFFFF : 0x9FD8FF), shade = SpeedLines.argb(a * 0.6f, 0x0A1830);
            arc(g, m, w / 2f, h / 2f, gap, 3.2f, shade);
            arc(g, m, w / 2f, h / 2f, gap + 0.8f, 1.6f, color);
        }
    }

    /** Две дуги слева и справа от прицела. */
    private static void arc(GuiGraphics g, Matrix4f m, float cx, float cy, float r, float thick, int color) {
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        int n = 8;
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < n; i++) {
                double a0 = side * Math.PI - 0.6 + 1.2 * i / n, a1 = side * Math.PI - 0.6 + 1.2 * (i + 1) / n;
                SealWheel.band(vc, m, cx, cy, r, r, a0, a1, 1f, 1f + thick / r, color, color);
            }
        }
        g.flush();
    }

    private Rhythm() {}
}