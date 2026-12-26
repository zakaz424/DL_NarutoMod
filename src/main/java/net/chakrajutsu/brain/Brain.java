package net.chakrajutsu.brain;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Мозг бойца (0.9.1.3): решает, кого бить и где стоять, по приказу и тому, что видит. Не знает, клон это или NPC (Body);
 * где место в строю, считает Formation. Умный бой и движение на чакре — после обсуждения с хозяином, сюда не придумывать.
 * <p>
 * Охрана (0.9.1.6, автор подтвердил формации): держатся кольцом вокруг ведущего, со всех сторон; кто идёт на ведущего — между ним и угрозой
 * встают первые, подошёл близко — перехват; ведущий складывает печати — кольцо теснее; далеко за врагом не уходят.
 * <p>
 * Окружение: цель (focus) — кого ведущий выбрал взглядом при приказе или последним ударил. Встают ровно по дуге вокруг неё, со стороны
 * ведущего просвет SURROUND_GAP (строй не закрывает ему цель), стоящие слегка покачиваются вдоль дуги;
 * бьёт один (по очереди, каждые STRIKE_TICKS — следующий), остальные держат круг. Выбыл клон — круг перестроился (место по номеру среди
 * окружающих). Цель погибла или ушла дальше SURROUND_LEASH от ведущего — снова охрана.
 */
public class Brain {
    /** Дальше этого от ведущего врагов не ищет и к нему возвращается. */
    public static final double LEASH = 16, ENGAGE = 12;
    /** Охрана: угрозу ищут в таком радиусе от ведущего, перехватывают ближе INTERCEPT, гонят не дальше GUARD_LEASH от ведущего. */
    public static final double THREAT = 10, INTERCEPT = 5, GUARD_LEASH = 8;
    /** Радиус кольца охраны: обычный и пока ведущий складывает печати. */
    public static final double GUARD_R = 2.2, GUARD_R_BUSY = 1.5;
    /** Сколько первых в строю встают между ведущим и угрозой. */
    public static final int SCREEN = 3;

    private LivingEntity target;
    /** Цель окружения. */
    private LivingEntity focus;
    /** Окружение: дальше этого от ведущего цель — бросить; радиус круга; сколько тиков бьёт один, пока не сменит следующий; поворот круга за тик. */
    public static final double SURROUND_LEASH = 24, SURROUND_R = 3.0, SURROUND_TURN = 1.2;
    /** Окружение: просвет в круге со стороны ведущего (градусы), чтобы клоны не закрывали ему цель; размах покачивания вдоль дуги. */
    public static final double SURROUND_GAP = 80, SURROUND_SWAY = 10;
    public static final int STRIKE_TICKS = 24;
    /** Кто последним бил само тело. */
    private LivingEntity hurtBy;

    /** Сколько наносекунд всего ушло на мозги (замер для автотеста: 8 клонов × 3 хозяина). */
    public static long nanos;

    public LivingEntity target() {
        return target;
    }

    public LivingEntity focus() {
        return focus;
    }

    public void focus(LivingEntity e) {
        focus = e;
    }

    public void hurtBy(LivingEntity e) {
        hurtBy = e;
    }

    public void tick(Body b) {
        long t0 = System.nanoTime();
        try {
            think(b);
        } finally {
            nanos += System.nanoTime() - t0;
        }
    }

    protected void think(Body b) {
        LivingEntity self = b.self(), leader = b.leader();
        if (b.order() == Order.SURROUND) {
            if (surround(b, self, leader)) return;
            focus = null;
            b.reorder(Order.GUARD);
        }
        boolean guard = b.order() == Order.GUARD && net.chakrajutsu.chakra.ServerConfig.cloneGuard();
        target = choose(b, self, leader, guard);
        if (target != null) {
            b.lookAt(target);
            b.attack(target);
            return;
        }
        if (leader == null || b.order() == Order.HOLD) {
            b.stop();
            return;
        }
        Vec3 place = guard ? guardPlace(b, leader) : Formation.RING.place(leader, b.slot(), b.slots());
        go(b, self, leader, place);
    }

    /** Окружение; false — окружать некого (цель пропала или ушла), пора назад в охрану. */
    boolean surround(Body b, LivingEntity self, LivingEntity leader) {
        if (!net.chakrajutsu.chakra.ServerConfig.cloneSurround() || leader == null || focus == null || !focus.isAlive() || focus.isRemoved()
                || focus.level() != self.level() || focus.distanceToSqr(leader) > SURROUND_LEASH * SURROUND_LEASH) return false;
        if (fits(b, hurtBy, self) && hurtBy != focus) { // бьёт кто-то другой — ответить
            target = hurtBy;
            b.lookAt(hurtBy);
            b.attack(hurtBy);
            return true;
        }
        hurtBy = null;
        target = focus;
        int slot = b.slot(), slots = b.slots();
        long now = self.level().getGameTime();
        b.lookAt(focus);
        if (slots == 1 || (now / STRIKE_TICKS) % slots == slot) { // его очередь
            b.attack(focus);
            return true;
        }
        double sway = Math.sin(Math.toRadians(now * SURROUND_TURN * 3)) * SURROUND_SWAY * Math.min(1, 4.0 / slots);
        Vec3 place = Formation.arc(focus, leader.position(), slot, slots, SURROUND_R + 0.15 * slots + focus.getBbWidth() / 2, SURROUND_GAP, sway);
        go(b, self, leader, place);
        return true;
    }

