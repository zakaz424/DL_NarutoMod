package net.chakrajutsu.network;

import java.util.ArrayList;
import java.util.List;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.JutsuSkill;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.Jutsu;

/**
 * Сервер → клиент: что нужно клиенту про навык — тренируемая техника (подсказки в меню),
 * опыт каждой печати (скорость складывания) и техник (описание свитка), развёрнутые свитки.
 */
public record SkillSyncPayload(int training, List<Integer> sealUses, List<Integer> jutsuCounts, long unlocked)
        implements CustomPacketPayload {
    public static final Type<SkillSyncPayload> TYPE = new Type<>(ChakraJutsuMod.id("skill_sync"));
    public static final StreamCodec<ByteBuf, SkillSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SkillSyncPayload::training,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)), SkillSyncPayload::sealUses,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)), SkillSyncPayload::jutsuCounts,
            ByteBufCodecs.VAR_LONG, SkillSyncPayload::unlocked,
            SkillSyncPayload::new);

    public static SkillSyncPayload of(JutsuSkill skill) {
        List<Integer> seals = new ArrayList<>();
        for (HandSeal s : HandSeal.values()) seals.add(skill.sealUses(s));
        List<Integer> counts = new ArrayList<>();
        for (Jutsu j : Jutsu.values()) counts.add(skill.count(j));
        Jutsu training = skill.training();
        return new SkillSyncPayload(training == null ? -1 : training.ordinal(), seals, counts, skill.unlockedMask());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
