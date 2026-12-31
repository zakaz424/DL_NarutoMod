package net.chakrajutsu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.brain.Order;
import net.chakrajutsu.entity.CloneEntity;
import net.chakrajutsu.jutsu.ShadowClones;
import net.chakrajutsu.network.CloneTossPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Подброс клоном (0.9.1.8): клиент не ждёт сервер — приказ и инь клона синхронизированы (CloneEntity.syncedOrder/syncedYin), толчок делается сразу,
 * сервер (ShadowClones.toss) проверяет и списывает инь клона. Нет такого клона рядом — обычный прыжок или рывок, без задержки.
 */
final class CloneToss {
    private CloneToss() {}

    /** Ближайший свой клон на «Подбросе», которому хватает инь и которого видно, не дальше reach. */
    static CloneEntity helper(LocalPlayer p, double reach, boolean grounded) {
        if (!net.chakrajutsu.chakra.ServerConfig.cloneToss()) return null;
        CloneEntity best = null;
        double bd = reach * reach;
        for (CloneEntity c : CloneWheel.mine(Minecraft.getInstance())) {
            if (c.syncedOrder() != Order.TOSS || c.syncedYin() < ShadowClones.TOSS_COST || grounded && !c.onGround()) continue;
            double d = c.distanceToSqr(p);
            if (d <= bd && p.hasLineOfSight(c)) { bd = d; best = c; }
        }
        return best;
    }

    /** Прыжок с земли: клон рядом подкидывает выше и чуть вперёд. */
    static boolean ground(LocalPlayer p) {
        CloneEntity c = helper(p, ShadowClones.TOSS_GROUND_REACH, true);
        if (c == null) return false;
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() > 1e-4) look = look.normalize();
        p.setDeltaMovement(p.getDeltaMovement().add(look.x * ShadowClones.TOSS_FORWARD, ShadowClones.TOSS_UP, look.z * ShadowClones.TOSS_FORWARD));
        c.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        PacketDistributor.sendToServer(new CloneTossPayload(c.getId(), false));
        return true;
    }

    /** Первый рывок в воздухе: клон подпрыгивает к хозяину и толкает его по взгляду; рывок и чакра хозяина целы. */
    static boolean air(LocalPlayer p) {
        CloneEntity c = helper(p, ShadowClones.TOSS_AIR_REACH, false);
        if (c == null) return false;
        Vec3 look = p.getLookAngle();
        p.setDeltaMovement(look.scale(ShadowClones.TOSS_PUSH).add(0, ShadowClones.TOSS_PUSH_UP, 0));
        p.resetFallDistance();
        c.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        PacketDistributor.sendToServer(new CloneTossPayload(c.getId(), true));
        return true;
    }
}