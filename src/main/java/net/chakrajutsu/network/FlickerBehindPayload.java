package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → клиенты, которые видят игрока (не ему самому): зашёл мерцанием за спину. Откуда исчез и куда был повёрнут;
 * показ целиком на клиенте (FlickerSmear): штрихами вверх, пауза, сверху вниз на новом месте.
 */
public record FlickerBehindPayload(int entityId, double x, double y, double z, float yaw) implements CustomPacketPayload {
    public static final Type<FlickerBehindPayload> TYPE = new Type<>(ChakraJutsuMod.id("flicker_behind"));
    public static final StreamCodec<ByteBuf, FlickerBehindPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FlickerBehindPayload::entityId,
            ByteBufCodecs.DOUBLE, FlickerBehindPayload::x,
            ByteBufCodecs.DOUBLE, FlickerBehindPayload::y,
            ByteBufCodecs.DOUBLE, FlickerBehindPayload::z,
            ByteBufCodecs.FLOAT, FlickerBehindPayload::yaw,
            FlickerBehindPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}