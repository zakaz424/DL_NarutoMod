package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Впуск теневого клона: сколько клонов уже набрано, предел, наполненность следующего и доля чакры на клона (0…1) — для значков без цифр. */
public record CloneCountPayload(int count, int cap, float next, float share) implements CustomPacketPayload {
    public static final Type<CloneCountPayload> TYPE = new Type<>(ChakraJutsuMod.id("clone_count"));
    public static final StreamCodec<ByteBuf, CloneCountPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CloneCountPayload::count, ByteBufCodecs.VAR_INT, CloneCountPayload::cap,
            ByteBufCodecs.FLOAT, CloneCountPayload::next, ByteBufCodecs.FLOAT, CloneCountPayload::share, CloneCountPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}