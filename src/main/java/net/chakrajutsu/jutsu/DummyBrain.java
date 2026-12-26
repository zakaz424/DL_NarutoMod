package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.entity.DummyEntity;
import net.chakrajutsu.network.DuelPayload;

/**
 * Чем манекен отвечает в тайдзюцу. Играет по тем же правилам, что и человек: узнаёт о метке из того же сообщения, что пришло бы игроку,
 * тратит очки, отбивает не раньше, чем успел бы среагировать. С умением реже ошибается, быстрее реагирует, чаще бьёт сильно, линией и апперкотом.
 */
public final class DummyBrain {
    /** Доля отбитых меток и пауза между атаками (тики): ученик Академии … Санин. */
    private static final float[] PARRY = {0.25f, 0.42f, 0.6f, 0.76f, 0.9f}, PAUSE = {50f, 38f, 28f, 20f, 14f};
    /** Линию, сильный удар и апперкот отбить труднее. */
    private static final float HARD = 0.85f;
    /** Когда отбивает — доля окна: новичок под конец, мастер почти сразу (разброс ± SPREAD). */
    private static final float[] REACT = {0.8f, 0.7f, 0.58f, 0.46f, 0.35f};
    private static final float SPREAD = 0.12f;
    /** Доли: линия вместо точки, сильный удар, апперкот; контратака точным повтором линии. */
    private static final float[] LINES = {0.15f, 0.25f, 0.35f, 0.45f, 0.5f}, STRONG = {0.05f, 0.1f, 0.18f, 0.26f, 0.35f},
            UPPER = {0f, 0f, 0.08f, 0.12f, 0.18f}, COUNTER = {0f, 0f, 0.06f, 0.15f, 0.3f};
    /** В режиме AIR: пауза между апперкотами и подбросами, доля подбросов; через столько тиков после подброса взлетает следом. */
    private static final float[] AIR_PAUSE = {80f, 70f, 60f, 50f, 42f};
    private static final float LAUNCHES = 0.7f;
    private static final int CHASE_AFTER = 7;
    /** В воздухе: первый удар — когда камера противника уже встала за спиной; дальше — через столько тиков (+ до SWAY), чтобы был ритм. */
    private static final int AIR_FIRST = 18, AIR_GAP = 9, AIR_SWAY = 3;
    /** Куда бьёт: голова, тело, руки, ноги (u, v на теле). */
    private static final float[][] SPOTS = {{0f, 1.7f}, {0f, 1.15f}, {0.38f, 1.1f}, {-0.38f, 1.1f}, {0.12f, 0.4f}, {-0.12f, 0.4f}};

    private record Parry(int id, long at, boolean counter) {}

    /** Тело как у человека (0.9.1.7, DuelBody): блок ставит за столько тиков до защиты и держит ещё столько после; замах держит столько тиков. */
    private static final int GUARD_BEFORE = 3, GUARD_AFTER = 3, WIND_MIN = 3, WIND_SPREAD = 3;
    /** Не стал отбивать — иногда всё же дёргает блок, поздно и впустую (новичок чаще). */
    private static final float[] LATE_GUARD = {0.5f, 0.4f, 0.3f, 0.2f, 0.1f};
    /** Блок: когда поставить, когда убрать, где на своём теле. */
    private record Guard(long down, long up, float u, float v) {}
    private final List<Guard> guards = new ArrayList<>();
    /** Замах, который уже виден: ударит в at. */
    private record Swing(int kind, float u0, float v0, float u1, float v1, float held, long at) {}
    private Swing swing;

    private final DummyEntity self;
    private final List<Parry> parries = new ArrayList<>();
    private long nextAttack, nextAir, over;
    /** Дольше стольких тиков после серии вниз не опускается: под ним может быть яма. */
    private static final int DOWN = 60;
    private boolean fighting, flying;

    public DummyBrain(DummyEntity self) {
        this.self = self;
    }

    private static float at(float[] by, Rank rank) {
        return by[Mth.clamp(rank.ordinal(), 0, by.length - 1)];
    }

    /** С кем он сейчас в бою, или null. */
    public static Entity foe(DummyEntity d) {
        int with = d.getData(ModAttachments.CAST).duelWith;
        return with < 0 ? null : d.level().getEntity(with);
    }

