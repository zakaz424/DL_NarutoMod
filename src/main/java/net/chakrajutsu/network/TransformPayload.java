package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → наблюдатели и сам игрок: облик Превращения (id типа существа; пусто — снят). 0.9.1.9. */
public record TransformPayload(int entityId, String form) implements CustomPacketPayload {
    public static final Type<TransformPayload> TYPE = new Type<>(ChakraJutsuMod.id("transform"));
    public static final StreamCodec<ByteBuf, TransformPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TransformPayload::entityId,
            ByteBufCodecs.STRING_UTF8, TransformPayload::form,
            TransformPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}