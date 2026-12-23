package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → наблюдатели и сам игрок: заряд куная в руке для свечения на модели (chakra.KunaiGlowPack, 0 — нет). */
public record WeaponGlowPayload(int entityId, int packed) implements CustomPacketPayload {
    public static final Type<WeaponGlowPayload> TYPE = new Type<>(ChakraJutsuMod.id("weapon_glow"));
    public static final StreamCodec<ByteBuf, WeaponGlowPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WeaponGlowPayload::entityId,
            ByteBufCodecs.VAR_INT, WeaponGlowPayload::packed,
            WeaponGlowPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
