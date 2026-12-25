package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → все рядом: какая техника горит в ведущей руке игрока (client.HandJutsuFx). power — сила 0…1, hit — только что ударил ею. */
public record HandJutsuPayload(int entityId, int kind, float power, boolean hit) implements CustomPacketPayload {
    public static final int NONE = 0, RASENGAN = 1, CHIDORI = 2;
    public static final Type<HandJutsuPayload> TYPE = new Type<>(ChakraJutsuMod.id("hand_jutsu"));
    public static final StreamCodec<ByteBuf, HandJutsuPayload> STREAM_CODEC = StreamCodec.of((b, v) -> {
        b.writeInt(v.entityId);
        b.writeByte(v.kind);
        b.writeFloat(v.power);
        b.writeBoolean(v.hit);
    }, b -> new HandJutsuPayload(b.readInt(), b.readByte(), b.readFloat(), b.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
