package net.chakrajutsu.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.chakrajutsu.chakra.WallState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** С чакрой в ногах по рыхлому снегу ходят, как в кожаных ботинках: не проваливаются и потому не мёрзнут; Shift — провалиться. */
@Mixin(PowderSnowBlock.class)
public abstract class PowderSnowMixin {
    @Inject(method = "canEntityWalkOnPowderSnow", at = @At("HEAD"), cancellable = true)
    private static void chakrajutsu$chakraFeet(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player p && WallState.holdsSnow(p)) cir.setReturnValue(true);
    }
}