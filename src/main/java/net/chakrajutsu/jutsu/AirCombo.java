package net.chakrajutsu.jutsu;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Art;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.network.DuelPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Воздушное продолжение тайдзюцу (по мотивам «Тени танцующего листа»).
 * <ol>
 * <li>Подброс: апперкот (удар точкой в подбородок — низ головы) или удар ногой в подбородок (линия снизу вверх, кончается в голове).
 * Дошёл (не отбит) — противник взлетает на 4–6 блоков, выше с тайдзюцу, плавно.</li>
 * <li>Догнать: рывком на чакре (Ctrl+пробел к противнику) за CATCH тиков. Пока он летит, бой из-за расстояния не кончается.
 * Не догнал — серия оборвалась, противник просто падает.</li>
 * <li>Воздух: оба медленно падают, камера у каждого — из-за своей спины, чуть сбоку (AirCam у клиентов). Меток нет: нападающий жмёт атаку
 * в ритм, каждое нажатие — удар (на каждое — WINDOW тиков), защитник гасит удар нажатием защиты, пока тот летит (TELL).</li>
 * <li>Добивание: HITS-й удар — удар вниз, противник с силой летит в землю и получает урон от удара о неё, нападающий мягко
 * приземляется. Не успел нажать вовремя — серия кончается тем же ударом вниз, но вдвое слабее.</li>
 * </ol>
 * Подмена срабатывает как от обычного удара: на подбросе — в Taijutsu.hit, в воздухе — на каждом ударе.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class AirCombo {
    /**
     * Догнать за столько тиков, пока противник не упал (GROUNDED тиков после подброса он ещё может числиться на земле: связь);
     * воздух — не дольше AIR; добивание ждёт земли не больше SLAM тиков.
     */
    private static final int CATCH = 30, GROUNDED = 8, AIR = 140, SLAM = 60;
    /** На первое нажатие в воздухе времени больше: камера ещё отъезжает. */
    private static final int FIRST = 30;
    /** Висят в воздухе, пока идёт серия: тяготение почти снято. Модификатор временный, в сохранение игрока не попадает. */
    private static final net.minecraft.resources.ResourceLocation FLOAT_ID = ChakraJutsuMod.id("air_combo_float");
    private static final double FLOAT = -0.99;

    private static void drift(LivingEntity p, boolean on) {
        var g = p.getAttribute(Attributes.GRAVITY);
        if (g == null) return;
        g.removeModifier(FLOAT_ID);
        if (on) g.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(FLOAT_ID, FLOAT,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** Нападающему: противник в воздухе, столько тиков на догон (0 — уже поздно). */
    private static void chase(Combo c, int ticks) {
        Taijutsu.send(c.attacker, DuelPayload.of(DuelPayload.AIR, c.attacker.getId(), 3, c.defender.getId(), ticks * 50f));
    }
    /** Ударов в воздухе (последний — вниз); окно на каждое нажатие; не чаще, чем раз в GAP тиков. */
    private static final int HITS = 4, WINDOW = 12, GAP = 6;
    /** Скорость подброса вверх (блоков в тик): новичок — около 4 блоков, Санин — около 6. */
    private static final float LIFT_MIN = 0.85f, LIFT_MAX = 1.05f;
    /** Ближе стольких блоков в воздухе — догнал. */
    private static final double REACH = 3.5;
    /** Удар в воздухе — эта доля обычного удара. */
    private static final float AIR_SHARE = 0.3f;
    /** Скорость вниз при добивании; урон от удара о землю: основа, за каждый блок высоты, прибавка Санина. */
    private static final double SLAM_SPEED = 2.2;
    private static final float SLAM_BASE = 3f, SLAM_PER_BLOCK = 0.6f, SLAM_TAI = 4f, WEAK = 0.5f;
    /** Удар в воздухе долетает через TELL тиков после нажатия: в это окно защитник гасит его нажатием защиты. Нажал защиту мимо — LOCK тиков не может. */
    private static final int TELL = 5, LOCK = 8;

    private enum Stage { LAUNCHED, AIR, SLAM }

    private static final class Combo {
        final LivingEntity attacker, defender;
        Stage stage = Stage.LAUNCHED;
        long until, last;
        int hits;
        double slamFrom;
        float power = 1f;
        boolean shown;
        /** Летящий удар: когда долетит (0 — нет), последний ли он, погашен ли; защита заперта до parryLock. */
        long strikeAt, parryLock;
        boolean strikeLast, parried;

        Combo(LivingEntity attacker, LivingEntity defender, long until) {
            this.attacker = attacker;
            this.defender = defender;
            this.until = until;
        }
    }

    /** По нападающему. */
    private static final Map<Integer, Combo> COMBOS = new HashMap<>();

    private static Combo of(LivingEntity p) {
        Combo c = COMBOS.get(p.getId());
        if (c != null) return c;
        for (Combo x : COMBOS.values()) if (x.defender == p) return x;
        return null;
    }

    /** Подброс, воздух или добивание идут: бой не кончается из-за расстояния, обычных атак нет. */
    public static boolean holds(LivingEntity p) {
        return of(p) != null;
    }

    /** Бой кончился снаружи (подмена, выход, смерть): серия обрывается, камера возвращается. */
    static void stop(LivingEntity p) {
        Combo c = of(p);
        if (c == null || c.stage == Stage.SLAM) return; // добивание уже летит — долетит
        COMBOS.remove(c.attacker.getId());
        hide(c);
    }

    /** Подброс (метка на подбородке) не отбит и дошёл (Taijutsu.hit, после подмены и урона): противник взлетает. */
    static void landed(LivingEntity a, LivingEntity d) {
        if (!d.isAlive() || of(a) != null || of(d) != null) return;
        float tai = Taijutsu.scale(a.getData(ModAttachments.CHAKRA), Art.TAIJUTSU) / Rank.SANNIN.ordinal();
        d.setDeltaMovement(0, Mth.lerp(tai, LIFT_MIN, LIFT_MAX), 0);
        d.hurtMarked = true;
        d.fallDistance = 0;
        Combo c = new Combo(a, d, a.level().getGameTime() + CATCH);
        COMBOS.put(a.getId(), c);
        chase(c, CATCH);
        anim(d, DuelPayload.ANIM_LAUNCHED, 0f);
        ServerLevel level = ((ServerLevel) d.level());
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.SWEEP_ATTACK, d.getX(), d.getY() + 1.5, d.getZ(), 1, 0, 0, 0, 0);
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CLOUD, d.getX(), d.getY() + 0.1, d.getZ(), 8, 0.3, 0.05, 0.3, 0.03);
        level.playSound(null, d.getX(), d.getY(), d.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.9f, 0.8f);
    }

    /** Нападающий нажал атаку в воздухе (DuelPayload.ATTACK с AIR_HIT): удар пошёл, долетит через TELL тиков. */
    static void strike(LivingEntity a) {
        Combo c = COMBOS.get(a.getId());
        if (c == null || c.stage != Stage.AIR || c.strikeAt != 0) return;
        long now = a.level().getGameTime();
        if (now - c.last < GAP) return;
        c.last = now;
        c.hits++;
        c.strikeLast = c.hits >= HITS;
        c.strikeAt = now + TELL;
        c.parried = false;
        anim(a, c.strikeLast ? DuelPayload.ANIM_SLAM : DuelPayload.ANIM_AIR, TELL * 50f);
        Taijutsu.send(c.defender, DuelPayload.of(DuelPayload.AIR, a.getId(), 2, c.defender.getId(), TELL * 50f));
    }

    /** Защитник нажал защиту в воздухе: удар летит — погашен; не летит — защита заперта на LOCK тиков (не долбить). */
    static void parry(LivingEntity d) {
        Combo c = of(d);
        if (c == null || c.defender != d || c.stage != Stage.AIR) return;
        long now = d.level().getGameTime();
        if (now < c.parryLock) return;
        if (c.strikeAt != 0 && !c.parried) {
            c.parried = true;
            c.parryLock = now + TELL;
        } else c.parryLock = now + LOCK;
    }

    /** Удар долетел: погашен — блок; нет — подмена, урон или добивание. */
    private static boolean land(Combo c, long now) {
        LivingEntity a = c.attacker, d = c.defender;
        boolean last = c.strikeLast;
        c.strikeAt = 0;
        if (c.parried) {
            ServerLevel level = ((ServerLevel) d.level());
            Vec3 mid = d.position().add(a.position()).scale(0.5).add(0, 1.2, 0);
            net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CRIT, mid.x, mid.y, mid.z, 8, 0.15, 0.2, 0.15, 0.2);
            level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.7f, 1.3f);
            anim(d, DuelPayload.ANIM_BLOCK, 0f);
            return !last; // погашено добивание — серия кончилась, противник просто падает
        }
        if (d instanceof ServerPlayer sp && Substitution.escape(sp, a)) return false; // ушёл подменой: серия кончилась
        if (last) {
            slam(c, now, 1f);
            return true;
        }
        float base = (float) Math.max(1.0, a.getAttributeValue(Attributes.ATTACK_DAMAGE));
        d.invulnerableTime = 0;
        d.hurt(Taijutsu.source(a), base * AIR_SHARE);
        if (d.isAlive()) anim(d, DuelPayload.ANIM_HIT, 0f);
        d.fallDistance = 0;
        ServerLevel level = ((ServerLevel) d.level());
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CRIT, d.getX(), d.getY() + 1.2, d.getZ(), 8, 0.25, 0.3, 0.25, 0.25);
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.SWEEP_ATTACK, d.getX(), d.getY() + 1.1, d.getZ(), 1, 0, 0, 0, 0);
        level.playSound(null, d.getX(), d.getY(), d.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.7f, 0.9f + 0.1f * c.hits);
        return true;
    }

    private static void anim(LivingEntity p, int anim, float more) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, DuelPayload.of(DuelPayload.ANIM, p.getId(), 0, anim, 0f, 1.2f, 0f, 1.2f, more));
    }

    /** Кого a подбросил и ещё не догнал; null — никого. С подброса прошло не меньше after тиков. */
    static LivingEntity launched(LivingEntity a, int after) {
        Combo c = COMBOS.get(a.getId());
        return c != null && c.stage == Stage.LAUNCHED && a.level().getGameTime() - (c.until - CATCH) >= after ? c.defender : null;
    }

    /** Бьёт ли a сейчас противника в воздухе. */
    static boolean strikes(LivingEntity a) {
        Combo c = COMBOS.get(a.getId());
        return c != null && c.stage == Stage.AIR;
    }

    /** Обоим: камера за спину (a = 1) или обратно (0). */
    private static void show(Combo c, boolean on) {
        DuelPayload m = DuelPayload.of(DuelPayload.AIR, c.attacker.getId(), on ? 1 : 0, c.defender.getId());
        Taijutsu.send(c.attacker, m);
        Taijutsu.send(c.defender, m);
        c.shown = on;
    }

    private static void hide(Combo c) {
        drift(c.attacker, false);
        drift(c.defender, false);
        if (c.shown) show(c, false);
    }

    private static void slam(Combo c, long now, float power) {
        LivingEntity d = c.defender, a = c.attacker;
        c.stage = Stage.SLAM;
        drift(a, false);
        drift(d, false);
        c.until = now + SLAM;
        c.slamFrom = d.getY();
        c.power = power;
        anim(d, DuelPayload.ANIM_LAUNCHED, 0f);
        d.removeEffect(MobEffects.SLOW_FALLING);
        d.setDeltaMovement(0, -SLAM_SPEED * (0.6 + 0.4 * power), 0);
        d.hurtMarked = true;
        d.fallDistance = 0;
        a.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false, false)); // мягко приземлиться
        ((ServerLevel) d.level()).sendParticles(ParticleTypes.SWEEP_ATTACK, d.getX(), d.getY() + 1.2, d.getZ(), 1, 0, 0, 0, 0);
        d.level().playSound(null, d.getX(), d.getY(), d.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1f, 0.6f);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (COMBOS.isEmpty()) return;
        // По копии: удар может убить или сработать подмена — тогда серия убирается из COMBOS прямо отсюда (stop).
        for (Combo c : new ArrayList<>(COMBOS.values())) {
            if (COMBOS.get(c.attacker.getId()) != c) continue;
            LivingEntity a = c.attacker, d = c.defender;
            if (a.isRemoved() || d.isRemoved() || !d.isAlive()) {
                COMBOS.remove(a.getId());
                hide(c);
                continue;
            }
            long now = d.level().getGameTime();
            switch (c.stage) {
                case LAUNCHED -> {
                    if (!a.isAlive() || now > c.until || a.getData(ModAttachments.CAST).duelWith != d.getId()
                            || net.chakrajutsu.chakra.WallState.stands(d) && now > c.until - CATCH + GROUNDED) {
                        COMBOS.remove(a.getId()); // не догнал — серия оборвалась
                        chase(c, 0);
                        continue;
                    }
                    if (!net.chakrajutsu.chakra.WallState.stands(a) && !net.chakrajutsu.chakra.WallState.stands(d) && a.distanceTo(d) <= REACH) { // догнал рывком — зависли
                        c.stage = Stage.AIR;
                        c.until = now + AIR;
                        c.last = now;
                        chase(c, 0);
                        for (LivingEntity x : new LivingEntity[]{a, d}) {
                            drift(x, true);
                            x.setDeltaMovement(Vec3.ZERO);
                            x.hurtMarked = true;
                        }
                        ((ServerLevel) d.level()).sendParticles(ParticleTypes.CLOUD, d.getX(), d.getY() + 1, d.getZ(), 6, 0.3, 0.3, 0.3, 0.02);
                        show(c, true);
                    }
                }
                case AIR -> {
                    if (!a.isAlive() || a.getData(ModAttachments.CAST).duelWith != d.getId() || net.chakrajutsu.chakra.WallState.stands(a) || a.isInWater()) {
                        COMBOS.remove(a.getId());
                        hide(c);
                        continue;
                    }
                    if (c.strikeAt != 0 && now >= c.strikeAt && !land(c, now)) {
                        COMBOS.remove(a.getId());
                        hide(c);
                        continue;
                    }
                    if (c.stage != Stage.AIR || COMBOS.get(a.getId()) != c) continue; // добивание пошло или бой кончился
                    if (c.strikeAt == 0 && (now - c.last > (c.hits == 0 ? FIRST : WINDOW) || now > c.until || net.chakrajutsu.chakra.WallState.stands(d) || d.isInWater())) { // не успел — слабое добивание
                        anim(a, DuelPayload.ANIM_SLAM, 0f);
                        slam(c, now, WEAK);
                        continue;
                    }
                    for (LivingEntity x : new LivingEntity[]{a, d}) {
                        x.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 0, false, false, false));
                        x.fallDistance = 0;
                    }
                }
                case SLAM -> {
                    d.fallDistance = 0; // урон от удара о землю — свой, ванильный от падения не добавляется
                    ServerLevel level = ((ServerLevel) d.level());
                    net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CLOUD, d.getX(), d.getY() + 1.0, d.getZ(), 2, 0.15, 0.3, 0.15, 0.01);
                    net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CRIT, d.getX(), d.getY() + 1.2, d.getZ(), 2, 0.2, 0.4, 0.2, 0.05);
                    if (net.chakrajutsu.chakra.WallState.stands(d) || d.isInWater() || now > c.until) {
                        COMBOS.remove(a.getId());
                        if (now <= c.until) impact(c);
                        hide(c);
                    }
                }
            }
        }
    }

    /** Удар о землю: урон от высоты и силы удара, пыль и крошка блока (или брызги). */
    private static void impact(Combo c) {
        LivingEntity d = c.defender, a = c.attacker;
        float tai = Taijutsu.scale(a.getData(ModAttachments.CHAKRA), Art.TAIJUTSU) / Rank.SANNIN.ordinal();
        double height = Math.max(0, c.slamFrom - d.getY());
        float damage = (SLAM_BASE + SLAM_PER_BLOCK * (float) height + SLAM_TAI * tai) * c.power;
        d.invulnerableTime = 0;
        d.hurt(Taijutsu.source(a), damage);
        ServerLevel level = ((ServerLevel) d.level());
        BlockPos below = d.blockPosition().below();
        var state = level.getBlockState(below);
        if (d.isInWater()) net.chakrajutsu.effect.Fx.send(level, ParticleTypes.SPLASH, d.getX(), d.getY() + 0.5, d.getZ(), 40, 0.6, 0.2, 0.6, 0.2);
        else if (!state.isAir()) net.chakrajutsu.effect.Fx.send(level, new BlockParticleOption(ParticleTypes.BLOCK, state), d.getX(), d.getY() + 0.1, d.getZ(), 40, 0.6, 0.1, 0.6, 0.15);
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CLOUD, d.getX(), d.getY() + 0.2, d.getZ(), 16, 0.7, 0.1, 0.7, 0.06);
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.EXPLOSION, d.getX(), d.getY() + 0.3, d.getZ(), 1, 0, 0, 0, 0);
        level.playSound(null, d.getX(), d.getY(), d.getZ(), SoundEvents.GENERIC_BIG_FALL, SoundSource.PLAYERS, 1f, 0.7f);
        level.playSound(null, d.getX(), d.getY(), d.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.8f, 0.6f);
        d.setDeltaMovement(Vec3.ZERO);
        d.hurtMarked = true;
    }

    private AirCombo() {}
}
