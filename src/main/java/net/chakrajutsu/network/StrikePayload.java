package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: долетел до противника ударом с налёта; speed — скорость налёта (блоков в тик), сервер её проверяет. */
public record StrikePayload(int target, float speed) implements CustomPacketPayload {
    public static final Type<StrikePayload> TYPE = new Type<>(ChakraJutsuMod.id("strike"));
    public static final StreamCodec<ByteBuf, StrikePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StrikePayload::target,
            ByteBufCodecs.FLOAT, StrikePayload::speed,
            StrikePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}