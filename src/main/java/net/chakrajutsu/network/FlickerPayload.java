package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: Телесное мерцание без печатей, двойным нажатием клавиши движения (вперёд, влево: −1, 0 или 1) или прыжка (up — вверх). */
public record FlickerPayload(int forward, int strafe, boolean up) implements CustomPacketPayload {
    public static final Type<FlickerPayload> TYPE = new Type<>(ChakraJutsuMod.id("flicker"));
    public static final StreamCodec<ByteBuf, FlickerPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FlickerPayload::forward,
            ByteBufCodecs.VAR_INT, FlickerPayload::strafe,
            ByteBufCodecs.BOOL, FlickerPayload::up,
            FlickerPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}