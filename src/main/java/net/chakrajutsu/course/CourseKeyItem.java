package net.chakrajutsu.course;

import java.util.List;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

/**
 * Ключ трассы: в руке видны зоны ворот (как в творческом). ПКМ по старту — ключ запоминает трассу; ПКМ по финишу или отметке — блок переходит
 * к этой трассе (когда два старта рядом).
 */
public final class CourseKeyItem extends Item {
    public CourseKeyItem(Properties props) {
        super(props);
    }

    public static UUID bound(ItemStack stack) {
        CompoundTag t = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return t.hasUUID("course") ? t.getUUID("course") : null;
    }

    public static void bind(ItemStack stack, Course c) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> {
            t.putUUID("course", c.id);
            t.putString("name", c.name);
        });
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        String name = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString("name");
        if (!name.isEmpty()) lines.add(Component.translatable("item.chakrajutsu.course_key.bound", name).withStyle(ChatFormatting.GREEN));
        lines.add(Component.translatable("item.chakrajutsu.course_key.tip1").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.chakrajutsu.course_key.tip2").withStyle(ChatFormatting.GRAY));
    }
}
