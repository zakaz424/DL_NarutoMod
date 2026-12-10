package net.narutomod.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.narutomod.NarutoMod;

/**
 * Сервер → клиент: чакра в ногах, руках и ведущей руке (индикатор конечностей, ходьба по воде/стенам, усиленные движения),
 * контроль чакры, ловкость, напряжение (виньетка), ужас и действующая техника.
 */
public record LimbSyncPayload(float legs, float arms, float hand, float control, float agility, float tension, boolean horror,
                              boolean sustaining) implements CustomPacketPayload {
    public static final Type<LimbSyncPayload> TYPE = new Type<>(NarutoMod.id("limb_sync"));
    public static final StreamCodec<ByteBuf, LimbSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeFloat(p.legs());
                buf.writeFloat(p.arms());
                buf.writeFloat(p.hand());
                buf.writeFloat(p.control());
                buf.writeFloat(p.agility());
                buf.writeFloat(p.tension());
                buf.writeBoolean(p.horror());
                buf.writeBoolean(p.sustaining());
            },
            buf -> new LimbSyncPayload(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readBoolean(), buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}