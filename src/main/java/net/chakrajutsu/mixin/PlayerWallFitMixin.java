package net.chakrajutsu.mixin;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.chakrajutsu.chakra.WallState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ваниль проверяет, помещается ли игрок, обычным вертикальным хитбоксом. На стене и потолке он уходит в блоки,
 * и игрок сам «пригибался» — шёл втрое медленнее. Место для тела там проверяет сам мод (ClientMovement).
 */
@Mixin(Player.class)
public abstract class PlayerWallFitMixin {
    @Inject(method = "canPlayerFitWithinBlocksAndEntitiesWhen", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$fitsOnWall(Pose pose, CallbackInfoReturnable<Boolean> cir) {
        if (WallState.side((Player) (Object) this) >= 0) cir.setReturnValue(true);
    }

    /** С Shift ваниль не даёт сойти с края; на воде опоры под ногами для неё нет, и персонаж замирал на месте. */
    @Inject(method = "isStayingOnGroundSurface", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$sneakOnWater(CallbackInfoReturnable<Boolean> cir) {
        if (WallState.onWater((Player) (Object) this)) cir.setReturnValue(false);
    }
}