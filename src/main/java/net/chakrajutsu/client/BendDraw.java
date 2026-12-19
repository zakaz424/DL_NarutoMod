package net.chakrajutsu.client;

import java.util.List;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.geom.ModelPart;

/**
 * Рисует руку или ногу, согнутую в суставе. Сами кубы не подменяются: грани, которые пересекают сустав, делятся надвое вместе с текстурой.
 * Поэтому одинаково гнутся скин, второй слой, броня и её узоры, а для прямой конечности всё рисует сама игра.
 */
public final class BendDraw implements VertexConsumer {
    private static final BendDraw IN = new BendDraw();
    private static final PoseStack.Pose LOCAL = new PoseStack().last();

    private static final class Vert {
        final Vector3f p = new Vector3f();
        float u, v;

        Vert set(Vert a, Vert b, float k) {
            a.p.lerp(b.p, k, p);
            u = a.u + (b.u - a.u) * k;
            v = a.v + (b.v - a.v) * k;
            return this;
        }
    }

    private final Vert[] quad = {new Vert(), new Vert(), new Vert(), new Vert()};
    private final Vert cut1 = new Vert(), cut2 = new Vert();
    private final Vector3f tmp = new Vector3f(), norm = new Vector3f();
    private int count;
    private float at, angle;
    private PoseStack.Pose pose;
    private VertexConsumer out;

    public static void draw(List<ModelPart.Cube> cubes, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color, float angle, float at) {
        IN.pose = pose;
        IN.out = out;
        IN.angle = angle;
        IN.at = at;
        IN.count = 0;
        for (ModelPart.Cube cube : cubes) cube.compile(LOCAL, IN, light, overlay, color);
        IN.out = null;
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        Vert q = quad[count++];
        q.p.set(x * 16f, y * 16f, z * 16f);
        q.u = u;
        q.v = v;
        if (count < 4) return;
        count = 0;
        int i = -1, j = -1;
        for (int k = 0; k < 4; k++) {
            float a = quad[k].p.y - at, b = quad[(k + 1) % 4].p.y - at;
            if (a < 0f && b > 0f) i = k;
            if (a > 0f && b < 0f) j = k;
        }
        if (i < 0 || j < 0) {
            boolean low = quad[0].p.y + quad[2].p.y > 2f * at;
            emit(low, color, overlay, light, nx, ny, nz, quad[0], quad[1], quad[2], quad[3]);
            return;
        }
        Vert a = quad[i], b = quad[(i + 1) % 4], c = quad[j], d = quad[(j + 1) % 4];
        cut1.set(a, b, (at - a.p.y) / (b.p.y - a.p.y));
        cut2.set(c, d, (at - c.p.y) / (d.p.y - c.p.y));
        emit(false, color, overlay, light, nx, ny, nz, d, a, cut1, cut2);
        emit(true, color, overlay, light, nx, ny, nz, cut1, b, c, cut2);
    }

    private void emit(boolean low, int color, int overlay, int light, float nx, float ny, float nz, Vert... q) {
        norm.set(nx, ny, nz);
        if (low) norm.rotateX(angle);
        pose.transformNormal(norm, norm);
        for (Vert v : q) {
            tmp.set(v.p);
            DuelRig.bend(tmp, at, angle);
            pose.pose().transformPosition(tmp.div(16f));
            out.addVertex(tmp.x, tmp.y, tmp.z, color, v.u, v.v, overlay, light, norm.x, norm.y, norm.z);
        }
    }

    // Кубы модели отдают вершину целиком (метод выше), по частям сюда ничего не приходит.
    @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
    @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
    @Override public VertexConsumer setUv(float u, float v) { return this; }
    @Override public VertexConsumer setUv1(int u, int v) { return this; }
    @Override public VertexConsumer setUv2(int u, int v) { return this; }
    @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }

    private BendDraw() {}
}