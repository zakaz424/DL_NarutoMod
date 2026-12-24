package net.chakrajutsu.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Поставить камеру в точку (вид из-за плеча, client.ShoulderCam). */
@Mixin(Camera.class)
public interface CameraAccess {
    @Invoker("setPosition")
    void chakrajutsu$setPosition(Vec3 pos);
}