    /** Сообщение боя, которое игроку ушло бы на клиент. */
    void on(DuelPayload m) {
        if (!self.mode().defends()) return;
        long now = self.level().getGameTime();
        RandomSource r = self.getRandom();
        if (m.op() == DuelPayload.AIR && m.a() == 2) { // в воздухе летит удар: нажать защиту, пока не долетел
            if (r.nextFloat() < at(PARRY, self.rank()) * HARD) parries.add(new Parry(DuelPayload.AIR_PARRY, now + 2 + r.nextInt(2), false));
            return;
        }
        if (m.op() != DuelPayload.INCOMING) return;
        DuelBody.gaze(self, -m.at(0), m.at(1)); // смотрит туда, откуда идёт удар (метка на нападающем — зеркально)
        boolean line = m.a() == DuelPayload.LINE, hard = line || m.at(7) > 0f || m.at(9) > 0f;
        if (r.nextFloat() >= at(PARRY, self.rank()) * (hard ? HARD : 1f)) {
            if (r.nextFloat() < at(LATE_GUARD, self.rank())) { // поздно и впустую: руки опустятся
                long late = now + (long) m.at(5) + 1;
                guards.add(new Guard(late, late + GUARD_AFTER, m.at(0), m.at(1)));
            }
            return;
        }
        // Разрез открывается не сразу, сильную метку надо держать — раньше этого не отбить и человеку.
        int window = (int) m.at(5), from = (int) m.at(4) + (m.at(8) > 0f ? Taijutsu.SLASH_TELL + 1 : 0);
        float k = Mth.clamp(at(REACT, self.rank()) + (r.nextFloat() * 2 - 1) * SPREAD, 0.15f, 0.95f);
        int wait = Mth.clamp(from + Math.round((window - from) * k), from + 1, Math.max(from + 1, window - 1));
        parries.add(new Parry(m.id(), now + wait, line && r.nextFloat() < at(COUNTER, self.rank())));
        guards.add(new Guard(Math.max(now + 1, now + wait - GUARD_BEFORE), now + wait + GUARD_AFTER, m.at(0), m.at(1)));
    }

    /** Блоки по расписанию: поставить, убрать. */
    private void guards(long now) {
        for (Iterator<Guard> it = guards.iterator(); it.hasNext(); ) {
            Guard g = it.next();
            if (now >= g.down() && now < g.up() && !DuelBody.guarding(self)) DuelBody.guard(self, true, g.u(), g.v());
            if (now >= g.up()) {
                if (DuelBody.guarding(self) && guards.stream().noneMatch(o -> o != g && now >= o.down() && now < o.up())) DuelBody.guard(self, false, 0f, 0f);
                it.remove();
            }
        }
    }

    /** Замах дошёл: удар; бой кончился или оглушён — замах уходит. */
    private void swing(long now) {
        if (swing == null || now < swing.at()) return;
        Swing s = swing;
        swing = null;
        CastState st = self.getData(ModAttachments.CAST);
        if (st.duelWith < 0 || Taijutsu.stunned(self) || AirCombo.holds(self)) {
            DuelBody.windup(self, 0, 0f, 0f);
            return;
        }
        send(s.kind(), s.u0(), s.v0(), s.u1(), s.v1(), s.held());
        DuelBody.windup(self, 0, 0f, 0f); // ударить не вышло (нет очков) — замах уходит; ударил — ничего не шлёт
    }

    public void tick() {
        air(self.level().getGameTime());
        Entity foe = foe(self);
        if (!(foe instanceof LivingEntity)) {
            fighting = false;
            parries.clear();
            guards.clear();
            swing = null;
            Taijutsu.tick(self);
            return;
        }
        long now = self.level().getGameTime();
        if (!fighting) { // бой только начался: дать противнику осмотреться
            fighting = true;
            nextAttack = now + 30;
        }
        Taijutsu.tick(self);
        guards(now);
        for (Iterator<Parry> it = parries.iterator(); it.hasNext(); ) {
            Parry p = it.next();
            if (now < p.at()) continue;
            it.remove();
            Taijutsu.defend(self, p.id(), p.counter());
        }
        swing(now);
        if (swing == null && self.mode().attacks() && now >= nextAttack && attack(now)) {
            float pause = at(self.mode() == DummyEntity.Mode.AIR ? AIR_PAUSE : PAUSE, self.rank());
            nextAttack = now + Math.round(pause * (0.7f + 0.6f * self.getRandom().nextFloat()));
        }
    }

