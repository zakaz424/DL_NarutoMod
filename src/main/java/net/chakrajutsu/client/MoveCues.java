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
 * заменяют прежнюю подпись Shift (ShiftHint), двух подписей разом нет. Пока картинок нет (размер не утверждён) — на их месте бледная рамка.
 * Считается, только когда подсказки включены (по умолчанию выключены): иначе тик ничего не стоит.
 */
public final class MoveCues {
    private MoveCues() {
    }

    /** Движение, его картинка (textures/gui/move/<icon>.png) и показывать ли его: последние три заложены, но автор их не подтвердил. */
    public enum Cue {
        /** Прыжок в воздухе рядом с противником — оттолкнуться от него. */
        SPRING("move_mob", true),
        /** Shift в воздухе — зацеп за стену или уступ, подтягивание. */
        GRAB("move_pull", true),
        /** Shift + прыжок с земли — прыжок к подсвеченному месту (Змея). */
        AIM_JUMP("move_jump", true),
        /** Прыжок на стене или потолке — оттолкнуться от неё. */
        WALL_JUMP("move_wall", true),
        /** Shift на бегу — подкат. */
        SLIDE("move_slide", false),
        /** Shift перед самым приземлением — перекат. */
        ROLL("move_roll", false),
        /** ЛКМ по подсвеченному противнику — удар с налёта. */
        STRIKE("move_strike", false);

        public final String icon;
        public final boolean shown;

        Cue(String icon, boolean shown) {
            this.icon = icon;
            this.shown = shown;
        }

        public KeyMapping[] keys() {
            Options o = Minecraft.getInstance().options;
            return switch (this) {
                case SPRING, WALL_JUMP -> new KeyMapping[] {o.keyJump};
                case GRAB, SLIDE, ROLL -> new KeyMapping[] {o.keyShift};
                case AIM_JUMP -> new KeyMapping[] {o.keyShift, o.keyJump};
                case STRIKE -> new KeyMapping[] {o.keyAttack};
            };
        }

        public ResourceLocation texture() {
            return ChakraJutsuMod.id("textures/gui/move/" + icon + ".png");
        }
    }

    /** Значок вместе с контуром; строки идут через ROW точек. */
    public static final int ICON = 12, ROW = 14, RIGHT = 14;
    private static final float QUIET = 0.42f;

    private static final EnumSet<Cue> NOW = EnumSet.noneOf(Cue.class);
    private static final Map<Cue, Boolean> HAS_PICTURE = new EnumMap<>(Cue.class);
    /** Для проверок: считать и при выключенной подсказке, и невыключенные значки тоже. */
    static boolean force;
    public static long nanos;

    static boolean enabled() {
        return force || ClientConfig.Switch.MOVE_CUES.on();
    }

    private static boolean wanted(Cue c) {
        return c.shown || force;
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
        if (Minecraft.getInstance().options.keyShift.isDown() && aimJumpReady(p)) NOW.add(Cue.AIM_JUMP);
        if (ClientMovement.wallJumpReady(p)) NOW.add(Cue.WALL_JUMP);
        if (wanted(Cue.SLIDE) && ClientMovement.slideReady(p)) NOW.add(Cue.SLIDE);
        if (wanted(Cue.ROLL) && ClientMovement.rollWindow(p)) NOW.add(Cue.ROLL);
        if (wanted(Cue.STRIKE) && Rhythm.prey() != null) NOW.add(Cue.STRIKE);
        nanos += System.nanoTime() - t0;
    }

    /**
     * Shift + прыжок уйдёт к подсвеченному месту: те же условия, что в ClientMovement.onJump, а место — то, что сейчас подсвечено (AimJump.goal,
     * с 0.9.1.8 только там, куда точно попадёшь). Подсветку считают, пока зажат Shift, поэтому и подсказка — пока он зажат.
     */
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
        int x = g.guiWidth() / 2 + RIGHT, y = g.guiHeight() / 2 - ICON / 2;
        for (Cue c : NOW) {
            if (!c.shown) continue;
            row(g, c, x, y, QUIET);
            if (c == Cue.GRAB) ShiftHint.corner(g, mc.player, x + rowWidth(c) + 4, y + (ICON - 7) / 2, QUIET);
            y += ROW;
        }
        // На стене Shift + ПКМ по её блоку — зацеп (прежняя подсказка ShiftHint), строкой под значками.
        if (ClientConfig.Switch.SHIFT_HINT.on() && ClientMovement.wallGrabTarget(mc.player) != null) ShiftHint.wallRow(g, mc.player, x, y + (ICON - KeyIcon.HEIGHT) / 2, QUIET);
    }

    /** Одна строка: значок и клавиши справа от него. */
    static void row(GuiGraphics g, Cue c, int x, int y, float alpha) {
        icon(g, c, x, y, alpha);
        int kx = x + ICON + 3, ky = y + (ICON - KeyIcon.HEIGHT) / 2;
        for (KeyMapping k : c.keys()) {
            KeyIcon.quiet(g, k, kx, ky, alpha);
            kx += KeyIcon.quietWidth(k) + 3;
        }
    }

    static int rowWidth(Cue c) {
        int w = ICON;
        for (KeyMapping k : c.keys()) w += 3 + KeyIcon.quietWidth(k);
        return w;
    }

    /** Картинка 12×12 один к одному; пока её нет — бледная рамка того же размера. */
    static void icon(GuiGraphics g, Cue c, int x, int y, float alpha) {
        if (HAS_PICTURE.computeIfAbsent(c, k -> Minecraft.getInstance().getResourceManager().getResource(k.texture()).isPresent())) {
            HudStyle.image(g, c.texture(), x, y, ICON, ICON, alpha, false);
            g.flush();
            return;
        }
        int col = SpeedLines.argb(alpha * 0.8f, 0xD8E8F4);
        g.fill(x, y, x + ICON, y + 1, col);
        g.fill(x, y + ICON - 1, x + ICON, y + ICON, col);
        g.fill(x, y + 1, x + 1, y + ICON - 1, col);
        g.fill(x + ICON - 1, y + 1, x + ICON, y + ICON - 1, col);
    }

}