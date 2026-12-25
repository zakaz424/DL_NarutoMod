package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → клиент: одиночная печать сработала (SoloSeals). cooldownMs — откат (клиент не даёт сложить раньше), ticks — сколько длится
 * эффект, extra — число для клиента (длина рывка Тигра и Кабана в сотых блока, радиус Птицы, дальность Зайца).
 */
public record SoloSealFxPayload(int seal, int cooldownMs, int ticks, int extra) implements CustomPacketPayload {
    public static final Type<SoloSealFxPayload> TYPE = new Type<>(ChakraJutsuMod.id("solo_seal_fx"));
    public static final StreamCodec<ByteBuf, SoloSealFxPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SoloSealFxPayload::seal, ByteBufCodecs.VAR_INT, SoloSealFxPayload::cooldownMs,
            ByteBufCodecs.VAR_INT, SoloSealFxPayload::ticks, ByteBufCodecs.VAR_INT, SoloSealFxPayload::extra, SoloSealFxPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}