package net.chakrajutsu.item;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Чакросталь (0.9.1.4, хозяин 25.12): «крафт всего оружия сделать из этого материала, который хорошо впитывает чакру»,
 * «ванильное оружие пусть нельзя будет заряжать», железное «оставить, но не дать их завпитывать вообще».
 * Чакру принимает только оружие из тега chakrajutsu:chakra_weapons (в нём только наше: кунаи, сюрикен из чакростали, незеритовая катана).
 */
public class ChakraSteel extends Item {
    public static final TagKey<Item> WEAPONS = ItemTags.create(ChakraJutsuMod.id("chakra_weapons"));

    public ChakraSteel(Properties properties) {
        super(properties);
    }

    /** Это оружие принимает чакру и стихию. */
    public static boolean takes(ItemStack stack) {
        return !stack.isEmpty() && stack.is(WEAPONS);
    }

    /** Железное оружие мода (не ванильное) — для подсказки «железо не держит чакру». */
    public static boolean iron(ItemStack stack) {
        return stack.getItem() instanceof KunaiItem || stack.getItem() instanceof KatanaItem;
    }

    /** Строка подсказки на оружии мода: принимает чакру или нет. */
    public static void tooltip(ItemStack stack, List<Component> lines) {
        lines.add(takes(stack) ? Component.translatable("tooltip.chakrajutsu.takes_chakra").withStyle(ChatFormatting.AQUA)
                : Component.translatable("tooltip.chakrajutsu.no_chakra").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.chakrajutsu." + (stack.getItem() == ModItems.FORGED_CHAKRA_STEEL_INGOT.get() ? "forged_chakra_steel" : "chakra_steel")).withStyle(ChatFormatting.GRAY));
    }
}