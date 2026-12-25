package net.chakrajutsu.chakra;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * Небольшой запас чакры у каждого моба (хозяин 24.12, 0.9.0.11). Не хранится и не рассылается: он выводится из вида моба и его
 * наибольшего здоровья (оно и так есть у клиента), поэтому сколько бы мобов ни было, сети и сохранению это ничего не стоит.
 * Обычный моб — меньше новичка (у новичка 100), у боссов больше. Видит его Птица (client.MobSense); испуг и урон по запасу — позже.
 */
public final class MobChakra {
    private MobChakra() {}

    /** Сколько чакры у моба; не моб (игрок, стойка для брони) — 0. */
    public static float of(LivingEntity e) {
        if (!(e instanceof Mob)) return 0f;
        return amount(e.getMaxHealth(), boss(e.getType()), (float) ServerConfig.mobChakraPerHealth(), (float) ServerConfig.mobChakraMost(), (float) ServerConfig.bossChakraMost());
    }

    /** То же числами: здоровье, босс ли, сколько на единицу здоровья и потолки. */
    public static float amount(float maxHealth, boolean boss, float perHealth, float most, float bossMost) {
        return Math.max(0f, Math.min(boss ? bossMost : most, maxHealth * perHealth));
    }

    public static boolean boss(EntityType<?> type) {
        return type.is(net.neoforged.neoforge.common.Tags.EntityTypes.BOSSES) || type == EntityType.WARDEN || type == EntityType.ELDER_GUARDIAN
                || type == EntityType.WITHER || type == EntityType.ENDER_DRAGON;
    }

    /** Птица видит, как у игроков: полностью в конусе LOOK_FULL°, к LOOK_EDGE° гаснет; к краю чутья тусклее до FADE. */
    private static final float LOOK_FULL = 30f, LOOK_EDGE = 50f, FADE = 0.45f;

    /** Насколько ярко Птица видит моба на расстоянии dist под углом deg к взгляду при чутье radius: 0 — не видно. */
    public static float seen(double dist, double radius, float deg) {
        if (dist > radius || radius <= 0) return 0f;
        float look = 1f - Math.max(0f, Math.min(1f, (deg - LOOK_FULL) / (LOOK_EDGE - LOOK_FULL)));
        return look * net.chakrajutsu.jutsu.Mobility.sightFade(dist, radius, FADE);
    }

    /** Насколько крупно пятно у Птицы: доля от запаса новичка, 0…1. */
    public static float share(float chakra) {
        return Math.max(0f, Math.min(1f, chakra / ChakraData.DEFAULT_MAX));
    }
}