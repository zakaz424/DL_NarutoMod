package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Клиент → сервер: ЛКМ в стойке с кунаем — бросок (номер не важен). Сервер → наблюдатели: игрок с этим номером бросает. */
public record KunaiThrowPayload(int entityId) implements CustomPacketPayload {
    public static final Type<KunaiThrowPayload> TYPE = new Type<>(ChakraJutsuMod.id("kunai_throw"));
    public static final StreamCodec<ByteBuf, KunaiThrowPayload> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(KunaiThrowPayload::new, KunaiThrowPayload::entityId);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
