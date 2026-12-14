package net.chakrajutsu.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.client.KunaiStance;
import net.chakrajutsu.client.TeethItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Пока руки складывают печати, предмет в них не рисуется: он в зубах (TeethItem). Кунай в стойке рисует KunaiStance. */
@Mixin(PlayerItemInHandLayer.class)
public abstract class HandItemLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$itemInTeeth(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack ps,
                                       MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (TeethItem.hideInHand(entity) || KunaiStance.holds(entity, arm)) ci.cancel();
    }
}