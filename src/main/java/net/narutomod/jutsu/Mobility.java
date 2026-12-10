package net.narutomod.jutsu;

import java.util.UUID;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.narutomod.NarutoMod;
import net.narutomod.chakra.CastState;
import net.narutomod.chakra.ChakraData;
import net.narutomod.chakra.Limbs;
import net.narutomod.chakra.ModAttachments;
import net.narutomod.entity.CloneEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Чакра в конечностях (серверная часть): накопление кнопкой вливания без сложенной техники,
 * усиленный бег, щит, утечка при движении на низком контроле, расход при ходьбе по воде и стенам,
 * распознавание силы (напряжение и ужас), рассеивание техник.
 * Сами движения (прыжок, рывок, вода, стены) клиент применяет у себя — сервер ведёт чакру.
 */
@EventBusSubscriber(modid = NarutoMod.MODID)
public final class Mobility {
    private static final ResourceLocation SPRINT_ID = NarutoMod.id("chakra_sprint");
    /** Радиус, в котором чувствуется чужая чакра. */
    public static final double SENSE_RADIUS = 32;
    /** Во сколько раз противник должен быть «мощнее», чтобы наблюдатель впал в ужас. */
    public static final float HORROR_RATIO = 3f;
    public static final int HORROR_TICKS = 60;

    public static void tick(ServerPlayer p, ChakraData chakra, CastState st, boolean moving) {
        float eff = Limbs.effectiveControl(chakra.control(), st.concentration);

        if (st.charging && !st.infusing) {
            float pool = st.chargeArms ? st.arms : st.legs;
            float got = chakra.drainSpirit(Math.min(JutsuServer.INFUSE_RATE, Limbs.CAP - pool));
            if (st.chargeArms) st.arms += got; else st.legs += got;
            if (got > 0 && p.level().getGameTime() % 4 == 0) {
                double y = st.chargeArms ? p.getY() + 1.1 : p.getY() + 0.15;
                p.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), y, p.getZ(), 2, 0.25, 0.1, 0.25, 0.003);
            }
        } else {
            if (st.waterWalking) {
                st.legs -= 0.12f * (1.2f - eff);
                chakra.trainControl(0.0001f);
            }
            if (st.wallWalking) {
                st.legs -= 0.2f * (1.2f - eff);
                chakra.trainControl(0.00005f);
            }
            // При низком контроле движения сбивают накопленную чакру (печать концентрации не даёт её терять).
            if (moving && !st.concentration) {
                float leak = (1f - eff) * 0.04f;
                st.legs -= leak;
                st.arms -= leak;
            }
            st.legs -= 0.01f;
            st.arms -= 0.01f;
        }

        // Усиленный бег.
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            if (p.isSprinting() && st.legs > 1f) {
                double amount = 0.3 + 0.7 * st.legs / Limbs.CAP;
                speed.addOrUpdateTransientModifier(new AttributeModifier(SPRINT_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                st.legs -= 0.25f;
            } else if (speed.hasModifier(SPRINT_ID)) {
                speed.removeModifier(SPRINT_ID);
            }
        }

        // Щит: удержание шифта тратит чакру из рук.
        if (p.isShiftKeyDown() && st.arms > 0 && !st.charging) {
            st.arms -= 0.1f;
            if (p.level().getGameTime() % 5 == 0) {
                p.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1.0, p.getZ(), 1, 0.35, 0.4, 0.35, 0.0);
            }
        }

        st.legs = Math.max(0f, Math.min(Limbs.CAP, st.legs));
        st.arms = Math.max(0f, Math.min(Limbs.CAP, st.arms));
    }

    /** Отпустил кнопку вливания без сложенной техники. Переборщил с чакрой на воде — отпрыгивает. */
    public static void onChargeRelease(ServerPlayer p, CastState st) {
        st.charging = false;
        if (st.waterWalking && st.legs > Limbs.WATER_MAX) {
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, 0.9, v.z);
            p.hurtMarked = true;
            st.legs = Limbs.WATER_MAX * 0.6f;
            p.serverLevel().sendParticles(ParticleTypes.SPLASH, p.getX(), p.getY(), p.getZ(), 30, 0.4, 0.1, 0.4, 0.2);
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, 0.6f, 1.4f);
        }
    }

    /** Клиент сделал усиленный прыжок/рывок: списываем чакру из ног. */
    public static void onBoost(ServerPlayer p, int kind, float used) {
        CastState st = p.getData(ModAttachments.CAST);
        st.legs = Math.max(0f, st.legs - Math.max(0f, Math.min(used, Limbs.BOOST_USE)));
        p.resetFallDistance();
        p.serverLevel().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.1, p.getZ(), 6, 0.2, 0.05, 0.2, 0.03);
    }

    /** Щит из чакры в руках поглощает урон. */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.isShiftKeyDown()) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (st.arms <= 0 || st.charging) return;
        float absorb = Math.min(event.getAmount() * 0.8f, st.arms / 2f);
        event.setAmount(event.getAmount() - absorb);
        st.arms -= absorb * 2f;
        p.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1.0, p.getZ(), 8, 0.4, 0.5, 0.4, 0.02);
    }

    /** Напряжение от чужой чакры поблизости и ужас перед намного более сильным. Раз в 4 тика. */
    public static void sense(ServerPlayer observer, ChakraData own, CastState st) {
        float tension = 0f;
        boolean horror = false;
        float ownMight = Math.max(0.1f, own.might());
        for (ServerPlayer s : observer.serverLevel().players()) {
            if (s == observer || s.isSpectator()) continue;
            double dist = s.distanceTo(observer);
            if (dist > SENSE_RADIUS) continue;
            CastState ss = s.getData(ModAttachments.CAST);
            float amount = ss.infusing ? ss.infused : ss.charging ? ss.legs + ss.arms : 0f;
            if (amount <= 0f) continue;
            // Чем больше объём и контроль противника относительно своих, тем сильнее давит его чакра.
            float ratio = s.getData(ModAttachments.CHAKRA).might() / ownMight;
            tension += amount / 60f * ratio * (float) (1.0 - dist / SENSE_RADIUS);
            if (ratio >= HORROR_RATIO && amount >= 40f) horror = true;
        }
        st.tension = Math.min(1f, tension);
        long now = observer.level().getGameTime();
        if (horror && now >= st.horrorUntil) {
            st.horrorUntil = now + HORROR_TICKS;
            observer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, HORROR_TICKS, 6, false, false));
            observer.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, HORROR_TICKS, 2, false, false));
            observer.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, HORROR_TICKS, 2, false, false));
            observer.displayClientMessage(Component.translatable("msg.narutomod.horror"), true);
        }
    }

    /** Кнопка рассеивания: свои клоны исчезают, туман рассеивается, сложенные печати распадаются. */
    public static void dispel(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        UUID id = p.getUUID();
        for (CloneEntity clone : level.getEntitiesOfClass(CloneEntity.class, p.getBoundingBox().inflate(64),
                c -> c.ownerId().map(id::equals).orElse(false))) {
            clone.hurt(level.damageSources().generic(), 1f);
        }
        WorldEffects.removeMists(level, id);
        CastState st = p.getData(ModAttachments.CAST);
        if (st.prepared != null && !st.infusing) {
            st.reset();
            p.displayClientMessage(Component.translatable("msg.narutomod.seals_faded"), true);
        }
    }

    private Mobility() {}
}
