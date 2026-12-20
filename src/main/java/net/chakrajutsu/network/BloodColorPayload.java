package net.chakrajutsu.network;

import java.util.UUID;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Цвет своей крови, выбранный игроком (0xRRGGBB, −1 — не выбран). Клиент → сервер: свой (player не важен); сервер → всем. */
public record BloodColorPayload(UUID player, int rgb) implements CustomPacketPayload {
    public static final Type<BloodColorPayload> TYPE = new Type<>(ChakraJutsuMod.id("blood_color"));
    public static final StreamCodec<ByteBuf, BloodColorPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, BloodColorPayload::player, ByteBufCodecs.INT, BloodColorPayload::rgb, BloodColorPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
