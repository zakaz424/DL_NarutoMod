package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: ПКМ по печати стойки держат (seal) или отпустили (-1). Чакра идёт только в эту точку (Mobility). */
public record PointChargePayload(int seal) implements CustomPacketPayload {
    public static final Type<PointChargePayload> TYPE = new Type<>(ChakraJutsuMod.id("point_charge"));
    public static final StreamCodec<ByteBuf, PointChargePayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PointChargePayload::seal, PointChargePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}