    void go(Body b, LivingEntity self, LivingEntity leader, Vec3 place) {
        if (self.position().distanceToSqr(place) > 0.16) b.moveTo(place, self.distanceToSqr(leader) > 64 ? 1.4 : 1.15);
        else b.stop();
    }

    /** Место в охране: кольцо вокруг ведущего; есть угроза — первые SCREEN встают на линию между ним и ею. */
    Vec3 guardPlace(Body b, LivingEntity leader) {
        int slot = b.slot(), slots = b.slots();
        double r = busy(leader) ? GUARD_R_BUSY : GUARD_R;
        LivingEntity threat = threat(leader);
        if (threat != null && slot < Math.min(SCREEN, slots)) {
            Vec3 to = threat.position().subtract(leader.position()).multiply(1, 0, 1);
            if (to.lengthSqr() > 1e-4) {
                to = to.normalize();
                Vec3 side = new Vec3(-to.z, 0, to.x);
                int n = Math.min(SCREEN, slots);
                double spread = (slot - (n - 1) / 2.0) * 1.1;
                return leader.position().add(to.scale(r * 0.9)).add(side.scale(spread));
            }
        }
        return Formation.around(leader, slot, slots, r + 0.15 * Math.max(0, slots - 4));
    }

    private LivingEntity choose(Body b, LivingEntity self, LivingEntity leader, boolean guard) {
        if (fits(b, hurtBy, self)) return hurtBy; // бьют меня — отвечаю при любом приказе
        hurtBy = null;
        if (leader == null || b.order() == Order.HOLD) return null;
        LivingEntity t = leader.getLastHurtByMob(); // охрана: тот, кто бьёт ведущего
        if (fits(b, t, leader) && leader.tickCount - leader.getLastHurtByMobTimestamp() < 200 && near(guard, t, leader)) return t;
        if (guard) {
            LivingEntity threat = threat(leader); // идёт на ведущего и уже близко — перехват
            if (threat != null && threat.distanceToSqr(leader) < INTERCEPT * INTERCEPT && fits(b, threat, leader)) return threat;
        }
        t = leader.getLastHurtMob(); // и тот, кого бьёт ведущий
        if (fits(b, t, leader) && leader.tickCount - leader.getLastHurtMobTimestamp() < (b.order() == Order.ATTACK ? 600 : 200) && near(guard, t, leader)) return t;
        return fits(b, target, leader) && near(guard, target, leader) ? target : null;
    }

    /** В охране далеко не уходят: враг дальше GUARD_LEASH от ведущего — бросить и вернуться. */
    private static boolean near(boolean guard, LivingEntity t, LivingEntity leader) {
        return !guard || t.distanceToSqr(leader) < GUARD_LEASH * GUARD_LEASH;
    }

    /** Ведущий складывает печати, вливает или держит руки в печати — охрана теснее. */
    static boolean busy(LivingEntity leader) {
        if (!(leader instanceof ServerPlayer p)) return false;
        var st = p.getData(net.chakrajutsu.chakra.ModAttachments.CAST);
        return st.prepared != null || st.infusing || st.handMode != 0;
    }

    private static final Map<LivingEntity, long[]> THREAT_AT = new WeakHashMap<>();
    private static final Map<LivingEntity, LivingEntity> THREATS = new WeakHashMap<>();

    /** Ближайший, кто идёт на ведущего (моб с ним в цели) в радиусе THREAT; считается раз в тик на ведущего. */
    public static LivingEntity threat(LivingEntity leader) {
        long now = leader.level().getGameTime();
        long[] at = THREAT_AT.computeIfAbsent(leader, l -> new long[] {-1});
        if (at[0] != now) {
            at[0] = now;
            LivingEntity best = null;
            double bd = Double.MAX_VALUE;
            for (Mob m : leader.level().getEntitiesOfClass(Mob.class, new AABB(leader.blockPosition()).inflate(THREAT), m -> m.isAlive() && m.getTarget() == leader)) {
                if (m instanceof net.chakrajutsu.entity.CloneEntity) continue;
                double d = m.distanceToSqr(leader);
                if (d < bd && d < THREAT * THREAT) { bd = d; best = m; }
            }
            THREATS.put(leader, best);
        }
        LivingEntity t = THREATS.get(leader);
        return t != null && t.isAlive() ? t : null;
    }

    /** Годится ли в цели: жив, не ведущий, не свой (тот же ведущий), недалеко от опоры. */
    protected boolean fits(Body b, LivingEntity t, LivingEntity anchor) {
        if (t == null || !t.isAlive() || t == b.self() || t == b.leader() || anchor == null) return false;
        if (t instanceof net.chakrajutsu.entity.CloneEntity c && b.leader() != null && c.ownerId().filter(b.leader().getUUID()::equals).isPresent()) return false;
        return t.distanceToSqr(anchor) < (b.order() == Order.ATTACK ? LEASH * LEASH * 2 : LEASH * LEASH) && t.distanceToSqr(b.self()) < 32 * 32;
    }
}
