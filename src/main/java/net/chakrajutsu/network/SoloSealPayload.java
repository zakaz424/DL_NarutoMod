package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: отпустил ЛКМ, держа одиночную печать seal (SoloSeals). */
public record SoloSealPayload(int seal) implements CustomPacketPayload {
    public static final Type<SoloSealPayload> TYPE = new Type<>(ChakraJutsuMod.id("solo_seal"));
    public static final StreamCodec<ByteBuf, SoloSealPayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, SoloSealPayload::seal, SoloSealPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}