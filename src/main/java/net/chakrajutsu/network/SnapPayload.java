package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → клиент: сущность уже стоит здесь. Обычное перемещение чужой клиент сглаживает, и телепорт выглядел бы скольжением. */
public record SnapPayload(int entityId, double x, double y, double z) implements CustomPacketPayload {
    public static final Type<SnapPayload> TYPE = new Type<>(ChakraJutsuMod.id("snap"));
    public static final StreamCodec<ByteBuf, SnapPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SnapPayload::entityId,
            ByteBufCodecs.DOUBLE, SnapPayload::x,
            ByteBufCodecs.DOUBLE, SnapPayload::y,
            ByteBufCodecs.DOUBLE, SnapPayload::z,
            SnapPayload::new);

    void apply(Level level) {
        Entity e = level.getEntity(entityId);
        if (e == null) return;
        e.setPos(x, y, z);
        e.setOldPosAndRot();
        e.lerpTo(x, y, z, e.getYRot(), e.getXRot(), 1);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}