package net.chakrajutsu.item;

import java.util.List;
import java.util.Map;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Утяжелители для ног: надеваются вместо поножей, не защищают. Любое движение с ними медленнее, зато ловкость и скорость
 * растут быстрее, пока владелец не дорос до Чунина (Access.weightGain).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public class LegWeights extends ArmorItem {
    public static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, ChakraJutsuMod.MODID);
    private static final Holder<ArmorMaterial> MATERIAL = MATERIALS.register("leg_weights", () -> new ArmorMaterial(Map.of(), 0,
            SoundEvents.ARMOR_EQUIP_CHAIN, () -> Ingredient.EMPTY, List.of(new ArmorMaterial.Layer(ChakraJutsuMod.id("leg_weights"))), 0f, 0f));

    /** Какая доля скорости остаётся — и шага, и движений на чакре. */
    public static final float PACE = 0.8f;
    private static final ResourceLocation ID = ChakraJutsuMod.id("leg_weights");

    public LegWeights(Properties properties) {
        super(MATERIAL, Type.LEGGINGS, properties.stacksTo(1).attributes(ItemAttributeModifiers.EMPTY));
    }

    /** Пустой набор свойств — и в подсказке нет строки про броню. */
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return ItemAttributeModifiers.EMPTY;
    }

    public static boolean worn(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.LEGS).getItem() instanceof LegWeights;
    }

    /** Во сколько раз с ними меняется скорость движений на чакре. */
    public static float pace(LivingEntity e) {
        return worn(e) ? PACE : 1f;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Pre event) {
        Player p = event.getEntity();
        AttributeInstance speed = p.level().isClientSide ? null : p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null || worn(p) == speed.hasModifier(ID)) return;
        if (worn(p)) speed.addTransientModifier(new AttributeModifier(ID, PACE - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else speed.removeModifier(ID);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.chakrajutsu.leg_weights").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.chakrajutsu.leg_weights_drop").withStyle(ChatFormatting.DARK_GRAY));
    }
}