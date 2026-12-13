package net.chakrajutsu.mixin;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.WallState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Игрок на стене: повёрнутый хитбокс и глаза в 1,62 от стены (прицел, удары, техники). */
@Mixin(Entity.class)
public abstract class EntityWallMixin {
    @ModifyVariable(method = "setBoundingBox", at = @At("HEAD"), argsOnly = true)
    private AABB chakrajutsu$wallBox(AABB box) {
        Entity self = (Entity) (Object) this;
        int side = WallState.side(self);
        return side < 0 ? box : WallState.box(self.position(), side);
    }

    /** Высота глаз — для воды у лица и прицела мобов: на стене глаза вровень со ступнями, на потолке ниже них. */
    @Inject(method = "getEyeY", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$wallEyeY(CallbackInfoReturnable<Double> cir) {
        Entity self = (Entity) (Object) this;
        int side = WallState.side(self);
        if (side >= 0) cir.setReturnValue(WallState.eye(self.position(), side).y);
    }

    @Inject(method = "getEyePosition()Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$wallEye(CallbackInfoReturnable<Vec3> cir) {
        Entity self = (Entity) (Object) this;
        int side = WallState.side(self);
        if (side >= 0) cir.setReturnValue(WallState.eye(self.position(), side));
    }

    @Inject(method = "getEyePosition(F)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    private void chakrajutsu$wallEyeLerp(float partialTick, CallbackInfoReturnable<Vec3> cir) {
        Entity self = (Entity) (Object) this;
        int side = WallState.side(self);
        if (side < 0) return;
        Vec3 feet = new Vec3(Mth.lerp(partialTick, self.xo, self.getX()), Mth.lerp(partialTick, self.yo, self.getY()),
                Mth.lerp(partialTick, self.zo, self.getZ()));
        cir.setReturnValue(WallState.eye(feet, side));
    }
}