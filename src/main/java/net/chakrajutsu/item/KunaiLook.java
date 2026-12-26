package net.chakrajutsu.item;

import java.util.List;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Вид куная (0.9.1.5, хозяин 25.12): «лучше делать скины», «пока что сделаем все скины доступными сразу, а изменение… меню в медитации».
 * Одна вещь — разный вид: номер скина в компоненте предмета, модель выбирается по нему (свойство chakrajutsu:skin), в руке, на земле, в рамке,
 * в полёте и воткнутым (ThrownKunai рисует свой предмет). Покраска обмотки — ванильный компонент dyed_color (тег minecraft:dyeable).
 */
public final class KunaiLook {
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ChakraJutsuMod.MODID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SKIN = COMPONENTS.registerComponentType("kunai_skin",
            b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** Листик чакры (0.9.1.7): какой стихией он только что отозвался (Nature.ordinal, +8 — лист израсходован и исчезнет); у целого листа нет. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> PAPER_NATURE = COMPONENTS.registerComponentType("chakra_paper_nature",
            b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** До какого тика мира виден отклик листа. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> PAPER_UNTIL = COMPONENTS.registerComponentType("chakra_paper_until",
            b -> b.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));

    /**
     * Скины по порядку; 0 — обычный. Новые — в конец (номер хранится в предмете). Модель models/item/kunai_skin_<имя>.json и строка
     * в overrides kunai.json и iron_kunai.json ({"chakrajutsu:skin": номер}, по возрастанию — побеждает последняя подходящая).
     * Одна картинка на всё — обычная модель handheld (как Минато; у ножа Асумы свой хват в руке: лезвие вниз, держат за кольца). Своя картинка для слота (пучок сенбонов) — модель neoforge:separate_transforms:
     * base — картинка слота, perspectives (руки, земля, рамка, голова и none — полёт и воткнутый, KunaiRenderer) — модель с картинкой для руки;
     * образец — сенбоны (kunai_skin_senbon.json: пучок в слоте, одна игла в руке, на земле, в рамке, в полёте и воткнутая). Краску обмотки скин прячет, но цвет остаётся в предмете (DYED_COLOR).
     */
    public static final List<String> SKINS = List.of("standard", "kiriko", "minato", "asuma", "senbon");

    public static int skin(ItemStack stack) {
        Integer s = stack.get(SKIN.get());
        return s == null || s < 0 || s >= SKINS.size() ? 0 : s;
    }

    /** Есть ли у этого предмета скины (кунай из чакростали и железный; не сюрикен). */
    public static boolean skinnable(ItemStack stack) {
        return stack.is(ModItems.KUNAI.get()) || stack.is(ModItems.IRON_KUNAI.get());
    }

    public static void set(ItemStack stack, int skin) {
        if (!skinnable(stack)) return;
        int s = Math.floorMod(skin, SKINS.size());
        if (s == 0) stack.remove(SKIN.get());
        else stack.set(SKIN.get(), s);
    }

    private KunaiLook() {}
}