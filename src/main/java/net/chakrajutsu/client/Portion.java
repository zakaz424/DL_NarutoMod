package net.chakrajutsu.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.chakrajutsu.chakra.Access;

/**
 * Порция чакры на одно движение. Пока чакра течёт в тело (клавиша чакры зажата), колесо мыши меняет её: больше — прыжок и рывок сильнее и
 * быстрее, но полных ног хватит на меньшее их число; меньше — слабее и экономнее. Уменьшать её можно с самого начала, увеличивать — с метки
 * Чунина в контроле; размах растёт плавно (Access.portion).
 */
final class Portion {
    /** Щелчков колеса от обычной порции до самой большой или самой малой. */
    private static final int STEPS = 4, STEPS_DOWN = 8;
    /** Шкала сбоку от прицела: отступ, половина высоты, длина засечек. */
    private static final int ASIDE = 12, HALF = 8, MARK = 3;
    private static final int COLOR = 0xBFEFFF;

    private static int set;
    private static float shown, at;

    static float share() {
        return Access.portion(along(set), ClientState.control);
    }

    /** −1 … 1: вниз шагов больше (STEPS_DOWN), чтобы малую порцию было удобно поставить точно. */
    private static float along(int set) {
        return set < 0 ? (float) set / STEPS_DOWN : (float) set / STEPS;
    }

    private static boolean open() {
        return ClientEvents.charging() && Access.portions(ClientState.control) && !ClientState.faint && !SealWheel.active();
    }

    /** Колесо повернули на delta. true — оно изменило порцию, предметы не листает. */
    static boolean scroll(double delta) {
        if (!open()) return false;
        set = Mth.clamp(set + (int) Math.signum(delta), -STEPS_DOWN, Access.bigger(ClientState.control) ? STEPS : 0);
        return true;
    }

    /** Тонкая шкала у прицела, только пока клавиша чакры зажата: засечка посередине — обычная порция, ползунок — выбранная. */
    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || ClientState.hudOff) return;
        float k = Math.min(1f, delta.getRealtimeDeltaTicks() * 0.4f);
        shown += ((open() ? 1f : 0f) - shown) * k;
        at += (along(set) - at) * Math.min(1f, k * 2f);
        if (shown < 0.03f) return;
        int x = g.guiWidth() / 2 + ASIDE, y = g.guiHeight() / 2, mark = y - Math.round(at * HALF);
        g.fill(x, y - HALF, x + 1, y + HALF + 1, SpeedLines.argb(shown * 0.22f, COLOR));
        g.fill(x - 1, y, x + 2, y + 1, SpeedLines.argb(shown * 0.3f, COLOR));
        // От обычной порции до выбранной — ярче.
        g.fill(x, Math.min(y, mark), x + 1, Math.max(y, mark) + 1, SpeedLines.argb(shown * 0.5f, COLOR));
        g.fill(x - 1, mark, x - 1 + MARK, mark + 1, SpeedLines.argb(shown * 0.9f, COLOR));
    }

    private Portion() {}
}