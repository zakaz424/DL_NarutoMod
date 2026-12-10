package net.narutomod.item;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.narutomod.client.ClientState;
import net.narutomod.jutsu.Jutsu;
import net.narutomod.jutsu.JutsuServer;

/**
 * Свиток с записанной техникой. ПКМ — развернуть и тренировать её (подсказки в меню печатей),
 * ещё раз ПКМ — свернуть. Описание меняется по мере освоения, без чисел.
 */
public class JutsuScrollItem extends Item {
    public final Jutsu jutsu;

    public JutsuScrollItem(Jutsu jutsu, Properties properties) {
        super(properties);
        this.jutsu = jutsu;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) JutsuServer.onScrollUse(sp, jutsu);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.narutomod.scroll.seals", jutsu.sealsText()).withStyle(ChatFormatting.GRAY));
        if (!ClientState.isUnlocked(jutsu)) {
            tooltip.add(Component.translatable("tooltip.narutomod.scroll.unread").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        } else {
            int count = ClientState.count(jutsu);
            int need = jutsu.requiredUses();
            String stage = count >= need ? "stage2" : count * 2 >= need ? "stage1" : "stage0";
            ChatFormatting color = count >= need ? ChatFormatting.GOLD : ChatFormatting.YELLOW;
            tooltip.add(Component.translatable("tooltip.narutomod.scroll." + stage).withStyle(color, ChatFormatting.ITALIC));
            if (ClientState.training == jutsu) {
                tooltip.add(Component.translatable("tooltip.narutomod.scroll.training").withStyle(ChatFormatting.AQUA));
            }
        }
        tooltip.add(Component.translatable("tooltip.narutomod.scroll.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
