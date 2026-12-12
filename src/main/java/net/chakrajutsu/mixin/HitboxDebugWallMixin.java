package net.chakrajutsu.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.WallState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** F3+B: «уровень глаз» игрока на стене — плоскость поперёк повёрнутого хитбокса в 1,62 от стены. */
@Mixin(EntityRenderDispatcher.class)
public abstract class HitboxDebugWallMixin {
    @Redirect(method = "renderHitbox", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLineBox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;DDDDDDFFFF)V"))
    private static void chakrajutsu$wallEyePlane(PoseStack ps, VertexConsumer buf, double x0, double y0, double z0, double x1, double y1,
                                              double z1, float r, float g, float b, float a, PoseStack ps2, VertexConsumer buf2,
                                              Entity entity, float pt, float red, float green, float blue) {
        int side = WallState.side(entity);
        if (side < 0) {
            LevelRenderer.renderLineBox(ps, buf, x0, y0, z0, x1, y1, z1, r, g, b, a);
            return;
        }
        Vec3 n = WallState.out(side);
        double e = WallState.EYE, h = WallState.HALF;
        double cx = n.x * e, cy = n.y * e, cz = n.z * e;
        double ex = n.x != 0 ? 0.01 : h, ey = n.y != 0 ? 0.01 : h, ez = n.z != 0 ? 0.01 : h;
        LevelRenderer.renderLineBox(ps, buf, cx - ex, cy - ey, cz - ez, cx + ex, cy + ey, cz + ez, r, g, b, a);
    }
}