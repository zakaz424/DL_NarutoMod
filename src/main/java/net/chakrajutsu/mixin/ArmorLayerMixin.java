package net.chakrajutsu.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.chakrajutsu.client.SitArmor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** В позе лотоса поножи и ботинки рисуются на согнутых ногах. */
@Mixin(HumanoidArmorLayer.class)
public abstract class ArmorLayerMixin {
    @ModifyVariable(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At("HEAD"), argsOnly = true)
    private HumanoidModel<?> chakrajutsu$sit(HumanoidModel<?> model, PoseStack ps, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot) {
        HumanoidModel<?> sit = SitArmor.of(entity, slot);
        return sit == null ? model : sit;
    }
}
