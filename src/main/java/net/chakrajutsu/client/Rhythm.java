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
 * Ритм. Разгон: рывки на чакре (Ctrl+прыжок) подряд, каждый следующий быстрее. Набрал скорость — включается темп:
 * ещё в полёте, до приземления, открывается окно, и ЛКМ в нём останавливает персонажа на треть секунды (ловит
 * концентрацию, игрок выбирает, куда дальше), после чего он отскакивает без чакры с 95% прошлой скорости.
 * Зажаты R, Ctrl, прыжок и движение — игрок хочет рывок на чакре: окна нет, разгон продолжается. Отпустил R — ловит
 * темп, и в окне прыжок с рывком не срабатывают. С одной R (без Ctrl+прыжка) отскок идёт на чакре, не слабее прошлого.
 */
public final class Rhythm {
    static final double KEEP = 0.95;
    /** Окно (тики): за сколько до приземления открывается и сколько держится после него. */
    private static final int BEFORE = 5, AFTER = 3;
    /** Прилетел точно на цель (AimJump): окно открывается на ней и держится столько же целиком. */
    private static final int AFTER_AIMED = BEFORE + AFTER;
    /** Ловкость от чуунина: сошёл с края блока — ЛКМ ещё ловится столько тиков, даже если окно на земле уже закрылось. */
    private static final int COYOTE = 3;
    /** Сколько тиков персонаж висит перед отскоком, выбирая направление. */
    private static final int FOCUS = 6;
    /** Разгон: во сколько раз следующий рывок длиннее прошлого, предел длины (блоки) и скорости (блоков в тик). */
    private static final double GROW = 1.2, MAX_DISTANCE = 18, MAX_SPEED = 3.2;
    /** Темп включается со второго рывка подряд такой длины; отскок короче MIN_DISTANCE — разгон иссяк. */
    private static final double TEMPO_DISTANCE = 8, MIN_DISTANCE = 4.5;
    /** Сколько тиков на земле разгон ещё не потерян. */
    private static final int GAP = 12;
    /** На сколько тиков вперёд считается приземление: дуги видны чуть раньше окна. */
    private static final int LEAD = 16;

    /** Длина последнего рывка (0 — разгона нет), за сколько тиков он пролетает, который он подряд. */
    private static double distance;
    private static int ticks, combo, groundTicks, focus;
    private static boolean tempo, landed, window, sprinting, aimed, lapsed;
    /** Сколько тиков назад сошёл с края (0 — не сходил). */
    private static int offEdge;
    /** Сколько тиков до земли (прогноз), −1 — не скоро. */
    private static int landing = -1;
    /** Пробел, зажатый в окне, не прыгает, пока его не отпустят (окно могло уже закрыться). */
    private static boolean jumpLatch;
    /** ЛКМ сделала отскок: пока её не отпустят, она не бьёт и не копает. */
    private static boolean swallow;
    private static long hopAt;
    private static float shownVignette, shownLead;

    /** Длина и длительность рывка Ctrl+прыжок с учётом разгона: подряд после приземления — быстрее прошлого. */
    static double ramp(double natural) {
        if (combo == 0 || distance <= 0 || !landed) {
            stop();
            combo = 1;
            return natural;
        }
        combo++;
        double d = Math.min(Math.max(natural, MAX_DISTANCE), Math.max(natural, distance * GROW));
        tempo = d >= TEMPO_DISTANCE;
        return d;
    }

    /** За сколько тиков пролетает рывок длины d из ramp: скорость не ниже прошлой, но не выше предела. */
    static int rampTicks(double d, int natural) {
        int t = natural;
        if (combo > 1) t = Math.min(t, (int) Math.floor(d / (distance / ticks * 1.1)));
        return Math.max(Math.max(3, t), (int) Math.ceil(d / MAX_SPEED));
    }

    static boolean chained() {
        return combo > 1;
    }

    /** Рывок или отскок начался: с этой длины и длительности считается следующий. */
    static void start(double dist, int dashTicks) {
        distance = dist;
        ticks = dashTicks;
        if (combo == 0) combo = 1;
        groundTicks = focus = 0;
        landed = window = aimed = lapsed = false;
        offEdge = 0;
        landing = -1;
    }

