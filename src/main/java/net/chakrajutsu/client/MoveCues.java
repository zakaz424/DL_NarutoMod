package net.chakrajutsu.client;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * 0.9.1.9: значки движений у прицела — что сработает, если нажать клавишу прямо сейчас (автор 27.12, «как в дедлоке»).
 * Отвечает теми же проверками, что и сами движения (ClientMovement.springTarget, grabHint, wallJumpReady, slideReady, rollWindow, подсветка
 * прыжка к прицелу, Rhythm.prey), а не их копией, чтобы не разошлись. Рывкам значки не нужны — у них кресты, отскоку в темпе — виньетка.
 * Справа от прицела, по строке на движение: значок 12×12 (с контуром, без дробного масштаба) и бледное имя клавиши рядом; эти строки
 * заменяют прежнюю подпись Shift (ShiftHint), двух подписей разом нет. Картинки — textures/gui/move (художник); нет картинки — бледная рамка.
 * Считается, только когда подсказки включены (по умолчанию включены, выключатель в «Экране»): выключены — тик ничего не стоит.
 */
public final class MoveCues {
    private MoveCues() {
    }

    /** Движение и его картинка (textures/gui/move/<icon>.png). */
    public enum Cue {
        /** Прыжок в воздухе рядом с противником — оттолкнуться от него. */
        SPRING("move_mob"),
        /** Shift в воздухе — зацеп за стену или уступ, подтягивание. */
        GRAB("move_pull"),
        /** Shift + прыжок с земли — плавный прыжок на чакре или прыжок к подсвеченному месту (Змея). */
        AIM_JUMP("move_jump"),
        /** Ctrl + прыжок с земли — рывок (0.9.1.10). */
        DASH("move_dash"),
        /** Прыжок на стене или потолке — оттолкнуться от неё. */
        WALL_JUMP("move_wall"),
        /** Shift на бегу — подкат. */
        SLIDE("move_slide"),
        /** Shift перед самым приземлением — перекат. */
        ROLL("move_roll"),
        /** ЛКМ по подсвеченному противнику — удар с налёта. */
        STRIKE("move_strike");

        public final String icon;

        Cue(String icon) {
            this.icon = icon;
        }

        public KeyMapping[] keys() {
            Options o = Minecraft.getInstance().options;
            return switch (this) {
                case SPRING, WALL_JUMP -> new KeyMapping[] {o.keyJump};
                case GRAB, SLIDE, ROLL -> new KeyMapping[] {o.keyShift};
                case AIM_JUMP -> new KeyMapping[] {o.keyShift, o.keyJump};
                case DASH -> new KeyMapping[] {o.keySprint, o.keyJump};
                case STRIKE -> new KeyMapping[] {o.keyAttack};
            };
        }

        public ResourceLocation texture() {
            return ChakraJutsuMod.id("textures/gui/move/" + icon + ".png");
        }
    }

    /** Значок вместе с контуром; строки идут через ROW точек. */
    /** Справа от прицела: порция чакры стоит на +12 (с меткой в 3 точки), строки начинаются за ней. */
    public static final int ICON = 12, ROW = 14, RIGHT = 17;
    /**
     * Меньше, не перерисовывая (автор 30.12): рисунок 12×12, а точка рисунка при масштабе интерфейса N занимает N−1 пикселей экрана
     * (2 → половина, 3 → две трети, 4 → три четверти; при 1 и ниже SHRINK_FROM — один к одному), угол — на целом пикселе экрана.
     */
    static int SHRINK_FROM = 2;

    /** Доля: сколько точек интерфейса занимает одна точка рисунка. */
    static float texel() {
        int n = (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale());
        return n < SHRINK_FROM || n <= 1 ? 1f : (n - 1f) / n;
    }

    /** Размер значка в точках интерфейса и ширина под него, округлённая вверх. */
    static float iconSize() {
        return ICON * texel();
    }

    static int iconSpan() {
        return (int) Math.ceil(iconSize());
    }

    /** Шаг строк: значок или клавиша, что выше, и две точки. */
    static int rowStep() {
        return Math.max(iconSpan(), (int) Math.ceil(KeyIcon.HEIGHT * texel())) + 2;
    }
    /** Значок и имя клавиши одной плотности: читаются и на снегу, и ночью, но не спорят с прицелом (0.9.1.10: прозрачнее, автор 31.12). */
    static final float ICON_ALPHA = 0.45f, KEY_ALPHA = 0.45f;

