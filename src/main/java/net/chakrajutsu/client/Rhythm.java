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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.Limbs;
import org.joml.Matrix4f;

/**
 * Ритм. Разгон: прыжки и рывки на чакре подряд (Shift+прыжок, Ctrl+прыжок, R в воздухе) складываются — второй на 120%
 * скорости, третий на 130% и дальше понемногу; падает персонаж во столько же раз быстрее. Темп включает не счёт, а
 * скорость при приземлении: разогнался рывками, бросился вниз рывком или просто быстро упал. В темпе перед приземлением
 * (или когда коснулся стены или потолка) открывается окно, и ЛКМ в нём останавливает персонажа на треть секунды (ловит
 * концентрацию, игрок выбирает, куда дальше), после чего он отскакивает без чакры с 95% прошлой скорости.
 * Зажаты R, Ctrl, прыжок и движение — игрок хочет рывок на чакре: окна нет, разгон продолжается. Отпустил R — ловит
 * темп, и в окне прыжок с рывком не срабатывают. С одной R (без Ctrl+прыжка) отскок идёт на чакре, не слабее прошлого.
 */
public final class Rhythm {
    static final double KEEP = 0.95;
    /** Разгон: скорость каждого следующего прыжка или рывка на чакре подряд; дальше последнего не растёт. */
    private static final double[] STACK = {1.0, 1.2, 1.3, 1.35, 1.38, 1.4};
    /** Предел длины рывка (блоки) и скорости (блоков в тик). */
    private static final double MAX_DISTANCE = 25, MAX_SPEED = 4.2;
    /** Темп: с такой скоростью (блоков в тик) летит рывок или ударился о землю. Отскок короче MIN_DISTANCE — разгон иссяк. */
    private static final double TEMPO_SPEED = 2.4, TEMPO_IMPACT = 2.0;
    private static final double MIN_DISTANCE = 4.5;
    /** Набрал скорость падением или рывком вниз: за сколько тиков пролетит отскок, который из неё получится. */
    private static final int IMPACT_TICKS = 5;
    /** Окно (тики): за сколько до приземления открывается и сколько держится после него. */
    private static final int BEFORE = 5, AFTER = 3;
    /** До земли окно открыть не успели (цель, рывок вниз, стена) — на опоре оно держится столько же целиком. */
    private static final int AFTER_LATE = BEFORE + AFTER;
    /** До стены и потолка окно открывается только вплотную: отскакивают от опоры, а не от воздуха. */
    private static final int BEFORE_WALL = 2;
    /** Ловкость от чуунина: сошёл с края блока — ЛКМ ещё ловится столько тиков, даже если окно на земле уже закрылось. */
    private static final int COYOTE = 3;
    /** Сколько тиков персонаж висит перед отскоком, выбирая направление. */
    private static final int FOCUS = 6;
    /** Сколько тиков на земле разгон ещё не потерян. */
    private static final int GAP = 12;
    /** На сколько тиков вперёд считается приземление: дуги видны чуть раньше окна. */
    private static final int LEAD = 16;