    /** То же для полёта точно на цель: скорость разгона сохраняется, путь задаёт AimJump. */
    static void startAimed(double dist, int dashTicks) {
        start(dist, dashTicks);
        aimed = true;
    }

    /** Длина и скорость следующего бесплатного отскока — для подсветки цели. */
    static double nextDistance() {
        return distance * KEEP;
    }

    static double nextSpeed() {
        return ticks > 0 ? distance * KEEP / ticks : 0;
    }

    private static int after() {
        return aimed ? AFTER_AIMED : AFTER;
    }

    static void stop() {
        distance = 0;
        combo = focus = 0;
        tempo = landed = window = lapsed = false;
        offEdge = 0;
        landing = -1;
    }

    static void reset() {
        stop();
        jumpLatch = swallow = false;
    }

    /** Идёт темп: скорость набрана. */
    static boolean tempo() {
        return tempo;
    }

    /** Висит перед отскоком. */
    static boolean focusing() {
        return focus > 0;
    }

    /** Окно открыто или персонаж ловит концентрацию. */
    static boolean holding() {
        return window || focus > 0;
    }

    /** Сейчас ловят темп: отпущенная R не должна сбить скорость рывком в воздухе. */
    static boolean catching() {
        return holding() || tempo && landing > 0 && landing <= BEFORE;
    }

    /** Зажато всё для рывка на чакре (R, Ctrl, прыжок, движение), и чакры в ногах хватает — он важнее темпа. */
    private static boolean wantsDash() {
        var o = Minecraft.getInstance().options;
        return o.keyJump.isDown() && o.keySprint.isDown() && ClientEvents.charging() && moving() && ClientMovement.legs() >= Limbs.BOOST_MIN;
    }

    static boolean blocksJump() {
        return holding() || jumpLatch;
    }

    static void tick(LocalPlayer p, boolean grounded, boolean held, boolean dashing) {
        var options = Minecraft.getInstance().options;
        if (!options.keyAttack.isDown()) swallow = false;
        if (!holding() && !options.keyJump.isDown()) jumpLatch = false;
        if (distance <= 0) return;
        // Только что сошёл с края: задел его боком — темп ещё жив.
        boolean slipped = landed && !grounded && offEdge < COYOTE && ClientMovement.sureFooted();
        boolean hit = focus == 0 && !slipped && p.horizontalCollision && !p.minorHorizontalCollision && !grounded;
        if (held || hit || p.isInWater() || p.isInLava() || p.isFallFlying() || ClientState.horror) {
            stop();
            return;
        }
        if (focus > 0) {
            if (--focus == 0) {
                if (sprinting) p.setSprinting(true);
                hopAt = Util.getMillis();
                ClientMovement.hop(p, distance * KEEP, ticks, distance);
            }
            return;
        }
        if (dashing) return;
        boolean dash = wantsDash();
        if (dash) window = jumpLatch = false;
        if (!grounded) {
            if (landed && ClientMovement.sureFooted() && p.getDeltaMovement().y <= 0) {
                if (++offEdge == 1 && lapsed && !dash) {
                    tempo = true;
                    open(p);
                } else if (offEdge > COYOTE && lapsed) {
                    window = tempo = lapsed = false;
                }
            }
            landing = p.getDeltaMovement().y < 0.15 ? predict(p) : -1;
            if (tempo && !dash && landing > 0 && landing <= BEFORE) open(p);
            return;
        }
        landing = -1;
        if (!landed) {
            landed = true;
            groundTicks = 0;
            if (!moving()) {
                stop(); // остановился
                return;
            }
            if (tempo && !dash) open(p);
        }
        offEdge = 0;
        groundTicks++;
        if (groundTicks > after() + (ClientMovement.edgeHeld() ? COYOTE : 0)) {
            lapsed |= tempo;
            window = tempo = false; // опоздал; разгон ещё можно подхватить рывком
        }
        if (groundTicks > (aimed ? GAP + AimJump.REST : GAP)) stop(); // пауза после прыжка на цель разгон не сбивает
    }

