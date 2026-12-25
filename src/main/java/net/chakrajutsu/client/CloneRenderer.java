package net.chakrajutsu.client;

import java.util.UUID;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.entity.CloneEntity;
import net.chakrajutsu.network.HandPosePayload;

/**
 * Двойник рисуется моделью игрока со скином хозяина и его именем над головой. Хозяин складывает печати или вливает
 * чакру — руки двойника делают то же в тот же миг, заряжен щитом — вокруг двойника такая же аура (искры шлёт сервер, CloneEcho).
 * Хозяин сел в лотос — двойник сидит так же. Это только вид: чакры в нём нет.
 */
public class CloneRenderer extends LivingEntityRenderer<CloneEntity, PlayerModel<CloneEntity>> {
    private static final int[] FREE = {HandPosePayload.NONE, -1};
    private final PlayerModel<CloneEntity> wide, slim;

    public CloneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        wide = model;
        slim = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), ctx.getModelManager()));
        addLayer(new ItemInHandLayer<>(this, ctx.getItemInHandRenderer()) {
            @Override
            public void render(PoseStack ps, MultiBufferSource buffers, int light, CloneEntity clone, float limbSwing, float limbSwingAmount,
                               float partialTick, float age, float headYaw, float headPitch) {
                if (pose(clone)[0] == HandPosePayload.NONE) super.render(ps, buffers, light, clone, limbSwing, limbSwingAmount, partialTick, age, headYaw, headPitch);
            }
        });
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack ps, MultiBufferSource buffers, int light, CloneEntity clone, float limbSwing, float limbSwingAmount,
                               float partialTick, float age, float headYaw, float headPitch) {
                if (clone.sit(partialTick) > 0.5f && !clone.isInvisible()) {
                    SplitLegs.render(ps, buffers, skin(clone).texture(), light, getOverlayCoords(clone, 0f), true);
                }
                int[] pose = pose(clone);
                // У хозяина предмет в зубах — у двойника тоже, иначе их не спутать.
                ItemStack bites = clone.isInvisible() ? ItemStack.EMPTY : TeethItem.slot(owner(clone));
                TeethItem.renderOnHead(ps, buffers, light, clone, bites, getParentModel());
                if (pose[0] == HandPosePayload.NONE || clone.isInvisible()) return;
                ItemStack held = clone.getMainHandItem().isEmpty() ? clone.getOffhandItem() : clone.getMainHandItem();
                if (bites.isEmpty()) TeethItem.renderOnHead(ps, buffers, light, clone, held, getParentModel());
                HandAnimation.SealArmsLayer.renderSeal(ps, buffers, light, skin(clone), true, getOverlayCoords(clone, 0f), getParentModel(), pose, age, 0);
            }
        });
        addLayer(new ShieldAura.Layer<>(this, CloneRenderer::owner));
        addLayer(new EyeGlow.Layer<>(this, CloneRenderer::owner));
        addLayer(new BijuFx.Layer<>(this, CloneRenderer::owner));
    }

    /** Хозяин, если он рядом и виден клиенту. */
    private static AbstractClientPlayer owner(CloneEntity clone) {
        return clone.ownerId().map(clone.level()::getPlayerByUUID).orElse(null) instanceof AbstractClientPlayer p ? p : null;
    }

    /** Чем заняты руки хозяина; зацеп за стену двойник не повторяет. */
    private static int[] pose(CloneEntity clone) {
        AbstractClientPlayer owner = owner(clone);
        if (owner != null) {
            int[] pose = HandAnimation.poseOf(owner);
            if (pose[0] != HandPosePayload.GRAB) return pose;
        }
        return FREE;
    }

    private static PlayerSkin skin(CloneEntity clone) {
        UUID id = clone.ownerId().orElse(clone.getUUID());
        ClientPacketListener conn = Minecraft.getInstance().getConnection();
        PlayerInfo info = conn == null ? null : conn.getPlayerInfo(id);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(id);
    }

    @Override
    public void render(CloneEntity clone, float yaw, float partialTick, PoseStack ps, MultiBufferSource buffers, int light) {
        model = skin(clone).model() == PlayerSkin.Model.SLIM ? slim : wide;
        // Руки в печати рисует слой, ванильные на это время спрятаны.
        boolean arms = pose(clone)[0] == HandPosePayload.NONE;
        model.leftArm.visible = model.rightArm.visible = model.leftSleeve.visible = model.rightSleeve.visible = arms;
        // Лотос: таз опускается, прямые ноги спрятаны, скрещённые рисует слой.
        float sit = clone.sit(partialTick);
        model.leftLeg.visible = model.rightLeg.visible = model.leftPants.visible = model.rightPants.visible = sit <= 0.5f;
        ps.pushPose();
        ps.translate(0f, -BodyPose.SIT_DROP * sit, 0f);
        super.render(clone, yaw, partialTick, ps, buffers, light);
        ps.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(CloneEntity entity) {
        return skin(entity).texture();
    }

    @Override
    protected void scale(CloneEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(0.9375f, 0.9375f, 0.9375f);
    }
}
