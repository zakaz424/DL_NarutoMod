package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Удар с чакрой в руке (печать концентрации чакры в руке). Следующий удар ближнего боя тратит всю чакру руки.
 * <p>
 * Точка расширения: ударные техники (Расенган, Райкири) будут формироваться через эту печать — регистрируются
 * в {@link #TECHNIQUES}. Если игрок знает хоть одну, накопленная в руке чакра идёт в неё; если ни одной —
 * базовое усиление атаки: урон и отбрасывание пропорционально чакре.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class HandStrike {
    /** Ударная техника, которую формирует чакра руки. */
    public interface Technique {
        /** Игрок её знает (выучил по свитку) и она сейчас подходит. */
        boolean available(ServerPlayer player);

        /** Нужный контроль (ранг): Расенган — RASENGAN_CONTROL, Райкири — RAIKIRI_CONTROL. Ниже — срывается с шансом Access.slip. */
        default net.chakrajutsu.chakra.Rank minControl() {
            return net.chakrajutsu.chakra.Rank.ACADEMY;
        }

        /** Удар: вся чакра руки уходит в технику. */
        void strike(ServerPlayer player, LivingEntity target, float chakra, LivingIncomingDamageEvent event);
    }

    /** Метка контроля, с которой будущие ударные техники уже не срываются; ниже их можно пробовать (Access.slip). */
    public static final net.chakrajutsu.chakra.Rank RASENGAN_CONTROL = net.chakrajutsu.chakra.Rank.CHUNIN,
            RAIKIRI_CONTROL = net.chakrajutsu.chakra.Rank.JONIN;

    /** Ударные техники (пока пусто: Расенган и Райкири добавятся сюда). */
    public static final List<Technique> TECHNIQUES = new ArrayList<>();

    /** Меньше этого в руке — удар обычный. Урон за единицу чакры, отбрасывание: база + за единицу. */
    public static final float MIN = 1f, DAMAGE_PER_CHAKRA = 0.2f, KNOCKBACK_BASE = 0.3f, KNOCKBACK_PER_CHAKRA = 1f / 40f;

    @SubscribeEvent
    public static void onHit(LivingIncomingDamageEvent event) {
        DamageSource src = event.getSource();
        if (!(src.getDirectEntity() instanceof ServerPlayer p) || src.getEntity() != p) return;
        if (!src.is(DamageTypes.PLAYER_ATTACK) || src.is(DamageTypeTags.IS_PROJECTILE)) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (st.hand < MIN) return;
        float chakra = st.hand;
        st.hand = 0f;
        LivingEntity target = event.getEntity();
        for (Technique t : TECHNIQUES) {
            if (t.available(p)) {
                t.strike(p, target, chakra, event);
                return;
            }
        }
        // Базовое усиление атаки.
        float k = net.chakrajutsu.chakra.Limbs.controlPower(p.getData(ModAttachments.CHAKRA).controlNow());
        event.setAmount(event.getAmount() + chakra * DAMAGE_PER_CHAKRA * k * net.chakrajutsu.ModGameRules.damage(p.level()));
        double dx = p.getX() - target.getX(), dz = p.getZ() - target.getZ();
        target.knockback((KNOCKBACK_BASE + chakra * KNOCKBACK_PER_CHAKRA) * k, dx, dz);
        ServerLevel level = p.serverLevel();
        double y = target.getY() + target.getBbHeight() * 0.6;
        level.sendParticles(net.chakrajutsu.effect.ModParticles.CHAKRA.get(), target.getX(), y, target.getZ(), 8 + (int) (chakra / 3), 0.25, 0.25, 0.25, 0.08);
        level.sendParticles(ParticleTypes.CRIT, target.getX(), y, target.getZ(), 6, 0.2, 0.2, 0.2, 0.3);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0f, 0.8f);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.5f, 1.4f);
    }

    private HandStrike() {}
}
