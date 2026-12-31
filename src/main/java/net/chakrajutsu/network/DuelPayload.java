package net.chakrajutsu.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Тайдзюцу (Taijutsu): одно сообщение на все случаи, op — какой.
 * Клиент → сервер: START (id — с кем, a = 1 — рывком), ATTACK (a — вид, f = u0, v0, u1, v1, тиков держал), DEFEND (id — какую атаку отбил).
 * Сервер → клиент: STATE (id — противник или −1, f = очки атаки, линии, защиты), INCOMING (id атаки, a — вид, f = u0, v0, u1, v1, держать тиков,
 * окно тиков, 1 — кунаем), RESOLVED (id атаки, a = 1 — отбита), WOUNDS (f — раны шести частей тела).
 */
public record DuelPayload(int op, int id, int a, float[] f) implements CustomPacketPayload {
    public static final int START = 0, ATTACK = 1, DEFEND = 2, STATE = 3, INCOMING = 4, RESOLVED = 5, WOUNDS = 6, OUTGOING = 7, ANIM = 8,
            /** Раны другого игрока (id — его сущность, f — шесть частей тела) — для крови и дрожи сломанной части. */
            LIMBS = 9,
            /** Воздушная серия (AirCombo): id — нападающий, a = 1 — началась, 0 — кончилась, 2 — летит удар (f = {защитник, мс до него}), 3 — противник подброшен, догоняй (f = {защитник, мс}). */
            AIR = 10, STUN = 11,
            /**
             * Тело в бою (0.9.1.7, jutsu.DuelBody), для поз — не для попаданий. GAZE: куда на теле противника смотрит прицел (f = u, v);
             * клиент → сервер не чаще раза в DuelBody.GAZE_TICKS, сервер → видящим (id — чей взгляд). WINDUP: замах с нажатия атаки
             * (a = 1 — рукой или клинком, 2 — уже линия, ногой, 0 — отменил или промахнулся; сервер → видящим f = вид ANIM_*, u, v).
             * GUARD: блок на нажатие защиты (a = 1 — поставил, f = u, v на своём теле; 0 — убрал, f[0] = 1 — ничего не отбил: рука опускается).
             */
            GAZE = 12, WINDUP = 13, GUARD = 14;
    /** ATTACK: точка, линия; AIR_HIT — удар в воздушной серии (без метки, просто нажатие); LAUNCH — подброс (метка на подбородке). */
    public static final int POINT = 0, LINE = 1, AIR_HIT = 2, LAUNCH = 3, UPPERCUT = 4,
            /** Захват и бросок (метка на груди) и подсечка (метка на ногах): откат общий с подбросом и апперкотом. */
            THROW = 5, SWEEP = 6;
    /** DEFEND с этим id — защита в воздушной серии (нажатие в такт удару). */
    public static final int AIR_PARRY = -2;
    /** ANIM: удар рукой, ногой, разрез кунаем, блок. */
    /** START: a — 0 вплотную, 1 рывок, 2 кунай с руки и рывок, START_SURE — бросок из стойки и рывок следом: бой будет наверняка. */
    public static final int START_SURE = 3;
    /** ...и воздушная серия: апперкот, удар ногой вверх, удар в воздухе, добивание вниз. */
    public static final int ANIM_PUNCH = 0, ANIM_KICK = 1, ANIM_SLASH = 2, ANIM_BLOCK = 3, ANIM_UPPERCUT = 4, ANIM_RISING = 5, ANIM_AIR = 6, ANIM_SLAM = 7, ANIM_STAGGER = 8, ANIM_COUNTER = 9;
    /**
     * ANIM_HIT — пропустил удар (f[5] — сильный), ANIM_LAUNCHED — летит от удара, ANIM_BLOW — замах перешёл в удар (f[5] — через сколько мс попадёт,
     * f[6] — вид удара), ANIM_STANCE — стойка боя (f[1] — вкл/выкл, f[2] — противник). Замахи: f[7] — сколько мс противник может отбивать;
     * ANIM_AIR и ANIM_SLAM: f[5] — через сколько мс попадёт.
     */
    public static final int ANIM_HIT = 10, ANIM_LAUNCHED = 11, ANIM_BLOW = 12, ANIM_STANCE = 13,
            /** Замах и удар: захват с броском через плечо, подсечка ногой по полу. */
            ANIM_THROW = 14, ANIM_SWEEP = 15;

    public static final Type<DuelPayload> TYPE = new Type<>(ChakraJutsuMod.id("duel"));
    public static final StreamCodec<ByteBuf, DuelPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                ByteBufCodecs.VAR_INT.encode(buf, p.op());
                ByteBufCodecs.VAR_INT.encode(buf, p.id());
                ByteBufCodecs.VAR_INT.encode(buf, p.a());
                ByteBufCodecs.VAR_INT.encode(buf, p.f().length);
                for (float v : p.f()) buf.writeFloat(v);
            },
            buf -> {
                int op = ByteBufCodecs.VAR_INT.decode(buf), id = ByteBufCodecs.VAR_INT.decode(buf), a = ByteBufCodecs.VAR_INT.decode(buf);
                int n = Math.min(16, ByteBufCodecs.VAR_INT.decode(buf));
                float[] f = new float[n];
                for (int i = 0; i < n; i++) f[i] = buf.readFloat();
                return new DuelPayload(op, id, a, f);
            });

    public static DuelPayload of(int op, int id, int a, float... f) {
        return new DuelPayload(op, id, a, f);
    }

    public float at(int i) {
        return i < f.length ? f[i] : 0f;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}