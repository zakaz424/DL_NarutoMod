package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Медитация от первого лица: опустил взгляд — видишь свои скрещённые ноги. Это те же ноги, что видят остальные (SplitLegs),
 * на том же месте; само тело от первого лица не рисуется, поэтому они чуть выдвинуты вперёд.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class LotusLegs {
    /** На сколько ноги впереди своего настоящего места, в блоках: глаза — прямо над тазом. */
    private static final float FORWARD = 0.16f;

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.getCameraEntity() != p || !mc.options.getCameraType().isFirstPerson() || p.isInvisible()) return;
        float sit = BodyPose.sit(p);
        if (sit <= 0.5f) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 at = p.getPosition(pt).subtract(event.getCamera().getPosition());
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(at.x, at.y - BodyPose.SIT_DROP * sit, at.z);
        // Как LivingEntityRenderer и PlayerRenderer ставят модель.
        ps.mulPose(Axis.YP.rotationDegrees(180f - Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot)));
        ps.translate(0f, 0f, -FORWARD);
        ps.scale(-0.9375f, -0.9375f, 0.9375f);
        ps.translate(0f, -1.501f, 0f);
        var buffers = mc.renderBuffers().bufferSource();
        SplitLegs.render(ps, buffers, p.getSkin().texture(), mc.getEntityRenderDispatcher().getPackedLightCoords(p, pt), OverlayTexture.NO_OVERLAY,
                p.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG));
        ps.popPose();
        buffers.endBatch();
    }

    private LotusLegs() {}
}