package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → все рядом: чакра сработала, и её видно один миг (client.ChakraFlash). SHIELD и OX: место — от ступней игрока, направление — к тому,
 * откуда ударили; у SHIELD power — сколько щита осталось (0…1, 0 — разбит). PUSH: место в мире, power — сила прыжка. PIERCE: середина цели и куда летит. WEDGE: летит с Кабаном на удар насквозь, power — сколько секунд рисовать клин.
 */
public record FlashPayload(int kind, int entityId, double x, double y, double z, float dx, float dy, float dz, float power) implements CustomPacketPayload {
    public static final int SHIELD = 0, OX = 1, PUSH = 2, PIERCE = 3, WEDGE = 4;
    public static final Type<FlashPayload> TYPE = new Type<>(ChakraJutsuMod.id("flash"));
    public static final StreamCodec<ByteBuf, FlashPayload> STREAM_CODEC = StreamCodec.of((b, v) -> {
        b.writeByte(v.kind);
        b.writeInt(v.entityId);
        b.writeDouble(v.x).writeDouble(v.y).writeDouble(v.z);
        b.writeFloat(v.dx).writeFloat(v.dy).writeFloat(v.dz).writeFloat(v.power);
    }, b -> new FlashPayload(b.readByte(), b.readInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
