package net.chakrajutsu.mixin;

import net.minecraft.world.entity.Entity;
import net.chakrajutsu.client.ShieldAura;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Чакра в глазах: игрока с заряженными руками, ногами или туловищем видно дальше 64 блоков, на которых игра перестаёт рисовать игроков. */
@Mixin(Entity.class)
public abstract class SensedRangeMixin {
    @Inject(method = "shouldRenderAtSqrDistance", at = @At("RETURN"), cancellable = true)
    private void chakrajutsu$sensed(double distance, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && ShieldAura.seenFar((Entity) (Object) this, distance)) cir.setReturnValue(true);
    }
}