package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → игрок: 12 точек стойки по порядку HandSeal (по байту на точку, 0…255): fill — заряд / вместимость, wounds — рана точки,
 * power — сила печати (Stance.power). flags: LEGACY — старые клавиши заряда (Shift + R, Alt + R, ЛКМ в колесе) включены, DODGE — Змея
 * накопила уклонение.
 */
public record PointsPayload(byte[] fill, byte[] wounds, byte[] power, int flags) implements CustomPacketPayload {
    public static final int LEGACY = 1, DODGE = 2,
            /** С бита 8: радиус своего чутья в блоках (Mobility.senseOf). */
            SENSE_SHIFT = 8;
    public static final Type<PointsPayload> TYPE = new Type<>(ChakraJutsuMod.id("points"));
    public static final StreamCodec<ByteBuf, PointsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE_ARRAY, PointsPayload::fill, ByteBufCodecs.BYTE_ARRAY, PointsPayload::wounds, ByteBufCodecs.BYTE_ARRAY, PointsPayload::power,
            ByteBufCodecs.VAR_INT, PointsPayload::flags, PointsPayload::new);

    public static byte pack(float x) {
        return (byte) Math.round(Math.max(0f, Math.min(1f, x)) * 255f);
    }

    public static float unpack(byte[] a, int i) {
        return i < a.length ? (a[i] & 0xFF) / 255f : 0f;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
