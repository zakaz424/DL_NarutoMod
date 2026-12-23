package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → наблюдатели и сам игрок: покровы чакры по областям тела и их стихии (BodyNature.packed); points — заряд каждой печати (BodyNature.points). */
public record ShroudPayload(int entityId, int packed, int points) implements CustomPacketPayload {
    public static final Type<ShroudPayload> TYPE = new Type<>(ChakraJutsuMod.id("shroud"));
    public static final StreamCodec<ByteBuf, ShroudPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShroudPayload::entityId,
            ByteBufCodecs.VAR_INT, ShroudPayload::packed,
            ByteBufCodecs.VAR_INT, ShroudPayload::points,
            ShroudPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
