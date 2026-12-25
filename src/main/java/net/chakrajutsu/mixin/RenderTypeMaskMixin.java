package net.chakrajutsu.mixin;

import com.mojang.blaze3d.vertex.MeshData;
import net.chakrajutsu.client.ByakuganMask;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Слои чакры и техник отмечаются в трафарете, пока горит Бьякуган: там мир не обесцвечивается (0.9.0.18). */
@Mixin(RenderType.class)
public abstract class RenderTypeMaskMixin {
    @Inject(method = "draw", at = @At("HEAD"))
    private void chakrajutsu$maskOn(MeshData mesh, CallbackInfo ci) {
        ByakuganMask.begin((RenderType) (Object) this);
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private void chakrajutsu$maskOff(MeshData mesh, CallbackInfo ci) {
        ByakuganMask.end();
    }
}