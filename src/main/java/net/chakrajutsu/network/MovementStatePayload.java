package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Клиент → сервер: состояние движения, которое видно только клиенту.
 * flags: 1 — сложена печать экономной концентрации (ПКМ в колесе), 2 — идёт по воде, 4 — идёт по стене, 8 — под ступнями не вода, а лава.
 */
public record MovementStatePayload(int flags) implements CustomPacketPayload {
    public static final int CONCENTRATION = 1, WATER = 2, WALL = 4, LAVA = 8;
    /** Биты 4–6: сторона стены (0 — нет, 1…4 — Direction.get2DDataValue() + 1). */
    public static final int SIDE_SHIFT = 4;
    /** Бит 7: бежит по стене (ванильный спринт на стене не держится). */
    public static final int WALL_RUN = 128;
    /** Биты 8–10: зацепился за стену в воздухе (0 — нет, 1…4 — Direction.get2DDataValue() + 1). */
    public static final int GRAB_SHIFT = 8;
    /** Бит 11: медитирует в позе лотоса. */
    public static final int LOTUS = 2048;
    /** Биты 23–28: движение на чакре для анимации тела (как BodyStatePayload.MOVE_SHIFT): 5 бит движения и бит запуска. */
    public static final int MOVE_SHIFT = 23, MOVE_MASK = 63;
    /** Бит 17: на эту сторону перешёл через край соседней грани того же блока (WallState.over). */
    public static final int EDGE = 1 << 17;
    /** Биты 18–21: порция чакры на движение — щелчки колеса + PORTION_ZERO (0 — клиент её не прислал, обычная). */
    public static final int PORTION_SHIFT = 18, PORTION_MASK = 15, PORTION_ZERO = 9;
    /** Бит 22: вместе с EDGE — не зашёл за край, а упёрся в соседний блок (WallState.inner). */
    public static final int INNER = 1 << 22;
    public static final Type<MovementStatePayload> TYPE = new Type<>(ChakraJutsuMod.id("movement_state"));
    public static final StreamCodec<ByteBuf, MovementStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MovementStatePayload::flags, MovementStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
