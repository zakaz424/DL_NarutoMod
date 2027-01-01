package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Тренировка стихии листом бумаги (jutsu.PaperTraining, client.PaperTrain).
 * Клиент → сервер: START (value — стихия), PRESS (нажатие R), HOLD (value — R зажата 1/0), DONE (value — 1 удача, 0 провал; seed — попаданий), EXIT.
 * Сервер → видящим: POSE (value — id игрока, hint 1 — держит лист перед глазами, 0 — опустил).
 * Сервер → клиенту: SHEET (value — стихия, seed — зерно листа, k — близость к открытию 0…1, hint 1 — показать подсказку словами), STOP (value — причина).
 */
public record PaperPayload(int op, int value, long seed, float k, int hint) implements CustomPacketPayload {
    public static final int START = 0, PRESS = 1, HOLD = 2, DONE = 3, EXIT = 4, SHEET = 10, STOP = 11, POSE = 12;
    /** Причины STOP. */
    public static final int BY_PLAYER = 0, NO_PAPER = 1, NO_CHAKRA = 2, HURT = 3, MOVED = 4, OPENED = 5, REFUSED = 6;

    public static final Type<PaperPayload> TYPE = new Type<>(ChakraJutsuMod.id("paper"));
    public static final StreamCodec<ByteBuf, PaperPayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PaperPayload::op,
            ByteBufCodecs.VAR_INT, PaperPayload::value, ByteBufCodecs.VAR_LONG, PaperPayload::seed, ByteBufCodecs.FLOAT, PaperPayload::k,
            ByteBufCodecs.VAR_INT, PaperPayload::hint, PaperPayload::new);

    public static PaperPayload of(int op, int value) {
        return new PaperPayload(op, value, 0L, 0f, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
