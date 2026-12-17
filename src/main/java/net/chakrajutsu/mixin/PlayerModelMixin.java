package net.chakrajutsu.mixin;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.chakrajutsu.client.DuelAnim;
import net.chakrajutsu.client.KunaiStance;
import net.chakrajutsu.client.MoveAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Позы движений на чакре: после ванильной анимации руки и ноги ставит MoveAnim, стойку с кунаем — KunaiStance. Броня и предметы повторяют модель сами. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void chakrajutsu$movePose(LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer p) {
            MoveAnim.ninjaLegs((PlayerModel<?>) (Object) this, p);
            MoveAnim.pose((PlayerModel<?>) (Object) this, p);
            KunaiStance.pose((PlayerModel<?>) (Object) this, p);
            DuelAnim.pose((PlayerModel<?>) (Object) this, p);
            net.chakrajutsu.client.LimbWounds.pose((PlayerModel<?>) (Object) this, p);
        }
    }
}
