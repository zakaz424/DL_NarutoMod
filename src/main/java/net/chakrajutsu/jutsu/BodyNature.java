package net.chakrajutsu.jutsu;

import java.util.List;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.chakra.Stance;
import net.chakrajutsu.network.ShroudPayload;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Стихия чакры в точках тела (хозяин 23.12): точка берёт стихию, выбранную на Alt, когда в неё льют чакру (R). Эффекты:
 * <ul>
 *   <li>огонь в руке (Обезьяна) — удар поджигает (как раньше удар со стихией, HandStrike);</li>
 *   <li>огонь в щите (Собака) — огненные шипы: ударивший вблизи загорается;</li>
 *   <li>вода в ногах — быстрее плаваешь;</li>
 *   <li>ветер в горле (Дракон) — дышишь под водой; ветер в ногах — прыжки выше;</li>
 *   <li>молния в ногах — быстрее двигаешься.</li>
 * </ul>
 * «Ноги» — Тигр, Лошадь (ноги) или Змея (стопы). Пока эффект работает, точка понемногу тратит заряд (natureUpkeep, конфиг).
 * Остальные сочетания пока ничего не дают (их предложения — в 0.9.1).
 */
public final class BodyNature {
    private static final ResourceLocation SWIM = ChakraJutsuMod.id("nature_swim"), JUMP = ChakraJutsuMod.id("nature_jump"),
            SPEED = ChakraJutsuMod.id("nature_speed");
    /** Огненные шипы: на сколько секунд загорается ударивший. */
    static final int FIRE_THORNS_SECONDS = 3;

    private BodyNature() {}

    /** Стихия в точке s; пустая точка стихии не держит. */
    public static Nature of(CastState st, HandSeal s) {
        return Stance.charge(st, s) < 0.5f ? Nature.NONE : st.pointNature[s.ordinal()];
    }

    /** Стихия в ногах: Тигр, Лошадь (ноги) или Змея (стопы) — у какой есть. */
    public static Nature legs(CastState st, List<HandSeal> stance) {
        for (HandSeal s : new HandSeal[]{HandSeal.TIGER, HandSeal.HORSE, HandSeal.SNAKE}) {
            if (stance.contains(s) && of(st, s) != Nature.NONE) return of(st, s);
        }
        return Nature.NONE;
    }

    /** Льёт чакру в точку s: она берёт выбранную стихию. */
    static void poured(ServerPlayer p, CastState st, HandSeal s) {
        st.pointNature[s.ordinal()] = StanceServer.nature(p);
    }

    static void clear(CastState st) {
        java.util.Arrays.fill(st.pointNature, Nature.NONE);
    }

    /** Каждый тик: ноги и горло. */
    static void tick(ServerPlayer p, ChakraData chakra, CastState st, List<HandSeal> stance) {
        boolean on = !ServerConfig.legacyChargeKeys();
        Nature legs = on ? legs(st, stance) : Nature.NONE;
        float upkeep = ServerConfig.natureUpkeep() / 20f;
        boolean swim = legs == Nature.WATER && p.isInWater();
        boolean jump = legs == Nature.WIND, fast = legs == Nature.LIGHTNING;
        set(p, NeoForgeMod.SWIM_SPEED, SWIM, swim ? ServerConfig.natureSwim() : 0);
        set(p, Attributes.JUMP_STRENGTH, JUMP, jump ? ServerConfig.natureJump() : 0);
        set(p, Attributes.MOVEMENT_SPEED, SPEED, fast ? ServerConfig.natureSpeed() : 0);
        boolean moving = p.getKnownMovement().horizontalDistanceSqr() > 1.0E-4;
        if (swim || (jump || fast) && moving) payLegs(st, stance, upkeep);
        // Ветер в горле: под водой воздух не кончается, пока в Драконе есть заряд.
        if (on && stance.contains(HandSeal.DRAGON) && of(st, HandSeal.DRAGON) == Nature.WIND && p.isUnderWater()) {
            p.setAirSupply(Math.min(p.getMaxAirSupply(), p.getAirSupply() + 4));
            Stance.add(st, HandSeal.DRAGON, -upkeep);
        }
        sync(p, st, stance);
    }

    private static void payLegs(CastState st, List<HandSeal> stance, float amount) {
        for (HandSeal s : new HandSeal[]{HandSeal.TIGER, HandSeal.HORSE, HandSeal.SNAKE}) {
            if (stance.contains(s) && of(st, s) != Nature.NONE) {
                Stance.add(st, s, -Math.min(amount, Stance.charge(st, s)));
                return;
            }
        }
    }

    private static void set(ServerPlayer p, Holder<Attribute> attr, ResourceLocation id, double amount) {
        AttributeInstance a = p.getAttribute(attr);
        if (a == null) return;
        if (amount <= 0) {
            a.removeModifier(id);
            return;
        }
        AttributeModifier.Operation op = attr == Attributes.JUMP_STRENGTH ? AttributeModifier.Operation.ADD_VALUE : AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
        a.addOrUpdateTransientModifier(new AttributeModifier(id, amount, op));
    }

