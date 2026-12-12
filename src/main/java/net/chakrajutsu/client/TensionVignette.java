package net.chakrajutsu.client;

import java.util.Random;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * «Напряжение»: когда рядом кто-то использует чакру, по краям экрана появляются манга-штрихи.
 * Чем сильнее давление (объём и контроль противника относительно своих), тем штрихов больше,
 * они плотнее и тянутся ближе к центру. Штрихи статичные (фиксированный seed).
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

    private static float shown;

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float target = ClientState.horror ? 1f : ClientState.tension;
        shown += (target - shown) * 0.08f;
        if (shown < 0.01f) return;

        float t = Math.min(1f, shown);
        strokes(g, t, ClientState.horror ? 0.04f * (float) Math.sin(Util.getMillis() / 90.0) : 0f);
    }

    /** Штрихи по краю экрана: t — сила 0…1 (густота, плотность, как далеко тянутся к центру). Их же берёт колесо печатей. */
    static void strokes(GuiGraphics g, float t, float extraReach) {
        float w = g.guiWidth(), h = g.guiHeight();
        float cx = w / 2f, cy = h / 2f;
        int visible = (int) (COUNT * (0.15f + 0.85f * t));
        float alpha = 0.2f + 0.7f * t;
        float reach = 0.10f + 0.45f * t + extraReach;
        int black = SpeedLines.argb(alpha, 0x050505);

        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        for (int i = 0; i < visible; i++) {
            float c = (float) Math.cos(ANGLE[i]), s = (float) Math.sin(ANGLE[i]);
            // Точка на краю экрана по этому направлению (чуть за краем, чтобы штрих начинался вне экрана).
            float k = Math.min(Math.abs(c) < 1e-4f ? Float.MAX_VALUE : cx / Math.abs(c),
                    Math.abs(s) < 1e-4f ? Float.MAX_VALUE : cy / Math.abs(s)) * 1.03f;
            float ex = cx + c * k, ey = cy + s * k;
            float f = reach * LENGTH[i];
            float tx = ex + (cx - ex) * f, ty = ey + (cy - ey) * f;
            SpeedLines.wedge(vc, m, tx, ty, ex, ey, -s, c, WIDTH[i] * (0.6f + 0.6f * t), black);
        }
        g.flush();
    }

    private TensionVignette() {}
}
