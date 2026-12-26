package net.chakrajutsu.mixin;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Подкат на бегу (ClientMovement, Mobility.slide): поза SLIDING у игрока — хитбокс в 0,6 блока, проходит под блоком на высоте одного.
 * Ваниль рисует её стоя (без поворота, как у ползком), поэтому тело кладёт MoveAnim.
 */
@Mixin(Player.class)
public abstract class PlayerSlideMixin {
    private static final EntityDimensions CHAKRAJUTSU$SLIDE = EntityDimensions.scalable(0.6f, 0.6f).withEyeHeight(net.chakrajutsu.jutsu.Mobility.SLIDE_EYE);

    @Inject(method = "getDefaultDimensions", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$slide(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (pose == Pose.SLIDING) cir.setReturnValue(CHAKRAJUTSU$SLIDE);
    }
}