    private static final EnumSet<Cue> NOW = EnumSet.noneOf(Cue.class);
    private static final Map<Cue, Boolean> HAS_PICTURE = new EnumMap<>(Cue.class);
    /** Для проверок: считать и при выключенной подсказке. */
    static boolean force;
    public static long nanos;

    static boolean enabled() {
        return force || ClientConfig.Switch.MOVE_CUES.on();
    }

    /** Что сработает сейчас. Пусто, когда подсказки выключены. */
    public static Set<Cue> now() {
        return Collections.unmodifiableSet(NOW);
    }

    static void clear() {
        NOW.clear();
    }

    /** Раз в тик, в конце ClientMovement.onTick (после подсказки зацепа и подсветки прыжка). */
    static void update(LocalPlayer p) {
        NOW.clear();
        if (!enabled()) return;
        long t0 = System.nanoTime();
        if (ClientMovement.springTarget(p) != null && !Rhythm.ready()) NOW.add(Cue.SPRING);
        if (ClientMovement.grabHint() >= 0) NOW.add(Cue.GRAB);
        var keys = Minecraft.getInstance().options;
        if (keys.keyShift.isDown() && (aimJumpReady(p) || leapReady(p))) NOW.add(Cue.AIM_JUMP);
        if (keys.keySprint.isDown() && !keys.keyShift.isDown() && dashReady(p)) NOW.add(Cue.DASH);
        if (ClientMovement.wallJumpReady(p)) NOW.add(Cue.WALL_JUMP);
        if (ClientMovement.slideReady(p)) NOW.add(Cue.SLIDE);
        if (ClientMovement.rollWindow(p)) NOW.add(Cue.ROLL);
        // ЛКМ ударит с налёта (Rhythm.onClientTickPre): подсвеченный противник есть, не в стойке с кунаем и не в бою (там ЛКМ — удар боя).
        if (Rhythm.prey() != null && !KunaiStance.guards(p) && !Duel.active()) NOW.add(Cue.STRIKE);
        nanos += System.nanoTime() - t0;
    }

    /**
     * Shift + прыжок уйдёт к подсвеченному месту: те же условия, что в ClientMovement.onJump, а место — то, что сейчас подсвечено (AimJump.goal,
     * с 0.9.1.8 только там, куда точно попадёшь). Подсветку считают, пока зажат Shift, поэтому и подсказка — пока он зажат.
     */
    /** С земли или воды, не на стене: прыжок (ClientMovement.onJump) приходит только оттуда. */
    private static boolean jumpsFromGround(LocalPlayer p) {
        return (p.onGround() || ClientMovement.onWater()) && ClientMovement.wallSide() < 0;
    }

    /** Shift + прыжок без подсвеченного места — плавный прыжок на чакре (ClientMovement.onJump, ветка up: leap). */
    private static boolean leapReady(LocalPlayer p) {
        return jumpsFromGround(p) && !StanceMove.horseOnly() && ClientMovement.part() >= net.chakrajutsu.chakra.Limbs.BOOST_MIN;
    }

    /** Ctrl + прыжок — рывок: те же условия, что в ClientMovement.onJump (dashReady; одна Лошадь — свой прыжок). */
    private static boolean dashReady(LocalPlayer p) {
        return jumpsFromGround(p) && ClientMovement.dashReady(p);
    }

