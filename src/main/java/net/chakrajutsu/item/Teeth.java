package net.chakrajutsu.item;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.network.TeethActionPayload;
import net.chakrajutsu.network.TeethPayload;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Слот «в зубах»: ещё один предмет, который персонаж держит во рту, пока руки заняты. Кладут его туда сами — клавишей из руки или в
 * инвентаре; сохраняется с игроком, после смерти выпадает. Решает всё сервер, клиенты только видят (TeethItem). Не путать с предметом из
 * руки, который сам перебирается в зубы на бегу: тот остаётся в своей ячейке.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class Teeth {
    /**
     * В зубы можно взять любой предмет, кроме блока. Семена, морковь, нить, редстоун и прочее, что ставится, но блоком не выглядит и не
     * называется (ItemNameBlockItem), — предметы.
     */
    public static boolean fits(ItemStack s) {
        return !s.isEmpty() && (!(s.getItem() instanceof BlockItem) || s.getItem() instanceof ItemNameBlockItem);
    }

    public static ItemStack get(Player p) {
        return p.getData(ModAttachments.TEETH);
    }

    static void set(ServerPlayer p, ItemStack s) {
        p.setData(ModAttachments.TEETH, s);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new TeethPayload(p.getId(), s.copy()));
    }

    /** Самому игроку: вошёл, возродился, сменил измерение. */
    public static void sync(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new TeethPayload(p.getId(), get(p).copy()));
    }

    public static void onAction(ServerPlayer p, int kind, ItemStack sent) {
        if (!p.isAlive() || p.isSpectator()) return;
        ItemStack in = get(p);
        switch (kind) {
            case TeethActionPayload.HAND -> {
                if (put(p, p.getMainHandItem(), true)) sound(p);
            }
            case TeethActionPayload.TAKE -> {
                if (in.isEmpty() || !p.getMainHandItem().isEmpty()) return;
                set(p, ItemStack.EMPTY);
                p.setItemInHand(InteractionHand.MAIN_HAND, in);
                sound(p);
            }
            case TeethActionPayload.CLICK -> {
                if (p.containerMenu != p.inventoryMenu) return;
                if (put(p, p.containerMenu.getCarried(), false)) sound(p);
                p.containerMenu.broadcastChanges();
            }
            case TeethActionPayload.QUICK -> {
                if (in.isEmpty() || p.getInventory().getFreeSlot() < 0) return;
                set(p, ItemStack.EMPTY);
                p.getInventory().add(in);
                p.inventoryMenu.broadcastChanges();
            }
            case TeethActionPayload.CREATIVE -> {
                if (p.isCreative() && (sent.isEmpty() || fits(sent))) set(p, sent.isEmpty() ? ItemStack.EMPTY : sent.copyWithCount(1));
            }
            default -> { }
        }
    }

    /**
     * Клавиша над ячейкой открытого окна, как у ванили «взять во вторую руку»: предмет из ячейки — в зубы, прежний из зубов — в ячейку; пустая
     * ячейка — в неё ложится то, что в зубах. inventory — index это место в инвентаре игрока (в творческом режиме свои номера ячеек), иначе —
     * номер ячейки в открытом меню.
     */
    public static void swap(ServerPlayer p, int index, boolean inventory) {
        if (!p.isAlive() || p.isSpectator()) return;
        Slot slot = null;
        if (inventory) {
            for (Slot s : p.inventoryMenu.slots) if (s.container == p.getInventory() && s.getContainerSlot() == index) slot = s;
        } else if (index >= 0 && index < p.containerMenu.slots.size() && p.containerMenu.stillValid(p)) slot = p.containerMenu.getSlot(index);
        if (slot == null || !slot.isActive()) return;
        ItemStack in = get(p), from = slot.getItem();
        if (from.isEmpty()) {
            if (in.isEmpty() || !slot.mayPlace(in)) return;
            set(p, ItemStack.EMPTY);
            slot.setByPlayer(in);
        } else {
            if (!fits(from)) {
                p.displayClientMessage(Component.translatable("msg.chakrajutsu.teeth_no", from.getHoverName()), true);
                return;
            }
            if (!slot.mayPickup(p)) return;
            ItemStack one = slot.safeTake(1, 1, p);
            if (one.isEmpty()) return;
            set(p, one);
            if (!in.isEmpty()) {
                if (slot.getItem().isEmpty() && slot.mayPlace(in) && in.getCount() <= slot.getMaxStackSize(in)) slot.setByPlayer(in);
                else p.getInventory().placeItemBackInInventory(in);
            }
        }
        sound(p);
        p.containerMenu.broadcastChanges();
        if (p.containerMenu != p.inventoryMenu) p.inventoryMenu.broadcastChanges();
    }

    /**
     * Предмет from (из руки или с курсора) — в зубы, прежний из зубов — на его место. Из стопки берёт один, прежний тогда — в инвентарь.
     * В зубы не взять — ничего не меняется.
     */
    private static boolean put(ServerPlayer p, ItemStack from, boolean hand) {
        ItemStack in = get(p);
        if (from.isEmpty() && in.isEmpty()) return false;
        if (!from.isEmpty() && !fits(from)) {
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.teeth_no", from.getHoverName()), true);
            return false;
        }
        set(p, from.isEmpty() ? ItemStack.EMPTY : from.split(1));
        if (!from.isEmpty()) {
            if (!in.isEmpty()) p.getInventory().placeItemBackInInventory(in);
        } else if (hand) {
            p.setItemInHand(InteractionHand.MAIN_HAND, in);
        } else {
            p.containerMenu.setCarried(in);
        }
        return true;
    }

    private static void sound(ServerPlayer p) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 0.4f, 1.5f);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer t && event.getEntity() instanceof ServerPlayer viewer && !get(t).isEmpty()) {
            PacketDistributor.sendToPlayer(viewer, new TeethPayload(t.getId(), get(t).copy()));
        }
    }

    /** Погиб — выпадает вместе с остальными вещами (и так же остаётся при keepInventory, и так же исчезает с проклятием утраты). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || get(p).isEmpty() || p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        ItemStack in = get(p);
        set(p, ItemStack.EMPTY);
        if (EnchantmentHelper.has(in, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) return;
        ItemEntity drop = new ItemEntity(p.level(), p.getX(), p.getEyeY() - 0.3, p.getZ(), in);
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }

    private Teeth() {}
}
