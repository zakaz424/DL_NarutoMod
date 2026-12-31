package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → все рядом: попадание в тренировочную мишень — короткая вспышка кольца ring (0 — точка … 3 — поле, 4 — мимо колец). */
public record TargetFlashPayload(BlockPos pos, int ring) implements CustomPacketPayload {
    public static final Type<TargetFlashPayload> TYPE = new Type<>(ChakraJutsuMod.id("target_flash"));
    public static final StreamCodec<ByteBuf, TargetFlashPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, TargetFlashPayload::pos, ByteBufCodecs.VAR_INT, TargetFlashPayload::ring, TargetFlashPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
