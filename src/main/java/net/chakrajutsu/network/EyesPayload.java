package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → игрок и все, кто его видит: какие у него глаза (jutsu.Dojutsu; 0 — обычные). moment — что сейчас случилось: включил (ON), применил технику (USE). */
public record EyesPayload(int entityId, int eyes, int moment) implements CustomPacketPayload {
    public static final int NOTHING = 0, ON = 1, USE = 2;
    public static final Type<EyesPayload> TYPE = new Type<>(ChakraJutsuMod.id("eyes"));
    public static final StreamCodec<ByteBuf, EyesPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EyesPayload::entityId,
            ByteBufCodecs.VAR_INT, EyesPayload::eyes,
            ByteBufCodecs.VAR_INT, EyesPayload::moment,
            EyesPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
