package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Поза рук (для анимации складывания печатей).
 * Клиент → сервер: своя поза (entityId не важен). Сервер → клиенты рядом: поза игрока entityId.
 * mode: 0 — руки свободны, 1 — складывает печати, 2 — вливает чакру, 3 — печать концентрации,
 * 4 — печать концентрации чакры в руке.
 * seal — последняя сложенная печать (порядковый номер) или -1.
 */
public record HandPosePayload(int entityId, int mode, int seal) implements CustomPacketPayload {
    public static final int NONE = 0, SEALING = 1, INFUSING = 2, CONCENTRATION = 3, HAND_FOCUS = 4,
            /** Только локально: зацеп за стену (другим — через BodyStatePayload). */
            GRAB = 5;
    public static final Type<HandPosePayload> TYPE = new Type<>(ChakraJutsuMod.id("hand_pose"));
    public static final StreamCodec<ByteBuf, HandPosePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, HandPosePayload::entityId,
            ByteBufCodecs.VAR_INT, HandPosePayload::mode,
            ByteBufCodecs.VAR_INT, HandPosePayload::seal,
            HandPosePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
