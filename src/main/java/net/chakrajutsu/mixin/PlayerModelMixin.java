package net.chakrajutsu.mixin;

import net.minecraft.client.model.HumanoidModel;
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
    /**
     * Модель одна на всех игроков, а ванилла каждый кадр выставляет не все поля частей (наклон головы и корпуса вбок, сдвиги).
     * Поэтому перед кадром все части возвращаются в исходную позу: поза удара, дрожь или рывок одного игрока не остаются на модели.
     */
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void chakrajutsu$resetPose(LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        PlayerModel<?> m = (PlayerModel<?>) (Object) this;
        for (net.minecraft.client.model.geom.ModelPart part : new net.minecraft.client.model.geom.ModelPart[] {m.head, m.hat, m.body, m.jacket,
                m.rightArm, m.leftArm, m.rightSleeve, m.leftSleeve, m.rightLeg, m.leftLeg, m.rightPants, m.leftPants}) part.resetPose();
        // Предмет в зубах: рука пустая и не вытянута вперёд, будто всё ещё его держит.
        if (net.chakrajutsu.client.TeethItem.hideInHand(entity)) {
            if (m.rightArmPose == HumanoidModel.ArmPose.ITEM) m.rightArmPose = HumanoidModel.ArmPose.EMPTY;
            if (m.leftArmPose == HumanoidModel.ArmPose.ITEM) m.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        }
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void chakrajutsu$movePose(LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer p) {
            MoveAnim.ninjaLegs((PlayerModel<?>) (Object) this, p);
            MoveAnim.pose((PlayerModel<?>) (Object) this, p);
            KunaiStance.pose((PlayerModel<?>) (Object) this, p);
            DuelAnim.pose((PlayerModel<?>) (Object) this, p, limbSwing, limbSwingAmount, headYaw, headPitch);
            net.chakrajutsu.client.BreathAnim.pose((PlayerModel<?>) (Object) this, p);
            net.chakrajutsu.client.HandAnimation.arms((PlayerModel<?>) (Object) this, p);
            net.chakrajutsu.client.NinjaRun.pose((PlayerModel<?>) (Object) this, p);
            net.chakrajutsu.client.NinjaHangs.pose((PlayerModel<?>) (Object) this, p);
            net.chakrajutsu.client.NinjaLeaps.pose((PlayerModel<?>) (Object) this, p);
            net.chakrajutsu.client.ItachiThrow.pose((PlayerModel<?>) (Object) this, p);
            net.chakrajutsu.client.BijuPose.pose((PlayerModel<?>) (Object) this, p, limbSwing, limbSwingAmount);
            net.chakrajutsu.client.BijuRun.pose((PlayerModel<?>) (Object) this, p);
            net.chakrajutsu.client.LimbWounds.pose((PlayerModel<?>) (Object) this, p);
            net.chakrajutsu.client.WeightDropClient.pose((PlayerModel<?>) (Object) this, p);
        } else if (entity instanceof net.chakrajutsu.entity.DummyEntity d) {
            DuelAnim.pose((PlayerModel<?>) (Object) this, d, limbSwing, limbSwingAmount, headYaw, headPitch);
            net.chakrajutsu.client.LimbWounds.pose((PlayerModel<?>) (Object) this, d);
        } else if (entity instanceof net.chakrajutsu.entity.CloneEntity) {
            net.chakrajutsu.client.BreathAnim.pose((PlayerModel<?>) (Object) this, entity);
            net.chakrajutsu.client.BijuPose.pose((PlayerModel<?>) (Object) this, entity, limbSwing, limbSwingAmount);
            net.chakrajutsu.client.BijuRun.pose((PlayerModel<?>) (Object) this, entity);
        }
    }
}
