package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Природа чакры (chakra.Nature). Клиент → сервер: выбрал в колесе стихий, value — номер стихии. Сервер → игрок: что выбрано и открыто,
 * value — упакованное число, как в ModAttachments.NATURE.
 */
public record NaturePayload(int value) implements CustomPacketPayload {
    public static final Type<NaturePayload> TYPE = new Type<>(ChakraJutsuMod.id("nature"));
    public static final StreamCodec<ByteBuf, NaturePayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, NaturePayload::value, NaturePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
