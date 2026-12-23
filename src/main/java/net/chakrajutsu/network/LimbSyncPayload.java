package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → клиент: чакра в ногах, туловище, ведущей руке и оружии в ней (индикатор конечностей, ходьба по воде/стенам, усиленные движения),
 * чакра в глазах, чакра своих по клану рядом (ally, 0…1), откуда давит чужая (from — курс в градусах, NaN — не чует),
 * контроль чакры, ловкость, скорость, телесная сила, напряжение (виньетка), ужас, действующая техника и состояние (слабость, обморок).
 */
public record LimbSyncPayload(float legs, float torso, float hand, float weapon, float control, float agility, float speed, float strength, float tension, boolean horror,
                              boolean sustaining, int condition, float eyes, float ally, float from) implements CustomPacketPayload {
    /** Биты condition. */
    public static final int WEAK = 1, FAINT = 2,
            /** Сервер выключил индикатор чакры (jutsuHud). */
            NO_HUD = 4,
            /** Перегруз прошёл прочность: схема 12 точек дрожит. */
            OVERLOAD = 8,
            /** Баран возвращает чакру в запас (линия от точки к шару). */
            RAM = 16;
    public static final Type<LimbSyncPayload> TYPE = new Type<>(ChakraJutsuMod.id("limb_sync"));
    public static final StreamCodec<ByteBuf, LimbSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeFloat(p.legs());
                buf.writeFloat(p.torso());
                buf.writeFloat(p.hand());
                buf.writeFloat(p.weapon());
                buf.writeFloat(p.control());
                buf.writeFloat(p.agility());
                buf.writeFloat(p.speed());
                buf.writeFloat(p.strength());
                buf.writeFloat(p.tension());
                buf.writeBoolean(p.horror());
                buf.writeBoolean(p.sustaining());
                buf.writeByte(p.condition());
                buf.writeFloat(p.eyes());
                buf.writeFloat(p.ally());
                buf.writeFloat(p.from());
            },
            buf -> new LimbSyncPayload(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readBoolean(), buf.readByte(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}