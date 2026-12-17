package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Вспышка разреза кунаем — сплошной светящийся «слэш» поверх тела, а не точки. Рисуется квадами с мягкими краями и сложением
 * цвета (как молния): белая сердцевина с холодным голубым ореолом. Около 0,36 с:
 * блик-звёздочка → яркая точка с тонкой линией → линия вытягивается в веретено → пик, по бокам ветвятся искры-трещинки →
 * веретено истончается, тускнеет, рвётся на 2–3 обрывка и пропадает.
 */
public final class SlashFx {
    private static final long LIFE_MS = 360;
    /** Полуширина веретена на пике (доля длины, но в пределах блоков) и ореола. */
    private static final float CORE = 0.045f, GLOW = 0.16f;
    /** Белый и голубой; у пропущенного разреза ореол красноватый. */
    private static final float[] WHITE = {1f, 1f, 1f}, ICE = {0.45f, 0.75f, 1f}, RED = {1f, 0.25f, 0.2f};

    /** Удар кунаем в точку — не разрез, а короткая вспышка-блик о четырёх лучах. */
    private static final long POINT_MS = 150;

    private record Fx(int entity, float u0, float v0, float u1, float v1, long start, boolean red, long seed, boolean point) {
        long life() {
            return point ? POINT_MS : LIFE_MS;
        }
    }

    private static final List<Fx> ALL = new ArrayList<>();

    /** Разрез по телу сущности entity от (u0, v0) до (u1, v1) в её координатах (как у меток тайдзюцу). */
    static void play(int entity, float u0, float v0, float u1, float v1, boolean red) {
        boolean point = Math.abs(u1 - u0) + Math.abs(v1 - v0) < 0.05f;
        long now = Util.getMillis();
        ALL.add(new Fx(entity, u0, v0, u1, v1, now, red, now ^ entity * 31L, point));
    }

    static void clear() {
        ALL.clear();
    }

    /** Рисует все живые разрезы; ps уже сдвинут на -камеру. */
    static void render(PoseStack ps, Vec3 cam) {
        if (ALL.isEmpty()) return;
        long now = Util.getMillis();
        ALL.removeIf(f -> now - f.start() > f.life());
        var level = Minecraft.getInstance().level;
        if (level == null || ALL.isEmpty()) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer c = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = ps.last().pose();
        for (Fx f : ALL) {
            if (!(level.getEntity(f.entity()) instanceof LivingEntity e)) continue;
            float t = (now - f.start()) / (float) f.life();
            if (f.point()) {
                flash(c, m, cam, Duel.world(e, f.u0(), f.v0()), t, f.red() ? RED : ICE, f.seed());
                continue;
            }
            Vec3 a = Duel.world(e, f.u0(), f.v0()), b = Duel.world(e, f.u1(), f.v1());
            draw(c, m, cam, a, b, (now - f.start()) / (float) LIFE_MS, f.red() ? RED : ICE, f.seed());
        }
        buffers.endBatch(RenderType.lightning());
    }

