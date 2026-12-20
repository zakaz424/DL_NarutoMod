package net.chakrajutsu.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → клиенты: что лежит в слоте «в зубах» у игрока entityId (пусто — ничего). */
public record TeethPayload(int entityId, ItemStack stack) implements CustomPacketPayload {
    public static final Type<TeethPayload> TYPE = new Type<>(ChakraJutsuMod.id("teeth"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TeethPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TeethPayload::entityId, ItemStack.OPTIONAL_STREAM_CODEC, TeethPayload::stack, TeethPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
