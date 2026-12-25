package net.chakrajutsu.item;

import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;

/**
 * Сюрикен (0.9.1, первое оружие: кунай, сюрикен, катана — решение В85). Всё, что умеет кунай, — стойка, отбивание, заряд чакрой и стихией,
 * залп по целям, рикошет за укрытие — работает и для него: он KunaiItem. Отличия:
 * <ul>
 *   <li>стопка 16, крафт из железа по 8 штук;</li>
 *   <li>бросок короче и чаще (замах 2 тика против 4), летит на 30% быстрее и почти не падает;</li>
 *   <li>бьёт слабее: 3,5 против 6, в руке — как деревянный меч, зато быстро;</li>
 *   <li>обычный бросок — веером: с ростом сюрикендзюцу из пальцев уходит больше сюрикенов (1 у академии … 5 у Санина) — KunaiVolley.fan.</li>
 * </ul>
 */
public class ShurikenItem extends KunaiItem {
    public static final float DAMAGE = 3.5f, SPEED = 1.3f;
    public static final int WINDUP_TICKS = 2, THROW_REST = 2;
    /** Ширина веера на каждый лишний сюрикен (градусы) и вес полёта: падает втрое медленнее куная. */
    public static final float FAN_STEP = 6f, GRAVITY_SCALE = 1f / 3f;

    public ShurikenItem(Properties properties) {
        super(properties.stacksTo(16).attributes(SwordItem.createAttributes(Tiers.WOOD, 2, -1.2f)), true);
    }

    /** Сколько сюрикенов в одном броске веером по сюрикендзюцу: 1 у академии, +1 за ранг, до 5 у Санина и Бога. */
    public static int fan(float shuriken) {
        return Math.min(5, 1 + (int) Math.floor(net.chakrajutsu.chakra.Rank.controlScale(shuriken) + 1e-3f));
    }
}