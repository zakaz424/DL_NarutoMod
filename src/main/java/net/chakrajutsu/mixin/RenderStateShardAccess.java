package net.chakrajutsu.mixin;

import net.minecraft.client.renderer.RenderStateShard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Имя типа отрисовки: по нему маска Бьякугана узнаёт слои чакры (client.ByakuganMask). */
@Mixin(RenderStateShard.class)
public interface RenderStateShardAccess {
    @Accessor("name")
    String chakrajutsu$name();
}