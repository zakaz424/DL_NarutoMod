package net.chakrajutsu.client;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.item.JutsuScrollItem;
import net.chakrajutsu.item.ModItems;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

/**
 * Буква ранга техники (E, D, C, B, A, S) на иконке свитка — в инвентаре и на панели (0.9.1.9, автор 30.12: «напишите ранг на свитке»).
 * Левый верхний угол, с тенью: число предметов стоит в правом нижнем и не перекрывается.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ScrollRankDecorator implements IItemDecorator {
    /** Цвет буквы по рангу: от тихого к яркому. */
    private static final int[] COLOR = {0xFFC8C8C8, 0xFF9FE8A0, 0xFF8FD8FF, 0xFFB89CFF, 0xFFFFC24A, 0xFFFF6A5A};

    @SubscribeEvent
    public static void register(RegisterItemDecorationsEvent event) {
        ScrollRankDecorator d = new ScrollRankDecorator();
        for (var item : ModItems.SCROLLS.values()) event.register(item.get(), d);
    }

    @Override
    public boolean render(GuiGraphics g, Font font, ItemStack stack, int x, int y) {
        if (!(stack.getItem() instanceof JutsuScrollItem s)) return false;
        int rank = s.jutsu.rank();
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 200f); // поверх предмета, как число предметов
        g.drawString(font, s.jutsu.rankLetter(), x, y, COLOR[Math.max(0, Math.min(5, rank - 1))], true);
        g.pose().popPose();
        return false;
    }
}