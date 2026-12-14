package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Клиент → сервер: клавиша чакры kind нажата (true) или отпущена (false) и ввод движения в этот момент
 * (вперёд/назад, влево/вправо: −1…1) — для техник, направленных клавишами (Телесное мерцание).
 */
public record ChakraInfusePayload(int kind, boolean pressed, float forward, float strafe) implements CustomPacketPayload {
    /** Клавиша движения (ноги, туловище), клавиша техники, одна клавиша на всё или чакра в глаза. */
    public static final int BODY = 0, TECHNIQUE = 1, ANY = 2, EYES = 3;
    public static final Type<ChakraInfusePayload> TYPE = new Type<>(ChakraJutsuMod.id("chakra_infuse"));
    public static final StreamCodec<ByteBuf, ChakraInfusePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ChakraInfusePayload::kind,
            ByteBufCodecs.BOOL, ChakraInfusePayload::pressed,
            ByteBufCodecs.FLOAT, ChakraInfusePayload::forward,
            ByteBufCodecs.FLOAT, ChakraInfusePayload::strafe,
            ChakraInfusePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
