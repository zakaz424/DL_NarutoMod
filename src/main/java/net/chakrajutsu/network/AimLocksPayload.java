package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → бросающий: на ком сводится прицел (KunaiVolley) и насколько (0…1). Пусто — ни на ком. */
public record AimLocksPayload(int[] ids, float[] locks) implements CustomPacketPayload {
    public static final Type<AimLocksPayload> TYPE = new Type<>(ChakraJutsuMod.id("aim_locks"));
    public static final StreamCodec<ByteBuf, AimLocksPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                ByteBufCodecs.VAR_INT.encode(buf, p.ids().length);
                for (int i = 0; i < p.ids().length; i++) {
                    ByteBufCodecs.VAR_INT.encode(buf, p.ids()[i]);
                    buf.writeFloat(p.locks()[i]);
                }
            },
            buf -> {
                int n = Math.min(32, ByteBufCodecs.VAR_INT.decode(buf));
                int[] ids = new int[n];
                float[] locks = new float[n];
                for (int i = 0; i < n; i++) {
                    ids[i] = ByteBufCodecs.VAR_INT.decode(buf);
                    locks[i] = buf.readFloat();
                }
                return new AimLocksPayload(ids, locks);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}