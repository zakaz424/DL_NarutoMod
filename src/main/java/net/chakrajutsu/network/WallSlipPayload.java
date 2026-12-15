package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: ступни соскользнули со стены, а до того поднялся по ней на climbed блоков. */
public record WallSlipPayload(float climbed) implements CustomPacketPayload {
    public static final Type<WallSlipPayload> TYPE = new Type<>(ChakraJutsuMod.id("wall_slip"));
    public static final StreamCodec<ByteBuf, WallSlipPayload> STREAM_CODEC = ByteBufCodecs.FLOAT.map(WallSlipPayload::new, WallSlipPayload::climbed);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}