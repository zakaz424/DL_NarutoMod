package net.chakrajutsu.jutsu;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.ServerConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Стихия против стихии (0.9.0.17, хозяин 25.12: «водный кунай проигнорирует часть огненной защиты. 30% игнора думаю пойдет»).
 * Атака стихией, которая по кругу сильнее стихии защиты, проходит мимо elementPierce этой защиты: щита Собаки и сердец покрова Быка.
 * Атака — заряженное оружие или снаряд, рука (Обезьяна) и техники. Обратный случай, одинаковые стихии и обычная чакра — как раньше.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class ElementPierce {
    /** Техника, чей урон сейчас наносится: её стихия (FireBreath, разряд молнии). */
    private static final ThreadLocal<Nature> JUTSU = new ThreadLocal<>();

    /** Нанести урон от лица техники этой стихии. */
    public static void asJutsu(Nature n, Runnable hurt) {
        Nature was = JUTSU.get();
        JUTSU.set(n);
        try { hurt.run(); } finally { JUTSU.set(was); }
    }

    /** Удар вблизи с чакрой (HandStrike): цель, тик и стихия — щит Собаки считает позже, когда заряд уже ушёл в удар. */
    private static final java.util.Map<Integer, long[]> MELEE = new java.util.HashMap<>();

    static void melee(LivingEntity target, Nature n) {
        MELEE.put(target.getId(), new long[]{target.level().getGameTime(), n.ordinal()});
    }

    /** Стихия, которой нанесён этот урон цели: техника, заряженный снаряд, удар заряженным оружием или рукой. */
    public static Nature attack(DamageSource src, LivingEntity target) {
        Nature jutsu = JUTSU.get();
        if (jutsu != null) return jutsu;
        if (src.getDirectEntity() instanceof AbstractArrow shot) return HandStrike.shotNature(shot);
        if (src.getDirectEntity() instanceof ServerPlayer p && src.getEntity() == p) {
            long[] m = MELEE.get(target.getId());
            if (m != null && m[0] == target.level().getGameTime()) return Nature.byId((int) m[1]);
            CastState st = p.getData(ModAttachments.CAST);
            if (HandStrike.isWeapon(p.getMainHandItem())) return st.weapon >= HandStrike.MIN ? st.weaponNature : Nature.NONE;
            return StanceEffects.handNature(p);
        }
        return Nature.NONE;
    }

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (!MELEE.isEmpty() && event.getServer().getTickCount() % 20 == 0) MELEE.clear();
    }

    /** Какая доля защиты стихии def остаётся против атаки стихией atk. */
    public static float keep(Nature atk, Nature def) {
        return atk.beats(def) ? 1f - ServerConfig.elementPierce() : 1f;
    }

    /** Покров Быка со стихией: сердца гасят на elementPierce меньше, если атака сильнее. */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || ServerConfig.legacyChargeKeys()) return;
        Nature def = BodyNature.of(p.getData(ModAttachments.CAST), HandSeal.OX);
        if (def == Nature.NONE || !StanceServer.stance(p).contains(HandSeal.OX)) return;
        float k = keep(attack(event.getSource(), p), def);
        if (k < 1f) event.getContainer().addModifier(DamageContainer.Reduction.ABSORPTION, (c, r) -> r * k);
    }

    private ElementPierce() {}
}