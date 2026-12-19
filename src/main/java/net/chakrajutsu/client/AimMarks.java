package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Прицел кунаев сводится на целях (KunaiVolley): вокруг каждой красная рамка, она сжимается к телу, пока прицел сводится. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class AimMarks {
    /** Рамка начинается на столько блоков шире тела. */
    private static final double WIDE = 1.2;
    private static final Map<Integer, Float> LOCKS = new HashMap<>();

    public static void set(int[] ids, float[] locks) {
        LOCKS.clear();
        for (int i = 0; i < ids.length; i++) LOCKS.put(ids[i], locks[i]);
    }

    public static boolean any() {
        return !LOCKS.isEmpty();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        LOCKS.clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || LOCKS.isEmpty() || mc.level == null || mc.player == null || mc.options.hideGui) return;
        if (!(mc.player.getMainHandItem().getItem() instanceof net.chakrajutsu.item.KunaiItem) && !(mc.player.getOffhandItem().getItem() instanceof net.chakrajutsu.item.KunaiItem)) return; // без куная рамок нет
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        var buffers = mc.renderBuffers().bufferSource();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (var e : LOCKS.entrySet()) {
            Entity t = mc.level.getEntity(e.getKey());
            if (t == null) continue;
            float lock = e.getValue();
            Vec3 at = t.getPosition(partial).subtract(t.position());
            AABB box = t.getBoundingBox().move(at).inflate(WIDE * (1f - lock) + 0.05);
            LevelRenderer.renderLineBox(ps, buffers.getBuffer(RenderType.lines()), box, 1f, 0.16f, 0.16f, 0.35f + 0.6f * lock);
        }
        buffers.endBatch(RenderType.lines());
        ps.popPose();
    }

    private AimMarks() {}
}