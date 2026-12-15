package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Клиент → сервер: ЛКМ в стойке с кунаем — бросок (номер не важен). Сервер → наблюдатели: игрок с этим номером бросает.
 * style — каким движением (KunaiStance: 0 хлёст тыльной стороной, 1 из-за головы вперёд, 2 сверху вниз); сервер его проверяет по сюрикендзюцу.
 */
public record KunaiThrowPayload(int entityId, int style) implements CustomPacketPayload {
    public static final Type<KunaiThrowPayload> TYPE = new Type<>(ChakraJutsuMod.id("kunai_throw"));
    public static final StreamCodec<ByteBuf, KunaiThrowPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, KunaiThrowPayload::entityId, ByteBufCodecs.VAR_INT, KunaiThrowPayload::style, KunaiThrowPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}