    /** Вспышка удара в точку: блик-звёздочка вспыхивает, чуть поворачивается и гаснет (t 0…1 за POINT_MS). */
    private static void flash(VertexConsumer c, Matrix4f m, Vec3 cam, Vec3 at, float t, float[] glow, long seed) {
        Vec3 view = cam.subtract(at);
        if (view.lengthSqr() < 1.0E-6) return;
        view = view.normalize();
        Vec3 up = Math.abs(view.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 side = up.cross(view).normalize(), vert = view.cross(side).normalize();
        float turn = 0.35f + 0.25f * t + (seed & 7) * 0.05f; // лучи косо, каждый раз немного иначе
        Vec3 dir = vert.scale(Mth.cos(turn)).add(side.scale(Mth.sin(turn)));
        Vec3 across = dir.cross(view).normalize();
        float grow = t < 0.35f ? smooth(t / 0.35f) : 1f, fade = t < 0.35f ? 1f : 1f - smooth((t - 0.35f) / 0.65f);
        float r = 0.07f + 0.13f * grow;
        star(c, m, at, dir, across, r, fade, glow);
        dot(c, m, at, dir, across, 0.025f + 0.025f * grow, fade, glow);
    }

    /** Один разрез в момент t (0…1). */
    private static void draw(VertexConsumer c, Matrix4f m, Vec3 cam, Vec3 a, Vec3 b, float t, float[] glow, long seed) {
        Vec3 axis = b.subtract(a);
        double len = axis.length();
        if (len < 1.0E-3) return;
        Vec3 dir = axis.scale(1 / len), mid = a.add(b).scale(0.5);
        Vec3 side = dir.cross(cam.subtract(mid));
        if (side.lengthSqr() < 1.0E-6) return;
        side = side.normalize();
        float scale = (float) Math.min(1.0, len / 0.7); // короткий разрез — тоньше
        if (t < 0.14f) { // 01: маленький блик о четырёх лучах
            float k = t / 0.14f, r = (0.05f + 0.07f * k) * scale;
            star(c, m, mid, dir, side, r, 0.9f, glow);
            dot(c, m, mid, dir, side, 0.03f * scale + 0.02f * k, 1f, glow);
            return;
        }
        if (t < 0.3f) { // 02: яркая точка и тонкая длинная линия по диагонали
            float k = (t - 0.14f) / 0.16f;
            double half = len * 0.5 * (0.35 + 0.65 * k);
            spindle(c, m, mid.subtract(dir.scale(half)), mid.add(dir.scale(half)), side, 0.008f * scale, 0.04f * scale, 1f, glow, 0f, 1f);
            dot(c, m, mid, dir, side, 0.05f * scale, 1f, glow);
            star(c, m, mid, dir, side, 0.12f * scale * (1f - k), 0.7f * (1f - k), glow);
            return;
        }
        if (t < 0.62f) { // 03–04: веретено толстеет до пика, на пике — искры-трещинки по бокам
            float k = (t - 0.3f) / 0.32f, w = smooth(k);
            spindle(c, m, a, b, side, (0.012f + (CORE - 0.012f) * w) * scale, (0.05f + (GLOW - 0.05f) * w) * scale, 0.75f + 0.25f * w, glow, 0f, 1f);
            if (k > 0.55f) cracks(c, m, a, dir, side, len, scale, (k - 0.55f) / 0.45f, seed, glow);
            return;
        }
        // Исчезание: истончается, тускнеет, распадается на 2–3 обрывка и пропадает.
        float k = (t - 0.62f) / 0.38f, fade = 1f - k;
        float core = CORE * scale * (1f - 0.85f * smooth(Math.min(1f, k * 1.6f))), halo = GLOW * scale * fade * fade;
        if (k < 0.35f) {
            spindle(c, m, a, b, side, core, halo, fade, glow, 0f, 1f);
            return;
        }
        Random r = new Random(seed);
        float[][] bits = {{0.12f, 0.3f}, {0.45f, 0.58f}, {0.72f, 0.86f}};
        int n = 2 + r.nextInt(2);
        float shrink = (k - 0.35f) / 0.65f;
        for (int i = 0; i < n; i++) {
            float[] s = bits[i == 1 && n == 2 ? 2 : i];
            float c0 = (s[0] + s[1]) * 0.5f, h = (s[1] - s[0]) * 0.5f * (1f - 0.7f * shrink);
            Vec3 p0 = a.add(axis.scale(c0 - h)), p1 = a.add(axis.scale(c0 + h));
            spindle(c, m, p0, p1, side, core * (1f - shrink * 0.5f), halo * 0.6f, fade, glow, 0f, 1f);
        }
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0f, 1f);
        return x * x * (3f - 2f * x);
    }

    /** Блик о четырёх лучах: два вдоль разреза, два поперёк. */
    private static void star(VertexConsumer c, Matrix4f m, Vec3 at, Vec3 dir, Vec3 side, float r, float alpha, float[] glow) {
        if (r <= 0.002f || alpha <= 0.01f) return;
        spindle(c, m, at.subtract(dir.scale(r)), at.add(dir.scale(r)), side, r * 0.07f, r * 0.25f, alpha, glow, 0f, 1f);
        spindle(c, m, at.subtract(side.scale(r * 0.7f)), at.add(side.scale(r * 0.7f)), dir, r * 0.06f, r * 0.2f, alpha, glow, 0f, 1f);
    }

    /** Круглое ядро-свечение: короткое толстое веретено и такое же поперёк. */
    private static void dot(VertexConsumer c, Matrix4f m, Vec3 at, Vec3 dir, Vec3 side, float r, float alpha, float[] glow) {
        spindle(c, m, at.subtract(dir.scale(r)), at.add(dir.scale(r)), side, r * 0.45f, r, alpha, glow, 0f, 1f);
        spindle(c, m, at.subtract(side.scale(r)), at.add(side.scale(r)), dir, r * 0.45f, r, alpha, glow, 0f, 1f);
    }

