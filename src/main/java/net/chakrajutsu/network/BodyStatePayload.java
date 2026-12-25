package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → наблюдатели: положение тела другого игрока.
 * flags: биты 0–2 — сторона стены, по которой он идёт (0 — нет, 1…4 — Direction.get2DDataValue() + 1),
 * бит 3 — бежит на чакре в ногах (руки назад), биты 4–6 — сторона стены, за которую он зацепился в воздухе
 * (0 — нет, 1…4 — Direction.get2DDataValue() + 1; тело вертикально).
 */
public record BodyStatePayload(int entityId, int flags) implements CustomPacketPayload {
    public static final int SIDE_MASK = 7, RUN = 8, GRAB_SHIFT = 4,
            /** Бит 7: сидит в позе лотоса. */
            LOTUS = 128,
            /** Биты 8–12: движение на чакре (MoveAnim) и чётность его запуска — чтобы повтор начал анимацию заново. */
            MOVE_SHIFT = 19, MOVE_MASK = 63,
            /** Биты 13–15: сколько чакры в туловище, 0…SHIELD_MAX — для ауры щита (ShieldAura). */
            SHIELD_SHIFT = 13, SHIELD_MAX = 7,
            /** Биты 16–18: прямо сейчас копит чакру (в теле, руке или технике); чакра есть в руке; чакра есть в ногах. */
            FILLING = 1 << 16, HAND = 1 << 17, LEGS = 1 << 18,
            /** Бит 8: чакра в глазах (голова светится для сенсорики). */
            HEAD = 1 << 8,
            /** Бит 9: горит покров на руке (Access.handShroud); биты 10–11: его яркость от мастерства, 0…3. */
            SHROUD = 1 << 9, SHROUD_LEVEL_SHIFT = 10,
            /** Биты 25–30: аура чакры, в блоках (Mobility.auraOf) — с какого расстояния его чувствуют вместе с чужим чутьём. */
            AURA_SHIFT = 25, AURA_MASK = 63,
            /** Спрятан одиночной Крысой: ни следов, ни импульса Птицы. */
            HIDDEN = 1 << 31;
    public static final Type<BodyStatePayload> TYPE = new Type<>(ChakraJutsuMod.id("body_state"));
    public static final StreamCodec<ByteBuf, BodyStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BodyStatePayload::entityId,
            ByteBufCodecs.VAR_INT, BodyStatePayload::flags,
            BodyStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}