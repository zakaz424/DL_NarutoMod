package net.chakrajutsu.mixin;

import net.minecraft.client.CameraType;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Прицел виден и в виде из-за плеча (client.ShoulderCam): камера смотрит туда же, куда персонаж, поэтому он точен. */
@Mixin(Gui.class)
public abstract class CrosshairShoulderMixin {
    @Redirect(method = "renderCrosshair", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CameraType;isFirstPerson()Z"))
    private boolean chakrajutsu$shoulderCrosshair(CameraType type) {
        return type.isFirstPerson() || net.chakrajutsu.client.ShoulderCam.active();
    }
}