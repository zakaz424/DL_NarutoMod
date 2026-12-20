package net.chakrajutsu.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.client.FlickerCam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Камера от третьего лица плавно едет за своим персонажем, который зашёл мерцанием за спину (FlickerCam). До отъезда: он ещё проверит стены. */
@Mixin(Camera.class)
public abstract class FlickerCamMixin {
    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Shadow
    public abstract Vec3 getPosition();

    @Inject(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V", shift = At.Shift.AFTER))
    private void chakrajutsu$flicker(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partialTick, CallbackInfo ci) {
        Vec3 shift = detached && entity instanceof LocalPlayer ? FlickerCam.shift() : null;
        if (shift != null) setPosition(getPosition().add(shift));
    }
}