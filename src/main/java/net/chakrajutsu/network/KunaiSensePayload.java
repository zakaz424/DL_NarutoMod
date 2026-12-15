package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → клиент: почуял летящий кунай. from — курс, откуда он летит (градусы), strength — сила полос (0…1), ally — бросил свой по клану. */
public record KunaiSensePayload(float from, float strength, boolean ally, boolean thrown) implements CustomPacketPayload {
    /** Чутьё без броска (полёт куная, стойка, сведение). */
    public KunaiSensePayload(float from, float strength, boolean ally) {
        this(from, strength, ally, false);
    }

    public static final Type<KunaiSensePayload> TYPE = new Type<>(ChakraJutsuMod.id("kunai_sense"));
    public static final StreamCodec<ByteBuf, KunaiSensePayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, KunaiSensePayload::from,
            ByteBufCodecs.FLOAT, KunaiSensePayload::strength, ByteBufCodecs.BOOL, KunaiSensePayload::ally,
            ByteBufCodecs.BOOL, KunaiSensePayload::thrown, KunaiSensePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
