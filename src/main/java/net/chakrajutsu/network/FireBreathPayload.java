package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Сервер → все рядом: игрок или его двойник выдувает огненный шар (client.FireFx). radius — каким шар станет, reach — насколько он за выдох отходит от рта,
 * chaos — рваный 0…1, age и duration — тики выдоха. duration 0 — выдох кончился. Повторяется, пока дует: подошедший позже увидит шар с нужного места.
 */
public record FireBreathPayload(int entityId, float radius, float reach, float chaos, int age, int duration) implements CustomPacketPayload {
    public static final Type<FireBreathPayload> TYPE = new Type<>(ChakraJutsuMod.id("fire_breath"));
    public static final StreamCodec<ByteBuf, FireBreathPayload> STREAM_CODEC = StreamCodec.of((b, v) -> {
        b.writeInt(v.entityId);
        b.writeFloat(v.radius);
        b.writeFloat(v.reach);
        b.writeFloat(v.chaos);
        b.writeInt(v.age);
        b.writeInt(v.duration);
    }, b -> new FireBreathPayload(b.readInt(), b.readFloat(), b.readFloat(), b.readFloat(), b.readInt(), b.readInt()));

    public static FireBreathPayload off(int entityId) {
        return new FireBreathPayload(entityId, 0f, 0f, 0f, 0, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
