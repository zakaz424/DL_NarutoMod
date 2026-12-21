package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.jutsu.KunaiSpots;
import net.chakrajutsu.jutsu.Mobility;

/**
 * Воткнутый кунай — цель рывка, чей бы он ни был: смотришь на него, и рывок приводит прямо на него (AimJump, KunaiSpots).
 * Остаток чакры в кунае тянет к себе: рывок к такому намного дальше. Сам кунай рывок не подбирает.
 */
final class KunaiMark {
    /** Во сколько раз дальше рывок к кунаю с самым ярким следом чакры (сверх обычной дальности); насколько ниже ног он может быть. */
    private static final double PULL = 2, DROP = 6;
    /** Ближе этого рваться незачем. На сколько блоков и градусов мимо куная может смотреть прицел. */
    private static final double NEAREST = 2.5, AIM = 0.45, AIM_ANGLE = Math.toRadians(1.2);

    /** Во сколько раз дальше можно рвануть к этому кунаю. */
    static double pull(ThrownKunai kunai) {
        return 1 + PULL * kunai.residue();
    }

    /** Воткнутые кунаи под прицелом, ближние к его середине — раньше; reach — обычная дальность рывка. */
    static List<ThrownKunai> aimed(LocalPlayer p, double reach) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        List<ThrownKunai> found = new ArrayList<>();
        double far = reach * (1 + PULL) * 1.15 + 2;
        for (ThrownKunai k : p.level().getEntitiesOfClass(ThrownKunai.class, new AABB(eye, eye.add(look.scale(far))).inflate(2), ThrownKunai::stuck)) {
            double dist = KunaiSpots.center(k).distanceTo(eye), reached = k.position().distanceTo(p.position());
            // Вниз рваться легче: спуск идёт в длину пути только долей (Reach.cost).
            double cost = net.chakrajutsu.chakra.Reach.cost(p.position(), k.position());
            if (reached < NEAREST || cost > reach * pull(k) * 1.15 + KunaiSpots.BESIDE || k.getY() - p.getY() < -DROP * pull(k)) continue;
            if (off(k, eye, look) > AIM + dist * Math.tan(AIM_ANGLE) || !seen(p, eye, k)) continue;
            found.add(k);
        }
        found.sort(Comparator.comparingDouble(k -> off(k, eye, look)));
        return found;
    }

    /** На сколько блоков луч взгляда проходит мимо куная. */
    private static double off(ThrownKunai k, Vec3 eye, Vec3 look) {
        Vec3 to = KunaiSpots.center(k).subtract(eye);
        double along = to.dot(look);
        return along <= 0 ? Double.MAX_VALUE : to.subtract(look.scale(along)).length();
    }

    /** На виду, а заряженный с чакрой в глазах — и сквозь стену (пролететь к нему всё равно должно быть где). */
    private static boolean seen(LocalPlayer p, Vec3 eye, ThrownKunai k) {
        if (k.residue() > 0f && ClientState.eyes >= Mobility.EYES_MIN) return true;
        HitResult hit = p.level().clip(new ClipContext(eye, KunaiSpots.center(k), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(KunaiSpots.center(k)) < 0.5 * 0.5;
    }

    /** Отсюда к этому кунаю ещё достал бы рывок с обычной порцией полных ног: ближе этого его чакру видно всегда. */
    static double reach(LocalPlayer p, ThrownKunai k) {
        return ClientMovement.dashReach(p, net.chakrajutsu.chakra.Limbs.capacity(ClientState.control)) * pull(k) * 1.15 + KunaiSpots.BESIDE;
    }

    private KunaiMark() {}
}
