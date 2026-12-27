package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → игрок: выбранное слияние стихий (chakra.NatureFusion), пустая строка — не выбрано. Клиент пока только хранит его. */
public record FusionPayload(String id) implements CustomPacketPayload {
    public static final Type<FusionPayload> TYPE = new Type<>(ChakraJutsuMod.id("fusion"));
    public static final StreamCodec<ByteBuf, FusionPayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(32), FusionPayload::id, FusionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}