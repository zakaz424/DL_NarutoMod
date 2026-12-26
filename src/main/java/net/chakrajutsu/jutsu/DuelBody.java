package net.chakrajutsu.jutsu;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.network.DuelPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Тело в бою тайдзюцу (0.9.1.7, автор 26.12): взгляд, замах с нажатия и блок на любое нажатие видны всем рядом. Сервер только проверяет,
 * что идёт бой, и пересылает видящим (DuelPayload.GAZE, WINDUP, GUARD): эти точки — для поз, попадания и защита считаются по-прежнему
 * (Taijutsu.attack, defend), клиентским точкам отсюда сервер не верит ни в чём.
 */
public final class DuelBody {
    /** Взгляд — не чаще раза в столько тиков (10 раз в секунду). */
    public static final int GAZE_TICKS = 2;
    /** Блок ничего не отбил: рука опускается, и столько тиков нажатие защиты блок не ставит (как у клиента Duel.DEFEND_LOCK_MS). */
    public static final int GUARD_LOCK = 8;

    private static final class Body {
        long gazeAt = Long.MIN_VALUE, lockUntil;
        boolean guard, guardWon;
        int winding; // 0 — нет, 1 — рукой (клинком), 2 — линией
    }

    private static final Map<Integer, Body> BODIES = new HashMap<>();

    private static Body body(LivingEntity p) {
        return BODIES.computeIfAbsent(p.getId(), k -> new Body());
    }

    /** Идёт бой с живым противником. */
    static boolean fighting(LivingEntity p) {
        CastState st = p.getData(ModAttachments.CAST);
        return st.duelWith >= 0 && Taijutsu.fighter(p.level().getEntity(st.duelWith)) != null;
    }

    private static float u(float u) {
        return Float.isFinite(u) ? Mth.clamp(u, -0.8f, 0.8f) : 0f;
    }

    private static float v(float v) {
        return Float.isFinite(v) ? Mth.clamp(v, 0f, 2.1f) : 1.2f;
    }

    /** Взгляд в точку (u, v) на теле противника; true — переслан. */
    public static boolean gaze(LivingEntity p, float u, float v) {
        if (!fighting(p)) return false;
        Body b = body(p);
        long now = p.level().getGameTime();
        if (now - b.gazeAt < GAZE_TICKS) return false;
        b.gazeAt = now;
        relay(p, DuelPayload.of(DuelPayload.GAZE, p.getId(), 0, u(u), v(v)));
        return true;
    }

    /** Замах: a = 1 — начал (рукой, с клинком — клинком), 2 — повёл линию (ногой), 0 — отменил; вид решает сервер. true — переслан. */
    public static boolean windup(LivingEntity p, int a, float u, float v) {
        Body b = body(p);
        if (a == 0) {
            if (b.winding == 0) return false;
            b.winding = 0;
            relay(p, DuelPayload.of(DuelPayload.WINDUP, p.getId(), 0));
            return true;
        }
        if (!fighting(p) || Taijutsu.stunned(p) || AirCombo.holds(p) || a != 1 && a != 2) return false;
        b.winding = a;
        relay(p, DuelPayload.of(DuelPayload.WINDUP, p.getId(), a, kind(p, a), u(u), v(v)));
        return true;
    }

    /** Каким видом удара пойдёт замах: та же развилка, что у самого удара (Taijutsu.look). */
    static int kind(LivingEntity p, int a) {
        return Taijutsu.look(net.chakrajutsu.item.Blades.armed(p), a == 2 ? DuelPayload.LINE : DuelPayload.POINT, 0);
    }

    /** Блок: поставил в точке (u, v) своего тела или убрал. Убрал, ничего не отбив, — рука опускается на GUARD_LOCK тиков. true — переслан. */
    public static boolean guard(LivingEntity p, boolean down, float u, float v) {
        Body b = body(p);
        long now = p.level().getGameTime();
        if (down) {
            if (!fighting(p) || b.guard || now < b.lockUntil || Taijutsu.stunned(p) || AirCombo.holds(p)) return false;
            b.guard = true;
            b.guardWon = false;
            relay(p, DuelPayload.of(DuelPayload.GUARD, p.getId(), 1, u(u), v(v)));
            return true;
        }
        if (!b.guard) return false;
        b.guard = false;
        boolean empty = !b.guardWon;
        if (empty) b.lockUntil = now + GUARD_LOCK;
        relay(p, DuelPayload.of(DuelPayload.GUARD, p.getId(), 0, empty ? 1f : 0f));
        return true;
    }

    /** Ударил (Taijutsu.attack): замах кончился ударом, отменять его не нужно. */
    static void struck(LivingEntity p) {
        Body b = BODIES.get(p.getId());
        if (b != null) b.winding = 0;
    }

    /** Защита отбила удар (Taijutsu.defend): этот блок не пустой. */
    static void parried(LivingEntity p) {
        Body b = BODIES.get(p.getId());
        if (b != null) b.guardWon = true;
    }

    public static boolean guarding(LivingEntity p) {
        Body b = BODIES.get(p.getId());
        return b != null && b.guard;
    }

    public static boolean locked(LivingEntity p) {
        Body b = BODIES.get(p.getId());
        return b != null && p.level().getGameTime() < b.lockUntil;
    }

    public static int winding(LivingEntity p) {
        Body b = BODIES.get(p.getId());
        return b == null ? 0 : b.winding;
    }

    /** Бой кончился: замах и блок снимаются у всех на глазах. */
    static void forget(LivingEntity p) {
        Body b = BODIES.remove(p.getId());
        if (b == null) return;
        if (b.winding != 0) relay(p, DuelPayload.of(DuelPayload.WINDUP, p.getId(), 0));
        if (b.guard) relay(p, DuelPayload.of(DuelPayload.GUARD, p.getId(), 0, 0f));
    }

    private static void relay(LivingEntity p, DuelPayload m) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, m);
    }

    private DuelBody() {}
}
