package net.chakrajutsu.jutsu;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.network.LimbSyncPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

/**
 * Истощение без цифр.
 * <ul>
 *   <li>Синяя чакра кончилась — слабость: замедление и темнеет в глазах, пока не восстановится хотя бы десятая часть запаса.</li>
 *   <li>Телесной энергии осталась десятая часть — обморок: персонаж падает, вливание срывается, двигаться и бить нельзя,
 *       пока тело не придёт в себя (понемногу восстанавливается само, даже без еды) или пока он не сядет в лотос (Shift).</li>
 * </ul>
 * Движение на чакре тоже слегка изматывает тело (ловкость это снимает), но само по себе до обморока не доводит.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class Exhaustion {
    /** Доли запаса (телесной — того, что тело держит при нынешнем здоровье): до какой держится слабость, с какой телесной энергии обморок и на какой он проходит. */
    public static final float WEAK_UNTIL = 0.10f, FAINT_AT = 0.10f, FAINT_UNTIL = 0.20f;
    /** Телесная энергия в обмороке восстанавливается сама (в тик). */
    public static final float FAINT_REGEN = 0.1f;
    /** Ниже этой доли телесной энергии движение её больше не снимает, но и бег на чакре не держится. */
    public static final float TIRED = 0.15f;
    /** Телесная энергия за единицу чакры, ушедшую в прыжок/рывок, и за тик бега на чакре (при нулевой ловкости). */
    public static final float BOOST_TIRE = 0.06f, RUN_TIRE = 0.08f;

    static void tick(ServerPlayer p, ChakraData chakra, CastState st) {
        if (p.isSpectator() || !p.isAlive()) return;
        long now = p.level().getGameTime();
        if (!st.weak && chakra.spirit() <= 0.01f) {
            st.weak = true;
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.weak"), true);
            p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.8f, 0.8f);
        } else if (st.weak && chakra.spirit() >= chakra.spiritMax() * WEAK_UNTIL) {
            st.weak = false;
        }
        if (st.weak && now % 10 == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1, false, false, false));
        }

        if (st.lotus) {
            // Сел в лотос — приходит в себя сразу и восстанавливается; встанет измотанным — снова упадёт.
            if (st.faint) wake(p, st);
            return;
        }
        if (!st.faint && chakra.bodyLeft() <= FAINT_AT) {
            fall(p, st);
        } else if (st.faint) {
            chakra.regenBody(FAINT_REGEN * chakra.yangBoost());
            if (chakra.bodyLeft() >= FAINT_UNTIL) wake(p, st);
        }
    }

    private static void fall(ServerPlayer p, CastState st) {
        st.faint = true;
        st.reset();
        st.charging = st.handCharging = false;
        FireBreath.stop(p);
        p.setSprinting(false);
        p.setForcedPose(Pose.SWIMMING);
        p.displayClientMessage(Component.translatable("msg.chakrajutsu.faint"), true);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_BIG_FALL, SoundSource.PLAYERS, 0.7f, 0.7f);
        p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.0f, 0.6f);
    }

    static void wake(ServerPlayer p, CastState st) {
        st.faint = false;
        p.setForcedPose(null);
    }

    /** Усталость от движения на чакре: с ловкостью почти не чувствуется. */
    static void tire(ChakraData chakra, float amount) {
        float spare = chakra.body() - chakra.bodyCap() * TIRED;
        if (spare > 0f) chakra.drainBody(Math.min(spare, amount * (1f - 0.85f * chakra.agility())));
    }

    /** Своя причина смерти: потратил больше чакры, чем было жизни. */
    static final net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> OVERUSE = net.minecraft.resources.ResourceKey.create(
            net.minecraft.core.registries.Registries.DAMAGE_TYPE, ChakraJutsuMod.id("chakra_exhaustion"));

    /** Не рассчитал чакру: телесная энергия кончилась, а с ней и жизнь. */
    static void die(ServerPlayer p) {
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().source(OVERUSE), Float.MAX_VALUE);
    }

    static boolean tooTired(ChakraData chakra) {
        return chakra.bodyLeft() <= TIRED + 0.01f;
    }

    static int flags(ServerPlayer p, CastState st) {
        return (st.weak ? LimbSyncPayload.WEAK : 0) | (st.faint ? LimbSyncPayload.FAINT : 0)
                | (net.chakrajutsu.ModGameRules.hud(p.level()) ? 0 : LimbSyncPayload.NO_HUD)
                | (st.overload > 0f && Overload.danger(p.getData(net.chakrajutsu.chakra.ModAttachments.CHAKRA), st) > 0f ? LimbSyncPayload.OVERLOAD : 0)
                | (st.ramOwed > 0f ? LimbSyncPayload.RAM : 0);
    }

    static boolean fainted(ServerPlayer p) {
        return p.getData(ModAttachments.CAST).faint;
    }

    /** В обмороке не бьют. */
    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && fainted(p)) event.setCanceled(true);
    }

    private Exhaustion() {}
}