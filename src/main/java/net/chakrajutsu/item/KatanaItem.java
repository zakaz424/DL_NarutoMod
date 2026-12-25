package net.chakrajutsu.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Art;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Катана (0.9.1, первое оружие: кунай, сюрикен, катана — В85; незерит для необычных мечей — В84). Меч: заряд чакрой и стихией печатью руки
 * (Обезьяна, ПКМ) работает как у любого меча. Своё:
 * <ul>
 *   <li>урон и скорость между мечом и топором того же материала: железная 7 и 1,3 удара в секунду (меч 6 и 1,6, топор 9 и 0,9), незеритовая 9;</li>
 *   <li>кендзюцу: удар катаной сильнее с рангом — до +30% у Бога шиноби, каждое попадание его растит;</li>
 *   <li>в тайдзюцу это клинок: удар линией — разрез, защищаться от разрезов ею можно, как кунаем (Taijutsu, Blades).</li>
 * </ul>
 * Новых клавиш нет.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public class KatanaItem extends SwordItem {
    /** Прибавка урона от кендзюцу у Бога шиноби; рост кендзюцу от попадания. */
    public static final float KEN_MOST = 0.3f, LEARN = 0.002f;

    public KatanaItem(Tier tier, Properties properties) {
        super(tier, properties.attributes(SwordItem.createAttributes(tier, 4, -2.7f)));
    }

    public static KatanaItem iron(Properties p) {
        return new KatanaItem(Tiers.IRON, p);
    }

    public static KatanaItem netherite(Properties p) {
        return new KatanaItem(Tiers.NETHERITE, p.fireResistant());
    }

    /** Множитель урона по кендзюцу: 1 у новичка, плавно до 1 + KEN_MOST у Бога шиноби (шкала 0…5). */
    public static float kenjutsu(float art) {
        return 1f + KEN_MOST * Math.min(1f, Rank.controlScale(art) / 5f);
    }

    @SubscribeEvent
    public static void onHit(LivingIncomingDamageEvent event) {
        var src = event.getSource();
        if (!(src.getDirectEntity() instanceof ServerPlayer p) || src.getEntity() != p || !src.is(DamageTypes.PLAYER_ATTACK)) return;
        ItemStack held = p.getMainHandItem();
        if (!(held.getItem() instanceof KatanaItem) || event.getEntity() == p) return;
        var chakra = p.getData(ModAttachments.CHAKRA);
        event.setAmount(event.getAmount() * kenjutsu(chakra.art(Art.KENJUTSU)));
        chakra.trainArt(Art.KENJUTSU, LEARN);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        ChakraSteel.tooltip(stack, lines);
    }
}