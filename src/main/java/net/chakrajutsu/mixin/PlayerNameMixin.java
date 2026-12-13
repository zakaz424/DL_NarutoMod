package net.chakrajutsu.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import net.chakrajutsu.client.MoveAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Тело в рывке наклонено или делает сальто, а имя над головой остаётся ровным. */
@Mixin(PlayerRenderer.class)
public abstract class PlayerNameMixin {
    @Unique
    private boolean chakrajutsu$upright;

    @Inject(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V", at = @At("HEAD"))
    private void chakrajutsu$keepName(AbstractClientPlayer p, Component name, PoseStack ps, MultiBufferSource buffers, int light, float partial, CallbackInfo ci) {
        chakrajutsu$upright = MoveAnim.nameUpright(p, ps);
    }

    @Inject(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V", at = @At("RETURN"))
    private void chakrajutsu$dropName(AbstractClientPlayer p, Component name, PoseStack ps, MultiBufferSource buffers, int light, float partial, CallbackInfo ci) {
        if (chakrajutsu$upright) ps.popPose();
        chakrajutsu$upright = false;
    }
}