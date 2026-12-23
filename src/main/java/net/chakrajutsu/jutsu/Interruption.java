package net.chakrajutsu.jutsu;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.effect.ModParticles;
import net.chakrajutsu.network.HandPosePayload;
import net.chakrajutsu.network.InfuseMarkPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Прерывание каста. Удар или толчок может сбить цепочку печатей, вливание, печать концентрации и медитацию.
 * Новичку хватает одного толчка; чем выше контроль и ранг концентрации, тем труднее сбить — мастера надо почти убить.
 * Сильный удар и тяжёлые раны повышают шанс. Под водой и оглушённым новичок печати не удержит, опытному это не помеха.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class Interruption {
    /** Устоял под ударом — контроль чуть растёт. */
    private static final float RESIST_TRAIN = 0.0006f;
    /** Насколько тяжёл толчок без урона (доля «полного» удара). */
    private static final float PUSH = 0.15f;

    /** Занят ли игрок тем, что можно сбить. */
    private static boolean casting(CastState st) {
        return st.prepared != null || st.lotus || st.concentration || st.handMode != HandPosePayload.NONE;
    }

    /** Сопротивление 0…1: контроль (с печатью концентрации и состоянием тела) и опыт концентрации. */
    private static float resist(ChakraData chakra, CastState st) {
        return Mth.clamp(Limbs.effectiveControl(chakra.controlNow(), st.concentration) + 0.05f * Rank.meditationScale(chakra.meditation()), 0f, 1f);
    }

    /** Шанс сбить: новичок ≈ 1, мастер — только от почти смертельного. */
    static float chance(float resist, float severity) {
        return Mth.clamp(1f - 1.35f * resist + severity * (1f - 0.5f * resist), 0f, 1f);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getNewDamage() <= 0f || !p.isAlive()) return;
        float max = Math.max(1f, p.getMaxHealth());
        roll(p, 2.5f * event.getNewDamage() / max + 0.6f * (1f - p.getHealth() / max));
    }

    @SubscribeEvent
    public static void onKnockBack(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getStrength() > 0.05f) roll(p, PUSH);
    }

    private static void roll(ServerPlayer p, float severity) {
        CastState st = p.getData(ModAttachments.CAST);
        long now = p.level().getGameTime();
        // Удар и отбрасывание от него — одно событие.
        if (!casting(st) || st.interruptRoll == now) return;
        st.interruptRoll = now;
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        if (p.getRandom().nextFloat() < chance(resist(chakra, st), severity)) interrupt(p, st);
        else chakra.trainControl(RESIST_TRAIN);
    }

    /** Раз в секунду: под водой или оглушённым новичок теряет печати. */
    static void tick(ServerPlayer p, ChakraData chakra, CastState st) {
        if (!casting(st)) return;
        MobEffectInstance slow = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        boolean stunned = slow != null && slow.getAmplifier() >= 6;
        if (!stunned && !p.isUnderWater()) return;
        if (p.getRandom().nextFloat() < (0.35f - resist(chakra, st)) * 2f) interrupt(p, st);
    }

    private static void interrupt(ServerPlayer p, CastState st) {
        float lost = st.infused;
        st.reset();
        st.handCharging = false;
        st.lotus = false;
        st.concentration = false;
        st.handMode = HandPosePayload.NONE;
        PacketDistributor.sendToPlayer(p, new InfuseMarkPayload(InfuseMarkPayload.INTERRUPT));
        p.displayClientMessage(Component.translatable("msg.chakrajutsu.interrupted"), true);
        net.chakrajutsu.effect.Fx.send(p.serverLevel(), ParticleTypes.SMOKE, p.getX(), p.getEyeY() - 0.4, p.getZ(), 10, 0.3, 0.2, 0.3, 0.03);
        if (lost > 1f) ModParticles.scatter(p.serverLevel(), p.getX(), p.getY() + 1.1, p.getZ(), 8 + (int) lost / 2, 0.35);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.5f);
    }

    private Interruption() {}
}