package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.chakrajutsu.course.Course;
import net.chakrajutsu.network.CoursePayloads;

import static net.chakrajutsu.client.HudStyle.*;

/**
 * Таймер трассы вверху экрана, в стиле тайдзюцу: плашка со временем (на трассе цифры нужны — это время, а не очки), под ней — отметки точками
 * (пройденные зелёные). Стоит в воротах старта — время на нуле, полоска слева бледно-голубая; бежит — янтарная; финиш — зелёная,
 * рекорд — золотая и вспышка. Справа — клавиша «Заново», пока бежит.
 */
public final class CourseHud {
    private static final long SHOW_FINISH_MS = 6000, FADE_MS = 600;
    /** Высота цифр времени: крупнее обычного текста. */
    private static final float BIG = 1.5f;

    private static int state = -1, passed, total, best = -1, finalTicks;
    private static long startMs, changedAt;
    private static boolean record;
    private static String name = "";

    public static void onRun(CoursePayloads.Run m) {
        long now = Util.getMillis();
        if (m.state() == CoursePayloads.Run.CANCEL) {
            state = -1;
            return;
        }
        if (m.state() == CoursePayloads.Run.STARTED || m.state() == CoursePayloads.Run.CHECKPOINT) startMs = now - m.ticks() * 50L;
        if (m.state() != CoursePayloads.Run.CHECKPOINT || state != CoursePayloads.Run.CHECKPOINT) changedAt = now;
        if (m.state() == CoursePayloads.Run.CHECKPOINT) changedAt = now;
        state = m.state();
        passed = m.passed();
        total = m.total();
        best = m.best();
        record = m.record();
        finalTicks = m.ticks();
        name = m.name();
    }

    /** Бежит или стоит в воротах старта: клавиша «Заново» что-то делает. */
    static boolean active() {
        return state == CoursePayloads.Run.ARMED || state == CoursePayloads.Run.STARTED || state == CoursePayloads.Run.CHECKPOINT;
    }

    static void reset() {
        state = -1;
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (state < 0 || mc.player == null || mc.options.hideGui) return;
        long now = Util.getMillis(), ms;
        float alpha = 1f;
        if (state == CoursePayloads.Run.FINISH) {
            long since = now - changedAt;
            if (since > SHOW_FINISH_MS) {
                state = -1;
                return;
            }
            alpha = Mth.clamp((SHOW_FINISH_MS - since) / (float) FADE_MS, 0f, 1f);
            ms = finalTicks * 50L;
        } else ms = state == CoursePayloads.Run.ARMED ? 0 : now - startMs;
        draw(g, mc.font, g.guiWidth() / 2, 4, ms, passed, total, state, best, record, name, alpha, now - changedAt, ClientSetup.COURSE_RETRY);
    }

    /** Только рисует: ms — время на табло; state — CoursePayloads.Run; age — сколько мс с последней перемены (вспышка, появление подписи). */
    static void draw(GuiGraphics g, Font font, int cx, int y, long ms, int passed, int total, int state, int best, boolean record, String name, float alpha, long age,
                     KeyMapping retry) {
        boolean done = state == CoursePayloads.Run.FINISH, armed = state == CoursePayloads.Run.ARMED;
        String time = Course.time((int) (ms / 50));
        int textW = Math.round(font.width(time) * BIG), w = Math.max(textW + 14, total * 7 + 8), h = total > 0 ? 24 : 18;
        int x = cx - w / 2;
        int accent = done ? record ? 0xFFD040 : GREEN : armed ? CHAKRA_LIGHT : AMBER;
        panel(g, x, y, w, h, accent, alpha * 0.9f);
        float f = done && record ? flash(System.currentTimeMillis() - age, System.currentTimeMillis()) : 0f;
        if (f > 0f) g.fill(x - 2, y - 2, x + w + 2, y + h + 2, SpeedLines.argb(0.6f * f * alpha, 0xFFFFFF));
        g.pose().pushPose();
        g.pose().translate(cx - textW / 2f, y + 3, 0);
        g.pose().scale(BIG, BIG, 1f);
        g.drawString(font, time, 0, 0, SpeedLines.argb(alpha * (armed ? 0.6f : 1f), done && record ? TEXT_GOLD : TEXT));
        g.pose().popPose();
        for (int i = 0; i < total; i++) {
            boolean on = i < passed;
            cell(g, cx - total * 7 / 2 + i * 7 + 1, y + h - 6, 4, 3, on ? 1f : 0f, 1f, on, GREEN, GREEN_LOW, 0, 0, false, alpha * 0.8f);
        }
        if (!done && !armed && retry != null) KeyIcon.draw(g, retry, x + w + 6, y + h / 2 - KeyIcon.HEIGHT / 2, 0.75f * alpha);
        // Подпись: на старте — имя трассы, на финише — «рекорд» или лучшее время.
        Component under = armed ? Component.literal(name) : done && record ? Component.translatable("hud.chakrajutsu.course.record") : done && best >= 0 ? Component.translatable("hud.chakrajutsu.course.best", Course.time(best)) : null;
        if (under != null && !under.getString().isEmpty()) label(g, font, under, cx, y + h + 4, done && record ? 0xFFD040 : armed ? CHAKRA_LIGHT : GREEN, alpha * 0.85f, age);
        g.flush();
    }

    private CourseHud() {}
}
