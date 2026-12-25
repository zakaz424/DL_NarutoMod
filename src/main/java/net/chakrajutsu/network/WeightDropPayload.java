package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сброс гирь, сервер → всем рядом (с 0.9.1.6 без клавиши: игрок снял гири и выбросил их из инвентаря): phase START — игрок entity
 * выпустил гири из рук (короткая поза: руки опускаются), THUD — гири ударились о землю в x, y, z с силой power (дрожь).
 */
public record WeightDropPayload(int entity, int phase, double x, double y, double z, float power) implements CustomPacketPayload {
    public static final int START = 1, THUD = 2;
    public static final Type<WeightDropPayload> TYPE = new Type<>(ChakraJutsuMod.id("weight_drop"));
    public static final StreamCodec<ByteBuf, WeightDropPayload> STREAM_CODEC = StreamCodec.of((b, v) -> {
        ByteBufCodecs.VAR_INT.encode(b, v.entity);
        ByteBufCodecs.VAR_INT.encode(b, v.phase);
        b.writeDouble(v.x);
        b.writeDouble(v.y);
        b.writeDouble(v.z);
        b.writeFloat(v.power);
    }, b -> new WeightDropPayload(ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}