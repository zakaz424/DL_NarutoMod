package net.chakrajutsu.jutsu;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.brain.Order;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.entity.CloneEntity;
import net.chakrajutsu.entity.ModEntities;

/**
 * Теневое клонирование (Кагэ Бушин). Печати клонирования и крест (ЛКМ в колесе после Тигра).
 * 0.9.1.3, хозяин 25.12: «ползунком ты выбираешь, сколько чакры ты отдаёшь клонам. А тем, как долго ты держишь впуск… количеством».
 * <ul>
 *   <li>ползунок порции — сколько чакры получит каждый клон (EACH × множитель порции, не меньше LEAST_EACH), фиксируется в начале впуска;</li>
 *   <li>время впуска — сколько клонов: каждая полная порция — ещё один клон (звук, строка над хотбаром), до предела по умению и месту;</li>
 *   <li>платишь инь (YinYang); клону она делится пополам: ян — здоровье (сколько ударов держит), инь — техники и движение на чакре;</li>
 *   <li>чакра снята с хозяина, пока клон жив; рассеялся сам — остаток возвращается, разбит ударами (ян кончился) — его ян пропал;</li>
 *   <li>у каждого клона свой приказ, флаг техник, поле под стойку; решает мозг (brain.Brain), место — строй (brain.Formation).</li>
 * </ul>
 * Теневой клон рядом на «Охране» нужен Расенгану ниже Джонина (PalmJutsu).
 */
public final class ShadowClones {
    /** Самое большее теневых клонов одновременно (FPS и сервер). */
    public static final int MOST = 8;
    /** Обычная порция на клона и меньше какой не дать (толпа пустых клонов не нужна). */
    public static final float EACH = 12f, LEAST_EACH = 6f;
    /** Удар клона — такая доля обычного удара хозяина (кулак 1 + оружие). */
    public static final float HIT_SHARE = 0.6f;
    /** Сколько живут (тиков) при минимуме и максимуме чакры на клона. */
    static final int LIFE_MIN = 600, LIFE_MAX = 1800;

    /** Порция на клона в этот впуск. */
    private static final Map<UUID, Float> LOCKED = new HashMap<>();
    /** Приказ и флаг техник, с которыми появляются новые клоны (окно клонов на H — потом). */
    private static final Map<UUID, Order> SPAWN_ORDER = new HashMap<>();
    private static final Map<UUID, Boolean> SPAWN_JUTSU = new HashMap<>();

    static float mastery(ServerPlayer p) {
        return Mth.clamp(p.getData(ModAttachments.SKILL).count(Jutsu.SHADOW_CLONE) / (float) Jutsu.SHADOW_CLONE.requiredUses(), 0f, 1f);
    }

    static int alive(ServerPlayer p) {
        int n = 0;
        for (CloneEntity c : CloneEntity.of(p)) if (c.shadow()) n++;
        return n;
    }

    /** Предел клонов за раз: по умению (2 у новичка … MOST у мастера) и месту (живые теневые клоны). */
    public static int cap(ServerPlayer p) {
        int skill = 2 + Math.round((MOST - 2) * mastery(p));
        return Math.max(0, Math.min(skill, MOST - alive(p)));
    }

    /** Порция на клона по ползунку сейчас. */
    public static float each(ServerPlayer p, CastState st) {
        var c = p.getData(ModAttachments.CHAKRA);
        boolean tiger = StanceServer.stance(p).contains(HandSeal.TIGER);
        return Math.max(LEAST_EACH, EACH * net.chakrajutsu.chakra.Access.portion(st.portion, c.controlNow(), tiger));
    }

    /** Начало впуска: порция на клона фиксируется, чтобы все были одинаковыми. */
    public static void lock(ServerPlayer p, CastState st) {
        LOCKED.put(p.getUUID(), each(p, st));
    }

    public static float locked(ServerPlayer p) {
        Float v = LOCKED.get(p.getUUID());
        return v != null ? v : each(p, p.getData(ModAttachments.CAST));
    }

    /** Больше этого в технику не влить: предел клонов × порция. */
    public static float limit(ServerPlayer p) {
        return Math.max(Jutsu.SHADOW_CLONE.minChakra, cap(p) * locked(p));
    }

    /** Сколько клонов выйдет из влитого. */
    public static int count(float infused, float each, int cap) {
        return Math.min(cap, (int) (infused / each + 1e-4f));
    }

