package net.chakrajutsu.brain;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Мозг бойца (0.9.1.3): решает, кого бить и где стоять, по приказу и тому, что видит. Не знает, клон это или NPC (Body),
 * и где место в строю (Formation). Сейчас только простое поведение: держится рядом, бьёт врагов ведущего, защищает его.
 * Умный бой, движение на чакре и формации — после обсуждения с хозяином, сюда не придумывать.
 */
public class Brain {
    /** Дальше этого от ведущего врагов не ищет и к нему возвращается. */
    public static final double LEASH = 16, ENGAGE = 12;
    private Formation formation = Formation.RING;
    private LivingEntity target;
    /** Кто последним бил само тело. */
    private LivingEntity hurtBy;

    public void formation(Formation f) {
        formation = f;
    }

    public LivingEntity target() {
        return target;
    }

    public void hurtBy(LivingEntity e) {
        hurtBy = e;
    }

    public void tick(Body b) {
        LivingEntity self = b.self(), leader = b.leader();
        target = choose(b, self, leader);
        if (target != null) {
            b.lookAt(target);
            b.attack(target);
            return;
        }
        if (leader == null || b.order() == Order.HOLD) {
            b.stop();
            return;
        }
        Vec3 place = formation.place(leader, b.slot(), b.slots());
        if (self.position().distanceToSqr(place) > 1.0) b.moveTo(place, self.distanceToSqr(leader) > 64 ? 1.4 : 1.1);
        else b.stop();
    }

    private LivingEntity choose(Body b, LivingEntity self, LivingEntity leader) {
        if (fits(b, hurtBy, self)) return hurtBy; // бьют меня — отвечаю при любом приказе
        hurtBy = null;
        if (leader == null || b.order() == Order.HOLD) return null;
        LivingEntity t = leader.getLastHurtByMob(); // охрана: тот, кто бьёт ведущего
        if (fits(b, t, leader) && leader.tickCount - leader.getLastHurtByMobTimestamp() < 200) return t;
        t = leader.getLastHurtMob(); // и тот, кого бьёт ведущий
        if (fits(b, t, leader) && leader.tickCount - leader.getLastHurtMobTimestamp() < (b.order() == Order.ATTACK ? 600 : 200)) return t;
        return fits(b, target, leader) ? target : null;
    }

    /** Годится ли в цели: жив, не ведущий, не свой (тот же ведущий), недалеко от опоры. */
    protected boolean fits(Body b, LivingEntity t, LivingEntity anchor) {
        if (t == null || !t.isAlive() || t == b.self() || t == b.leader() || anchor == null) return false;
        if (t instanceof net.chakrajutsu.entity.CloneEntity c && b.leader() != null && c.ownerId().filter(b.leader().getUUID()::equals).isPresent()) return false;
        return t.distanceToSqr(anchor) < (b.order() == Order.ATTACK ? LEASH * LEASH * 2 : LEASH * LEASH) && t.distanceToSqr(b.self()) < 32 * 32;
    }
}