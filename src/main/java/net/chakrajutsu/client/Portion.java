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

    /** Столбик сбоку от прицела: отступ, ширина и высота. */
    private static final int ASIDE = 12, WIDE = 4, HIGH = 18;
    private static long setAt;

    private static int set;
    private static float shown, at;

    static float share() {
        return Access.portion(along(set), ClientState.control);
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
    static boolean scroll(double delta) {
        if (!open()) return false;
        setAt = net.minecraft.Util.getMillis();
        set = Mth.clamp(set + (int) Math.signum(delta), -Access.PORTION_DOWN, Access.bigger(ClientState.control) ? Access.PORTION_UP : 0);
        return true;
    }

    /** Столбик у прицела, только пока клавиша чакры зажата: засечка посередине — обычная порция, заливка — выбранная. */
    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || ClientState.hudOff) return;
        float k = Math.min(1f, delta.getRealtimeDeltaTicks() * 0.4f);
        shown += ((open() ? 1f : 0f) - shown) * k;
        at += (along(set) - at) * Math.min(1f, k * 2f);
        if (shown < 0.03f) return;
        long now = net.minecraft.Util.getMillis();
        draw(g, g.guiWidth() / 2 + ASIDE, g.guiHeight() / 2 - HIGH / 2, at, Access.bigger(ClientState.control), shown, setAt, now);
    }

    /** at — −1 (наименьшая) … 0 (обычная, засечка) … 1 (наибольшая); недоступная половина затемнена. */
    static void draw(GuiGraphics g, int x, int y, float at, boolean bigger, float alpha, long changed, long now) {
        HudStyle.cell(g, x, y, WIDE, HIGH, (at + 1f) / 2f, bigger ? 1f : 0.5f, at > 0.98f, HudStyle.CHAKRA, HudStyle.CHAKRA_LOW, 0L, now, true, alpha * 0.9f);
        int mark = y + HIGH - Math.round(HIGH * (at + 1f) / 2f);
        g.fill(x - 2, y + HIGH / 2, x + WIDE + 2, y + HIGH / 2 + 1, SpeedLines.argb(alpha * 0.55f, 0xE8F0FF));
        g.fill(x - 1, mark - 1, x + WIDE + 1, mark + 1, SpeedLines.argb(alpha * (0.85f + 0.15f * HudStyle.flash(changed, now)), HudStyle.flash(changed, now) > 0f ? 0xFFFFFF : HudStyle.CHAKRA_LIGHT));
    }

    private Portion() {}
}