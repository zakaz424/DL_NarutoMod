package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: кнопка рассеивания — убрать свои клоны и туман, рассеять сложенные печати. clones — только клонов, остальное не трогать. */
public record DispelPayload(boolean clones) implements CustomPacketPayload {
    public static final Type<DispelPayload> TYPE = new Type<>(ChakraJutsuMod.id("dispel"));
    public static final StreamCodec<ByteBuf, DispelPayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, DispelPayload::clones, DispelPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
