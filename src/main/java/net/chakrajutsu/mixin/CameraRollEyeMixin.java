package net.chakrajutsu.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перекат от первого лица: глаза идут не к высоте позы, а к высоте глаз подката (Mobility.SLIDE_EYE) — тем же шагом, что ваниль
 * (половина остатка за тик), поэтому вниз и обратно плавно и без рывка при переходе в подкат, бег или прыжок. Хитбокс не меняется,
 * а точка ниже обычных глаз всегда внутри него — в блок камера не уходит. Когда опускать, решает ClientMovement.rollEyesDown.
 */
@Mixin(Camera.class)
public abstract class CameraRollEyeMixin {
    @Shadow
    private Entity entity;
    @Shadow
    private float eyeHeight;
    @Shadow
    private float eyeHeightOld;

    @Inject(method = "tick", at = @At("TAIL"))
    private void chakrajutsu$rollEye(CallbackInfo ci) {
        if (entity == null || !net.chakrajutsu.client.ClientMovement.rollEyesDown(entity)) return;
        float want = Math.min(entity.getEyeHeight(), net.chakrajutsu.jutsu.Mobility.SLIDE_EYE);
        eyeHeight = eyeHeightOld + (want - eyeHeightOld) * 0.5f;
    }
}