    /** Который по счёту прыжок или рывок подряд (0 — разгона нет); длина последнего рывка (0 — были только прыжки) и за сколько тиков. */
    private static int combo;
    private static double distance;
    private static int ticks = IMPACT_TICKS;
    private static int groundTicks, focus, cling;
    private static boolean tempo, landed, window, sprinting, aimed, late, dive, lapsed;
    /** Сколько тиков назад сошёл с края (0 — не сходил). */
    private static int offEdge;
    /** Сколько тиков до опоры (прогноз), −1 — не скоро; её нормаль и скорость, с которой о неё ударится. */
    private static int landing = -1;
    private static Vec3 landingNormal = UP();
    private static double landingSpeed;
    /** От чего отталкивается отскок: нормаль стены или потолка, null — земля. */
    private static Vec3 surface;
    /** Пролетает в темпе мимо стены: столько тиков (0,7 с) от неё ещё можно оттолкнуться; не нажал — летит дальше как летел. */
    private static final int PASS_TICKS = 14;
    private static int pass, passAway;
    private static Vec3 passNormal = UP();
    /** От этой стены уже оттолкнулся или её пропустил: окно откроется снова, когда она останется позади. */
    private static boolean passed;
    /** Пробел, зажатый в окне, не прыгает, пока его не отпустят (окно могло уже закрыться). */
    private static boolean jumpLatch;
    /** ЛКМ сделала отскок: пока её не отпустят, она не бьёт и не копает. */
    private static boolean swallow;
    private static long hopAt;
    private static float shownVignette, shownLead, shownSide;
    /** В воздухе, и скорости хватит на отскок при приземлении: дуги стоят разведёнными с самого взлёта. */
    private static boolean enough;
    /** Просвет неподвижных дуг; ближе чем за ~8 тиков до опоры они начинают сходиться. */
    private static final float STILL_GAP = 48f;
    /** Непрозрачность дуг: неподвижных, сходящихся у земли и белых, когда можно жать. */
    private static final float ARC_STILL = 0.28f, ARC_CLOSING = 0.4f, ARC_WINDOW = 0.6f;

    private static Vec3 UP() {
        return new Vec3(0, 1, 0);
    }

    /** Ещё один прыжок или рывок на чакре подряд. Возвращает, во сколько раз он быстрее обычного. */
    static double chain() {
        combo++;
        groundTicks = focus = cling = pass = 0;
        passed = false;
        landed = window = aimed = late = dive = lapsed = false;
        offEdge = 0;
        landing = -1;
        return pace();
    }

    /** Разгон сейчас: во столько раз быстрее прыжок, рывок и падение. */
    static double pace() {
        return combo == 0 ? 1.0 : STACK[Math.min(combo, STACK.length) - 1];
    }

    /** Длина рывка на чакре с учётом разгона: не короче прошлого, даже если чакры в ногах меньше. */
    static double ramp(double natural) {
        double last = distance, before = pace(), now = chain();
        double d = last > 0 ? Math.max(natural * now, last * now / before) : natural * now;
        return Math.min(Math.max(natural, MAX_DISTANCE), d);
    }

    /** За сколько тиков пролетает рывок длины d из ramp: скорость не ниже прошлой, но не выше предела. */
    static int rampTicks(double d, int natural) {
        int t = natural;
        if (combo > 1 && distance > 0) t = Math.min(t, (int) Math.floor(d / (distance / ticks) + 1.0E-6));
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
        if (dist / dashTicks >= TEMPO_SPEED) tempo = true;
        passed = surface != null;
        groundTicks = focus = cling = pass = passAway = 0;
        landed = window = aimed = late = dive = lapsed = false;
        offEdge = 0;
        landing = -1;
        surface = null;
    }

    /** То же для полёта точно на цель: скорость разгона сохраняется, путь задаёт AimJump. */
    static void startAimed(double dist, int dashTicks) {
        start(dist, dashTicks);
        aimed = true;
    }

    /** Рывок вниз: набранное раньше не теряется, а темп даст скорость удара о землю. Клавиши движения не нужны. */
    static void startDive() {
        dive = true;
    }

    /** Длина и скорость следующего бесплатного отскока — для подсветки цели. */
    static double nextDistance() {
        return distance * KEEP;
    }

    static double nextSpeed() {
        return ticks > 0 ? distance * KEEP / ticks : 0;
    }

    private static int after() {
        return late ? AFTER_LATE : AFTER;
    }

    static void stop() {
        distance = 0;
        combo = focus = cling = pass = 0;
        tempo = landed = window = late = dive = lapsed = false;
        offEdge = 0;
        landing = -1;
        surface = null;
    }

    static void reset() {
        stop();
        enough = false;
        jumpLatch = swallow = false;
    }

    /** Стена или потолок, от которых оттолкнёт ЛКМ (нормаль): коснулся их в полёте или упирается в стену, стоя на земле. Иначе null. */
    static Vec3 surface(LocalPlayer p) {
        return surface != null ? surface : ClientMovement.against(p);
    }