    private static boolean aimJumpReady(LocalPlayer p) {
        return (p.onGround() || ClientMovement.onWater()) && ClientMovement.wallSide() < 0 && !ClientState.legacyKeys
                && StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.SNAKE) && ClientMovement.snakeLegs() >= net.chakrajutsu.chakra.Limbs.BOOST_MIN && AimJump.goal() != null;
    }

    /** Подсказки у прицела рисует MoveCues, а не ShiftHint: строки идут в одном столбце, не налезая друг на друга. */
    static boolean owns() {
        return ClientConfig.Switch.MOVE_CUES.on();
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!owns() || mc.options.hideGui || ClientState.hudOff || mc.player == null || mc.screen != null) return;
        int span = iconSpan(), x = g.guiWidth() / 2 + RIGHT, y = g.guiHeight() / 2 - span / 2;
        for (Cue c : NOW) {
            row(g, c, x, y);
            if (c == Cue.GRAB) ShiftHint.corner(g, mc.player, x + rowWidth(c) + 4, y + (span - 7) / 2, KEY_ALPHA);
            y += rowStep();
        }
        // На стене Shift + ПКМ по её блоку — зацеп (прежняя подсказка ShiftHint), строкой под значками.
        if (ClientConfig.Switch.SHIFT_HINT.on() && ClientMovement.wallGrabTarget(mc.player) != null) ShiftHint.wallRow(g, mc.player, x + span + 3, y + (span - KeyIcon.HEIGHT) / 2, KEY_ALPHA);
    }

    /** Одна строка: значок и клавиши справа от него. */
    static void row(GuiGraphics g, Cue c, int x, int y) {
        icon(g, c, x, y, ICON_ALPHA);
        int span = iconSpan(), kx = x + span + 3, ky = y + (span - KeyIcon.HEIGHT) / 2;
        KeyMapping[] keys = c.keys();
        for (int i = 0; i < keys.length; i++) {
            if (i > 0) { // «Shift + Space»
                text(g, "+", kx, ky);
                kx += Minecraft.getInstance().font.width("+") + 3;
            }
            key(g, keys[i], kx, ky);
            kx += keyWidth(keys[i]) + 3;
        }
    }

    /** Имя клавиши с тенью в точку: бледное, но на снегу не пропадает (белое на белом без тени не прочесть). */
    static void key(GuiGraphics g, KeyMapping k, int x, int y) {
        if (KeyIcon.mouse(k)) {
            // Значок мыши уменьшается так же, как значок движения: по середине строки.
            float t = texel(), h = KeyIcon.HEIGHT * t;
            g.pose().pushPose();
            g.pose().translate(x, snap(y + (KeyIcon.HEIGHT - h) / 2f), 0f);
            g.pose().scale(t, t, 1f);
            KeyIcon.quiet(g, k, 0, 0, KEY_ALPHA);
            g.pose().popPose();
        } else text(g, KeyIcon.label(k), x, y);
    }

    /** Бледная подпись с тенью в точку, как KeyIcon.quiet. */
    private static void text(GuiGraphics g, String s, int x, int y) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, s, x + 1, y + 3, SpeedLines.argb(KEY_ALPHA * 0.7f, 0x0A0E14), false);
        g.drawString(font, s, x, y + 2, SpeedLines.argb(KEY_ALPHA, 0xD8E8F4), false);
    }

    static int rowWidth(Cue c) {
        int w = iconSpan();
        KeyMapping[] keys = c.keys();
        for (int i = 0; i < keys.length; i++) w += 3 + keyWidth(keys[i]) + (i > 0 ? Minecraft.getInstance().font.width("+") + 3 : 0);
        return w;
    }

    /** Ширина клавиши в строке: значок мыши уменьшен вместе со значком движения. */
    static int keyWidth(KeyMapping k) {
        return KeyIcon.mouse(k) ? (int) Math.ceil(KeyIcon.quietWidth(k) * texel()) : KeyIcon.quietWidth(k);
    }

    /** Координата интерфейса на ближайшем целом пикселе экрана. */
    static float snap(float v) {
        double n = Minecraft.getInstance().getWindow().getGuiScale();
        return (float) (Math.round(v * n) / n);
    }

    /** Картинка 12×12, точка рисунка — целое число пикселей экрана (texel); пока её нет — бледная рамка того же размера. */
    static void icon(GuiGraphics g, Cue c, int x, int y, float alpha) {
        float s = iconSize();
        if (HAS_PICTURE.computeIfAbsent(c, k -> Minecraft.getInstance().getResourceManager().getResource(k.texture()).isPresent())) {
            HudStyle.image(g, c.texture(), snap(x), snap(y), s, s, alpha, false);
            g.flush();
            return;
        }
        int col = SpeedLines.argb(alpha * 0.5f, 0xD8E8F4), e = iconSpan();
        g.fill(x, y, x + e, y + 1, col);
        g.fill(x, y + e - 1, x + e, y + e, col);
        g.fill(x, y + 1, x + 1, y + e - 1, col);
        g.fill(x + e - 1, y + 1, x + e, y + e - 1, col);
    }

}