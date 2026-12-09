package net.narutomod.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.narutomod.NarutoMod;

/** Клиент → сервер: кнопка вливания чакры нажата (true) или отпущена (false). */
public record ChakraInfusePayload(boolean pressed) implements CustomPacketPayload {
    public static final Type<ChakraInfusePayload> TYPE = new Type<>(NarutoMod.id("chakra_infuse"));
    public static final StreamCodec<ByteBuf, ChakraInfusePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ChakraInfusePayload::pressed, ChakraInfusePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
