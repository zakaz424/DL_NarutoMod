package net.chakrajutsu.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.chakrajutsu.client.MistClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** В тумане видны силуэты тех, кто копит чакру (контур, как у ванильного свечения). */
@Mixin(Minecraft.class)
public abstract class MistSilhouetteMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
    private void chakrajutsu$mistSilhouette(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && (MistClient.silhouette(entity) || net.chakrajutsu.client.SoloSeal.pulseSilhouette(entity))) cir.setReturnValue(true);
    }
}