    private static void open(LocalPlayer p) {
        if (window) return;
        if (distance * KEEP < MIN_DISTANCE) {
            tempo = false; // разгон иссяк
            return;
        }
        window = jumpLatch = true;
        p.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.35f, 1.5f);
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
            v = new Vec3(v.x, (v.y - p.getGravity() * 0.6) * Limbs.DRAG, v.z);
        }
        return -1;
    }

    /** Окно открыто и ЛКМ сейчас — отскок, а не удар. */
    static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        return window && focus == 0 && moving() && mc.screen == null && !SealWheel.active() && !ClientState.handFocusing
                && !ClientState.sustaining && !ClientState.faint && !Lotus.active();
    }

    /** Нажатие ЛКМ: в окне — отскок. Вызывается до ванильной обработки клавиш. */
    static void onClientTickPre(Minecraft mc) {
        if (mc.player == null || !ready()) return;
        KeyMapping attack = mc.options.keyAttack;
        if (!attack.consumeClick()) return;
        while (attack.consumeClick()) { }
        swallow = attack.isDown();
        window = false;
        focus = FOCUS;
        sprinting = mc.player.isSprinting() || ClientMovement.edgeHeld() && ClientMovement.inputForward() > 0;
        ClientMovement.hover(mc.player);
        mc.player.playSound(SoundEvents.BREEZE_INHALE, 0.25f, 1.6f);
    }

    static boolean swallowing() {
        return swallow;
    }

    /** Виньетка, пока можно нажать и пока персонаж висит; дуги сходятся к прицелу к моменту приземления. */
    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        boolean open = ready(), hang = focus > 0;
        float part = delta.getGameTimeDeltaPartialTick(false);
        // Окно: виньетка вспыхивает сразу и сжимается к краю, пока время уходит. Концентрация: густеет до вылета.
        float ahead = landed ? 0f : Math.max(0f, Math.min(BEFORE, landing < 0 ? BEFORE : landing - part));
        float left = open ? Math.max(0f, (ahead + after() - (landed ? groundTicks + part : 0f)) / (BEFORE + AFTER)) : 0f;
        float want = hang ? 0.6f + 0.4f * (1f - (focus - part) / FOCUS) : open ? 0.3f + 0.6f * left : 0f;
        shownVignette += (want - shownVignette) * (want > shownVignette ? 0.5f : 0.25f);
        int w = g.guiWidth(), h = g.guiHeight();
        Matrix4f m = g.pose().last().pose();
        if (shownVignette > 0.02f) {
            int band = (int) (Math.min(w, h) * (0.10f + 0.20f * shownVignette));
            int edge = SpeedLines.argb(0.20f + 0.45f * shownVignette, 0x58B4FF), clear = SpeedLines.argb(0f, 0x58B4FF);
            VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
            InfuseMarkers.quad(vc, m, 0, 0, w, 0, w, band, 0, band, edge, edge, clear, clear);
            InfuseMarkers.quad(vc, m, 0, h - band, w, h - band, w, h, 0, h, clear, clear, edge, edge);
            InfuseMarkers.quad(vc, m, 0, 0, band, 0, band, h, 0, h, edge, clear, clear, edge);
            InfuseMarkers.quad(vc, m, w - band, 0, w, 0, w, h, w - band, h, clear, edge, edge, clear);
            g.flush();
        }
        // Дуги: голубые — приготовься, белые — можно жать; сомкнулись у прицела — земля.
        boolean lead = tempo && !open && !hang && landing > 0 && moving() && !SealWheel.active();
        float hop = (Util.getMillis() - hopAt) / 220f;
        float target = open || hang ? 1f : lead ? 0.6f : 0f;
        shownLead += (target - shownLead) * 0.35f;
        if (shownLead > 0.03f || hop < 1f) {
            float gap = hang ? 7f : open ? 9f + 24f * ahead / BEFORE : lead ? 9f + 24f * Math.max(0f, landing - part) / BEFORE
                    : 7f + 22f * Math.min(1f, hop);
            float a = hop < 1f && !open && !lead && !hang ? 1f - hop : shownLead;
            int color = SpeedLines.argb(a, open || hang ? 0xFFFFFF : 0x9FD8FF), shade = SpeedLines.argb(a * 0.6f, 0x0A1830);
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