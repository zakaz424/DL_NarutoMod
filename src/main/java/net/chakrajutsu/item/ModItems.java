package net.chakrajutsu.item;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.Jutsu;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ChakraJutsuMod.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ChakraJutsuMod.MODID);

    /** Свиток на каждую технику: scroll_<ключ техники>. */
    public static final Map<Jutsu, DeferredItem<JutsuScrollItem>> SCROLLS = new EnumMap<>(Jutsu.class);

    static {
        for (Jutsu j : Jutsu.values()) {
            SCROLLS.put(j, ITEMS.register("scroll_" + j.key(),
                    () -> new JutsuScrollItem(j, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))));
        }
    }

    /** Дневник шиноби — ранги умений словами. */
    public static final DeferredItem<ShinobiJournalItem> JOURNAL = ITEMS.register("shinobi_journal",
            () -> new ShinobiJournalItem(new Item.Properties().stacksTo(1)));

    /** Кунай: удар, отбивание, бросок. */
    public static final DeferredItem<KunaiItem> KUNAI = ITEMS.register("kunai", () -> new KunaiItem(new Item.Properties()));
    /** Кунай Кирико: тот же кунай, другие имя и вид. */
    public static final DeferredItem<KunaiItem> KIRIKO_KUNAI = ITEMS.register("kiriko_kunai", () -> new KunaiItem(new Item.Properties()));

    /** Сюрикен: бросок веером, легче и быстрее куная (0.9.1). */
    public static final DeferredItem<ShurikenItem> SHURIKEN = ITEMS.register("shuriken", () -> new ShurikenItem(new Item.Properties()));

    /** Катана: между мечом и топором, растёт с кендзюцу; незеритовая — из железной на столе кузнеца (0.9.1). */
    public static final DeferredItem<KatanaItem> KATANA = ITEMS.register("katana", () -> KatanaItem.iron(new Item.Properties()));
    public static final DeferredItem<KatanaItem> NETHERITE_KATANA = ITEMS.register("netherite_katana", () -> KatanaItem.netherite(new Item.Properties()));

    /** Утяжелители для ног: медленнее, но ловкость и скорость растут быстрее. */
    public static final DeferredItem<LegWeights> LEG_WEIGHTS = ITEMS.register("leg_weights", () -> new LegWeights(new Item.Properties()));

    /** Тренировочный манекен для тайдзюцу. */
    public static final DeferredItem<DummyItem> DUMMY = ITEMS.register("training_dummy", () -> new DummyItem(new Item.Properties().stacksTo(16)));

    public static final Supplier<CreativeModeTab> TAB = TABS.register("scrolls", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.chakrajutsu"))
            .icon(() -> new ItemStack(SCROLLS.get(Jutsu.FIRE_FIREBALL).get()))
            .displayItems((params, output) -> {
                output.accept(JOURNAL.get());
                output.accept(KUNAI.get());
                output.accept(KIRIKO_KUNAI.get());
                output.accept(SHURIKEN.get());
                output.accept(KATANA.get());
                output.accept(NETHERITE_KATANA.get());
                output.accept(LEG_WEIGHTS.get());
                output.accept(DUMMY.get());
                output.accept(net.chakrajutsu.course.ModBlocks.COURSE_START_ITEM.get());
                output.accept(net.chakrajutsu.course.ModBlocks.COURSE_CHECKPOINT_ITEM.get());
                output.accept(net.chakrajutsu.course.ModBlocks.COURSE_FINISH_ITEM.get());
                output.accept(net.chakrajutsu.course.ModBlocks.COURSE_KEY.get());
                for (Jutsu j : Jutsu.values()) output.accept(SCROLLS.get(j).get());
            })
            .build());

    private ModItems() {}
}
