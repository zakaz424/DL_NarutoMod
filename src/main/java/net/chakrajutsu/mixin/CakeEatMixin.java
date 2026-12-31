package net.chakrajutsu.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Торт, поставленный блоком, ест не событие «доел предмет» (JutsuServer.onAte), а CakeBlock.eat — и чакру не восстанавливал (0.9.1.9).
 * Съел кусок (и торт со свечой тоже идёт сюда) — то же, что обычная еда с той же сытостью.
 */
@Mixin(CakeBlock.class)
public abstract class CakeEatMixin {
    @Inject(method = "eat", at = @At("RETURN"))
    private static void chakrajutsu$ateSlice(LevelAccessor level, BlockPos pos, BlockState state, Player player, CallbackInfoReturnable<InteractionResult> cir) {
        if (player instanceof ServerPlayer sp && cir.getReturnValue().consumesAction()) net.chakrajutsu.jutsu.JutsuServer.ateCake(sp);
    }
}