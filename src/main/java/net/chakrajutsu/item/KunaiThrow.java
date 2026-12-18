package net.chakrajutsu.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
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
    /** Знак в стиле броска (сервер → клиенты): кунай ушёл за спину, вторая рука бросает из-за спины. */
    public static final int BEHIND = 8;

    public static void start(ServerPlayer p, int style) {
        CastState st = p.getData(ModAttachments.CAST);
        boolean charged = st.handCharging && HandStrike.weapon(p).getItem() instanceof KunaiItem;
        ItemStack stack = charged ? HandStrike.weapon(p) : p.getUseItem();
        if (st.throwAt != 0 || st.faint || !charged && !p.isUsingItem() || !(stack.getItem() instanceof KunaiItem kunai) || p.getCooldowns().isOnCooldown(kunai)) return;
        st.throwAt = p.level().getGameTime() + KunaiItem.WINDUP_TICKS;
        st.throwHand = !charged ? p.getUsedItemHand() : stack == p.getMainHandItem() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        st.throwCharged = charged;
        st.throwAir = !p.onGround();
        p.getCooldowns().addCooldown(kunai, KunaiItem.THROW_REST);
        PacketDistributor.sendToPlayersTrackingEntity(p, new KunaiThrowPayload(p.getId(),
                Math.min(Math.max(0, style), styleMost(p.getData(ModAttachments.CHAKRA).shuriken()))));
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
        KunaiVolley.warnThrow(p);
        var chakra = p.getData(ModAttachments.CHAKRA);
        float speed = KunaiItem.THROW_SPEED * Access.throwSpeed(chakra.shuriken()), spread = KunaiItem.THROW_SPREAD * Access.throwSpread(chakra.shuriken());
        if (KunaiVolley.release(p, stack, speed, spread)) {
            chakra.trainShuriken(LEARN * 2);
            p.level().playSound(null, p, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
            p.awardStat(Stats.ITEM_USED.get(stack.getItem()));
            return;
        }
        ThrownKunai kunai = new ThrownKunai(p.level(), p, stack.copyWithCount(1));
        // Не shootFromRotation: тот добавляет кунаю вертикальную скорость бросающего, если он не на земле. Стоящий на воде на чакре
        // для сервера «не на земле» и всё время падает, и кунай уходил вниз под воду. Скорость бросающего — только по горизонтали.
        Vec3 look = Vec3.directionFromRotation(p.getXRot(), p.getYRot());
        kunai.shoot(look.x, look.y, look.z, speed, spread);
        Vec3 run = p.getKnownMovement();
        kunai.setDeltaMovement(kunai.getDeltaMovement().add(run.x, 0, run.z));
        chakra.trainShuriken(LEARN);
        p.level().addFreshEntity(kunai);
        p.level().playSound(null, kunai, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.7f, 1.6f);
        p.awardStat(Stats.ITEM_USED.get(stack.getItem()));
        stack.consume(1, p);
    }

    /** Движение броска по сюрикендзюцу: с Джонина — ещё из-за головы, с Санина — сверху вниз. */
    public static final float STYLE_OVERHEAD = 3f, STYLE_DOWN = 4f;

    /** Самое мастерское движение, какое уже по силам (2 и 3 — у Санина). */
    public static int styleMost(float shuriken) {
        float s = net.chakrajutsu.chakra.Rank.controlScale(shuriken);
        return s >= STYLE_DOWN ? 3 : s >= STYLE_OVERHEAD ? 1 : 0;
    }

    /** Каким движением бросить: новичок хлещет тыльной стороной; Джонин, целясь вверх, бросает из-за головы; Санин — сверху вниз. */
    public static int style(float shuriken, float pitch) {
        return style(shuriken, pitch, false);
    }

    /**
     * Санин и выше бросают всегда как Итачи: руки скрещены перед лицом, разводит их в стороны (3), и на земле, и в воздухе, куда бы ни целился.
     * Джонин, целясь вверх, — из-за головы, как Асума (1); иначе и до Джонина — хлёст тыльной стороной (0). fan оставлен для вызовов.
     */
    public static int style(float shuriken, float pitch, boolean fan) {
        int most = styleMost(shuriken);
        if (most == 3) return 3;
        if (most == 0) return 0;
        return pitch < -10f ? 1 : 0;
    }

    private KunaiThrow() {}
}