    /** Идёт темп: скорость набрана. */
    static boolean tempo() {
        return tempo;
    }

    /** Висит перед отскоком. */
    static boolean focusing() {
        return focus > 0;
    }

    /** Коснулся в темпе стены или потолка и держится на них, пока открыто окно. */
    static boolean clinging() {
        return cling > 0;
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

    /** speed — с какой скоростью летел перед этим тиком; touch — нормаль стены или потолка, которых коснулся, или null. */
    static void tick(LocalPlayer p, boolean grounded, boolean held, boolean dashing, double speed, Vec3 touch) {
        step(p, grounded, held, dashing, speed, touch);
        passBy(p, grounded, held);
        enough = !grounded && !held && !p.isInWater() && !p.isInLava() && !p.isFallFlying() && focus == 0
                && (tempo ? distance * KEEP >= MIN_DISTANCE : (!dashing || dive) && ClientMovement.fallsFast(p, TEMPO_IMPACT));
    }

    /** Окно отскока от стены, мимо которой пролетает: ничего не тормозит и само проходит. */
    private static void passBy(LocalPlayer p, boolean grounded, boolean held) {
        if (grounded || held || !tempo || window || focus > 0 || cling > 0 || distance * KEEP < MIN_DISTANCE) {
            pass = 0;
            if (grounded || held) passed = false;
            return;
        }
        Vec3 wall = ClientMovement.passing(p);
        if (pass > 0) {
            pass--;
            return;
        }
        if (wall == null) {
            if (++passAway > 2) passed = false;
            return;
        }
        passAway = 0;
        if (passed) return;
        passed = true;
        pass = PASS_TICKS;
        passNormal = wall;
        p.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.25f, 1.2f);
    }

    private static void step(LocalPlayer p, boolean grounded, boolean held, boolean dashing, double speed, Vec3 touch) {
        var options = Minecraft.getInstance().options;
        if (!options.keyAttack.isDown()) swallow = false;
        if (!holding() && !options.keyJump.isDown()) jumpLatch = false;
        if (held || p.isInWater() || p.isInLava() || p.isFallFlying() || ClientState.horror) {
            stop();
            return;
        }
        if (focus > 0) {
            if (--focus == 0) {
                if (sprinting) p.setSprinting(true);
                hopAt = Util.getMillis();
                ClientMovement.hop(p, distance * KEEP, ticks, distance, surface(p));
            }
            return;
        }
        if (grounded) cling = 0;
        if (cling > 0) {
            if (--cling == 0) stop(); // не оттолкнулся — падает
            return;
        }
        if (!grounded && touch != null && tempo && (dashing || !landed)) {
            open(p);
            if (window) {
                surface = touch;
                cling = AFTER_LATE;
                return;
            }
        }
        // Только что сошёл с края: задел его боком — темп ещё жив.
        boolean slipped = landed && !grounded && offEdge < COYOTE && ClientMovement.sureFooted();
        if (combo > 0 && !slipped && !grounded && p.horizontalCollision && !p.minorHorizontalCollision) {
            stop();
            return;
        }
        if (dashing) return;
        boolean dash = wantsDash();
        if (dash) window = jumpLatch = false;
        if (!grounded) {
            if (landed) {
                offEdge++;
                if (ClientMovement.sureFooted() && p.getDeltaMovement().y <= 0) {
                    if (offEdge == 1 && lapsed && !dash) {
                        tempo = true;
                        open(p);
                    } else if (offEdge > COYOTE && lapsed) {
                        window = tempo = lapsed = false;
                    }
                }
                if (offEdge > COYOTE) landed = late = false; // летит дальше: приземление будет новым
            }
            landing = p.getDeltaMovement().lengthSqr() > 0.01 && (p.getDeltaMovement().y < 0.15 || tempo) ? predict(p) : -1;
            if (landing > 0 && landing <= BEFORE && landingNormal.y > 0.5 && landingSpeed >= TEMPO_IMPACT && (moving() || dive)) gain(landingSpeed);
            boolean ground = landingNormal.y > 0.5;
            if (tempo && !dash && landing > 0 && landing <= (ground ? BEFORE : BEFORE_WALL)) {
                open(p);
                if (window) surface = ground ? null : landingNormal;
            }
            return;
        }
        landing = -1;
        if (!landed) {
            landed = true;
            groundTicks = offEdge = 0;
            surface = null;
            if (speed >= TEMPO_IMPACT && (moving() || dive)) gain(speed);
            if (combo == 0) return;
            if (!moving() && !dive) tempo = window = false; // остановился: темпа нет, но прыжки на месте ещё складываются
            late = !window;
            if (tempo && !dash) open(p);
        }
        if (combo == 0) return;
        offEdge = 0;
        groundTicks++;
        if (groundTicks > after() + (ClientMovement.edgeHeld() ? COYOTE : 0)) {
            lapsed |= tempo;
            window = tempo = false; // опоздал; разгон ещё можно подхватить рывком
        }
        if (groundTicks > (aimed ? GAP + AimJump.REST : GAP)) { // пауза после прыжка на цель разгон не сбивает
            stop();
            landed = true;
        }
    }

