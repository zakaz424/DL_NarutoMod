package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → клиент: запас обеих энергий (для прозрачности половин индикатора)
 * и сложенная техника (её название держится на экране, пока техника не применена).
 * prepared = -1, если ничего не сложено.
 */
public record ChakraSyncPayload(float spirit, float spiritMax, float body, float bodyMax, int prepared, boolean infusing, float meditation,
                                float handFocus, float shuriken)
        implements CustomPacketPayload {
    public static final Type<ChakraSyncPayload> TYPE = new Type<>(ChakraJutsuMod.id("chakra_sync"));
    public static final StreamCodec<ByteBuf, ChakraSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeFloat(p.spirit());
                buf.writeFloat(p.spiritMax());
                buf.writeFloat(p.body());
                buf.writeFloat(p.bodyMax());
                ByteBufCodecs.VAR_INT.encode(buf, p.prepared());
                buf.writeBoolean(p.infusing());
                buf.writeFloat(p.meditation());
                buf.writeFloat(p.handFocus());
                buf.writeFloat(p.shuriken());
            },
            buf -> new ChakraSyncPayload(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    ByteBufCodecs.VAR_INT.decode(buf), buf.readBoolean(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
