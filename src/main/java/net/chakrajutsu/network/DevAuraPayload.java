package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.chakrajutsu.ChakraJutsuMod;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Сервер → клиент, только при /dev sense: своя аура (как её видят другие, с Крысой) и есть ли заряженные точки (0.9.0.18). */
public record DevAuraPayload(float aura, boolean charged) implements CustomPacketPayload {
    public static final Type<DevAuraPayload> TYPE = new Type<>(ChakraJutsuMod.id("dev_aura"));
    public static final StreamCodec<ByteBuf, DevAuraPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, DevAuraPayload::aura, ByteBufCodecs.BOOL, DevAuraPayload::charged, DevAuraPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}