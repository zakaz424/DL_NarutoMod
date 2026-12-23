package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.chakrajutsu.ChakraJutsuMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Чакра в руке (хозяин 23.12, v9: «давай попробуем руку такую»): без частиц — кисть светится сама, как свет глаз. Пиксели размером в пиксель
 * скина, лицом к камере: на кисти лёгкий голубой отлив, вокруг ореол ступенями (3 ступени, внешняя мерцает), над кистью поднимается пара светлых
 * пикселей. На модели (3-е лицо, другие игроки) — от кисти правой руки (ShieldAura); от 1-го лица — у руки в кадре (здесь).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class HandGlow {
    private static final int GLOW = 0x4696FF, LIGHT = 0xC8ECFF;
    /** Прозрачность ступеней ореола: 0 — на самой кисти, дальше наружу. */
    private static final float[] STEP = {0.22f, 0.5f, 0.28f, 0.12f};

    private HandGlow() {}

    /**
     * Свечение вокруг прямоугольника кисти. center — середина кисти в пространстве камеры (камера в начале координат), px — размер пикселя,
     * w и h — полуширина и полувысота кисти в пикселях, seed — чтобы у разных игроков мерцало по-разному.
     */
    static void draw(VertexConsumer vc, Matrix4f m, Vector3f center, float px, float w, float h, float t, int seed) {
        Vector3f view = new Vector3f(center).normalize();
        Vector3f right = new Vector3f(view).cross(0f, 1f, 0f);
        if (right.lengthSquared() < 1e-6f) right.set(1f, 0f, 0f);
        right.normalize();
        Vector3f up = new Vector3f(right).cross(view).normalize();
        Vector3f behind = new Vector3f(center).add(new Vector3f(view).mul(px * 3f)), front = new Vector3f(center).sub(new Vector3f(view).mul(px * 2.5f));
        int frame = (int) (t * 6f);
        int reach = (int) Math.ceil(Math.max(w, h)) + 3;
        for (int gx = -reach; gx < reach; gx++) for (int gy = -reach; gy < reach; gy++) {
            float cx = gx + 0.5f, cy = gy + 0.5f;
            int r = (int) Math.ceil(Math.max(Math.abs(cx) - w, Math.abs(cy) - h));
            if (r > 3) continue;
            if (r < 0) r = 0;
            if (r == 3 && ((gx * 3 + gy * 5 + frame + seed) & 3) == 0) continue; // внешняя ступень мерцает
            float a = STEP[r];
            if (r == 0) a += 0.08f * (cy + h) / Math.max(1f, 2f * h); // к пальцам ярче
            cell(vc, m, r == 0 ? front : behind, right, up, gx * px, gy * px, px, SpeedLines.argb(a, GLOW));
        }
        // Пара светлых пикселей поднимается над кистью.
        for (int k = 0; k < 3; k++) {
            float life = (t * 1.6f + k / 3f + seed * 0.37f) % 1f;
            int gx = Math.floorMod(seed * 7 + k * 5 + (int) (t * 1.6f + k / 3f) * 3, (int) (2 * w) + 2) - (int) w - 1;
            float gy = h + 1 + Mth.floor(life * 5f);
            cell(vc, m, front, right, up, gx * px, gy * px, px, SpeedLines.argb(0.85f * (1f - life), LIGHT));
        }
    }

    private static void cell(VertexConsumer vc, Matrix4f m, Vector3f c, Vector3f right, Vector3f up, float x, float y, float s, int color) {
        float x0 = x, x1 = x + s, y0 = y, y1 = y + s;
        vertex(vc, m, c, right, up, x0, y0, color);
        vertex(vc, m, c, right, up, x1, y0, color);
        vertex(vc, m, c, right, up, x1, y1, color);
        vertex(vc, m, c, right, up, x0, y1, color);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vector3f c, Vector3f right, Vector3f up, float x, float y, int color) {
        vc.addVertex(m, c.x + right.x * x + up.x * y, c.y + right.y * x + up.y * y, c.z + right.z * x + up.z * y).setColor(color);
    }

    /** От 1-го лица: рука своей модели в кадре не рисуется — свет у руки, которую видно (ванильная рука или поднятые кисти). */
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || !mc.options.getCameraType().isFirstPerson() || event.getCamera().isDetached() || mc.options.hideGui && false) return;
        if (!ShieldAura.handCharged(p)) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = p.getEyePosition(pt), look = p.getViewVector(pt), cam = event.getCamera().getPosition();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 down = right.cross(look).normalize().scale(-1);
        boolean raised = HandAnimation.focusing();
        Vec3 at = raised ? eye.add(look.scale(0.55)).add(down.scale(0.18)) : eye.add(look.scale(0.6)).add(right.scale(0.3)).add(down.scale(0.3));
        Vector3f center = new Vector3f((float) (at.x - cam.x), (float) (at.y - cam.y), (float) (at.z - cam.z));
        PoseStack ps = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(ShieldAura.TYPE);
        float t = (System.currentTimeMillis() % 100000L) / 1000f;
        draw(vc, ps.last().pose(), center, 0.018f, 2f, 2.5f, t, p.getId());
        buffers.endBatch(ShieldAura.TYPE);
    }
}
