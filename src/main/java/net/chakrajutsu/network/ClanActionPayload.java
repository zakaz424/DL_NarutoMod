package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: действие в меню клана; text — название нового клана или имя того, кого зовут. */
public record ClanActionPayload(int kind, String text) implements CustomPacketPayload {
    /** ASK — только прислать список (открыл меню). */
    public static final int ASK = 0, CREATE = 1, INVITE = 2, ACCEPT = 3, DECLINE = 4, LEAVE = 5;
    public static final Type<ClanActionPayload> TYPE = new Type<>(ChakraJutsuMod.id("clan_action"));
    public static final StreamCodec<ByteBuf, ClanActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClanActionPayload::kind,
            ByteBufCodecs.stringUtf8(64), ClanActionPayload::text,
            ClanActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}