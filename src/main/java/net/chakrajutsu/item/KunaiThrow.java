package net.chakrajutsu.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Access;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.jutsu.HandStrike;
import net.chakrajutsu.network.KunaiThrowPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Бросок куная: после короткого замаха он вылетает из разгибающейся руки туда, куда игрок смотрит уже в этот миг. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class KunaiThrow {
    /** Сколько сюрикендзюцу даёт сам бросок; попадание — больше (ThrownKunai). */
    private static final float LEARN = 0.0005f;

    /** ЛКМ в стойке или ПКМ, пока кунай заряжают печатью руки: замах, его видят и другие. С чакрой летит только второй. */
    public static void start(ServerPlayer p) {
        CastState st = p.getData(ModAttachments.CAST);
        boolean charged = st.handCharging && HandStrike.weapon(p).getItem() instanceof KunaiItem;
        ItemStack stack = charged ? HandStrike.weapon(p) : p.getUseItem();
        if (st.throwAt != 0 || st.faint || !charged && !p.isUsingItem() || !(stack.getItem() instanceof KunaiItem kunai) || p.getCooldowns().isOnCooldown(kunai)) return;
        st.throwAt = p.level().getGameTime() + KunaiItem.WINDUP_TICKS;
        st.throwHand = !charged ? p.getUsedItemHand() : stack == p.getMainHandItem() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        st.throwCharged = charged;
        p.getCooldowns().addCooldown(kunai, KunaiItem.THROW_REST);
        PacketDistributor.sendToPlayersTrackingEntity(p, new KunaiThrowPayload(p.getId()));
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (st.throwAt == 0 || p.level().getGameTime() < st.throwAt) return;
        st.throwAt = 0;
        boolean charged = st.throwCharged;
        st.throwCharged = false;
        if (!charged) st.weapon = st.weaponStack.getItem() instanceof KunaiItem ? 0f : st.weapon; // печать отпущена раньше броска
        ItemStack stack = p.getItemInHand(st.throwHand);
        if (!(stack.getItem() instanceof KunaiItem) || !p.isAlive() || p.isSpectator() || st.faint) return; // убрал из руки — не бросил
        ThrownKunai kunai = new ThrownKunai(p.level(), p, stack.copyWithCount(1));
        var chakra = p.getData(ModAttachments.CHAKRA);
        kunai.shootFromRotation(p, p.getXRot(), p.getYRot(), 0f, KunaiItem.THROW_SPEED * Access.throwSpeed(chakra.shuriken()),
                KunaiItem.THROW_SPREAD * Access.throwSpread(chakra.shuriken()));
        chakra.trainShuriken(LEARN);
        p.level().addFreshEntity(kunai);
        p.level().playSound(null, kunai, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.7f, 1.6f);
        p.awardStat(Stats.ITEM_USED.get(stack.getItem()));
        stack.consume(1, p);
    }

    private KunaiThrow() {}
}