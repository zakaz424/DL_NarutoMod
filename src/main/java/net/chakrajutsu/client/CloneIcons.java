package net.chakrajutsu.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.chakrajutsu.jutsu.Jutsu;

/**
 * Впуск теневого клона (0.9.1.4): над прицелом по силуэту на каждого набранного клона, следующий наполняется по мере впуска.
 * Рост силуэта — доля чакры на клона (ползунок порции). Без цифр (вместо строки «Клонов: N, по X чакры»). Тихо, как всё у прицела.
 */
public final class CloneIcons {
    private static int count, cap;
    private static float next, share, shown;
    private static long changedAt;

    public static void on(net.chakrajutsu.network.CloneCountPayload p) {
        if (p.count() != count) changedAt = net.minecraft.Util.getMillis();
        count = p.count();
        cap = p.cap();
        next = p.next();
        share = p.share();
    }

    static boolean open() {
        return ClientState.infusing && ClientState.prepared == Jutsu.SHADOW_CLONE && cap > 0;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || ClientState.hudOff) return;
        float k = Math.min(1f, delta.getRealtimeDeltaTicks() * 0.4f);
        shown += ((open() ? 1f : 0f) - shown) * k;
        if (shown < 0.03f) {
            if (!open()) count = cap = 0;
            return;
        }
        draw(g, g.guiWidth() / 2, g.guiHeight() / 2 - 14, count, cap, next, share, shown, net.minecraft.Util.getMillis() - changedAt);
    }

    /** cx — середина ряда, bottom — низ силуэтов. */
    static void draw(GuiGraphics g, int cx, int bottom, int count, int cap, float next, float share, float alpha, long age) {
        int body = 4 + Math.round(4 * Math.max(0f, Math.min(1f, share))), head = 3, w = 4, gap = 3;
        int shownN = Math.min(cap, count + (count < cap ? 1 : 0));
        int total = shownN * w + Math.max(0, shownN - 1) * gap, x = cx - total / 2;
        float a = 0.42f * alpha;
        for (int i = 0; i < shownN; i++, x += w + gap) {
            boolean done = i < count;
            float part = done ? 1f : next;
            float pop = done && i == count - 1 ? HudStyle.pop(age) : 1f;
            int top = bottom - body - head - 1;
            HudStyle.fill(g, x + 1, top, w - 2, head, part, done, HudStyle.CHAKRA_LIGHT, HudStyle.CHAKRA_LOW, true, a * pop);
            HudStyle.fill(g, x, top + head + 1, w, body, part, done, HudStyle.CHAKRA_LIGHT, HudStyle.CHAKRA_LOW, true, a * pop);
        }
    }

    private CloneIcons() {}
}