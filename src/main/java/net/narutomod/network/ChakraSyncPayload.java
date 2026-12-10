package net.narutomod.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.narutomod.NarutoMod;

/**
 * Сервер → клиент: запас обеих энергий (для прозрачности половин индикатора)
 * и сложенная техника (её название держится на экране, пока техника не применена).
 * prepared = -1, если ничего не сложено.
 */
public record ChakraSyncPayload(float spirit, float spiritMax, float body, float bodyMax, int prepared, boolean infusing)
        implements CustomPacketPayload {
    public static final Type<ChakraSyncPayload> TYPE = new Type<>(NarutoMod.id("chakra_sync"));
    public static final StreamCodec<ByteBuf, ChakraSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, ChakraSyncPayload::spirit,
            ByteBufCodecs.FLOAT, ChakraSyncPayload::spiritMax,
            ByteBufCodecs.FLOAT, ChakraSyncPayload::body,
            ByteBufCodecs.FLOAT, ChakraSyncPayload::bodyMax,
            ByteBufCodecs.VAR_INT, ChakraSyncPayload::prepared,
            ByteBufCodecs.BOOL, ChakraSyncPayload::infusing,
            ChakraSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
