package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → клиент: чакра в ногах, туловище и ведущей руке (индикатор конечностей, ходьба по воде/стенам, усиленные движения),
 * контроль чакры, ловкость, скорость, напряжение (виньетка), ужас, действующая техника и состояние (слабость, обморок).
 */
public record LimbSyncPayload(float legs, float torso, float hand, float control, float agility, float speed, float tension, boolean horror,
                              boolean sustaining, int condition) implements CustomPacketPayload {
    /** Биты condition. */
    public static final int WEAK = 1, FAINT = 2,
            /** Сервер выключил индикатор чакры (jutsuHud). */
            NO_HUD = 4;
    public static final Type<LimbSyncPayload> TYPE = new Type<>(ChakraJutsuMod.id("limb_sync"));
    public static final StreamCodec<ByteBuf, LimbSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeFloat(p.legs());
                buf.writeFloat(p.torso());
                buf.writeFloat(p.hand());
                buf.writeFloat(p.control());
                buf.writeFloat(p.agility());
                buf.writeFloat(p.speed());
                buf.writeFloat(p.tension());
                buf.writeBoolean(p.horror());
                buf.writeBoolean(p.sustaining());
                buf.writeByte(p.condition());
            },
            buf -> new LimbSyncPayload(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readBoolean(), buf.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}