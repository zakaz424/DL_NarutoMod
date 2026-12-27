package net.chakrajutsu.jutsu;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Удар с налёта: на скорости персонаж бьёт кулаком или тем, что в руке, и скорость умножает урон. Сам бросок и отскок
 * считает клиент (TargetDash), сервер проверяет, что противник рядом и что игрок и правда так быстро летел.
 * Без чакры в глазах не выходит, она же на удар и уходит (Mobility.EYES_ATTACK). Чакра, собранная в руке, уходит в этот же удар (HandStrike) — её скорость не множит.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class SpeedStrike {
    /** Урон × скорость / SPEED_UNIT: при 2,4 блока в тик (порог темпа) — ×1,5; не больше MULT_MAX. */
    public static final float SPEED_UNIT = 1.6f, MULT_MAX = 2.5f;
    /** Прибавка к голому кулаку до умножения: разогнавшийся шиноби бьёт не на одно очко. */
    public static final float FIST = 3f;
    /** Отбрасывание: база, за блок в тик, предел. */
    public static final double KNOCK_BASE = 0.4, KNOCK_PER_SPEED = 0.3, KNOCK_MAX = 1.6;
    /** С какого расстояния удар засчитывается (с запасом на задержку сети) и сколько тиков между такими ударами. */
    public static final double REACH = 6;
    public static final int COOLDOWN = 5;
    /** Насколько названная клиентом скорость может превышать увиденную сервером. */
    public static final float SPEED_SLACK = 1.25f;
    private static final float AGILITY = 0.0005f; // 0.9.1.8: было 0.002

    private static final AttributeModifier FULL_SWING = new AttributeModifier(ChakraJutsuMod.id("speed_strike"), 100, AttributeModifier.Operation.ADD_VALUE);

    public static void strike(ServerPlayer p, int id, float claimed) {
        CastState st = p.getData(ModAttachments.CAST);
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        if (st.faint || now < st.horrorUntil || p.isSpectator() || !p.isAlive() || now - st.struckAt < COOLDOWN) return;
        if (!(level.getEntity(id) instanceof LivingEntity e) || !Targeting.valid(p, e)) return;
        // Только что сам бросил (захват): знает, куда кинул, — догоняет без чакры в глазах и сквозь туман.
        boolean known = st.chaseId == e.getId() && now <= st.chaseUntil;
        if (e.getBoundingBox().distanceToSqr(p.getEyePosition()) > REACH * REACH || !Targeting.sees(p, e) || !known && WorldEffects.hinders(p, e)) return;
        // Удар насквозь с Кабаном (0.9.0.8): чакра глаз не нужна, платит Кабан (StanceEffects.onMelee).
        boolean pierce = StanceEffects.piercing(st, now) && StanceEffects.boarPower(p) > 0.01f;
        if (known) st.chaseUntil = 0;
        else if (!pierce && !Mobility.spendEyes(st)) return;
        float speed = Float.isFinite(claimed) ? Math.min(claimed, st.recentSpeed * SPEED_SLACK) : 0f;
        st.struckAt = now;
        st.strikeMult = Mth.clamp(speed / SPEED_UNIT, 1f, MULT_MAX);
        st.strikeLanded = false;
        // Удар всегда в полную силу: замах копился налётом. Ванильный толчок бегуна гасил бы его скорость.
        boolean sprint = p.isSprinting();
        p.setSprinting(false);
        p.resetFallDistance();
        var swing = p.getAttribute(Attributes.ATTACK_SPEED);
        if (swing != null) swing.addOrUpdateTransientModifier(FULL_SWING);
        // Неуязвимость после прошлого удара (полсекунды) этот удар не гасит: налетел — значит попал. Спасают только блок и подмена.
        e.invulnerableTime = 0;
        try {
            p.attack(e);
        } finally {
            st.strikeMult = 0f;
            if (swing != null) swing.removeModifier(FULL_SWING.id());
            p.setSprinting(sprint);
        }
        if (!st.strikeLanded) return;
        if (level.getGameTime() - st.pierceAt <= 2) ChakraFlashes.pierce(p, e);
        e.knockback(Math.min(KNOCK_MAX, KNOCK_BASE + KNOCK_PER_SPEED * speed), p.getX() - e.getX(), p.getZ() - e.getZ());
        e.hurtMarked = true;
        p.getData(ModAttachments.CHAKRA).trainAgility(AGILITY);
        double y = e.getY() + e.getBbHeight() * 0.6;
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CRIT, e.getX(), y, e.getZ(), 8 + (int) (speed * 5), 0.3, 0.3, 0.3, 0.5);
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.EXPLOSION, e.getX(), y, e.getZ(), 1, 0, 0, 0, 0);
        level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0f, 0.7f);
        level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.8f, 0.8f);
    }

    /** Раньше HandStrike: скорость множит сам удар, а не чакру руки. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent event) {
        var src = event.getSource();
        if (!src.is(DamageTypes.PLAYER_ATTACK) || !(src.getDirectEntity() instanceof ServerPlayer p)) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (st.strikeMult <= 0f || st.strikeLanded) return; // размах меча по соседям — обычный
        st.strikeLanded = true;
        float fist = p.getMainHandItem().isEmpty() ? FIST : 0f;
        event.setAmount((event.getAmount() + fist) * st.strikeMult * net.chakrajutsu.ModGameRules.damage(p.level()));
    }

    private SpeedStrike() {}
}