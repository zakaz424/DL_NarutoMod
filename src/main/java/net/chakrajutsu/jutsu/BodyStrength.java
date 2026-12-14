package net.chakrajutsu.jutsu;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ModAttachments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * Телесная сила растёт от того, что тело терпит и делает само, без чакры: удары в ближнем бою, полученные в драке раны
 * и вис на руках (Mobility.onBoost). Пока от неё зависит, сколько держишься на зацепе (Access.hangTicks).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class BodyStrength {
    /** За удар, дошедший до цели; за единицу здоровья, потерянную в драке (не больше WOUND_MOST за раз); за зацеп. */
    private static final float HIT = 0.0015f, WOUND = 0.0005f, WOUND_MOST = 0.005f;
    static final float GRAB = 0.002f;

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