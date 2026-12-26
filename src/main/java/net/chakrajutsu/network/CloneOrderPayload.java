package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Клиент → сервер: приказ из колеса клонов (H). order — Order.ordinal(); who — id одного клона или -1 (всем своим теневым);
 * target — на кого смотрел хозяин в миг приказа (-1 — ни на кого); jutsu — можно ли клонам техники: -1 не менять, 0 нет, 1 да.
 * Сервер сам проверяет, что клон свой, а цель — живая и рядом.
 */
public record CloneOrderPayload(int order, int who, int target, int jutsu) implements CustomPacketPayload {
    public static final Type<CloneOrderPayload> TYPE = new Type<>(ChakraJutsuMod.id("clone_order"));
    public static final StreamCodec<ByteBuf, CloneOrderPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CloneOrderPayload::order, ByteBufCodecs.INT, CloneOrderPayload::who,
            ByteBufCodecs.INT, CloneOrderPayload::target, ByteBufCodecs.INT, CloneOrderPayload::jutsu, CloneOrderPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
