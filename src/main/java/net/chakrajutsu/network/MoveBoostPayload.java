package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Клиент → сервер: игрок сделал усиленное чакрой движение (прыжок, рывок в воздухе, отталкивание от стены),
 * на него ушло used чакры из ног. Само движение клиент применяет сразу, сервер списывает чакру.
 */
public record MoveBoostPayload(int kind, float used) implements CustomPacketPayload {
    public static final int JUMP = 0, DASH = 1, WALL_JUMP = 2, WALL_GRAB = 3,
            /** Рывок вниз (сильнее смягчить приземление) и «магнит к земле» на бегу (только смягчение). */
            DASH_DOWN = 4, MAGNET = 5,
            /** Отскок в ритме: без чакры. */
            HOP = 6,
            /** Рывок отпусканием клавиши чакры в воздухе: отталкивается от облачка дыма. */
            AIR_DASH = 7,
            /** Не движение, а расплата за разгон; used — скорость: врезался в стену, рывок в землю без чакры. Торможение Shift — used чакры. */
            SLAM = 8, STOMP = 9, BRAKE = 10,
            /** Рывок за спину противнику: уходит чакра глаз. Чакру ног списывает сам рывок, отдельным сообщением. */
            BEHIND = 11,
            /** Темп пойман: сейчас коснётся земли и сразу отскочит — за это падение не ранить. */
            TOUCH = 12;
    public static final Type<MoveBoostPayload> TYPE = new Type<>(ChakraJutsuMod.id("move_boost"));
    public static final StreamCodec<ByteBuf, MoveBoostPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MoveBoostPayload::kind,
            ByteBufCodecs.FLOAT, MoveBoostPayload::used,
            MoveBoostPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
