package net.chakrajutsu.client;

import java.util.Random;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * «Напряжение»: когда рядом кто-то использует чакру, по краям экрана появляются манга-штрихи.
 * Чем сильнее давление (объём и контроль противника относительно своих), тем штрихов больше,
 * они плотнее и тянутся ближе к центру. Штрихи статичные (фиксированный seed).
 * Чакра своих по клану — такие же штрихи, но белые. С чакрой в глазах (сенсорика) штрихи собираются с той стороны, откуда
 * давит чужая: сверху — спереди, снизу — сзади, по бокам — сбоку.
 * Летящий кунай (KunaiSensePayload) — короткая вспышка красных штрихов оттуда, откуда он летит; бросил свой по клану — белых.
 * В ужасе — экран почти закрывается штриховкой и она едва заметно пульсирует.
 */
public final class TensionVignette {
    private static final int COUNT = 240;
    private static final float[] ANGLE = new float[COUNT], LENGTH = new float[COUNT], WIDTH = new float[COUNT];

    static {
        Random rnd = new Random(0x4B4F4E4FL);
        for (int i = 0; i < COUNT; i++) {
            ANGLE[i] = (float) (rnd.nextFloat() * Math.PI * 2);
            LENGTH[i] = 0.35f + rnd.nextFloat() * 0.65f;
            WIDTH[i] = 1.2f + rnd.nextFloat() * rnd.nextFloat() * 6f;
        }
    }

    private static float shown, shownAlly;
    /** Сторона, откуда давит: насколько она сейчас проступает (0…1) и её курс. */
    private static float sided, course;

    /** Вспышка от куная держится и потом тает (мс). */
    private static final float ALARM_HOLD = 350f, ALARM_FADE = 550f;
    private static final int RED = 0xE02424, WHITE = 0xF4F8FF;
    /** Чужой кунай и кунай своего: {сила, курс} и когда почуял. */
    private static final float[][] ALARM = new float[2][2];
    private static final long[] ALARM_AT = new long[2];

    /** Почуял летящий кунай. Прежняя вспышка сильнее — остаётся она. */
    public static void kunai(net.chakrajutsu.network.KunaiSensePayload payload) {
        int i = payload.ally() ? 1 : 0;
        if (payload.thrown()) { // бросок в тебя: вспышка во всю силу, чёрные рваные полосы и звук
            thrownAt = Util.getMillis();
            thrownFrom = payload.from();
            var p = Minecraft.getInstance().player;
            if (p != null) p.playSound(net.minecraft.sounds.SoundEvents.PHANTOM_SWOOP, THROW_VOLUME, THROW_PITCH);
        }
        if (payload.strength() < alarm(i)) return;
        ALARM[i][0] = payload.strength();
        ALARM[i][1] = payload.from();
        ALARM_AT[i] = Util.getMillis();
    }

    /** Бросок в тебя: когда и откуда; чёрные полосы держатся THROW_MS и тают. */
    private static long thrownAt;
    private static float thrownFrom;
    private static final float THROW_MS = 650f, THROW_VOLUME = 0.6f, THROW_PITCH = 1.7f;

    private static float alarm(int i) {
        return ALARM[i][0] * Mth.clamp(1f - (Util.getMillis() - ALARM_AT[i] - ALARM_HOLD) / ALARM_FADE, 0f, 1f);
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float target = ClientState.horror ? 1f : ClientState.tension;
        shown += (target - shown) * 0.08f;
        shownAlly += (ClientState.ally - shownAlly) * 0.08f;
        boolean knows = !Float.isNaN(ClientState.from) && !ClientState.horror;
        sided += ((knows ? 1f : 0f) - sided) * 0.1f;
        if (knows) course = sided < 0.15f ? ClientState.from : Mth.rotLerp(0.2f, course, ClientState.from);
        if (shownAlly >= 0.01f) strokes(g, Math.min(1f, shownAlly), 0f, WHITE, true, 0f, 0f);
        for (int i = 0; i < 2; i++) {
            float a = alarm(i);
            if (a >= 0.01f && i == 0) HudStyle.vignette(g, 0.14f, RED, 0.3f * a);
            if (a >= 0.01f) strokes(g, a, 0f, i == 0 ? RED : WHITE, true, 1f, (float) Math.toRadians(ALARM[i][1] - mc.gameRenderer.getMainCamera().getYRot()));
        }
        float thrown = 1f - (Util.getMillis() - thrownAt) / THROW_MS;
        if (thrownAt != 0 && thrown > 0f) // поверх красной вспышки — чёрные рваные полосы, тянутся дальше к центру
            strokes(g, thrown, 0.12f * thrown, 0x050505, false, 0.6f, (float) Math.toRadians(thrownFrom - mc.gameRenderer.getMainCamera().getYRot()));
        if (shown < 0.01f) return;

        float t = Math.min(1f, shown);
        float turn = (float) Math.toRadians(course - mc.gameRenderer.getMainCamera().getYRot());
        strokes(g, t, ClientState.horror ? 0.04f * (float) Math.sin(Util.getMillis() / 90.0) : 0f, 0x050505, false, sided, turn);
    }

    /** Штрихи по краю экрана: t — сила 0…1 (густота, плотность, как далеко тянутся к центру). Их же берёт колесо печатей. */
    static void strokes(GuiGraphics g, float t, float extraReach) {
        strokes(g, t, extraReach, 0x050505, false, 0f, 0f);
    }

    /** С той стороны, откуда давит, штрихи сильнее во столько раз (и ещё на SIDE_LEAST, чтобы слабую чакру вдали тоже было видно), с прочих — слабее. */
    private static final float SIDE_MORE = 2.2f, SIDE_REST = 0.35f, SIDE_LEAST = 0.25f;

    /** other — другой набор штрихов, чтобы белые не ложились на чёрные; sided — насколько выделена сторона turn (радианы вправо от взгляда). */
    private static void strokes(GuiGraphics g, float strength, float extraReach, int rgb, boolean other, float sided, float turn) {
        float w = g.guiWidth(), h = g.guiHeight();
        float cx = w / 2f, cy = h / 2f;
        float sx = (float) Math.sin(turn), sy = (float) -Math.cos(turn);

        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        for (int n = 0; n < COUNT; n++) {
            int i = other ? COUNT - 1 - n : n;
            float c = (float) Math.cos(ANGLE[i]), s = (float) Math.sin(ANGLE[i]);
            float t = strength;
            if (sided > 0.01f) {
                float near = Math.max(0f, c * sx + s * sy);
                near *= near;
                t = Mth.lerp(sided, t, Mth.lerp(near, t * SIDE_REST, Math.min(1f, t * SIDE_MORE + SIDE_LEAST)));
            }
            if (n >= (int) (COUNT * (0.15f + 0.85f * t))) continue;
            float reach = 0.10f + 0.45f * t + extraReach;
            // Точка на краю экрана по этому направлению (чуть за краем, чтобы штрих начинался вне экрана).
            float k = Math.min(Math.abs(c) < 1e-4f ? Float.MAX_VALUE : cx / Math.abs(c),
                    Math.abs(s) < 1e-4f ? Float.MAX_VALUE : cy / Math.abs(s)) * 1.03f;
            float ex = cx + c * k, ey = cy + s * k;
            float f = reach * LENGTH[i];
            float tx = ex + (cx - ex) * f, ty = ey + (cy - ey) * f;
            SpeedLines.wedge(vc, m, tx, ty, ex, ey, -s, c, WIDTH[i] * (0.6f + 0.6f * t), SpeedLines.argb(0.2f + 0.7f * t, rgb));
        }
        g.flush();
    }

    private TensionVignette() {}
}
