package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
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
        // В бою надпись мешала бы меткам и картинке, а издалека — просто лишняя.
        return Minecraft.renderNames() && !Duel.active() && entityRenderDispatcher.distanceToSqr(dummy) < LABEL * LABEL;
    }

    /** Надпись о режиме видно с этого расстояния. */
    private static final double LABEL = 12;

    /** Вместо имени — что он сейчас делает; своё имя с бирки — перед этим. */
    @Override
    protected void renderNameTag(DummyEntity dummy, Component name, PoseStack ps, MultiBufferSource buffers, int light, float partialTick) {
        super.renderNameTag(dummy, dummy.hasCustomName() ? name.copy().append(" · ").append(dummy.label()) : dummy.label(), ps, buffers, light, partialTick);
    }

    @Override
    protected void scale(DummyEntity dummy, PoseStack ps, float partialTick) {
        ps.scale(0.9375f, 0.9375f, 0.9375f);
    }
}
