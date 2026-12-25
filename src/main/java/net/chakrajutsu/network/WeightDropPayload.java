package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сброс гирь (0.9.1.3). Клиент → сервер: нажата клавиша (entity и всё прочее не важно). Сервер → всем рядом:
 * phase START — игрок entity начал снимать гири (поза), THUD — гири ударились о землю в x, y, z с силой power (дрожь, конец позы).
 */
public record WeightDropPayload(int entity, int phase, double x, double y, double z, float power) implements CustomPacketPayload {
    public static final int REQUEST = 0, START = 1, THUD = 2;
    public static final Type<WeightDropPayload> TYPE = new Type<>(ChakraJutsuMod.id("weight_drop"));
    public static final StreamCodec<ByteBuf, WeightDropPayload> STREAM_CODEC = StreamCodec.of((b, v) -> {
        ByteBufCodecs.VAR_INT.encode(b, v.entity);
        ByteBufCodecs.VAR_INT.encode(b, v.phase);
        b.writeDouble(v.x);
        b.writeDouble(v.y);
        b.writeDouble(v.z);
        b.writeFloat(v.power);
    }, b -> new WeightDropPayload(ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat()));

    public static WeightDropPayload request() {
        return new WeightDropPayload(0, REQUEST, 0, 0, 0, 0f);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}