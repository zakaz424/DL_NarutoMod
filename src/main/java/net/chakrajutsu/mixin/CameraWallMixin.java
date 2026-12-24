package net.chakrajutsu.mixin;

import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.client.BodyPose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Камера на стене опирается на глаза повёрнутого тела (ступни на стене + нормаль × 1,62), а не на y + 1,62.
 * От первого лица — прямо в глазах; от третьего — отъезд назад по взгляду от этой точки с ванильной
 * проверкой столкновений (камера не залезает в стену).
 */
@Mixin(Camera.class)
public abstract class CameraWallMixin {
    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Shadow
    public abstract Vec3 getPosition();

    @Shadow
    protected abstract void move(float zoom, float dy, float dx);

    @Shadow
    private float getMaxZoom(float maxZoom) {
        throw new AssertionError();
    }

    @Inject(method = "setup", at = @At("TAIL"))
    private void chakrajutsu$wallEye(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partialTick, CallbackInfo ci) {
        Vec3 feet = new Vec3(Mth.lerp(partialTick, entity.xo, entity.getX()), Mth.lerp(partialTick, entity.yo, entity.getY()),
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
        Vec3 vanillaEye = new Vec3(feet.x, getPosition().y, feet.z);
        if (detached) {
            // Ванильная точка опоры отъезда — y + высота глаз; на стене берём её же как «прежние глаза».
            vanillaEye = new Vec3(feet.x, feet.y + entity.getEyeHeight(), feet.z);
        }
        Vec3 eye = BodyPose.cameraEye(entity, feet, detached ? vanillaEye : getPosition());
        if (detached && !reverse && net.chakrajutsu.client.ShoulderCam.place((Camera) (Object) this, level, entity, eye != null && Double.isFinite(eye.x + eye.y + eye.z) ? eye : vanillaEye))
            return; // из-за плеча (0.9.0.11)
        if (eye == null || !Double.isFinite(eye.x + eye.y + eye.z)) return; // NaN в камере вешает игру (Frustum)
        // Камера никогда не уходит в блоки: путь от безопасной точки (центр тела) к глазам проверяется на столкновение.
        Vec3 safe = entity.getBoundingBox().getCenter();
        if (partialTick < 1f) safe = safe.subtract(entity.getX() - feet.x, entity.getY() - feet.y, entity.getZ() - feet.z);
        BlockHitResult hit = level.clip(new ClipContext(safe, eye, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
        if (hit.getType() != HitResult.Type.MISS) {
            Vec3 dir = eye.subtract(safe);
            double len = dir.length();
            eye = len < 1.0E-4 ? safe : safe.add(dir.scale(Math.max(0.0, hit.getLocation().distanceTo(safe) - 0.15) / len));
        }
        setPosition(eye);
        if (detached) {
            float scale = entity instanceof LivingEntity living ? living.getScale() : 1.0F;
            float dist = net.neoforged.neoforge.client.ClientHooks.getDetachedCameraDistance((Camera) (Object) this, reverse, scale, 4.0F);
            float free = getMaxZoom(dist * scale + 0.15F);
            // Запас 0,15 до блока всегда: на стене отъезд идёт отвесно в пол.
            move(-Math.max(0.0F, free - 0.15F), 0.0F, 0.0F);
        }
    }
}