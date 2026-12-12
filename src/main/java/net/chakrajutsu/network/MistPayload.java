package net.chakrajutsu.network;

import java.util.ArrayList;
import java.util.List;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → клиент: все облака тумана в измерении игрока (список целиком). own — туман выпустил он сам. */
public record MistPayload(List<Cloud> clouds) implements CustomPacketPayload {
    /** age — сколько тиков облаку уже есть (оно растёт первые секунды). */
    public record Cloud(double x, double y, double z, float radius, int age, boolean own) {}

    public static final Type<MistPayload> TYPE = new Type<>(ChakraJutsuMod.id("mist"));
    public static final StreamCodec<ByteBuf, MistPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeShort(p.clouds().size());
                for (Cloud c : p.clouds()) {
                    buf.writeDouble(c.x());
                    buf.writeDouble(c.y());
                    buf.writeDouble(c.z());
                    buf.writeFloat(c.radius());
                    buf.writeInt(c.age());
                    buf.writeBoolean(c.own());
                }
            },
            buf -> {
                int n = buf.readUnsignedShort();
                List<Cloud> list = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    list.add(new Cloud(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readInt(), buf.readBoolean()));
                }
                return new MistPayload(list);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}