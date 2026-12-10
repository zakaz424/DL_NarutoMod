package net.narutomod.jutsu;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.narutomod.entity.FireballJutsuEntity;
import net.narutomod.entity.ModEntities;

/**
 * Техника: последовательность печатей + сколько чакры можно влить.
 * Каждый шаг последовательности — набор допустимых печатей (например, «Тигр или Змея»).
 */
public enum Jutsu {
    /** Катон: Гокакю но Дзюцу. Тигр|Змея → Баран → Обезьяна → Кабан → Лошадь → Тигр. */
    FIRE_FIREBALL("fire_fireball",
            List.of(EnumSet.of(HandSeal.TIGER, HandSeal.SNAKE), EnumSet.of(HandSeal.RAM), EnumSet.of(HandSeal.MONKEY),
                    EnumSet.of(HandSeal.BOAR), EnumSet.of(HandSeal.HORSE), EnumSet.of(HandSeal.TIGER)),
            10f, 20f, 60f) {
        @Override
        public void cast(ServerPlayer player, float chakra) {
            float power = chakra / baseChakra; // 0.5 … 3.0
            Vec3 look = player.getLookAngle();
            FireballJutsuEntity fireball = new FireballJutsuEntity(ModEntities.FIREBALL.get(), player.level());
            fireball.setOwner(player);
            fireball.setPower(power);
            fireball.setPos(player.getX() + look.x * 1.5, player.getEyeY() - 0.3 + look.y * 1.5, player.getZ() + look.z * 1.5);
            fireball.setDeltaMovement(look.scale(0.6 + 0.2 * power));
            player.level().addFreshEntity(fireball);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.0f + power * 0.3f, 0.8f);
        }
    };

    private final String key;
    private final List<Set<HandSeal>> sequence;
    /** Меньше этого — техника не срабатывает. */
    public final float minChakra;
    /** Столько чакры даёт «нормальную» силу 1.0. */
    public final float baseChakra;
    /** Больше этого влить нельзя. */
    public final float maxChakra;

    Jutsu(String key, List<Set<HandSeal>> sequence, float minChakra, float baseChakra, float maxChakra) {
        this.key = key;
        this.sequence = sequence;
        this.minChakra = minChakra;
        this.baseChakra = baseChakra;
        this.maxChakra = maxChakra;
    }

    public abstract void cast(ServerPlayer player, float chakra);

    public Component displayName() {
        return Component.translatable("jutsu.narutomod." + key);
    }

    public boolean matches(List<HandSeal> seals) {
        if (seals.size() != sequence.size()) return false;
        for (int i = 0; i < seals.size(); i++) {
            if (!sequence.get(i).contains(seals.get(i))) return false;
        }
        return true;
    }

    public static Jutsu byId(int id) {
        Jutsu[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }

    public static Jutsu match(List<HandSeal> seals) {
        for (Jutsu j : values()) {
            if (j.matches(seals)) return j;
        }
        return null;
    }
}
