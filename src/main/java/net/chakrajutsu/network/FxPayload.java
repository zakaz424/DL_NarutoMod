package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → клиенты рядом: пиксельные частицы мода (effect.Fx, client.PixelFx). Поля — как у sendParticles. */
public record FxPayload(byte kind, int color, double x, double y, double z, short count, float dx, float dy, float dz, float speed)
        implements CustomPacketPayload {
    public static final Type<FxPayload> TYPE = new Type<>(ChakraJutsuMod.id("fx"));
    public static final StreamCodec<ByteBuf, FxPayload> STREAM_CODEC = StreamCodec.of((buf, m) -> {
        FriendlyByteBuf b = new FriendlyByteBuf(buf);
        b.writeByte(m.kind);
        b.writeInt(m.color);
        b.writeDouble(m.x);
        b.writeDouble(m.y);
        b.writeDouble(m.z);
        b.writeShort(m.count);
        b.writeFloat(m.dx);
        b.writeFloat(m.dy);
        b.writeFloat(m.dz);
        b.writeFloat(m.speed);
    }, buf -> {
        FriendlyByteBuf b = new FriendlyByteBuf(buf);
        return new FxPayload(b.readByte(), b.readInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readShort(), b.readFloat(), b.readFloat(),
                b.readFloat(), b.readFloat());
    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
