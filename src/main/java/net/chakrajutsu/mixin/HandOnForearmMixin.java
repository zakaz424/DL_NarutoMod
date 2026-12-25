package net.chakrajutsu.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.chakrajutsu.client.BendPart;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.HumanoidArm;

/** Предмет в руке держится за предплечье: рука согнута в локте — предмет идёт за кистью. */
@Mixin({HumanoidModel.class, PlayerModel.class})
public abstract class HandOnForearmMixin {
    @Inject(method = "translateToHand", at = @At("TAIL"))
    private void chakrajutsu$alongForearm(HumanoidArm side, PoseStack ps, CallbackInfo ci) {
        HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
        BendPart arm = (BendPart) (Object) (side == HumanoidArm.LEFT ? m.leftArm : m.rightArm);
        if (arm.chakrajutsu$bendAngle() == 0f && arm.chakrajutsu$wrist() == 0f) return;
        ps.translate(0f, arm.chakrajutsu$bendAt() / 16f, 0f);
        ps.mulPose(Axis.XP.rotation(arm.chakrajutsu$bendAngle()));
        ps.translate(0f, -arm.chakrajutsu$bendAt() / 16f, 0f);
        if (arm.chakrajutsu$wrist() == 0f) return;
        ps.translate(0f, arm.chakrajutsu$wristAt() / 16f, 0f);
        ps.mulPose(Axis.XP.rotation(arm.chakrajutsu$wrist()));
        ps.translate(0f, -arm.chakrajutsu$wristAt() / 16f, 0f);
    }
}