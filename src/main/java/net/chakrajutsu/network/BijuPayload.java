package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → все рядом: сколько хвостов у покрова игрока, 0 — покрова нет (client.BijuCloak). */
public record BijuPayload(int entityId, int stage) implements CustomPacketPayload {
    public static final Type<BijuPayload> TYPE = new Type<>(ChakraJutsuMod.id("biju"));
    public static final StreamCodec<ByteBuf, BijuPayload> STREAM_CODEC = StreamCodec.of((b, v) -> {
        b.writeInt(v.entityId);
        b.writeByte(v.stage);
    }, b -> new BijuPayload(b.readInt(), b.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
