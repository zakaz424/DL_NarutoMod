package net.chakrajutsu.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Стрелка у противника: с какой стороны от него появится игрок, если сейчас рвануть (TargetDash.mark). Встанет перед ним — короткая стрелка снизу
 * к груди, за спиной — дуга над головой, остриём в спину. Видит её только сам игрок, и сквозь тело противника тоже.
 */
final class DashArrow {
    private static final long HOLD_MS = 120, FADE_MS = 140;
    private static final float WIDTH = 0.07f, HEAD = 0.2f, EDGE = 0.035f;
    private static final float[] COLOR = {0.45f, 0.8f, 1f}, GLOW = HudStyle.rgb(HudStyle.CHAKRA), DARK = {0.03f, 0.08f, 0.14f};

    private static LivingEntity target;
    private static Vec3 side = Vec3.ZERO;
    private static boolean behind;
    private static long since, until;

    /** to — от противника к месту, где игрок встанет. */
    static void show(LivingEntity e, Vec3 to, boolean back) {
        long now = Util.getMillis();
        if (e != target || back != behind || now > until + FADE_MS) since = now;
        target = e;
        side = new Vec3(to.x, 0, to.z).normalize();
        behind = back;
        until = now + HOLD_MS;
    }

    /** ps уже сдвинут на -камеру. */
    static void render(PoseStack ps, Vec3 cam, float partial) {
        long now = Util.getMillis();
        if (target == null) return;
        if (now > until + FADE_MS || target.isRemoved() || Minecraft.getInstance().level != target.level()) {
            target = null;
            return;
        }
        if (Minecraft.getInstance().options.hideGui) return;
        float alpha = Math.min(1f, (now - since) / 100f) * (now <= until ? 1f : 1f - (now - until) / (float) FADE_MS);
        Vec3[] way = path(target.getPosition(partial), side, target.getBbWidth(), target.getBbHeight(), behind, 0.06f * Mth.sin(now * 0.008f));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = ps.last().pose();
        draw(b, m, cam, way, WIDTH * 2.6f, HEAD * 1.7f, GLOW, alpha * 0.22f);
        draw(b, m, cam, way, WIDTH + EDGE, HEAD + EDGE * 2, DARK, alpha * 0.55f);
        draw(b, m, cam, way, WIDTH, HEAD, COLOR, alpha * 0.95f);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /** Путь стрелки от хвоста к острию. */
    static Vec3[] path(Vec3 feet, Vec3 side, float width, float height, boolean behind, float sway) {
        double r = width * 0.5;
        if (!behind) {
            Vec3 from = feet.add(side.scale(r + 0.75 + sway)).add(0, height * 0.12, 0), to = feet.add(side.scale(r + 0.12 + sway)).add(0, height * 0.55, 0);
            return new Vec3[]{from, from.lerp(to, 0.5), to};
        }
        // Дуга: от лба над головой — к спине.
        int n = 12;
        Vec3[] out = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            double a = Math.PI * (0.8 - 1.0 * i / n); // с лицевой стороны вверх и вниз за спину
            double reach = r + 0.45 + sway;
            out[i] = feet.add(side.scale(Math.cos(a) * reach)).add(0, height * 0.82 + Math.sin(a) * height * 0.4, 0);
        }
        // Остриё загибается к спине.
        out[n] = feet.add(side.scale(r + 0.1 + sway)).add(0, height * 0.6, 0);
        return out;
    }

    private static void draw(BufferBuilder b, Matrix4f m, Vec3 cam, Vec3[] way, float width, float head, float[] c, float alpha) {
        int n = way.length;
        Vec3 tip = way[n - 1], back = tip.subtract(tip.subtract(way[n - 2]).normalize().scale(head * 1.2));
        Vec3 prevL = null, prevR = null;
        for (int i = 0; i < n; i++) {
            Vec3 at = i == n - 1 ? back : way[i];
            Vec3 dir = (i == 0 ? way[1].subtract(way[0]) : i == n - 1 ? tip.subtract(way[n - 2]) : way[i + 1].subtract(way[i - 1])).normalize();
            Vec3 w = across(dir, cam, at).scale(width * (0.35 + 0.65 * i / (n - 1)));
            Vec3 l = at.add(w), r = at.subtract(w);
            float a0 = alpha * Math.max(0, i - 1) / (n - 1), a1 = alpha * i / (n - 1); // хвост тает
            if (prevL != null) quad(b, m, prevL, prevR, r, l, c, n <= 3 ? alpha * (i == 1 ? 0.3f : 0.8f) : a0, n <= 3 ? alpha * (i == 1 ? 0.8f : 1f) : a1);
            prevL = l;
            prevR = r;
        }
        Vec3 w = across(tip.subtract(back).normalize(), cam, back).scale(head);
        quad(b, m, back.add(w), back.subtract(w), tip, tip, c, alpha, alpha);
    }

    private static Vec3 across(Vec3 dir, Vec3 cam, Vec3 at) {
        Vec3 w = dir.cross(cam.subtract(at));
        return w.lengthSqr() < 1.0E-8 ? new Vec3(0, 1, 0) : w.normalize();
    }

    private static void quad(BufferBuilder b, Matrix4f m, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float[] c, float a0, float a1) {
        vertex(b, m, p0, c, a0);
        vertex(b, m, p1, c, a0);
        vertex(b, m, p2, c, a1);
        vertex(b, m, p3, c, a1);
    }

    private static void vertex(BufferBuilder b, Matrix4f m, Vec3 p, float[] c, float a) {
        b.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(c[0], c[1], c[2], Mth.clamp(a, 0f, 1f));
    }

    private DashArrow() {}
}