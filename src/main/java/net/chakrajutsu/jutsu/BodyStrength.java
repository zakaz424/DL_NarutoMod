package net.chakrajutsu.jutsu;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Access;
import net.chakrajutsu.chakra.ModAttachments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Телесная сила растёт от того, что тело терпит и делает само, без чакры: удары в ближнем бою, полученные в драке раны
 * и вис на руках (Mobility.onBoost). От неё сильнее удар вблизи, больше сердец, слабее чужие удары (Access.bodyFit) и дольше
 * вис на зацепе (Access.hangTicks).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class BodyStrength {
    /** За удар, дошедший до цели; за единицу здоровья, потерянную в драке (не больше WOUND_MOST за раз); за зацеп. */
    private static final float HIT = 0.000375f, WOUND = 0.000125f, WOUND_MOST = 0.00125f; // 0.9.1.8: вчетверо медленнее (было 0.0015 / 0.0005 / 0.005)
    static final float GRAB = 0.0005f; // 0.9.1.8: было 0.002

    /** У предела: удар в ближнем бою сильнее на столько (доля), сердец больше на столько, чужой удар слабее на столько (доля). */
    private static final float DAMAGE = 1f, GUARD = 0.15f;
    private static final int HEARTS = 10;
    private static final ResourceLocation ID = ChakraJutsuMod.id("body_strength");

    private static float fit(ServerPlayer p) {
        return Access.bodyFit(p.getData(ModAttachments.CHAKRA).strength());
    }

    /** Удар и здоровье — по нынешней силе. Сердца прибавляются по одному; доля здоровья при этом не меняется. */
    static void apply(ServerPlayer p) {
        float fit = fit(p);
        set(p.getAttribute(Attributes.ATTACK_DAMAGE), DAMAGE * fit, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        float before = p.getMaxHealth();
        set(p.getAttribute(Attributes.MAX_HEALTH), 2 * (int) (HEARTS * fit + 1.0E-3f), AttributeModifier.Operation.ADD_VALUE);
        float now = p.getMaxHealth();
        if (now != before && p.isAlive() && before > 0f) p.setHealth(p.getHealth() * now / before);
    }

    /** Постоянные: здоровье читается из мира сразу после них, временный срезал бы его до обычных десяти сердец. */
    private static void set(AttributeInstance at, double amount, AttributeModifier.Operation how) {
        if (at == null) return;
        AttributeModifier old = at.getModifier(ID);
        if (old == null ? amount == 0 : old.amount() == amount) return;
        at.removeModifier(ID);
        if (amount != 0) at.addPermanentModifier(new AttributeModifier(ID, amount, how));
    }

    /** Новое тело (возрождение, выход из Края): сердца силы сразу на месте. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        apply(p);
        p.setHealth(event.isWasDeath() ? p.getMaxHealth() : event.getOriginal().getHealth());
    }

    /** Крепкое тело держит удар: не действует на то, от чего не защищает и броня тела, — пустоту, голод, удушье. */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        DamageSource src = event.getSource();
        if (!(event.getEntity() instanceof ServerPlayer p) || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypeTags.BYPASSES_RESISTANCE)
                || src.is(DamageTypeTags.IS_DROWNING) || src.is(DamageTypes.STARVE) || src.is(DamageTypes.IN_WALL)) return;
        event.setAmount(event.getAmount() * (1f - GUARD * fit(p)));
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        DamageSource src = event.getSource();
        if (event.getNewDamage() <= 0f) return;
        if (src.is(DamageTypes.PLAYER_ATTACK) && src.getDirectEntity() instanceof ServerPlayer p) train(p, HIT);
        if (event.getEntity() instanceof ServerPlayer p && src.getEntity() != null && src.getEntity() != p) {
            train(p, Math.min(WOUND_MOST, event.getNewDamage() * WOUND));
        }
    }

    private static void train(ServerPlayer p, float amount) {
        p.getData(ModAttachments.CHAKRA).trainStrength(amount);
    }

    private BodyStrength() {}
}