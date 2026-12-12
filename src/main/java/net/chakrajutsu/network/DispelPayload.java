package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: кнопка рассеивания — убрать свои клоны и туман, рассеять сложенные печати. */
public record DispelPayload() implements CustomPacketPayload {
    public static final DispelPayload INSTANCE = new DispelPayload();
    public static final Type<DispelPayload> TYPE = new Type<>(ChakraJutsuMod.id("dispel"));
    public static final StreamCodec<ByteBuf, DispelPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
