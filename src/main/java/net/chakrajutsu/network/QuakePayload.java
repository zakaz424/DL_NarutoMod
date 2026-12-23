package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → все рядом: ударная волна от приземления со Змеёй и Быком (jutsu.OxQuake) — где и какого радиуса. */
public record QuakePayload(double x, double y, double z, float radius) implements CustomPacketPayload {
    public static final Type<QuakePayload> TYPE = new Type<>(ChakraJutsuMod.id("quake"));
    public static final StreamCodec<ByteBuf, QuakePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, QuakePayload::x,
            ByteBufCodecs.DOUBLE, QuakePayload::y,
            ByteBufCodecs.DOUBLE, QuakePayload::z,
            ByteBufCodecs.FLOAT, QuakePayload::radius,
            QuakePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
