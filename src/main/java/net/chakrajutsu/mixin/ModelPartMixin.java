package net.chakrajutsu.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.chakrajutsu.client.BendDraw;
import net.chakrajutsu.client.BendPart;
import net.minecraft.client.model.geom.ModelPart;

/** Сустав у части модели: сгиб копируется вместе с позой (второй слой, броня) и сбрасывается вместе с ней. */
@Mixin(ModelPart.class)
public abstract class ModelPartMixin implements BendPart {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Unique private float chakrajutsu$angle, chakrajutsu$at;

    @Override
    public void chakrajutsu$bend(float angle, float at) {
        chakrajutsu$angle = angle;
        chakrajutsu$at = at;
    }

    @Override
    public float chakrajutsu$bendAngle() {
        return chakrajutsu$angle;
    }

    @Override
    public float chakrajutsu$bendAt() {
        return chakrajutsu$at;
    }

    @Inject(method = "copyFrom", at = @At("TAIL"))
    private void chakrajutsu$copyBend(ModelPart from, CallbackInfo ci) {
        BendPart b = (BendPart) (Object) from;
        chakrajutsu$angle = b.chakrajutsu$bendAngle();
        chakrajutsu$at = b.chakrajutsu$bendAt();
    }

    @Inject(method = "loadPose", at = @At("TAIL"))
    private void chakrajutsu$straighten(CallbackInfo ci) {
        chakrajutsu$angle = 0f;
    }

    @Inject(method = "compile", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$drawBent(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color, CallbackInfo ci) {
        if (chakrajutsu$angle == 0f) return;
        BendDraw.draw(cubes, pose, buffer, light, overlay, color, chakrajutsu$angle, chakrajutsu$at);
        ci.cancel();
    }
}