package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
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
 * Медитация от первого лица: опустил взгляд — видишь своё туловище и скрещённые ноги. Ноги — те же, что видят остальные (SplitLegs).
 * Глаза — прямо над шеей, поэтому туловище отодвинуто чуть назад, а ноги — чуть вперёд.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class LotusLegs {
    /** На сколько ноги впереди своего настоящего места, а туловище — позади, в блоках. */
    private static final float FORWARD = 0.06f, BACK = 0.16f;

    private static ModelPart body, jacket;

    private static ModelPart torso(int v, CubeDeformation d) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, v).addBox(-4f, 0f, -2f, 8f, 12f, 4f, d), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("body");
    }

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
        ps.scale(-0.9375f, -0.9375f, 0.9375f);
        ps.translate(0f, -1.501f, 0f);
        var buffers = mc.renderBuffers().bufferSource();
        var skin = p.getSkin().texture();
        int light = mc.getEntityRenderDispatcher().getPackedLightCoords(p, pt);
        ps.translate(0f, 0f, -FORWARD);
        SplitLegs.render(ps, buffers, skin, light, OverlayTexture.NO_OVERLAY, p.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG));
        ps.translate(0f, 0f, FORWARD + BACK);
        if (body == null) {
            body = torso(16, CubeDeformation.NONE);
            jacket = torso(32, new CubeDeformation(0.25f));
        }
        body.render(ps, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        if (p.isModelPartShown(PlayerModelPart.JACKET)) jacket.render(ps, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
        buffers.endBatch();
    }

    private LotusLegs() {}
}