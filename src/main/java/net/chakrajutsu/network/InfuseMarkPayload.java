package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → клиент: маркеры наполнения без цифр.
 * THRESHOLD — в технику влит минимум, она сработает (виньетка); MAX_ON / MAX_OFF — упёрся в максимум по контролю
 * (чакра «вытекает» из индикатора) и перестал.
 */
public record InfuseMarkPayload(int kind) implements CustomPacketPayload {
    public static final int THRESHOLD = 1, MAX_ON = 2, MAX_OFF = 3,
            /** Каст сбит ударом: колесо закрывается, печати рассыпаются. */
            INTERRUPT = 4,
            /** /dev sense: показать или убрать сферы чутья (client.DevSense). */
            DEV_SENSE_ON = 5, DEV_SENSE_OFF = 6,
            /** Сюрикен оборвал складывание печатей (ShurikenBreak): незаконченная цепочка рассыпается, стойка и точки целы. */
            SEAL_BREAK = 7;
    public static final Type<InfuseMarkPayload> TYPE = new Type<>(ChakraJutsuMod.id("infuse_mark"));
    public static final StreamCodec<ByteBuf, InfuseMarkPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, InfuseMarkPayload::kind,
            InfuseMarkPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
