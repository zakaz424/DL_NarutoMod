package net.chakrajutsu.item;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Дневник шиноби: ПКМ открывает книгу с рангами умений — контроль и объём чакры, 12 печатей, известные техники.
 * Только слова, без чисел. Экран открывает клиент (хук задаётся клиентской настройкой, сервер о нём не знает).
 */
public class ShinobiJournalItem extends Item {
    /** Открыть экран дневника; на выделенном сервере ничего не делает. */
    public static Runnable openScreen = () -> {};

    public ShinobiJournalItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) openScreen.run();
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.chakrajutsu.journal").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
