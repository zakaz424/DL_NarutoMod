package net.chakrajutsu.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.chakrajutsu.chakra.WallState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Тряска на стене: ванильный клиент каждый тик выталкивает игрока из блока, если колонна у его ступней
 * «душит» (moveTowardsClosestSpace). На стене ступни стоят на её поверхности — колонна внутри стены, и игрока
 * толкало от стены на 0,1, а прижим возвращал обратно. На стене это выталкивание не нужно.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerWallMixin {
    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$noPushOnWall(double x, double z, CallbackInfo ci) {
        if (WallState.side((LocalPlayer) (Object) this) >= 0) ci.cancel();
    }
}