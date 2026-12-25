package net.chakrajutsu.item;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Клинок для тайдзюцу: удар линией — разрез, и им можно отбить разрез. Кунай (не сюрикен) и катана. */
public final class Blades {
    public static boolean blade(ItemStack s) {
        return s.getItem() instanceof KatanaItem || s.getItem() instanceof KunaiItem && !(s.getItem() instanceof ShurikenItem);
    }

    public static boolean armed(LivingEntity e) {
        return blade(e.getMainHandItem());
    }

    private Blades() {}
}