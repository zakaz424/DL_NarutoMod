package net.chakrajutsu.jutsu;

import java.util.Map;
import java.util.UUID;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.network.HandPosePayload;
import net.chakrajutsu.network.InfuseMarkPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.Team;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Сюрикен обрывает складывание печатей (хозяин 25.12: «урон маленький, но попадание обрывает врагу складывание печатей»).
 * <p>
 * Попал сюрикен в игрока, который сейчас складывает печати (поза рук SEALING), — незаконченная цепочка рассыпается: колесо у него
 * закрывается, чакра не тратится. Готовую стойку, заряженные точки и уже запущенную технику это не трогает (в отличие от общего
 * Interruption, который от любого удара с шансом сбивает и сложенную технику). Не обрывает, если урон целиком поглощён (щит, щит Собаки,
 * подмена — тогда нет события нанесённого урона) или сюрикен отбит в воздухе, и не от своих и соклановцев. После обрыва — короткая
 * защита от повторного, чтобы потоком нельзя было запереть врага навсегда. Кунай печати не обрывает.
 * <p>
 * Решает сервер; клиенту цели уходит InfuseMarkPayload.SEAL_BREAK, и он сам закрывает цепочку.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class ShurikenBreak {
    private ShurikenBreak() {}

    /** Когда у игрока последний раз оборвали цепочку (игровой тик). */
    private static final Map<UUID, Long> LAST = new java.util.HashMap<>();

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getNewDamage() <= 0f || !p.isAlive()) return;
        if (!(event.getSource().getDirectEntity() instanceof ThrownKunai k) || !k.shuriken() || k.clashed()) return;
        Entity owner = k.getOwner();
        if (owner == p || owner instanceof ServerPlayer o && (Clans.same(o, p) || allied(o, p))) return;
        tryBreak(p);
    }

    /** Оборвать цепочку, если игрок её складывает и защита прошла. true — оборвали. */
    public static boolean tryBreak(ServerPlayer p) {
        CastState st = p.getData(ModAttachments.CAST);
        if (st.handMode != HandPosePayload.SEALING) return false;
        long now = p.level().getGameTime();
        Long last = LAST.get(p.getUUID());
        if (last != null && now - last < ServerConfig.sealBreakGuardTicks()) return false;
        LAST.put(p.getUUID(), now);
        st.handMode = HandPosePayload.NONE;
        PacketDistributor.sendToPlayer(p, new InfuseMarkPayload(InfuseMarkPayload.SEAL_BREAK));
        // Видно всем: печати рассыпаются искрами у рук, сухой щелчок.
        double hx = p.getX() + p.getLookAngle().x * 0.4, hz = p.getZ() + p.getLookAngle().z * 0.4, hy = p.getY() + 1.05;
        net.chakrajutsu.effect.Fx.send(p.serverLevel(), ParticleTypes.CRIT, hx, hy, hz, 8, 0.15, 0.1, 0.15, 0.25);
        net.chakrajutsu.effect.ModParticles.scatter(p.serverLevel(), hx, hy, hz, 6, 0.25);
        p.level().playSound(null, hx, hy, hz, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.6f, 1.7f);
        return true;
    }

    private static boolean allied(ServerPlayer a, ServerPlayer b) {
        Team t = a.getTeam();
        return t != null && t.isAlliedTo(b.getTeam()) && !t.isAllowFriendlyFire();
    }

    /** Для автотестов: забыть защиту. */
    public static void forget(ServerPlayer p) {
        LAST.remove(p.getUUID());
    }
}
