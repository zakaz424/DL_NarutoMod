package net.chakrajutsu.item;

import net.chakrajutsu.ChakraJutsuMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Кунай Кирико больше не отдельный предмет, а скин обычного (хозяин 25.12: «Кирико кунай должен быть скином для обычного»).
 * Предмет kiriko_kunai остаётся в реестре только затем, чтобы старые миры загрузились; где бы он ни встретился — в инвентаре, эндер-сундуке,
 * сундуке и любом контейнере, в шалкере внутри них, на земле, в рамке, воткнутым или в полёте, — он становится кунаем из чакростали со скином
 * Кирико. Количество, заряд, стихия, имя, зачарования и остальные свойства предмета сохраняются (transmuteCopy переносит все компоненты).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class KirikoMigration {
    /** Номер скина Кирико в KunaiLook.SKINS. */
    public static final int KIRIKO = KunaiLook.SKINS.indexOf("kiriko");

    private KirikoMigration() {}

    public static boolean old(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.KIRIKO_KUNAI.get());
    }

    /** Старый кунай Кирико → кунай со скином Кирико; шалкер — с переделанным содержимым; иначе тот же предмет. */
    public static ItemStack convert(ItemStack stack) {
        if (stack.isEmpty()) return stack;
        if (old(stack)) {
            ItemStack out = stack.transmuteCopy(ModItems.KUNAI.get(), stack.getCount());
            KunaiLook.set(out, KIRIKO);
            return out;
        }
        ItemContainerContents inside = stack.get(DataComponents.CONTAINER);
        if (inside != null && inside.stream().anyMatch(s -> old(s) || s.has(DataComponents.CONTAINER))) {
            List<ItemStack> items = new ArrayList<>();
            slots(items, inside);
            boolean changed = false;
            for (int i = 0; i < items.size(); i++) {
                ItemStack c = convert(items.get(i));
                if (c != items.get(i)) { items.set(i, c); changed = true; }
            }
            if (changed) {
                ItemStack out = stack.copy();
                out.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
                return out;
            }
        }
        return stack;
    }

    private static net.minecraft.core.NonNullList<ItemStack> slots(List<ItemStack> into, ItemContainerContents inside) {
        int slots = (int) Math.max(27, inside.stream().count());
        net.minecraft.core.NonNullList<ItemStack> list = net.minecraft.core.NonNullList.withSize(slots, ItemStack.EMPTY);
        inside.copyInto(list);
        into.addAll(list);
        return list;
    }

    /** Переделывает все ячейки контейнера; true — что-то поменялось. */
    public static boolean convert(Container c) {
        boolean changed = false;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i), n = convert(s);
            if (n != s) { c.setItem(i, n); changed = true; }
        }
        if (changed) c.setChanged();
        return changed;
    }

    /** Предмет на земле, в рамке, кунай воткнутый или в полёте. */
    public static void convert(Entity e) {
        if (e instanceof ItemEntity item) {
            ItemStack s = item.getItem(), n = convert(s);
            if (n != s) item.setItem(n);
        } else if (e instanceof ItemFrame frame) {
            ItemStack s = frame.getItem(), n = convert(s);
            if (n != s) frame.setItem(n, false);
        } else if (e instanceof net.chakrajutsu.entity.ThrownKunai k) {
            k.migrateKiriko();
        } else if (e instanceof Container c) { // вагонетки с сундуком, лодки с сундуком
            convert(c);
        }
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        convert(event.getEntity());
        if (event.getEntity() instanceof Player p) {
            convert(p.getInventory());
            convert(p.getEnderChestInventory());
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        convert(event.getEntity().getInventory());
        convert(event.getEntity().getEnderChestInventory());
    }

    /** Открыл контейнер (в том числе чужого мода) — его ячейки переделываются. */
    @SubscribeEvent
    public static void onOpen(PlayerContainerEvent.Open event) {
        if (event.getEntity().level().isClientSide()) return;
        for (var slot : event.getContainer().slots) {
            ItemStack s = slot.getItem(), n = convert(s);
            if (n != s) slot.set(n);
        }
    }

    /** Загрузился кусок мира — сундуки, бочки, воронки и прочие контейнеры в нём. */
    @SubscribeEvent
    public static void onChunk(ChunkEvent.Load event) {
        if (event.getLevel().isClientSide() || !(event.getChunk() instanceof LevelChunk chunk)) return;
        for (var be : chunk.getBlockEntities().values()) {
            if (be instanceof Container c) convert(c);
        }
    }
}