package net.chakrajutsu.network;

import java.util.List;

import io.netty.buffer.ByteBuf;
import net.chakrajutsu.ChakraJutsuMod;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Сервер → клиент: строки дев-показа чакры (/dev chakra, 0.9.0.17); пустой список — выключить. Только для разработки, поэтому с цифрами. */
public record DevChakraPayload(List<String> lines) implements CustomPacketPayload {
    public static final Type<DevChakraPayload> TYPE = new Type<>(ChakraJutsuMod.id("dev_chakra"));
    public static final StreamCodec<ByteBuf, DevChakraPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64)), DevChakraPayload::lines,
            DevChakraPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}