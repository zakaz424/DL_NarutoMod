package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.entity.DummyEntity;

/** Манекен — модель игрока с соломенной «кожей»: стойку, удары и дрожь сломанных частей ей ставит то же, что и игроку (PlayerModelMixin). */
public class DummyRenderer extends LivingEntityRenderer<DummyEntity, PlayerModel<DummyEntity>> {
    private static final ResourceLocation TEXTURE = ChakraJutsuMod.id("textures/entity/training_dummy.png");

    public DummyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(DummyEntity dummy) {
        return TEXTURE;
    }

    @Override
    protected boolean shouldShowName(DummyEntity dummy) {
        return dummy.hasCustomName() && super.shouldShowName(dummy);
    }

    @Override
    protected void scale(DummyEntity dummy, PoseStack ps, float partialTick) {
        ps.scale(0.9375f, 0.9375f, 0.9375f);
    }
}