    /** Скорости при приземлении хватает для темпа, как бы её ни набрали. */
    private static void gain(double speed) {
        if (combo == 0) combo = 1;
        tempo = true;
        if (speed * IMPACT_TICKS > distance && (distance <= 0 || speed > distance / ticks)) {
            ticks = IMPACT_TICKS;
            distance = Math.min(MAX_DISTANCE, Math.min(MAX_SPEED, speed) * IMPACT_TICKS);
        }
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

    /** Прогноз: через сколько тиков персонаж коснётся опоры (земли, воды, по которой можно идти, стены или потолка). */
    private static int predict(LocalPlayer p) {
        Vec3 pos = p.position(), v = p.getDeltaMovement();
        for (int i = 1; i <= LEAD; i++) {
            Vec3 next = pos.add(v);
            BlockHitResult hit = p.level().clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER,
                    p.isInWater() ? ClipContext.Fluid.NONE : ClipContext.Fluid.ANY, p));
            if (hit.getType() != HitResult.Type.MISS) {
                landingNormal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                landingSpeed = v.length();
                return i;
            }
            pos = next;
            v = new Vec3(v.x, (v.y - p.getGravity() * 0.6 * pace()) * Limbs.DRAG, v.z);
        }
        return -1;
    }
    /** Окно открыто и ЛКМ сейчас — отскок, а не удар. */
    static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        return (window && (moving() || dive || cling > 0) || pass > 0) && focus == 0 && mc.screen == null && !SealWheel.active() && !ClientState.handFocusing
                && !ClientState.sustaining && !ClientState.faint && !Lotus.active();
    }

    /** Нажатие ЛКМ: в окне — отскок. Вызывается до ванильной обработки клавиш. */
    static void onClientTickPre(Minecraft mc) {
        if (mc.player == null || !ready()) return;
        KeyMapping attack = mc.options.keyAttack;
        if (!attack.consumeClick()) return;
        while (attack.consumeClick()) { }
        swallow = attack.isDown();
        if (!window) surface = passNormal; // окна у земли нет — отталкивается от стены, мимо которой летит
        window = false;
        pass = 0;
        focus = FOCUS;
        cling = 0;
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
        boolean can = ready(), open = can && window, side = can && !window, hang = focus > 0;
        float part = delta.getGameTimeDeltaPartialTick(false);
        // Окно: виньетка вспыхивает сразу и сжимается к краю, пока время уходит. Концентрация: густеет до вылета.
        float ahead = landed || cling > 0 ? 0f : Math.max(0f, Math.min(BEFORE, landing < 0 ? BEFORE : landing - part));
        float left = open ? cling > 0 ? (cling - part) / AFTER_LATE : Math.max(0f, (ahead + after() - (landed ? groundTicks + part : 0f)) / (BEFORE + AFTER)) : 0f;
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
        // Пролетает мимо стены: светится только край экрана с её стороны и белеет одна дуга, пока ещё можно оттолкнуться.
        double yaw = Math.toRadians(mc.player.getYRot());
        boolean right = passNormal.x * Math.cos(yaw) + passNormal.z * Math.sin(yaw) > 0;
        shownSide += ((side ? 0.35f + 0.5f * (pass - part) / PASS_TICKS : 0f) - shownSide) * (side ? 0.5f : 0.3f);
        if (shownSide > 0.02f) {
            int band = (int) (w * (0.06f + 0.12f * shownSide)), edge = SpeedLines.argb(0.15f + 0.45f * shownSide, 0x58B4FF), clear = SpeedLines.argb(0f, 0x58B4FF);
            VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
            if (right) InfuseMarkers.quad(vc, m, w - band, 0, w, 0, w, h, w - band, h, clear, edge, edge, clear);
            else InfuseMarkers.quad(vc, m, 0, 0, band, 0, band, h, 0, h, edge, clear, clear, edge);
            g.flush();
        }
        // Дуги: голубые неподвижные — скорости хватит на отскок, у земли сходятся; белые — можно жать; сомкнулись у прицела — земля.
        boolean lead = enough && !open && !hang && mc.screen == null && !SealWheel.active();
        float hop = (Util.getMillis() - hopAt) / 220f;
        float target = open || hang ? ARC_WINDOW : lead ? landing > 0 && still(part, 1f) < STILL_GAP ? ARC_CLOSING : ARC_STILL : 0f;
        shownLead += (target - shownLead) * 0.35f;
        if (shownLead > 0.03f || hop < 1f) {
            float gap = hang ? 7f : open ? 9f + 24f * ahead / BEFORE : lead ? still(part, hop)
                    : 7f + 22f * Math.min(1f, hop);
            float a = hop < 1f && !open && !lead && !hang ? (1f - hop) * ARC_WINDOW : shownLead;
            int color = SpeedLines.argb(a, open || hang ? 0xFFFFFF : 0x9FD8FF), shade = SpeedLines.argb(a * 0.6f, 0x0A1830);
            int skip = side ? right ? 0 : 1 : -1;
            arc(g, m, w / 2f, h / 2f, gap, 3.2f, shade, skip);
            arc(g, m, w / 2f, h / 2f, gap + 0.8f, 1.6f, color, skip);
        }
        if (side) {
            float gap = 14f + 20f * (pass - part) / PASS_TICKS;
            arc(g, m, w / 2f, h / 2f, gap, 3.2f, SpeedLines.argb(ARC_WINDOW * 0.6f, 0x0A1830), right ? 1 : 0);
            arc(g, m, w / 2f, h / 2f, gap + 0.8f, 1.6f, SpeedLines.argb(ARC_WINDOW, 0xFFFFFF), right ? 1 : 0);
        }
    }

    /** Просвет дуг до окна: после отскока расходятся от прицела, стоят и у самой опоры идут обратно. */
    private static float still(float part, float hop) {
        float gap = landing > 0 ? Math.min(STILL_GAP, 9f + 24f * Math.max(0f, landing - part) / BEFORE) : STILL_GAP;
        return 7f + (gap - 7f) * Math.min(1f, hop);
    }

    /** Две дуги справа (0) и слева (1) от прицела; skip — которую не рисовать, −1 — обе. */
    private static void arc(GuiGraphics g, Matrix4f m, float cx, float cy, float r, float thick, int color, int skip) {
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        int n = 8;
        for (int side = 0; side < 2; side++) {
            if (side == skip) continue;
            for (int i = 0; i < n; i++) {
                double a0 = side * Math.PI - 0.6 + 1.2 * i / n, a1 = side * Math.PI - 0.6 + 1.2 * (i + 1) / n;
                SealWheel.band(vc, m, cx, cy, r, r, a0, a1, 1f, 1f + thick / r, color, color);
            }
        }
        g.flush();
    }

    private Rhythm() {}
}