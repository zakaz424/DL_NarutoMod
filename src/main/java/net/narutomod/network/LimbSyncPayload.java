package net.narutomod.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.narutomod.NarutoMod;

/**
 * Сервер → клиент: чакра в ногах и руках (индикатор конечностей, ходьба по воде/стенам, усиленные движения),
 * контроль чакры, напряжение (виньетка) и ужас.
 */
public record LimbSyncPayload(float legs, float arms, float control, float tension, boolean horror, boolean sustaining) implements CustomPacketPayload {
    public static final Type<LimbSyncPayload> TYPE = new Type<>(NarutoMod.id("limb_sync"));
    public static final StreamCodec<ByteBuf, LimbSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, LimbSyncPayload::legs,
            ByteBufCodecs.FLOAT, LimbSyncPayload::arms,
            ByteBufCodecs.FLOAT, LimbSyncPayload::control,
            ByteBufCodecs.FLOAT, LimbSyncPayload::tension,
            ByteBufCodecs.BOOL, LimbSyncPayload::horror,
            ByteBufCodecs.BOOL, LimbSyncPayload::sustaining,
            LimbSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
