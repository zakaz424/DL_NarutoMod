package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Пачка кунаев на зажатую ЛКМ (0.9.1.7). Клиент → сервер: want — сколько кунаев сейчас между пальцами (0 — отмена), остальное пусто.
 * Сервер → бросающий: сколько набрано на деле, скорость броска и у каждого куная смещение от взгляда (рысканье, тангаж в градусах) и множитель
 * скорости, по три числа подряд в offs. Эти же числа сервер возьмёт при броске, поэтому клиент рисует точки ровно там, куда кунаи прилетят.
 */
public record KunaiPackPayload(int want, float speed, float[] offs) implements CustomPacketPayload {
    public static final Type<KunaiPackPayload> TYPE = new Type<>(ChakraJutsuMod.id("kunai_pack"));
    public static final StreamCodec<ByteBuf, KunaiPackPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                ByteBufCodecs.VAR_INT.encode(buf, p.want());
                buf.writeFloat(p.speed());
                ByteBufCodecs.VAR_INT.encode(buf, p.offs().length);
                for (float f : p.offs()) buf.writeFloat(f);
            },
            buf -> {
                int want = ByteBufCodecs.VAR_INT.decode(buf);
                float speed = buf.readFloat();
                int n = Math.min(3 * 64, ByteBufCodecs.VAR_INT.decode(buf));
                float[] offs = new float[n];
                for (int i = 0; i < n; i++) offs[i] = buf.readFloat();
                return new KunaiPackPayload(want, speed, offs);
            });

    public static KunaiPackPayload ask(int want) {
        return new KunaiPackPayload(want, 0f, new float[0]);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
