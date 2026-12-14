package net.chakrajutsu.jutsu;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.network.KunaiSensePayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Чутьё на летящий кунай: чужой — красные полосы с той стороны, откуда он летит, от своего по клану — белые. Простой кунай чуешь
 * вблизи, заряженный чакрой — во весь радиус чутья (Mobility.senseRadius, чакра в глазах его расширяет).
 */
public final class KunaiSense {
    /** С какого расстояния чуется кунай без чакры (блоки). */
    private static final double PLAIN_RADIUS = 10;
    /** Сила полос у простого и у заряженного куная вблизи; у края радиуса — такая доля её. */
    private static final float PLAIN = 0.3f, CHARGED = 0.55f, EDGE = 0.5f;

    /** Каждый тик полёта, до движения. Каждому говорит один раз за бросок; отбили — считается новым броском. */
    public static void tick(ServerLevel level, ThrownKunai kunai) {
        Entity owner = kunai.getOwner();
        Vec3 from = kunai.position(), way = kunai.getDeltaMovement();
        for (ServerPlayer p : level.players()) {
            if (p == owner || p.isSpectator() || !p.isAlive()) continue;
            double radius = kunai.charged() ? Mobility.senseRadius(p.getData(ModAttachments.CAST).eyes, p.getData(ModAttachments.CHAKRA).control(), false, false, false) : PLAIN_RADIUS;
            // Ближайшая к игроку точка пути за этот тик: быстрый кунай между тиками не проскочит.
            Vec3 me = p.getEyePosition().subtract(from);
            double along = way.lengthSqr() < 1.0E-6 ? 0 : Math.max(0, Math.min(1, me.dot(way) / way.lengthSqr())), dist = me.distanceTo(way.scale(along));
            if (dist > radius || !kunai.noticedBy(p)) continue;
            float strength = (kunai.charged() ? CHARGED : PLAIN) * (float) (1 - (1 - EDGE) * dist / radius);
            PacketDistributor.sendToPlayer(p, new KunaiSensePayload((float) Math.toDegrees(Math.atan2(me.x, -me.z)), strength,
                    owner instanceof ServerPlayer thrower && Clans.same(p, thrower)));
        }
    }

    private KunaiSense() {}
}
