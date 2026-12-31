package net.chakrajutsu.item;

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
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.client.ClientState;
import net.chakrajutsu.jutsu.Jutsu;
import net.chakrajutsu.jutsu.JutsuServer;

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
        // 0.9.1.9: ранг техники; если контроля мало — какой нужен, словами.
        tooltip.add(Component.translatable("tooltip.chakrajutsu.scroll.rank", jutsu.rankLetter()).withStyle(ChatFormatting.GOLD));
        if (ClientState.control + 1e-6f < jutsu.controlNeed())
            tooltip.add(Component.translatable("tooltip.chakrajutsu.scroll.need", Jutsu.rankFor(jutsu.controlNeed()).text()).withStyle(ChatFormatting.RED));
        List<Component> seals = jutsu.sealsLines(6); // 0.9.1.9: у Чидори 11 печатей — двумя строками
        if (!jutsu.sequence().isEmpty()) // Расенган — без печатей: пустая строка «Печати:» сбивала с толку
            tooltip.add(Component.translatable("tooltip.chakrajutsu.scroll.seals", seals.get(0)).withStyle(ChatFormatting.GRAY));
        for (int i = 1; i < seals.size(); i++) tooltip.add(seals.get(i).copy().withStyle(ChatFormatting.GRAY));
        // 0.9.1.10: как сделать технику, если это не очевидно по печатям (Расенган, Чидори): строки .how.<id>.1, .2, … пока есть в языке.
        for (int i = 1; i <= 6; i++) {
            String key = "tooltip.chakrajutsu.scroll.how." + jutsu.key() + "." + i;
            if (!net.minecraft.locale.Language.getInstance().has(key)) break;
            tooltip.add(Component.translatable(key, net.chakrajutsu.client.ClientSetup.CLAN.getTranslatedKeyMessage()).withStyle(ChatFormatting.DARK_AQUA)); // %s — клавиша меню мода
        }
        if (!ClientState.isUnlocked(jutsu)) {
            tooltip.add(Component.translatable("tooltip.chakrajutsu.scroll.unread").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        } else {
            Rank rank = Rank.forJutsu(ClientState.count(jutsu), jutsu.requiredUses());
            tooltip.add(Component.translatable("tooltip.chakrajutsu.scroll." + rank.name().toLowerCase(java.util.Locale.ROOT))
                    .withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC));
            tooltip.add(rank.text().withStyle(rank.color));
            // 0.9.1.10: пропуск печатей виден — правило и какие печати пропустить можно прямо сейчас (заряжены в стойке).
            if (jutsu.sequence().size() > net.chakrajutsu.jutsu.SealSkip.ALWAYS) {
                tooltip.add(Component.translatable("tooltip.chakrajutsu.scroll.skip_rule").withStyle(ChatFormatting.DARK_GRAY));
                List<Integer> skip = net.chakrajutsu.jutsu.SealSkip.skippableNow(jutsu, net.chakrajutsu.client.SealWheel.conducted(),
                        net.chakrajutsu.jutsu.SealSkip.skips(ClientState.control));
                if (!skip.isEmpty()) {
                    net.minecraft.network.chat.MutableComponent names = Component.empty();
                    for (int k = 0; k < skip.size(); k++) {
                        if (k > 0) names.append(", ");
                        names.append(jutsu.sequence().get(skip.get(k)).iterator().next().displayName());
                    }
                    tooltip.add(Component.translatable("tooltip.chakrajutsu.scroll.skip_now", names).withStyle(ChatFormatting.AQUA));
                }
            }
            if (ClientState.training == jutsu) {
                tooltip.add(Component.translatable("tooltip.chakrajutsu.scroll.training").withStyle(ChatFormatting.AQUA));
            }
        }
        tooltip.add(Component.translatable("tooltip.chakrajutsu.scroll.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
