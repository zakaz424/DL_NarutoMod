package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Клиент → сервер: кнопка вливания чакры нажата (true) или отпущена (false) и ввод движения в этот момент
 * (вперёд/назад, влево/вправо: −1…1) — для техник, направленных клавишами (Телесное мерцание).
 */
public record ChakraInfusePayload(boolean pressed, float forward, float strafe) implements CustomPacketPayload {
    public static final Type<ChakraInfusePayload> TYPE = new Type<>(ChakraJutsuMod.id("chakra_infuse"));
    public static final StreamCodec<ByteBuf, ChakraInfusePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ChakraInfusePayload::pressed,
            ByteBufCodecs.FLOAT, ChakraInfusePayload::forward,
            ByteBufCodecs.FLOAT, ChakraInfusePayload::strafe,
            ChakraInfusePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
