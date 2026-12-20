package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Тяжёлое приземление на чакре. Клиент → сервер: приземлился сам (номер не важен). Сервер → наблюдатели: этот игрок. fall — скорость падения, блоков в тик. */
public record LandingPayload(int entityId, float fall) implements CustomPacketPayload {
    public static final Type<LandingPayload> TYPE = new Type<>(ChakraJutsuMod.id("landing"));
    public static final StreamCodec<ByteBuf, LandingPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LandingPayload::entityId, ByteBufCodecs.FLOAT, LandingPayload::fall, LandingPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
