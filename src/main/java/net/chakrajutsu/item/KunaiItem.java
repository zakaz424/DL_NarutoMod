package net.chakrajutsu.item;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.entity.ThrownKunai;

/**
 * Кунай. ЛКМ — быстрый удар с уроном каменного меча. Нажатие ПКМ — отбить снаряд, который вот-вот попадёт (KunaiParry);
 * подержал ПКМ и отпустил — бросок.
 */
public class KunaiItem extends Item {
    /** Окно отбивания с нажатия ПКМ; сколько держать до броска; после короткого нажатия ПКМ столько отдыхает (тиков). */
    public static final int PARRY_TICKS = 8, THROW_TICKS = 6, PARRY_REST = 12;
    /** Скорость броска (блоков в тик) и разброс: быстро и почти точно в прицел. */
    private static final float THROW_SPEED = 3.2f, THROW_SPREAD = 0.3f;

    public KunaiItem(Properties properties) {
        // Урон удара как у каменного меча (5), бьёт чаще: 2 удара в секунду против 1,6.
        super(properties.stacksTo(16).attributes(SwordItem.createAttributes(Tiers.STONE, 3, -2.0f)));
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return !player.isCreative();
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        if (!level.isClientSide) player.getData(ModAttachments.CAST).parryUntil = level.getGameTime() + PARRY_TICKS;
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;
        if (getUseDuration(stack, entity) - timeLeft < THROW_TICKS) {
            player.getCooldowns().addCooldown(this, PARRY_REST);
            player.swing(player.getUsedItemHand());
            return;
        }
        if (!level.isClientSide) {
            ThrownKunai kunai = new ThrownKunai(level, player, stack.copyWithCount(1));
            kunai.shootFromRotation(player, player.getXRot(), player.getYRot(), 0f, THROW_SPEED, THROW_SPREAD);
            level.addFreshEntity(kunai);
            level.playSound(null, kunai, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.7f, 1.6f);
            stack.consume(1, player);
        }
        player.swing(player.getUsedItemHand());
        player.awardStat(Stats.ITEM_USED.get(this));
    }
}
