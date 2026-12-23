package net.chakrajutsu.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.chakrajutsu.chakra.Access;

/**
 * Порция чакры на одно движение. Пока чакра течёт в тело (клавиша чакры зажата), колесо мыши меняет её: больше — бег быстрее, прыжок и рывок сильнее и
 * быстрее, но полных ног хватит на меньшее их число; меньше — слабее и экономнее. Уменьшать её можно с самого начала, увеличивать — с метки
 * Чунина в контроле; размах растёт плавно (Access.portion).
 */
final class Portion {

    /** Тонкая шкала сбоку от прицела: отступ, половина высоты и ширина ползунка. */
    private static final int ASIDE = 12, HALF = 8, MARK = 3, COLOR = 0xBFEFFF;

    private static int set;
    private static float shown, at;

    static float share() {
        return Access.portion(along(set), ClientState.control, StanceMove.tiger());
    }

    private static float along(int set) {
        return Access.portionAlong(set);
    }

    /** Щелчки колеса от обычной порции: их знает и сервер — порция меняет и скорость бега (Mobility). */
    static int set() {
        return set;
    }

    private static boolean open() {
        return ClientEvents.charging() && Access.portions(ClientState.control) && !ClientState.faint && !SealWheel.active();
    }

    /** Колесо повернули на delta. true — оно изменило порцию, предметы не листает. */
    private static final net.chakrajutsu.chakra.WheelSteps WHEEL = new net.chakrajutsu.chakra.WheelSteps();

    static boolean scroll(double delta) {
        if (!open()) return false;
        int step = WHEEL.step(delta, net.minecraft.Util.getMillis());
        if (step == 0) return true;
        set = Mth.clamp(set + step, -Access.PORTION_DOWN, Access.bigger(ClientState.control, StanceMove.tiger()) ? Access.PORTION_UP : 0);
        return true;
    }

    /** Тонкая шкала у прицела, только пока клавиша чакры зажата: засечка посередине — обычная порция, ползунок — выбранная. */
    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || ClientState.hudOff) return;
        float k = Math.min(1f, delta.getRealtimeDeltaTicks() * 0.4f);
        shown += ((open() && ClientConfig.Switch.PORTION.on() ? 1f : 0f) - shown) * k;
        at += (along(set) - at) * Math.min(1f, k * 2f);
        if (shown < 0.03f) return;
        // Выбрано «выплеснуть всё» (Бог, верхний щелчок) — ползунок красный.
        boolean all = Access.allAtOnce(set, ClientState.control);
        red += ((all ? 1f : 0f) - red) * Math.min(1f, k * 2f);
        draw(g, g.guiWidth() / 2 + ASIDE, g.guiHeight() / 2, at, shown, red);
    }

    /** at — −1 (наименьшая) … 0 (обычная, засечка) … 1 (наибольшая); y — середина шкалы. */
    static void draw(GuiGraphics g, int x, int y, float at, float alpha) {
        draw(g, x, y, at, alpha, 0f);
    }

    private static float red;

    private static int mixRgb(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gr = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | gr << 8 | bl;
    }

    /** danger — 0…1: насколько ползунок уже красный (выбрано «выплеснуть всё»). */
    static void draw(GuiGraphics g, int x, int y, float at, float alpha, float danger) {
        int COLOR = mixRgb(Portion.COLOR, HudStyle.RED, danger);
        int mark = y - Math.round(at * HALF);
        g.fill(x, y - HALF, x + 1, y + HALF + 1, SpeedLines.argb(alpha * 0.22f, COLOR));
        g.fill(x - 1, y, x + 2, y + 1, SpeedLines.argb(alpha * 0.3f, COLOR));
        // От обычной порции до выбранной — ярче.
        g.fill(x, Math.min(y, mark), x + 1, Math.max(y, mark) + 1, SpeedLines.argb(alpha * 0.5f, COLOR));
        g.fill(x - 1, mark, x - 1 + MARK, mark + 1, SpeedLines.argb(alpha * 0.9f, COLOR));
    }

    private Portion() {}
}