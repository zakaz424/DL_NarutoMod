package net.chakrajutsu.network;

import java.util.ArrayList;
import java.util.List;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.HandSeal;

/** Клиент → сервер: игрок отпустил клавишу меню, вот сложенная последовательность печатей. */
public record SealSequencePayload(List<Integer> seals) implements CustomPacketPayload {
    public static final int MAX_SEALS = 16;
    public static final Type<SealSequencePayload> TYPE = new Type<>(ChakraJutsuMod.id("seal_sequence"));
    public static final StreamCodec<ByteBuf, SealSequencePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_SEALS)), SealSequencePayload::seals,
            SealSequencePayload::new);

    public static SealSequencePayload of(List<HandSeal> seals) {
        List<Integer> ids = new ArrayList<>(seals.size());
        for (HandSeal s : seals) ids.add(s.ordinal());
        return new SealSequencePayload(ids);
    }

    /** Не печать, а метка: после печатей сложен крест клонирования (ЛКМ в колесе) — теневой клон вместо обычного (0.9.1). */
    public static final int CROSS = 99;

    public static SealSequencePayload of(List<HandSeal> seals, boolean cross) {
        SealSequencePayload p = of(seals);
        if (cross) p.seals().add(CROSS);
        return p;
    }

    public boolean cross() {
        return seals.contains(CROSS);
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
