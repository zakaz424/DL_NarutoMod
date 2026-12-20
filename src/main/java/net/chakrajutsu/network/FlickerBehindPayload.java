package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → клиенты, которые видят игрока, и ему самому: зашёл мерцанием за спину. Откуда исчез, куда был повёрнут и где появится;
 * показ целиком на клиенте (FlickerSmear): штрихами вверх, пауза, сверху вниз на новом месте.
 */
public record FlickerBehindPayload(int entityId, double x, double y, double z, float yaw, double toX, double toY, double toZ) implements CustomPacketPayload {
    public static final Type<FlickerBehindPayload> TYPE = new Type<>(ChakraJutsuMod.id("flicker_behind"));
    public static final StreamCodec<ByteBuf, FlickerBehindPayload> STREAM_CODEC = StreamCodec.of((b, m) -> {
        VarInt.write(b, m.entityId);
        b.writeDouble(m.x).writeDouble(m.y).writeDouble(m.z).writeFloat(m.yaw).writeDouble(m.toX).writeDouble(m.toY).writeDouble(m.toZ);
    }, b -> new FlickerBehindPayload(VarInt.read(b), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readDouble(), b.readDouble(), b.readDouble()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}