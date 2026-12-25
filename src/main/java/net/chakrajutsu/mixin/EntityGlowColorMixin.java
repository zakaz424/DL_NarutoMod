package net.chakrajutsu.mixin;

import net.minecraft.world.entity.Entity;
import net.chakrajutsu.client.EnemyGlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Цвет контура противника — синий, как чакра (только у клиента). */
@Mixin(Entity.class)
public abstract class EntityGlowColorMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$enemy(CallbackInfoReturnable<Integer> cir) {
        if (EnemyGlow.lit((Entity) (Object) this)) cir.setReturnValue(EnemyGlow.color((Entity) (Object) this));
        else if (net.chakrajutsu.client.SoloSeal.pulseSilhouette((Entity) (Object) this)) cir.setReturnValue(net.chakrajutsu.client.SoloSeal.PULSE_COLOR);
    }
}