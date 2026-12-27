package net.chakrajutsu.client;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;

/**
 * 0.9.1.9: какие движения сработают, если нажать их клавиши прямо сейчас — основа иконок у прицела (автор 27.12, «как в дедлоке»).
 * Отвечает теми же проверками, что и сами движения (ClientMovement.springTarget, dashCue, wallJumpReady, подсказка зацепа, подсветка
 * прыжка к прицелу, окно темпа), а не их копией, чтобы не разошлись. Считается, только когда подсказки включены (по умолчанию выключены):
 * иначе тик ничего не стоит. Картинки нарисует художник; пока вместо них — бледные имена клавиш.
 */
public final class MoveCues {
    private MoveCues() {
    }

    /** Движение и клавиши, которыми оно делается (по текущему назначению в меню клавиш). */
    public enum Cue {
        /** Прыжок в воздухе рядом с противником — оттолкнуться от него. */
        SPRING,
        /** Shift в воздухе — зацеп за стену или уступ, подтягивание. */
        GRAB,
        /** Ctrl + прыжок с земли — рывок по взгляду. */
        DASH,
        /** Shift + прыжок с земли — прыжок к подсвеченному месту (Змея). */
        AIM_JUMP,
        /** Клавиша темпа — отскок в ритме. */
        TEMPO,
        /** Ctrl + прыжок с земли — рывок к противнику под прицелом. */
        ENEMY_DASH,
        /** Прыжок на стене или потолке — оттолкнуться от неё. */
        WALL_JUMP;

        public KeyMapping[] keys() {
            Options o = Minecraft.getInstance().options;
            return switch (this) {
                case SPRING, WALL_JUMP -> new KeyMapping[] {o.keyJump};
                case GRAB -> new KeyMapping[] {o.keyShift};
                case DASH, ENEMY_DASH -> new KeyMapping[] {o.keySprint, o.keyJump};
                case AIM_JUMP -> new KeyMapping[] {o.keyShift, o.keyJump};
                case TEMPO -> new KeyMapping[] {ClientSetup.TEMPO};
            };
        }
    }

    private static final EnumSet<Cue> NOW = EnumSet.noneOf(Cue.class);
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
        int dash = ClientMovement.dashCue(p);
        if (dash == 1) NOW.add(Cue.ENEMY_DASH);
        else if (dash == 0) NOW.add(Cue.DASH);
        if (Minecraft.getInstance().options.keyShift.isDown() && aimJumpReady(p)) NOW.add(Cue.AIM_JUMP);
        if (Rhythm.ready()) NOW.add(Cue.TEMPO);
        if (ClientMovement.wallJumpReady(p)) NOW.add(Cue.WALL_JUMP);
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

    /** Заглушка до картинок: бледные имена клавиш справа под прицелом, по строке на движение. */
    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!ClientConfig.Switch.MOVE_CUES.on() || mc.options.hideGui || mc.player == null || mc.screen != null || NOW.isEmpty()) return;
        int x = g.guiWidth() / 2 + 14, y = g.guiHeight() / 2 + 12;
        for (Cue c : NOW) {
            int cx = x;
            for (KeyMapping k : c.keys()) {
                KeyIcon.quiet(g, k, cx, y, 0.4f);
                cx += KeyIcon.quietWidth(k) + 3;
            }
            y += 9;
        }
    }
}