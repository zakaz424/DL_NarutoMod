package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Геном (chakra.Genome). С сервера: active и preferred — маски, drawn — выпал ли уже (нет — клиент показывает экран выбора).
 * С клиента: preferred — отмеченные игроком, active — номер главного отмеченного + 1 (0 — нет).
 */
public record GenomePayload(int active, int preferred, boolean drawn) implements CustomPacketPayload {
    public static final Type<GenomePayload> TYPE = new Type<>(ChakraJutsuMod.id("genome"));
    public static final StreamCodec<ByteBuf, GenomePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GenomePayload::active,
            ByteBufCodecs.VAR_INT, GenomePayload::preferred,
            ByteBufCodecs.BOOL, GenomePayload::drawn,
            GenomePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
