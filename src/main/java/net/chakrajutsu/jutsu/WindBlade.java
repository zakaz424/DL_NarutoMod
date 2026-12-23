package net.chakrajutsu.jutsu;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.chakra.YinYang;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Клинок ветра из куная (хозяин 23.12): кунай полон чакрой ветра, а ПКМ на Обезьяне всё ещё держат — из острия плавно растёт
 * длинный полупрозрачный клинок. Длина (и дальность удара — столько же) и урон растут с влитым, предел длины — от контроля.
 * Пока держится, понемногу ест заряд куная; кончился заряд, убрал кунай, сменил стихию или бросил — клинок рассеивается.
 * Дуэль тайдзюцу клинок не трогает: её дистанция своя, клинок прибавляет только урон удара.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class WindBlade {
    private WindBlade() {}

    static final ResourceLocation REACH = ChakraJutsuMod.id("wind_blade_reach");

    /** Самый длинный клинок при этом контроле. */
    public static float maxLength(float control) {
        float lo = ServerConfig.windBladeMin(), hi = ServerConfig.windBladeMax();
        return lo + (hi - lo) * Math.max(0f, Math.min(1f, control));
    }

    /** Из Mobility.tickHand: растёт, пока льют в полный кунай с ветром; держится за счёт заряда куная. */
    static void tick(ServerPlayer p, ChakraData chakra, CastState st, ItemStack weapon, boolean arms, float cap) {
        boolean holds = !weapon.isEmpty() && weapon == st.weaponStack && st.weaponNature == Nature.WIND && st.weapon > 0.5f
                && weapon.getItem() instanceof net.chakrajutsu.item.KunaiItem;
        if (!holds) {
            drop(p, st);
            return;
        }
        float max = maxLength(chakra.controlNow());
        if (arms && st.weapon >= cap - 0.5f && st.windBlade < max) {
            float step = Math.min(max - st.windBlade, ServerConfig.windBladeGrow() / 20f);
            float got = chakra.drainChakra(step * ServerConfig.windBladeCost(), YinYang.HAND);
            st.windBlade += ServerConfig.windBladeCost() > 0f ? got / ServerConfig.windBladeCost() : step;
        }
        st.windBlade = Math.min(st.windBlade, max);
        if (st.windBlade > 0f) {
            st.weapon = Math.max(0f, st.weapon - ServerConfig.windBladeUpkeep() / 20f * st.windBlade);
            if (st.weapon <= 0.5f) {
                drop(p, st);
                return;
            }
        }
        var reach = p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (reach != null) {
            if (st.windBlade > 0.05f) reach.addOrUpdateTransientModifier(new AttributeModifier(REACH, st.windBlade, AttributeModifier.Operation.ADD_VALUE));
            else if (reach.hasModifier(REACH)) reach.removeModifier(REACH);
        }
    }

    /** Клинок рассеивается (бросок, убрал кунай, кончился заряд, G). */
    public static void drop(ServerPlayer p, CastState st) {
        st.windBlade = 0f;
        var reach = p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (reach != null && reach.hasModifier(REACH)) reach.removeModifier(REACH);
    }

    /** Удар клинком: урон растёт с его длиной. */
    @SubscribeEvent
    public static void onHit(LivingIncomingDamageEvent event) {
        DamageSource src = event.getSource();
        if (!(src.getDirectEntity() instanceof ServerPlayer p) || src.getEntity() != p || !src.is(DamageTypes.PLAYER_ATTACK)
                || src.is(DamageTypeTags.IS_PROJECTILE)) return;
        float len = p.getData(ModAttachments.CAST).windBlade;
        if (len > 0.05f) event.setAmount(event.getAmount() * (1f + ServerConfig.windBladeDamage() * len));
    }
}
