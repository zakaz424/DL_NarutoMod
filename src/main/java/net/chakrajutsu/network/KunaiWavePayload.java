package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → все, кто видит игрока: бросок Итачи в прыжке (KunaiVolley, 0.9.1.7), для анимации и замедленного падения.
 * Подробно для аниматора — itachi-throw-spec.md. data по kind:
 * FLIP — пусто: начался переворот вниз головой (в воздухе, стойка с кунаем, сведённая метка).
 * START — [промежуток в тиках, число волн n, затем n раз: номер, угол относительно тела (−180…180, плюс — вправо), число кунаев, через сколько тиков вылет].
 * FIX — [номер волны, новый угол]: цель уехала больше чем на 20°.
 * WAVE — [номер, угол, сколько кунаев вылетело на деле].
 * LAND — пусто: приземлился, остаток волн уходит сразу.
 * END — [1 — оборвано (урон, смерть, обморок), 0 — кончилось или переворот снят].
 */
public record KunaiWavePayload(int entityId, int kind, IntList data) implements CustomPacketPayload {
    public static final int FLIP = 0, START = 1, FIX = 2, WAVE = 3, LAND = 4, END = 5;
    public static final Type<KunaiWavePayload> TYPE = new Type<>(ChakraJutsuMod.id("kunai_wave"));
    private static final StreamCodec<ByteBuf, IntList> INTS = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)).map(IntArrayList::new, l -> l);
    public static final StreamCodec<ByteBuf, KunaiWavePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, KunaiWavePayload::entityId, ByteBufCodecs.VAR_INT, KunaiWavePayload::kind, INTS, KunaiWavePayload::data, KunaiWavePayload::new);

    public int at(int i) {
        return i < data.size() ? data.getInt(i) : 0;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
