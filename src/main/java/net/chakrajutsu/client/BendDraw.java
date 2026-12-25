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
    /** Сустав из кубиков: чья часть, её куб и передняя грань среза, которая ждёт заднюю. */
    private BendPart part;
    private ModelPart.Cube cube;
    private final Vert[][] edge = new Vert[6][];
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

    /** То же, но сустав из цельных кубиков (BendPart.cubes): каждая половина остаётся коробкой со своим дном, на сгибе они заходят друг за друга. */
    public static void cubes(List<ModelPart.Cube> cubes, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color, BendPart part) {
        IN.pose = pose;
        IN.out = out;
        IN.count = 0;
        IN.part = part;
        for (ModelPart.Cube cube : cubes) {
            IN.cube = cube;
            java.util.Arrays.fill(IN.edge, null);
            cube.compile(LOCAL, IN, light, overlay, color);
        }
        IN.out = null;
        IN.part = null;
        IN.cube = null;
    }

    /** Точка части (пиксели от её шарнира) после сгибов: по ней ложится то, что рисуется поверх тела. */
    public static Vector3f move(Vector3f p, BendPart part) {
        float at = part.chakrajutsu$bendAt(), wristAt = part.chakrajutsu$wristAt();
        return move(p, part, wristAt > 0f && p.y > wristAt ? 2 : p.y > at ? 1 : 0);
    }

    /** piece: 0 — до сустава, 1 — за ним, 2 — за запястьем. */
    private static Vector3f move(Vector3f p, BendPart part, int piece) {
        float at = part.chakrajutsu$bendAt(), wristAt = part.chakrajutsu$wristAt();
        if (piece == 2) p.sub(0f, wristAt, 0f).rotateX(part.chakrajutsu$wrist()).add(0f, wristAt, 0f);
        if (piece >= 1) p.sub(0f, at, 0f).rotateX(part.chakrajutsu$bendAngle()).add(0f, at, 0f);
        return p;
    }

    /** Грань куба по кускам: 0 — до сустава, 1 — за ним, 2 — за запястьем. */
    private void pieces(int color, int overlay, int light, float nx, float ny, float nz) {
        float at = part.chakrajutsu$bendAt(), over = part.chakrajutsu$over(), wristAt = part.chakrajutsu$wristAt();
        for (int i = 0; i < (wristAt > 0f ? 3 : 2); i++) {
            float lo = i == 0 ? -100f : i == 1 ? at - over : wristAt, hi = i == 0 ? at + over : i == 1 && wristAt > 0f ? wristAt : 100f;
            if (Math.abs(ny) > 0.5f) { // верх и низ самой части
                if (quad[0].p.y >= lo && quad[0].p.y <= hi && (i > 0 || quad[0].p.y < at) && (i != 1 || quad[0].p.y > at)) piece(i, color, overlay, light, nx, ny, nz, quad);
                continue;
            }
            // Рёбра грани вдоль части: a–d и b–c, порядок вершин прежний.
            int s = Math.abs(quad[0].p.y - quad[1].p.y) < 1e-3f ? 0 : 1;
            Vert a = quad[s], b = quad[s + 1], c = quad[s + 2], d = quad[(s + 3) % 4];
            float y0 = a.p.y, y1 = d.p.y, from = Math.max(lo, Math.min(y0, y1)), to = Math.min(hi, Math.max(y0, y1));
            if (to - from < 1e-3f) continue;
            float k0 = ((y0 < y1 ? from : to) - y0) / (y1 - y0), k1 = ((y0 < y1 ? to : from) - y0) / (y1 - y0);
            Vert[] q = {new Vert().set(a, d, k0), new Vert().set(b, c, k0), new Vert().set(b, c, k1), new Vert().set(a, d, k1)};
            piece(i, color, overlay, light, nx, ny, nz, q);
            if (Math.abs(nz) < 0.5f) continue;
            // Дно на срезе: от передней грани до задней, краска — крайний ряд передней.
            if (from == lo) cap(i * 2, i, y0 < y1 ? q[0] : q[3], y0 < y1 ? q[1] : q[2], -1f, color, overlay, light);
            if (to == hi) cap(i * 2 + 1, i, y0 < y1 ? q[3] : q[0], y0 < y1 ? q[2] : q[1], 1f, color, overlay, light);
        }
    }

    private void cap(int slot, int piece, Vert a, Vert b, float ny, int color, int overlay, int light) {
        if (a.p.x > b.p.x) {
            Vert t = a;
            a = b;
            b = t;
        }
        Vert[] first = edge[slot];
        if (first == null) {
            edge[slot] = new Vert[] {a, b};
            return;
        }
        Vert[] face = first[0].p.z < a.p.z ? first : new Vert[] {a, b}; // перед у модели — меньший z
        a.u = face[0].u;
        a.v = first[0].v = face[0].v;
        b.u = face[1].u;
        b.v = first[1].v = face[1].v;
        first[0].u = face[0].u;
        first[1].u = face[1].u;
        piece(piece, color, overlay, light, 0f, ny, 0f, first[0], first[1], b, a);
    }

    private void piece(int i, int color, int overlay, int light, float nx, float ny, float nz, Vert... q) {
        norm.set(nx, ny, nz);
        if (i == 2) norm.rotateX(part.chakrajutsu$wrist());
        if (i >= 1) norm.rotateX(part.chakrajutsu$bendAngle());
        pose.transformNormal(norm, norm);
        float mid = (cube.minX + cube.maxX) / 2f, thin = i == 0 ? 1f : i == 1 ? 0.985f : 0.97f; // чуть тоньше, чтобы грани не мерцали друг в друге
        for (Vert v : q) {
            move(tmp.set(mid + (v.p.x - mid) * thin, v.p.y, v.p.z * thin), part, i);
            pose.pose().transformPosition(tmp.div(16f));
            out.addVertex(tmp.x, tmp.y, tmp.z, color, v.u, v.v, overlay, light, norm.x, norm.y, norm.z);
        }
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        Vert q = quad[count++];
        q.p.set(x * 16f, y * 16f, z * 16f);
        q.u = u;
        q.v = v;
        if (count < 4) return;
        count = 0;
        if (part != null) {
            pieces(color, overlay, light, nx, ny, nz);
            return;
        }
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