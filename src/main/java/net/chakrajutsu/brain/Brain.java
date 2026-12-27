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
        Order o = b.order();
        if (!enabled(o)) { // выключили в настройках, пока приказ висел — снова охрана
            focus = null;
            b.reorder(o = Order.GUARD);
        }
        if (o != Order.AMBUSH) b.crouch(false);
        switch (o) {
            case SURROUND -> {
                if (surround(b, self, leader)) return;
                focus = null;
                b.reorder(o = Order.GUARD);
            }
            case DECOY -> {
                if (decoy(b, self, leader)) return;
                focus = null;
                b.reorder(o = Order.GUARD);
            }
            case WEDGE, CHAIN, SCATTER -> {
                if (shape(b, self, leader, o)) return;
            }
            case AMBUSH -> {
                if (ambush(b, self, leader)) return;
            }
            default -> {}
        }
        // Подброс: в остальном как охрана; сам подброс просит хозяин (CloneToss).
        boolean guard = (o == Order.GUARD || o == Order.TOSS) && net.chakrajutsu.chakra.ServerConfig.cloneGuard();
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

    /** Включён ли приказ в настройках сервера. */
    public static boolean enabled(Order o) {
        return switch (o) {
            case SURROUND -> net.chakrajutsu.chakra.ServerConfig.cloneSurround();
            case DECOY -> net.chakrajutsu.chakra.ServerConfig.cloneDecoy();
            case TOSS -> net.chakrajutsu.chakra.ServerConfig.cloneToss();
            case WEDGE -> net.chakrajutsu.chakra.ServerConfig.cloneWedge();
            case CHAIN -> net.chakrajutsu.chakra.ServerConfig.cloneChain();
            case SCATTER -> net.chakrajutsu.chakra.ServerConfig.cloneScatter();
            case AMBUSH -> net.chakrajutsu.chakra.ServerConfig.cloneAmbush();
            default -> true;
        };
    }

    // ---------------------------------------------------------------- 0.9.1.8: новые формации

    /** Приманка: остальные ждут за спиной цели на таком расстоянии; приманка «завязала бой», если ближе DECOY_CLOSE столько тиков. */
    public static final double DECOY_BEHIND = 3.5, DECOY_CLOSE = 3.0;
    public static final int DECOY_LURE = 20, DECOY_LURE_FOCUSED = 8;
    /** Цепь: шаг, кого перехватывают (от своего места) и дальше какого не гонят. */
    public static final double CHAIN_STEP = 2.0, CHAIN_REACH = 4.0, CHAIN_LEASH = 5.0;
    /** Рассредоточиться: расстояние между соседями, в каком радиусе от своего места каждый ищет свою цель. */
    public static final double SCATTER_GAP = 7.0, SCATTER_REACH = 8.0;
    /** Засада: где искать укрытие (от ведущего), на каком расстоянии враг поднимает всех; как часто пересматривать укрытие; после боя — когда снова прятаться. */
    public static final double AMBUSH_SEARCH = 12, AMBUSH_SPRING = 4;
    public static final int AMBUSH_RETHINK = 40, AMBUSH_CALM = 60;

    /** Когда дан нынешний приказ (время мира): засада срабатывает только от того, что было после него. */
    private long orderedAt = Long.MIN_VALUE / 2;
    private int lured, calm;
    private boolean out;
    private long hiddenAt = Long.MIN_VALUE / 2;
    private Vec3 cover;
    private long coverAt = Long.MIN_VALUE / 2;
    /** Засада поднялась (время мира) — по ведущему, чтобы вставали все вместе. */
    private static final Map<LivingEntity, Long> SPRUNG = new WeakHashMap<>();
    /** Занятые укрытия: чтобы двое не лезли за один куст. */
    private static final Map<LivingEntity, Vec3> COVERS = new WeakHashMap<>();
    /** Безопасное место: тот же расчёт не повторять каждый тик. */
    private Vec3 lastWant, lastSafe;
    private long safeAt;

    public void ordered(long now) {
        orderedAt = now;
        lured = calm = 0;
        out = false;
        cover = null;
        coverAt = Long.MIN_VALUE / 2;
    }

    public boolean hidden() {
        return !out && cover != null;
    }

    private Vec3 safe(LivingEntity self, Vec3 want, Vec3 fallback) {
        long now = self.level().getGameTime();
        if (lastWant != null && lastWant.distanceToSqr(want) < 0.5 && now - safeAt < 10) return lastSafe;
        lastWant = want;
        lastSafe = Formation.safe(self.level(), want, fallback);
        safeAt = now;
        return lastSafe;
    }

    /** Свой: теневой клон того же ведущего (или сам ведущий). */
    public static boolean ours(net.minecraft.world.entity.Entity e, LivingEntity leader) {
        if (e == null || leader == null) return false;
        return e == leader || e instanceof net.chakrajutsu.entity.CloneEntity c && c.ownerId().filter(leader.getUUID()::equals).isPresent();
    }

    /** Враг: монстр или тот, кто целится в ведущего либо в его клона. */
    public static boolean hostile(LivingEntity e, LivingEntity leader) {
        if (e == null || !e.isAlive() || ours(e, leader) || e instanceof net.minecraft.world.entity.player.Player) return false;
        return e instanceof net.minecraft.world.entity.monster.Enemy || e instanceof Mob m && ours(m.getTarget(), leader);
    }

    /** Цель ведущего: кто его бьёт или кого он бьёт (последние 10 с). */
    private LivingEntity leaderTarget(Body b, LivingEntity leader) {
        LivingEntity t = leader.getLastHurtByMob();
        if (fits(b, t, leader) && leader.tickCount - leader.getLastHurtByMobTimestamp() < 200) return t;
        t = leader.getLastHurtMob();
        if (fits(b, t, leader) && leader.tickCount - leader.getLastHurtMobTimestamp() < 200) return t;
        return null;
    }

    /**
     * Приманка: первый в строю лезет на цель в лоб и отвлекает её (моб переключается на него), остальные ждут дугой за спиной цели
     * и бьют все сразу, когда приманка завязала бой. false — цели нет, назад в охрану.
     */
    boolean decoy(Body b, LivingEntity self, LivingEntity leader) {
        if (leader == null || focus == null || !focus.isAlive() || focus.isRemoved() || focus.level() != self.level()
                || focus.distanceToSqr(leader) > SURROUND_LEASH * SURROUND_LEASH) return false;
        if (fits(b, hurtBy, self) && hurtBy != focus) {
            target = hurtBy;
            b.lookAt(hurtBy);
            b.attack(hurtBy);
            return true;
        }
        hurtBy = null;
        target = focus;
        b.lookAt(focus);
        int slot = b.slot(), slots = b.slots();
        if (slot == 0) {
            if (focus instanceof Mob m && !ours(m.getTarget(), leader) && m.distanceToSqr(self) < 64) m.setTarget(self);
            b.attack(focus);
            return true;
        }
        java.util.List<LivingEntity> mates = b.mates();
        LivingEntity bait = mates.isEmpty() ? null : mates.get(0);
        boolean busy = bait != null && bait != self && bait.isAlive() && bait.distanceToSqr(focus) < DECOY_CLOSE * DECOY_CLOSE;
        lured = busy ? lured + 1 : 0;
        boolean focused = focus instanceof Mob m && ours(m.getTarget(), leader) && m.getTarget() != leader;
        if (lured >= (focused ? DECOY_LURE_FOCUSED : DECOY_LURE) || bait == null || !bait.isAlive()) {
            b.attack(focus);
            return true;
        }
        Vec3 from = bait != null ? bait.position() : leader.position();
        Vec3 place = Formation.arc(focus, from, slot - 1, Math.max(1, slots - 1), DECOY_BEHIND + focus.getBbWidth() / 2, 220, 0);
        go(b, self, leader, safe(self, place, self.position()));
        return true;
    }

    /** Клин, Цепь, Рассредоточиться: место по формации, цель — по её правилу. */
    boolean shape(Body b, LivingEntity self, LivingEntity leader, Order o) {
        if (leader == null) return false;
        int slot = b.slot(), slots = b.slots();
        Vec3 want = switch (o) {
            case WEDGE -> Formation.wedge(leader, slot, slots);
            case CHAIN -> Formation.chain(leader, slot, slots, CHAIN_STEP);
            default -> Formation.scatter(leader, slot, slots, SCATTER_GAP);
        };
        Vec3 spot = safe(self, want, leader.position());
        LivingEntity t = null;
        if (fits(b, hurtBy, self)) t = hurtBy;
        else hurtBy = null;
        if (t == null) t = switch (o) {
            case WEDGE -> wedgeTarget(b, self, leader);
            case CHAIN -> chainTarget(b, self, leader, spot);
            default -> scatterTarget(b, self, leader, spot);
        };
        target = t;
        if (t != null) {
            b.lookAt(t);
            b.attack(t);
            return true;
        }
        go(b, self, leader, spot);
        return true;
    }

    /** Клин: цель ведущего бьют сначала ближние к ней (половина строя), остальные держат угол. Бьют самого ведущего — все. */
    private LivingEntity wedgeTarget(Body b, LivingEntity self, LivingEntity leader) {
        LivingEntity t = leaderTarget(b, leader);
        if (t == null || t.distanceToSqr(leader) > GUARD_LEASH * GUARD_LEASH * 2.25) return null;
        if (t == leader.getLastHurtByMob() && leader.tickCount - leader.getLastHurtByMobTimestamp() < 40) return t;
        double mine = self.distanceToSqr(t);
        int closer = 0;
        for (LivingEntity m : b.mates()) if (m != self && m.isAlive() && m.distanceToSqr(t) < mine) closer++;
        return closer < Math.max(1, (b.slots() + 1) / 2) ? t : null;
    }

    /** Цепь: перехват тех, кто подошёл к своему месту ближе CHAIN_REACH; дальше CHAIN_LEASH от места не гонят. */
    private LivingEntity chainTarget(Body b, LivingEntity self, LivingEntity leader, Vec3 spot) {
        if (target != null && target.isAlive() && fits(b, target, leader) && target.distanceToSqr(spot) < CHAIN_LEASH * CHAIN_LEASH) return target;
        LivingEntity best = null;
        double bd = CHAIN_REACH * CHAIN_REACH;
        for (LivingEntity e : self.level().getEntitiesOfClass(LivingEntity.class, new AABB(BlockPos(spot)).inflate(CHAIN_REACH), e -> hostile(e, leader))) {
            double d = e.distanceToSqr(spot);
            if (d < bd && fits(b, e, leader)) { bd = d; best = e; }
        }
        return best;
    }

    /** Рассредоточиться: каждый берёт свою ближайшую цель у своего места; занятые другими — только если свободных нет. */
    private LivingEntity scatterTarget(Body b, LivingEntity self, LivingEntity leader, Vec3 spot) {
        LivingEntity hit = leader.getLastHurtByMob();
        if (fits(b, hit, leader) && leader.tickCount - leader.getLastHurtByMobTimestamp() < 40 && hit.distanceToSqr(self) < SCATTER_REACH * SCATTER_REACH) return hit;
        java.util.Set<LivingEntity> taken = new java.util.HashSet<>();
        for (LivingEntity m : b.mates()) if (m != self && m instanceof Mob mob && mob.getTarget() != null) taken.add(mob.getTarget());
        LivingEntity free = null, any = null;
        double fd = Double.MAX_VALUE, ad = Double.MAX_VALUE;
        for (LivingEntity e : self.level().getEntitiesOfClass(LivingEntity.class, new AABB(BlockPos(spot)).inflate(SCATTER_REACH), e -> hostile(e, leader))) {
            if (!fits(b, e, leader)) continue;
            double d = e.distanceToSqr(spot);
            if (d > SCATTER_REACH * SCATTER_REACH) continue;
            if (d < ad) { ad = d; any = e; }
            if (!taken.contains(e) && d < fd) { fd = d; free = e; }
        }
        return free != null ? free : any;
    }

    private static net.minecraft.core.BlockPos BlockPos(Vec3 v) {
        return net.minecraft.core.BlockPos.containing(v);
    }

    /**
     * Засада: каждый занимает своё укрытие (до AMBUSH_SEARCH от ведущего) вне линии взгляда врага, приседает и замирает. Все вместе нападают,
     * когда враг подошёл ближе AMBUSH_SPRING к кому-то из них, ведущий ударил или задели кого-то из них. После боя снова прячутся.
     */
    boolean ambush(Body b, LivingEntity self, LivingEntity leader) {
        if (leader == null) return false;
        long now = self.level().getGameTime();
        LivingEntity near = nearestHostile(self, self.position(), AMBUSH_SPRING, leader, b);
        boolean struck = leader.getLastHurtMob() != null && leader.tickCount - leader.getLastHurtMobTimestamp() < 3;
        if (near != null || fits(b, hurtBy, self) || struck) SPRUNG.put(leader, now);
        long sprung = SPRUNG.getOrDefault(leader, Long.MIN_VALUE);
        if (!out && sprung >= Math.max(orderedAt, hiddenAt)) out = true;
        if (out) {
            b.crouch(false);
            LivingEntity t = fits(b, hurtBy, self) ? hurtBy : null;
            if (t == null) hurtBy = null;
            if (t == null) t = leaderTarget(b, leader);
            if (t == null) t = nearestHostile(self, self.position(), ENGAGE, leader, b);
            target = t;
            if (t != null) {
                calm = 0;
                b.lookAt(t);
                b.attack(t);
                return true;
            }
            if (++calm < AMBUSH_CALM) {
                b.stop();
                return true;
            }
            out = false; // тихо: снова в укрытия
            hiddenAt = now + 1;
            cover = null;
        }
        target = null;
        if (cover == null || now - coverAt >= AMBUSH_RETHINK) {
            coverAt = now;
            LivingEntity enemy = nearestHostile(leader, leader.position(), 24, leader, b);
            Vec3 found = Formation.cover(self.level(), leader.position(), self.position(), enemy, AMBUSH_SEARCH, taken(self));
            cover = found != null ? found : self.position();
            COVERS.put(self, cover);
        }
        if (self.position().distanceToSqr(cover) > 0.36) {
            b.crouch(false);
            b.moveTo(cover, self.distanceToSqr(leader) > 64 ? 1.4 : 1.15);
        } else {
            b.stop();
            b.crouch(true);
        }
        return true;
    }

    private static java.util.List<Vec3> taken(LivingEntity self) {
        java.util.List<Vec3> out = new java.util.ArrayList<>();
        for (var e : COVERS.entrySet()) if (e.getKey() != self && e.getKey().isAlive()) out.add(e.getValue());
        return out;
    }

    private LivingEntity nearestHostile(LivingEntity around, Vec3 at, double r, LivingEntity leader, Body b) {
        LivingEntity best = null;
        double bd = r * r;
        for (LivingEntity e : around.level().getEntitiesOfClass(LivingEntity.class, new AABB(BlockPos(at)).inflate(r), e -> hostile(e, leader))) {
            double d = e.distanceToSqr(at);
            if (d < bd && fits(b, e, leader)) { bd = d; best = e; }
        }
        return best;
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
