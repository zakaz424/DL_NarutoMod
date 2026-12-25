package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: вид куная в ведущей руке (меню в медитации, Lotus). */
public record KunaiSkinPayload(int skin) implements CustomPacketPayload {
    public static final Type<KunaiSkinPayload> TYPE = new Type<>(ChakraJutsuMod.id("kunai_skin"));
    public static final StreamCodec<ByteBuf, KunaiSkinPayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, KunaiSkinPayload::skin, KunaiSkinPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}