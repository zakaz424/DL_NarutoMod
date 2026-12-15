package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: соскальзывая, ударил кунаем по этому блоку — зарубка на стене. */
public record WallMarkPayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<WallMarkPayload> TYPE = new Type<>(ChakraJutsuMod.id("wall_mark"));
    public static final StreamCodec<ByteBuf, WallMarkPayload> STREAM_CODEC = BlockPos.STREAM_CODEC.map(WallMarkPayload::new, WallMarkPayload::pos);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}