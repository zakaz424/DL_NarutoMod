package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Упражнение на контроль (jutsu.ControlDrill). Клиент → сервер: ПКМ на Обезьяне с листвой в руке — начать или снять (поля не важны).
 * Сервер → видящим: у игрока entity листик из блока leaf, state — 1 ровно, 2 слабо, 3 сильно; 0 — листика нет.
 */
public record DrillPayload(int entity, String leaf, int state) implements CustomPacketPayload {
    public static final Type<DrillPayload> TYPE = new Type<>(ChakraJutsuMod.id("drill"));
    public static final StreamCodec<ByteBuf, DrillPayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, DrillPayload::entity,
            ByteBufCodecs.stringUtf8(128), DrillPayload::leaf, ByteBufCodecs.VAR_INT, DrillPayload::state, DrillPayload::new);

    public static DrillPayload toggle() {
        return new DrillPayload(-1, "", 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}