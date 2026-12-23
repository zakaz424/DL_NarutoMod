package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → все рядом: после слайда по воде поднялась стена воды (jutsu.WaterWall) — где, какой высоты, сколько тиков стоит. */
public record WaterWallPayload(double x, double y, double z, float height, int ticks) implements CustomPacketPayload {
    public static final Type<WaterWallPayload> TYPE = new Type<>(ChakraJutsuMod.id("water_wall"));
    public static final StreamCodec<ByteBuf, WaterWallPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, WaterWallPayload::x,
            ByteBufCodecs.DOUBLE, WaterWallPayload::y,
            ByteBufCodecs.DOUBLE, WaterWallPayload::z,
            ByteBufCodecs.FLOAT, WaterWallPayload::height,
            ByteBufCodecs.VAR_INT, WaterWallPayload::ticks,
            WaterWallPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
