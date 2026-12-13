package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.item.ModItems;

/** Летящий и воткнутый кунай — модель самого предмета остриём вперёд. */
final class KunaiRenderer extends EntityRenderer<ThrownKunai> {
    private static final float SIZE = 0.75f;

    private final ItemRenderer items;
    private final ItemStack stack = new ItemStack(ModItems.KUNAI.get());

    KunaiRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
    }

    @Override
    public void render(ThrownKunai kunai, float yaw, float partial, PoseStack ps, MultiBufferSource buffers, int light) {
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partial, kunai.yRotO, kunai.getYRot()) - 90f));
        ps.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partial, kunai.xRotO, kunai.getXRot())));
        float shake = kunai.shakeTime - partial;
        if (shake > 0f) ps.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(shake * 3f) * shake));
        ps.mulPose(Axis.XP.rotationDegrees(45f));
        ps.translate(-0.3f, 0f, 0f); // в блок уходит только остриё
        ps.scale(SIZE, SIZE, SIZE);
        ps.mulPose(Axis.ZP.rotationDegrees(-45f)); // на рисунке остриё смотрит вправо вверх
        items.renderStatic(stack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, ps, buffers, kunai.level(), kunai.getId());
        ps.popPose();
        super.render(kunai, yaw, partial, ps, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownKunai kunai) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
