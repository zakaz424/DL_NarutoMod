package net.chakrajutsu.mixin;

import net.chakrajutsu.client.ByakuganMask;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Частицы (огонь, молния, ветер, пыль техник) Бьякуган оставляет цветными: их тоже метит трафарет (0.9.0.18). */
@Mixin(ParticleEngine.class)
public abstract class ParticleMaskMixin {
    @Inject(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V", at = @At("HEAD"))
    private void chakrajutsu$maskOn(LightTexture light, Camera camera, float partial, Frustum frustum, java.util.function.Predicate<ParticleRenderType> types, CallbackInfo ci) {
        ByakuganMask.particles(true);
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V", at = @At("RETURN"))
    private void chakrajutsu$maskOff(LightTexture light, Camera camera, float partial, Frustum frustum, java.util.function.Predicate<ParticleRenderType> types, CallbackInfo ci) {
        ByakuganMask.particles(false);
    }
}