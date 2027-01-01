package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * «Три звезды» у дерева (jutsu.TreeTraining, client.TreeTrain).
 * Клиент → сервер: START (pos — ствол), STRIKE (value — 1 попал, 0 мимо; side — 0 правая, 1 левая), SERIES (value — длительность серии в мс), EXIT.
 * Сервер → клиенту: BEGIN (pos, value — чистых серий до этого, side 1 — показать подсказку), STOP (value — причина).
 */
public record TreePayload(int op, BlockPos pos, int value, int side) implements CustomPacketPayload {
    public static final int START = 0, STRIKE = 1, SERIES = 2, EXIT = 3, BEGIN = 10, STOP = 11;

    public static final Type<TreePayload> TYPE = new Type<>(ChakraJutsuMod.id("tree"));
    public static final StreamCodec<ByteBuf, TreePayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, TreePayload::op,
            BlockPos.STREAM_CODEC, TreePayload::pos, ByteBufCodecs.VAR_INT, TreePayload::value, ByteBufCodecs.VAR_INT, TreePayload::side, TreePayload::new);

    public static TreePayload of(int op, int value, int side) {
        return new TreePayload(op, BlockPos.ZERO, value, side);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
