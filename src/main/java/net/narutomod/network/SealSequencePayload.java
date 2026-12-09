package net.narutomod.network;

import java.util.ArrayList;
import java.util.List;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.narutomod.NarutoMod;
import net.narutomod.jutsu.HandSeal;

/** Клиент → сервер: игрок отпустил клавишу меню, вот сложенная последовательность печатей. */
public record SealSequencePayload(List<Integer> seals) implements CustomPacketPayload {
    public static final int MAX_SEALS = 16;
    public static final Type<SealSequencePayload> TYPE = new Type<>(NarutoMod.id("seal_sequence"));
    public static final StreamCodec<ByteBuf, SealSequencePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_SEALS)), SealSequencePayload::seals,
            SealSequencePayload::new);

    public static SealSequencePayload of(List<HandSeal> seals) {
        List<Integer> ids = new ArrayList<>(seals.size());
        for (HandSeal s : seals) ids.add(s.ordinal());
        return new SealSequencePayload(ids);
    }

    public List<HandSeal> toSeals() {
        List<HandSeal> out = new ArrayList<>(seals.size());
        for (int id : seals) {
            HandSeal s = HandSeal.byId(id);
            if (s != null) out.add(s);
        }
        return out;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
