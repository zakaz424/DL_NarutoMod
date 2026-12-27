package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер (0.9.1.8): свой клон на «Подбросе» подкинул хозяина (air — в воздухе вместо первого рывка). Клиент толкнул себя сам; сервер списывает инь клона. */
public record CloneTossPayload(int helper, boolean air) implements CustomPacketPayload {
    public static final Type<CloneTossPayload> TYPE = new Type<>(ChakraJutsuMod.id("clone_toss"));
    public static final StreamCodec<ByteBuf, CloneTossPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, CloneTossPayload::helper, ByteBufCodecs.BOOL, CloneTossPayload::air, CloneTossPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}