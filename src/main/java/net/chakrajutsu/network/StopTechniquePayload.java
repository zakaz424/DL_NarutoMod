package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: ЛКМ рассеивает действующую боевую технику (огненный шар). */
public record StopTechniquePayload() implements CustomPacketPayload {
    public static final StopTechniquePayload INSTANCE = new StopTechniquePayload();
    public static final Type<StopTechniquePayload> TYPE = new Type<>(ChakraJutsuMod.id("stop_technique"));
    public static final StreamCodec<ByteBuf, StopTechniquePayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
