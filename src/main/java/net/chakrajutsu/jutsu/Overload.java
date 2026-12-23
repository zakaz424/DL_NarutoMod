package net.chakrajutsu.jutsu;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.chakra.Stance;
import net.chakrajutsu.chakra.YinYang;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Перегруз чакры (хозяин 23.12): все точки стойки полны, а R держат дальше — чакра из запаса (инь и ян) уходит сверх полного.
 * До «прочности» — без последствий; прочность растёт с контролем, но кончается у любого. Дальше — дрожь схемы, искры, звук, потом раны
 * всех точек стойки; держать до конца — взрыв: урон себе и всем рядом (блоки — только с флагом overloadBreaksBlocks). Отпустил R — спадает.
 * Пока есть незаполненная точка, поток идёт в неё, и перегруза нет (Mobility.fillStance). Числа — в серверном конфиге (ServerConfig).
 */
public final class Overload {
    public static final ResourceKey<DamageType> BLAST = ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE, ChakraJutsuMod.id("chakra_overload"));

    /** Сколько можно перелить без последствий: прочность растёт с контролем (0 … 1). */
    public static float toughness(float control) {
        // Растёт и с ростом вместимости (Limbs.boost): у Бога шиноби точки вдесятеро больше — и перелить можно больше, но не бесконечно.
        return ServerConfig.overloadToughness() * (1f + ServerConfig.overloadControlToughness() * Math.max(0f, Math.min(1f, control))) * Limbs.boost(control);
    }

    /** Полной считаем точку от этой доли: постоянные печати чуть вливают каждый тик, и до самой крышки их не долить. */
    public static final float FULL = 0.97f;

    /** Все точки стойки полны (раненые насквозь не считаются): дальше лить некуда. */
    public static boolean full(ChakraData chakra, CastState st, List<HandSeal> stance) {
        if (stance.isEmpty()) return false;
        for (HandSeal s : stance) {
            if (Stance.wound(st, s) >= 1f) continue;
            if (Stance.charge(st, s) < Stance.capacity(chakra, stance, s) * FULL) return false;
        }
        return true;
    }

    /** R держат при полной стойке: льётся сверх полного. Возвращает true, если взорвался. */
    public static boolean push(ServerPlayer p, ChakraData chakra, CastState st, List<HandSeal> stance) {
        float got = chakra.drainChakra(Limbs.fillRate(chakra.controlNow()) * ServerConfig.overloadRate(), YinYang.STANCE);
        if (got <= 0f) return false;
        st.overload += got;
        st.overloadPushed = true;
        float tough = toughness(chakra.controlNow()), span = ServerConfig.overloadSpan() * Limbs.boost(chakra.controlNow()), over = st.overload - tough;
        if (over <= 0f) return false;
        Level level = p.level();
        long now = level.getGameTime();
        if (!st.overloadWarned) {
            st.overloadWarned = true;
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.overload"), true);
        }
        if (now % 3 == 0) CloneEcho.particles(p, ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1.0, p.getZ(), 4, 0.35, 0.6, 0.35, 0.05);
        if (now % 16 == 0) level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.8f, 1.4f + over / span);
        // Вторая треть пути — раны: всем точкам стойки поровну.
        if (over > span / 3f) {
            float wound = got / span * ServerConfig.overloadWounds();
            for (HandSeal s : stance) st.pointWounds[s.ordinal()] = Math.min(1f, st.pointWounds[s.ordinal()] + wound);
        }
        if (over >= span) {
            blast(p, st);
            return true;
        }
        return false;
    }

    /** Каждый тик: если в этот тик сверх полного не лили — перегруз плавно спадает. */
    public static void tick(CastState st) {
        if (!st.overloadPushed) {
            st.overload = Math.max(0f, st.overload - ServerConfig.overloadDecay());
            if (st.overload <= 0f) st.overloadWarned = false;
        }
        st.overloadPushed = false;
    }

    /** Насколько близко к взрыву (0 — в прочности, 1 — взрыв): для дрожи схемы на экране. */
    public static float danger(ChakraData chakra, CastState st) {
        float over = st.overload - toughness(chakra.controlNow());
        return over <= 0f ? 0f : Math.min(1f, over / (ServerConfig.overloadSpan() * Limbs.boost(chakra.controlNow())));
    }

    static void blast(ServerPlayer p, CastState st) {
        st.overload = 0f;
        st.overloadWarned = false;
        Level level = p.level();
        float r = ServerConfig.overloadRadius();
        var source = p.damageSources().source(BLAST, p);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), e -> e != p && e.isAlive())) {
            double d = e.distanceTo(p);
            if (d > r) continue;
            e.hurt(source, (float) (ServerConfig.overloadDamage() * (1.0 - d / r * 0.6)));
            e.knockback(1.2 * (1.0 - d / r), p.getX() - e.getX(), p.getZ() - e.getZ());
        }
        // Взрыв для вида и звука; блоки ломает только с флагом (по умолчанию нет — против гриферства на сервере).
        level.explode(p, source, null, p.getX(), p.getY() + 1.0, p.getZ(), Math.min(r, 4f) * 0.75f, false,
                ServerConfig.overloadBreaksBlocks() ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.NONE);
        CloneEcho.particles(p, net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX(), p.getY() + 1.0, p.getZ(), 80, 1.2, 1.2, 1.2, 0.4);
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().source(BLAST), p.getMaxHealth() * ServerConfig.overloadSelf());
    }

    private Overload() {}
}
