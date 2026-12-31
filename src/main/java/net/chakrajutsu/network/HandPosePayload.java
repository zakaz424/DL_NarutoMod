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
// CROSS — номер позы печати Креста (после 12 печатей и особых поз, HandAnimation.POSES[17]).
public record HandPosePayload(int entityId, int mode, int seal) implements CustomPacketPayload {
    /** Печать Креста (теневой клон): её номер позы рук. */
    public static final int CROSS = 17;
    public static final int NONE = 0, SEALING = 1, INFUSING = 2, CONCENTRATION = 3, HAND_FOCUS = 4,
            /** Только локально: зацеп за стену (другим — через BodyStatePayload). */
            GRAB = 5,
            /** Заряжает точку стойки через её печать (ПКМ по печати в колесе): seal — эта печать. Сервер ставит сам по своей стойке (CastState.focusPoint). 6 занят BREATH. */
            POINT_CHARGE = 7;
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
