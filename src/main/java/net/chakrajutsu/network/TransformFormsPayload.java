package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Превращение (0.9.1.9). Сервер → игрок: в кого можно превратиться (убитые, без боссов) и выбранный облик. Игрок → сервер: выбрал облик (forms пустой). */
public record TransformFormsPayload(List<String> forms, String chosen) implements CustomPacketPayload {
    public static final Type<TransformFormsPayload> TYPE = new Type<>(ChakraJutsuMod.id("transform_forms"));
    public static final StreamCodec<ByteBuf, TransformFormsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(512)), TransformFormsPayload::forms,
            ByteBufCodecs.STRING_UTF8, TransformFormsPayload::chosen,
            TransformFormsPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}