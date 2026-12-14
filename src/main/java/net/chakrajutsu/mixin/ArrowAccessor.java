package net.chakrajutsu.mixin;

import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Воткнулась ли стрела в блок. */
@Mixin(AbstractArrow.class)
public interface ArrowAccessor {
    @Accessor("inGround")
    boolean chakrajutsu$inGround();
}
