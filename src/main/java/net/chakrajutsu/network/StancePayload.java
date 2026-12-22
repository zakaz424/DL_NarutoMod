package net.chakrajutsu.network;

import java.util.List;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Боевая стойка (chakra.Stance), печати по номерам. Клиент → сервер: собрал в колесе. Сервер → игрок: какая стойка сейчас. */
public record StancePayload(List<Integer> seals) implements CustomPacketPayload {
    /** Запас сверх Stance.MAX: длиннее сервер обрежет сам. */
    public static final int MAX_SEALS = 16;
    public static final Type<StancePayload> TYPE = new Type<>(ChakraJutsuMod.id("stance"));
    public static final StreamCodec<ByteBuf, StancePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_SEALS)), StancePayload::seals, StancePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