    /** Мелкие ветвящиеся искры у боков веретена на пике: короткие ломаные, тают за growth. */
    private static void cracks(VertexConsumer c, Matrix4f m, Vec3 a, Vec3 dir, Vec3 side, double len, float scale, float growth, long seed, float[] glow) {
        Random r = new Random(seed * 7 + 3);
        int n = 4 + r.nextInt(3);
        float alpha = 0.9f * (1f - growth * 0.5f);
        for (int i = 0; i < n; i++) {
            float along = 0.15f + r.nextFloat() * 0.7f, out = (r.nextBoolean() ? 1f : -1f);
            Vec3 root = a.add(dir.scale(len * along)).add(side.scale(out * CORE * scale * 0.8f));
            Vec3 d1 = side.scale(out).add(dir.scale((r.nextFloat() - 0.5f) * 1.2f)).normalize();
            float l1 = (0.05f + r.nextFloat() * 0.06f) * scale * Math.min(1f, growth * 2.5f);
            Vec3 p1 = root.add(d1.scale(l1));
            spindle(c, m, root, p1, across(d1, dir, side), 0.004f, 0.014f, alpha, glow, 0.3f, 1f);
            // развилка на конце
            for (int k = 0; k < 2; k++) {
                Vec3 d2 = d1.add(dir.scale((k == 0 ? 1 : -1) * (0.5f + r.nextFloat() * 0.5f))).normalize();
                Vec3 p2 = p1.add(d2.scale(l1 * (0.4f + r.nextFloat() * 0.3f)));
                spindle(c, m, p1, p2, across(d2, dir, side), 0.003f, 0.01f, alpha * 0.8f, glow, 0.3f, 1f);
            }
        }
    }

    /** Поперёк отрезка d в плоскости разреза (dir, side): та из двух осей, что дальше от d. */
    private static Vec3 across(Vec3 d, Vec3 dir, Vec3 side) {
        return Math.abs(d.dot(side)) < Math.abs(d.dot(dir)) ? side : dir;
    }

    /**
     * Веретено от p0 до p1: толще в середине, острые концы. Сердцевина core (белая), ореол halo (glow), края гаснут в ноль —
     * при сложении цвета это мягкое свечение. side — в какую сторону ширина (лицом к камере).
     */
    private static void spindle(VertexConsumer c, Matrix4f m, Vec3 p0, Vec3 p1, Vec3 side, float core, float halo, float alpha, float[] glow,
                                float tip0, float tip1) {
        Vec3 axis = p1.subtract(p0);
        if (axis.lengthSqr() < 1.0E-8) return;
        // ширина ⟂ оси, в плоскости, обращённой к камере
        Vec3 w = side.subtract(axis.normalize().scale(side.dot(axis.normalize())));
        if (w.lengthSqr() < 1.0E-8) return;
        w = w.normalize();
        int n = 10;
        for (int i = 0; i < n; i++) {
            float f0 = i / (float) n, f1 = (i + 1) / (float) n;
            float s0 = shape(f0, tip0), s1 = shape(f1, tip0);
            Vec3 q0 = p0.add(axis.scale(f0)), q1 = p0.add(axis.scale(f1));
            // ореол: от оси (glow, alpha) к краю (0)
            band(c, m, q0, q1, w, 0f, 0f, halo * s0, halo * s1, glow, alpha * 0.55f);
            band(c, m, q0, q1, w.scale(-1), 0f, 0f, halo * s0, halo * s1, glow, alpha * 0.55f);
            // сердцевина: белая, мягкий край
            band(c, m, q0, q1, w, 0f, 0f, core * s0, core * s1, WHITE, alpha);
            band(c, m, q0, q1, w.scale(-1), 0f, 0f, core * s0, core * s1, WHITE, alpha);
        }
    }

    /** Толщина вдоль веретена: острые концы, толстая середина. tip — сколько остаётся у начала (для искр, растущих от корня). */
    private static float shape(float f, float tip) {
        float s = Mth.sin(f * Mth.PI);
        if (tip > 0f) s = Math.max(s, tip * (1f - f));
        return (float) Math.pow(Math.max(0f, s), 0.8);
    }

    /** Полоса от оси (q0–q1, ширина in0/in1) наружу (out0/out1) по w: у оси цвет col с alpha, снаружи — ноль. */
    private static void band(VertexConsumer c, Matrix4f m, Vec3 q0, Vec3 q1, Vec3 w, float in0, float in1, float out0, float out1, float[] col, float alpha) {
        if (out0 <= 0f && out1 <= 0f) return;
        vertex(c, m, q0.add(w.scale(in0)), col, alpha);
        vertex(c, m, q0.add(w.scale(out0)), col, 0f);
        vertex(c, m, q1.add(w.scale(out1)), col, 0f);
        vertex(c, m, q1.add(w.scale(in1)), col, alpha);
    }

    private static void vertex(VertexConsumer c, Matrix4f m, Vec3 p, float[] col, float alpha) {
        // RenderType.lightning() складывает цвет с учётом альфы: прозрачный край ничего не добавляет.
        c.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(col[0], col[1], col[2], Mth.clamp(alpha, 0f, 1f));
    }

    private SlashFx() {}
}
