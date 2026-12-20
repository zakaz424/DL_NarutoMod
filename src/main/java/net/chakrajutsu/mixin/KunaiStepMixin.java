package net.chakrajutsu.mixin;

import net.minecraft.world.entity.Entity;
import net.chakrajutsu.entity.ThrownKunai;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Кунай, торчащий из стены, — опора: на нём стоят и от него отпрыгивают. Сверху держит, снизу и сбоку не мешает (ThrownKunai.bears). */
@Mixin(Entity.class)
public abstract class KunaiStepMixin {
    @Inject(method = "canCollideWith", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$kunaiStep(Entity other, CallbackInfoReturnable<Boolean> cir) {
        if (other instanceof ThrownKunai kunai && kunai.bears((Entity) (Object) this)) cir.setReturnValue(true);
    }
}
