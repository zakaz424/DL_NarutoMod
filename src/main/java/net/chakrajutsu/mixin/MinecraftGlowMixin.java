package net.chakrajutsu.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.chakrajutsu.client.EnemyGlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Противник, до которого достанет рывок с ударом, обведён контуром. */
@Mixin(Minecraft.class)
public abstract class MinecraftGlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$enemy(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (EnemyGlow.lit(entity)) cir.setReturnValue(true);
    }
}