    /** Подбросил — взлетает следом и бьёт в ритм; серия кончилась — обратно на место. */
    private void air(long now) {
        if (self.mode() == DummyEntity.Mode.AIR && AirCombo.launched(self, CHASE_AFTER) instanceof LivingEntity up && !net.chakrajutsu.chakra.WallState.stands(up)) {
            self.chase(up);
            return;
        }
        if (AirCombo.strikes(self)) {
            if (!flying) nextAir = now + AIR_FIRST;
            flying = true;
            if (now < nextAir) return;
            AirCombo.strike(self);
            nextAir = now + AIR_GAP + self.getRandom().nextInt(AIR_SWAY);
            return;
        }
        if (flying) over = now;
        flying = false;
        if (self.away() && !AirCombo.holds(self)) {
            // Последний удар отбит — падают оба рядом, и бой не кончается из-за расстояния; противник уже на земле — сразу на место.
            self.fallDistance = 0;
            if (foe(self) instanceof LivingEntity foe && !net.chakrajutsu.chakra.WallState.stands(foe) && !self.onGround() && now - over < DOWN) return;
            self.comeBack();
            nextAttack = Math.max(nextAttack, now + 50); // дать противнику подняться
        }
    }

    /** true — ударил; иначе очков ещё нет, попробует в следующий тик. */
    private boolean attack(long now) {
        CastState st = self.getData(ModAttachments.CAST);
        if (st.duelWith < 0 || Taijutsu.stunned(self) || AirCombo.holds(self)) return false;
        RandomSource r = self.getRandom();
        if (self.mode() == DummyEntity.Mode.AIR) {
            Entity foe = foe(self);
            if (foe == null || !net.chakrajutsu.chakra.WallState.stands(foe) || foe instanceof LivingEntity l && Taijutsu.stunned(l)) return false;
            st.launchReadyAt = 0; // на тренировке отката нет: темп задаёт AIR_PAUSE
            send(r.nextFloat() < LAUNCHES ? DuelPayload.LAUNCH : DuelPayload.UPPERCUT, 0f, 1.55f, 0f, 1.55f, 0f);
            return true;
        }
        if (now >= st.launchReadyAt && r.nextFloat() < at(UPPER, self.rank())) {
            // Особый удар: апперкот, захват или подсечка — поровну.
            int pick = r.nextInt(3);
            if (pick == 0) send(DuelPayload.UPPERCUT, 0f, 1.55f, 0f, 1.55f, 0f);
            else if (pick == 1) send(DuelPayload.THROW, 0f, 1.15f, 0f, 1.15f, 0f);
            else send(DuelPayload.SWEEP, 0f, 0.3f, 0f, 0.3f, 0f);
            return true;
        }
        if (st.duelLine >= 1f && r.nextFloat() < at(LINES, self.rank())) {
            float[] a = spot(r), b = spot(r);
            if (Math.hypot(a[0] - b[0], a[1] - b[1]) > 0.35) {
                windup(DuelPayload.LINE, a[0], a[1], b[0], b[1], 0f, now);
                return true;
            }
        }
        if (st.duelAttack < 1f) return false;
        float[] at = spot(r);
        windup(DuelPayload.POINT, at[0], at[1], at[0], at[1], r.nextFloat() < at(STRONG, self.rank()) ? Taijutsu.STRONG : 0f, now);
        return true;
    }

    /** Замах с начала, как у человека: смотрит в точку, замахивается; сильный держит Taijutsu.STRONG тиков, обычный — пару тиков. */
    private void windup(int kind, float u0, float v0, float u1, float v1, float held, long now) {
        int hold = held > 0f ? Math.round(held) : WIND_MIN + self.getRandom().nextInt(WIND_SPREAD);
        DuelBody.gaze(self, u0, v0);
        DuelBody.windup(self, kind == DuelPayload.LINE ? 2 : 1, u0, v0);
        swing = new Swing(kind, u0, v0, u1, v1, held, now + hold);
    }

    private void send(int kind, float u0, float v0, float u1, float v1, float held) {
        Taijutsu.attack(self, DuelPayload.of(DuelPayload.ATTACK, 0, kind, u0, v0, u1, v1, held));
    }

    /** Место на теле с небольшим разбросом, всегда на силуэте. */
    private static float[] spot(RandomSource r) {
        float[] s = SPOTS[r.nextInt(SPOTS.length)];
        float u = s[0] + (r.nextFloat() - 0.5f) * 0.2f, v = s[1] + (r.nextFloat() - 0.5f) * 0.3f;
        return Taijutsu.onSilhouette(u, v) ? new float[]{u, v} : s;
    }

    public boolean wounded() {
        CastState st = self.getData(ModAttachments.CAST);
        for (float w : st.wounds) if (w > 0f) return true;
        return st.stunUntil > self.level().getGameTime();
    }

    public void mend() {
        Taijutsu.cure(self);
    }
}
