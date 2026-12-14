package net.chakrajutsu.item;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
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

/**
 * Кунай. ЛКМ — быстрый удар с уроном каменного меча. Нажатие ПКМ — отбить снаряд, который вот-вот попадёт (KunaiParry);
 * подержал ПКМ и отпустил — бросок.
 */
public class KunaiItem extends Item {
    /** Окно отбивания с нажатия ПКМ; сколько держать до броска; после короткого нажатия ПКМ столько отдыхает (тиков). */
    public static final int PARRY_TICKS = 8, THROW_TICKS = 6, PARRY_REST = 12;
    /** Отпустил ПКМ — рука ещё столько тиков прижимает кунай к себе и разгибается, потом он летит (KunaiThrow). */
    public static final int WINDUP_TICKS = 3;
    /** Скорость броска (блоков в тик) и разброс: быстро и почти точно в прицел. */
    public static final float THROW_SPEED = 3.2f;
    static final float THROW_SPREAD = 0.3f;

    public KunaiItem(Properties properties) {
        // Урон удара как у каменного меча (5), бьёт чаще: 2 удара в секунду против 1,6.
        super(properties.stacksTo(1).attributes(SwordItem.createAttributes(Tiers.STONE, 3, -2.0f)));
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return !player.isCreative();
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE; // стойку и бросок рисует KunaiStance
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
            return;
        }
        player.getCooldowns().addCooldown(this, WINDUP_TICKS + 1);
        if (player instanceof ServerPlayer p) KunaiThrow.windUp(p, p.getUsedItemHand());
    }
}
