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
            /** Не движение, а расплата за разгон; used — скорость: врезался в стену, рывок в землю без чакры. Торможение назад (S) — used чакры. */
            SLAM = 8, STOMP = 9, BRAKE = 10,
            /** Рывок за спину противнику: уходит чакра глаз. Чакру ног списывает сам рывок, отдельным сообщением. */
            BEHIND = 11,
            /** Темп пойман: сейчас коснётся земли и сразу отскочит — за это падение не ранить. */
            TOUCH = 12,
            /** Перекат: Shift у самой земли — падение гасится, скорость остаётся (Mobility.ROLL_SOFTEN). */
            ROLL = 13,
            /** Отскок от противника в воздухе; used — id противника: его чуть толкает вниз. */
            SPRING = 14,
            /** Подкат на бегу: used 1 — лёг в позу SLIDING (хитбокс 0,6), 0 — встал. */
            SLIDE = 15,
            /** Прыжок Shift к прицелу от Змеи: платит её точка. */
            SNAKE_JUMP = 16,
            /** Прыжок на чакре одной Лошади (без Тигра): платит её точка (сердце), ноги не трогает; used — цена. */
            HORSE_JUMP = 17,
            /** Рывок к кунаю по рассчитанному пути: ни в полёте, ни при прилёте падение не ранит; used — тики пути. */
            KUNAI_FLIGHT = 18,
            /** Удар насквозь с Кабаном: следующий удар с налёта (StrikePayload) — его, не глаз. */
            BOAR_PIERCE = 19,
            /** Резко встал на воде на предельной скорости: волна отталкивает тех, кто впереди (BrakeWave); used — направление бега, угол atan2(z, x). */
            BRAKE_WAVE = 20,
            /** Начал удар насквозь с Кабаном: клин перед плечом видят и другие (FlashPayload.WEDGE); used — тики рывка. */
            BOAR_RUSH = 21,
            /** Рывок к цели перед ней с чакрой в Птице: она платит EYES_ATTACK (0.9.0.17). */
            TARGET = 22;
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
