package net.chakrajutsu.mixin;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.chakrajutsu.client.FlickerSmear;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Заходит мерцанием за спину: вместо модели, тени и имени рисуются штрихи (FlickerSmear). */
@Mixin(EntityRenderDispatcher.class)
public abstract class FlickerHideMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$flicker(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (FlickerSmear.hides(entity)) cir.setReturnValue(false);
    }
}