    /** Огонь в щите Собаки: ударивший вблизи загорается (с первого уровня, шипы по-прежнему с Санина). */
    static void fireShield(ServerPlayer p, CastState st, DamageSource src, float absorbed) {
        if (absorbed <= 0f || ServerConfig.legacyChargeKeys() || of(st, HandSeal.DOG) != Nature.FIRE) return;
        if (!(src.getEntity() instanceof LivingEntity attacker) || attacker == p || src.getDirectEntity() != attacker
                || attacker.distanceToSqr(p) > StanceEffects.THORNS_REACH * StanceEffects.THORNS_REACH) return;
        attacker.igniteForSeconds(FIRE_THORNS_SECONDS);
    }

    // ---------------------------------------------------------------- покровы — наблюдателям и себе

    /** Области тела для покрова: голова (глаза, горло), туловище (Собака), руки (Обезьяна), ноги, всё тело (Бык). */
    public static final int HEAD = 0, TORSO = 1, HANDS = 2, LEGS = 3, WHOLE = 4, REGIONS = 5;

    /** По 3 бита на область: 0 — пусто, иначе 1 + стихия; биты 15–17 — сила покрова Быка (0…7); с бита 18 по 2 бита — сколько чакры в области (0…3). */
    static int packed(CastState st, List<HandSeal> stance, ChakraData chakra) {
        int v = 0;
        v |= region(st, stance, HandSeal.BIRD, HandSeal.DRAGON) << HEAD * 3;
        v |= region(st, stance, HandSeal.DOG) << TORSO * 3;
        v |= region(st, stance, HandSeal.MONKEY) << HANDS * 3;
        v |= region(st, stance, HandSeal.TIGER, HandSeal.HORSE, HandSeal.SNAKE) << LEGS * 3;
        v |= region(st, stance, HandSeal.OX) << WHOLE * 3;
        v |= amount(st, stance, chakra, HandSeal.BIRD, HandSeal.DRAGON) << 18 + HEAD * 2;
        v |= amount(st, stance, chakra, HandSeal.DOG) << 18 + TORSO * 2;
        v |= amount(st, stance, chakra, HandSeal.MONKEY) << 18 + HANDS * 2;
        v |= amount(st, stance, chakra, HandSeal.TIGER, HandSeal.HORSE, HandSeal.SNAKE) << 18 + LEGS * 2;
        if (stance.contains(HandSeal.OX)) {
            float cap = Math.max(1f, Stance.capacity(chakra, stance, HandSeal.OX));
            int ox = Math.round(Math.min(1f, Stance.charge(st, HandSeal.OX) / cap) * 7);
            v |= Math.max(0, Math.min(7, ox)) << 15;
        }
        return v;
    }

    /** Сколько чакры в области (0…3 — доля вместимости): от неё толщина покрова. */
    private static int amount(CastState st, List<HandSeal> stance, ChakraData chakra, HandSeal... seals) {
        float most = 0f;
        for (HandSeal s : seals) if (stance.contains(s)) most = Math.max(most, Stance.charge(st, s) / Math.max(1f, Stance.capacity(chakra, stance, s)));
        return Math.max(0, Math.min(3, Math.round(Math.min(1f, most) * 3f)));
    }

    private static int region(CastState st, List<HandSeal> stance, HandSeal... seals) {
        for (HandSeal s : seals) if (stance.contains(s) && Stance.charge(st, s) >= 0.5f) return 1 + st.pointNature[s.ordinal()].ordinal();
        return 0;
    }

    /** Заряжена ли печать s в упаковке points (см. points ниже): например, Крыса прячет следы Змеи (client.ChakraFlash). */
    public static boolean charged(int points, HandSeal s) {
        return (points >>> s.ordinal() * 2 & 3) != 0;
    }

    /** Заряд каждой печати стойки для Птицы (client.ChakraSpots): по 2 бита по порядку HandSeal, 0 — пусто, 3 — полная. */
    static int points(CastState st, List<HandSeal> stance, ChakraData chakra) {
        int v = 0;
        for (HandSeal s : stance) if (Stance.charge(st, s) >= 0.5f) v |= Math.max(1, amount(st, stance, chakra, s)) << s.ordinal() * 2;
        return v;
    }

    private static void sync(ServerPlayer p, CastState st, List<HandSeal> stance) {
        if (p.tickCount % 5 != 0) return;
        ChakraData chakra = p.getData(net.chakrajutsu.chakra.ModAttachments.CHAKRA);
        int v = ServerConfig.legacyChargeKeys() ? 0 : packed(st, stance, chakra), points = ServerConfig.legacyChargeKeys() ? 0 : points(st, stance, chakra);
        if (v == st.sentShroud && points == st.sentCharges) return;
        st.sentShroud = v;
        st.sentCharges = points;
        ShroudPayload msg = new ShroudPayload(p.getId(), v, points);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, msg);
    }
}