    /** Впуск идёт: набралась ещё одна порция — ещё клон (звук и строка над хотбаром). */
    public static void onInfuse(ServerPlayer p, float was, float now) {
        float each = locked(p);
        int cap = cap(p);
        int before = count(was, each, cap), after = count(now, each, cap);
        if (after > before)
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.5f, 1.2f + 0.08f * after);
        // Значки над прицелом без цифр (0.9.1.4): силуэт на каждого набранного клона, следующий наполняется.
        float nextWas = after >= cap ? 1f : (was - before * each) / each, nextNow = after >= cap ? 1f : (now - after * each) / each;
        if (after != before || (int) (nextNow * 12) != (int) (nextWas * 12) || was <= 0f)
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new net.chakrajutsu.network.CloneCountPayload(after, cap,
                    Mth.clamp(nextNow, 0f, 1f), Mth.clamp(each / (EACH * 2f), 0f, 1f)));
    }

    /** Приказ отдельному клону (окно клонов — потом; сейчас — тесты). */
    public static void order(CloneEntity c, Order o) {
        c.order(o);
    }

    /** Окружить цель: клону приказ «Окружение» и цель. */
    public static void surround(CloneEntity c, net.minecraft.world.entity.LivingEntity target) {
        c.order(Order.SURROUND);
        c.brain().focus(target);
    }

    /** Насколько далеко от хозяина может быть цель окружения, выбранная взглядом. */
    public static final double ORDER_REACH = 32;

    /**
     * Приказ из колеса (CloneOrderPayload). Проверяет всё сам: приказать можно только своим теневым клонам (чужой id — ничего не делает),
     * цель окружения — живая, не сам хозяин и не его клон, не дальше ORDER_REACH; нет такой — тот, кого хозяин бил последним (10 с).
     * Возвращает, скольким клонам приказ дошёл.
     */
    public static int command(ServerPlayer p, net.chakrajutsu.network.CloneOrderPayload m) {
        java.util.List<CloneEntity> to = new java.util.ArrayList<>();
        if (m.who() < 0) {
            for (CloneEntity c : CloneEntity.of(p)) if (c.shadow()) to.add(c);
        } else if (p.level().getEntity(m.who()) instanceof CloneEntity c && c.shadow() && c.ownerId().filter(p.getUUID()::equals).isPresent()) to.add(c);
        if (to.isEmpty()) return 0;
        if (m.jutsu() >= 0) for (CloneEntity c : to) c.jutsuAllowed(m.jutsu() == 1);
        if (m.order() < 0) return to.size();
        Order o = Order.byId(m.order());
        if (!net.chakrajutsu.brain.Brain.enabled(o)) {
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.order_off"), true);
            return 0;
        }
        if (o == Order.SURROUND || o == Order.DECOY) {
            net.minecraft.world.entity.LivingEntity t = null;
            if (p.level().getEntity(m.target()) instanceof net.minecraft.world.entity.LivingEntity e && targetable(p, e, ORDER_REACH)) t = e;
            if (t == null && p.getLastHurtMob() != null && p.tickCount - p.getLastHurtMobTimestamp() < 200 && targetable(p, p.getLastHurtMob(), net.chakrajutsu.brain.Brain.SURROUND_LEASH)) t = p.getLastHurtMob();
            if (t == null) {
                p.displayClientMessage(Component.translatable("msg.chakrajutsu.no_surround_target"), true);
                return 0;
            }
            for (CloneEntity c : to) {
                if (o == Order.DECOY) {
                    c.order(Order.DECOY);
                    c.brain().focus(t);
                } else surround(c, t);
            }
            return to.size();
        }
        for (CloneEntity c : to) {
            c.order(o);
            c.brain().focus(null);
        }
        return to.size();
    }

    /**
     * Подброс (0.9.1.8, хозяин 25.12: «если у клона хватает чакры ко мне подпрыгнуть — вместо первого рывка в воздухе»). Цена — инь клона,
     * хозяин не тратит ни чакры, ни рывка. С земли: клон рядом (до TOSS_GROUND_REACH) подкидывает при прыжке; в воздухе: клон до TOSS_AIR_REACH
     * подпрыгивает к хозяину и толкает его по взгляду. Толчок делает клиент сам (CloneToss), сервер проверяет и списывает.
     */
    public static final float TOSS_COST = 3f;
    public static final double TOSS_GROUND_REACH = 3.0, TOSS_AIR_REACH = 8.0, TOSS_UP = 0.55, TOSS_FORWARD = 0.35, TOSS_PUSH = 1.3, TOSS_PUSH_UP = 0.35;

    public static boolean toss(ServerPlayer p, int cloneId, boolean air) {
        if (!net.chakrajutsu.chakra.ServerConfig.cloneToss()) return false;
        if (!(p.level().getEntity(cloneId) instanceof CloneEntity c) || !c.shadow() || c.order() != Order.TOSS
                || c.ownerId().filter(p.getUUID()::equals).isEmpty()) return false;
        if (c.distanceTo(p) > (air ? TOSS_AIR_REACH : TOSS_GROUND_REACH) + 2.0 || !c.spendYin(TOSS_COST)) return false;
        c.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        net.minecraft.world.phys.Vec3 to = p.position().subtract(c.position());
        if (air && to.lengthSqr() > 1e-4) c.setDeltaMovement(to.normalize().scale(Math.min(1.2, to.length() * 0.25)).add(0, 0.55, 0));
        else c.setDeltaMovement(c.getDeltaMovement().add(0, 0.3, 0));
        c.hurtMarked = true;
        var st = p.getData(net.chakrajutsu.chakra.ModAttachments.CAST);
        st.boostSoften = Math.max(st.boostSoften, 6f);
        st.boostUntil = Math.max(st.boostUntil, p.level().getGameTime() + 80);
        p.level().playSound(null, c.getX(), c.getY(), c.getZ(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.5f, 1.0f);
        return true;
    }

    static boolean targetable(ServerPlayer p, net.minecraft.world.entity.LivingEntity e, double reach) {
        if (!e.isAlive() || e == p || e.level() != p.level() || e.distanceToSqr(p) > reach * reach || e.isSpectator()) return false;
        return !(e instanceof CloneEntity c && c.ownerId().filter(p.getUUID()::equals).isPresent());
    }

    /** Приказ и флаг техник для клонов, которые появятся. */
    public static void spawnWith(ServerPlayer p, Order o, boolean jutsu) {
        SPAWN_ORDER.put(p.getUUID(), o);
        SPAWN_JUTSU.put(p.getUUID(), jutsu);
    }

    /** Через Jutsu.Effect: power 0…1. Влитое — из Jutsu.cast (infusedNow). */
    public static void cast(ServerPlayer p, float t) {
        castWith(p, infusedNow);
    }

    /** Влито в технику в этот каст (Jutsu.cast кладёт перед эффектом). */
    static float infusedNow;

    public static void castWith(ServerPlayer p, float infused) {
        ServerLevel level = p.serverLevel();
        float each = locked(p);
        LOCKED.remove(p.getUUID());
        int cap = cap(p);
        var chakra = p.getData(ModAttachments.CHAKRA);
        int n = count(infused, each, cap);
        if (n <= 0 && cap > 0) { // влил меньше порции, но не меньше порога — один клон послабее
            n = 1;
            each = infused;
        }
        if (n <= 0) {
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.shadow_clone_most"), true);
            chakra.regenSpirit(infused); // места нет — влитое не пропадает
            return;
        }
        float hit = (float) Math.max(1.0, p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)) * HIT_SHARE;
        int life = Math.round(Mth.lerp(Mth.clamp((each - LEAST_EACH) / (EACH * 2f - LEAST_EACH), 0f, 1f), LIFE_MIN, LIFE_MAX));
        Order order = SPAWN_ORDER.getOrDefault(p.getUUID(), Order.GUARD);
        boolean jutsu = SPAWN_JUTSU.getOrDefault(p.getUUID(), false);
        Vec3 fwd = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        float back = infused - each * n; // лишнее сверх целых порций — хозяину
        for (int i = 0; i < n; i++) {
            CloneEntity clone = ModEntities.CLONE.get().create(level);
            if (clone == null) {
                back += each;
                continue;
            }
            double a = (i + 0.5) / n - 0.5;
            Vec3 pos = p.position().add(side.scale(a * 2.0 * Math.min(n, 4))).add(fwd.scale(i % 2 == 0 ? 0.8 : -0.6));
            clone.moveTo(pos.x, p.getY(), pos.z, p.getYRot(), 0f);
            if (!level.noCollision(clone)) clone.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0f);
            clone.setup(p, life);
            clone.makeShadow(hit, each * 0.5f, each * 0.5f, order, jutsu);
            level.addFreshEntity(clone);
            level.sendParticles(ParticleTypes.CLOUD, clone.getX(), clone.getY() + 1, clone.getZ(), 24, 0.35, 0.7, 0.35, 0.03);
        }
        if (back > 0.01f) chakra.regenSpirit(back);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PUFFER_FISH_BLOW_UP, SoundSource.PLAYERS, 1f, 0.8f);
    }

    /** Для Расенгана ниже Джонина: есть ли свой теневой клон на «Охране» в пределах d блоков. */
    public static boolean near(ServerPlayer p, double d) {
        for (CloneEntity c : CloneEntity.of(p)) if (c.shadow() && c.order() == Order.GUARD && c.distanceToSqr(p) <= d * d) return true;
        return false;
    }

    public static void forget(UUID id) {
        LOCKED.remove(id);
        SPAWN_ORDER.remove(id);
        SPAWN_JUTSU.remove(id);
    }

    private ShadowClones() {}
}