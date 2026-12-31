package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.ModGameRules;
import net.chakrajutsu.chakra.Art;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.entity.DummyEntity;
import net.chakrajutsu.item.KunaiItem;
import net.chakrajutsu.network.DuelPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Тайдзюцу: бой вплотную двух игроков — или игрока с тренировочным манекеном (DummyEntity).
 * <p>
 * Начинается ПКМ по игроку вплотную или ПКМ вместо ЛКМ, когда доступен рывок к нему: тогда первая атака — удар с налёта (с кунаем — кунаем).
 * Оба стоят около двух блоков друг от друга; ходить — только вперёд и назад; кто отошёл дальше END, тот бой закончил.
 * <p>
 * Атака стоит очко. Очко атаки приходит раз в ATTACK_PERIOD тиков, очко линии — раз в LINE_PERIOD, у мастера тайдзюцу чуть чаще.
 * Атака точкой — куда смотрит прицел на теле противника (голова, тело, руки, ноги); долгое нажатие — сильная. Линия — ногой или кунаем
 * по всем частям тела, которые она задела. Защитник видит метку зеркально, на теле нападающего, и успевает нажать её в окно,
 * которое растёт с тайдзюцу и кендзюцу; сильную держит столько же, сколько держал нападающий; кунай без своего куная — дольше.
 * Очков защиты по умолчанию нет (защита — чистое умение), их включает /gamerule taijutsuDefensePoints true.
 * <p>
 * Пропущенная атака снимает здоровье вчетверо слабее обычного удара и ранит часть тела: рука — медленнее заряд в ней и печати, нога — медленнее
 * заряд ног, бег и прыжки, тело — меньше сопротивление, голова — больше телесного урона. Полностью раненую часть зарядить нельзя.
 * Раны проходят сами, в концентрации быстрее. В бою не восстанавливаются здоровье и чакра и не тратится голод.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class Taijutsu {
    public static final int HEAD = 0, TORSO = 1, LEFT_ARM = 2, RIGHT_ARM = 3, LEFT_LEG = 4, RIGHT_LEG = 5;

    /** Начать можно не дальше START блоков (между ступнями); рывок ждёт сближения столько тиков; дальше END — бой окончен. */
    public static final double START = 3.0, END = 4.0;
    private static final int PENDING = 25;
    /**
     * Бросок из стойки и рывок следом начинают бой наверняка: ждёт рывок дольше, бой начинается уже в пределах END,
     * а начатый раньше (кунай долетел первым) не кончается из-за расстояния, пока рывок летит.
     */
    private static final int SURE = 60;
    /** Очко атаки и очко линии приходят раз в столько тиков; каждое место шкалы тайдзюцу сокращает их на эту долю. Больше MOST не копится. */
    public static final float ATTACK_PERIOD = 40f, LINE_PERIOD = 100f, PER_RANK = 0.06f, MOST_ATTACK = 3f, MOST_LINE = 1f;
    /**
     * Сверх MOST копится дальше, но каждое следующее очко — в SLOWER раз дольше предыдущего. Потолок растёт с тайдзюцу плавно:
     * у Санина ещё EXTRA_ATTACK ударов и EXTRA_LINE линий.
     */
    public static final float SLOWER = 1.5f, EXTRA_ATTACK = 3f, EXTRA_LINE = 2f;
    /** Линию можно начать вне силуэта, но не дальше этого (блоки) от него: засчитывается часть, что прошла по телу. */
    public static final float LINE_REACH = 0.7f;
    /** Окно защиты (тики): основа, прибавка от тайдзюцу и от кендзюцу на всей шкале до Санина. */
    public static final float WINDOW = 12f, WINDOW_TAI = 10f, WINDOW_KEN = 5f;
    /** Кунай против пустых рук — держать дольше на столько тиков; сильная атака — держал не меньше STRONG тиков. */
    public static final int KUNAI_HOLD = 6, STRONG = 8;
    /** Урон по здоровью — эта доля обычного удара; сильная, голова, кунай, линия — множители. */
    public static final float HP_SHARE = 0.25f, STRONG_MULT = 1.8f, HEAD_MULT = 1.5f, LINE_MULT = 1.2f;
    /** Рана за попадание; сильная и кунай — множители. Голова отнимает столько телесной (красной) чакры. */
    public static final float WOUND = 0.2f, WOUND_STRONG = 1.6f, WOUND_KUNAI = 1.5f, HEAD_BODY = 6f;
    /** Раны: тело — урон по нему больше на долю, ноги — медленнее бег и чуть ниже прыжок (на блок запрыгнет и сломанными ногами), руки — печати дольше на долю. */
    public static final float TORSO_WEAK = 0.6f, LEG_SLOW = 0.4f, LEG_JUMP = 0.07f, ARM_SEALS = 1f;
    /** Рана проходит целиком за столько тиков (5 минут), в концентрации — во столько раз быстрее. */
    public static final float HEAL_TICKS = 6000f, HEAL_CONCENTRATION = 4f;
    /** Учёба: попал, отбил. */
    private static final float LEARN_HIT = 0.002f, LEARN_DEFEND = 0.003f;

    private static final ResourceLocation SPEED_ID = ChakraJutsuMod.id("wounded_legs_speed"), JUMP_ID = ChakraJutsuMod.id("wounded_legs_jump");

    /** Атака, которую ещё можно отбить. */
    private record Attack(int id, LivingEntity attacker, LivingEntity defender, int kind, float[] at, boolean strong, boolean kunai, int zones, long deadline,
            net.chakrajutsu.entity.ThrownKunai shot, long opened, int special) {}

    /** Особые удары (Attack.special): подброс ногой (AirCombo), апперкот (оглушение), захват и бросок, подсечка. */
    public static final int KICK_UP = 1, UPPERCUT = 2, THROW = 3, SWEEP = 4;
    /** Бросок: скорость вбок и вверх (улетает блоков на пять, за пределы боя), сколько тиков оглушён. */
    private static final double THROW_AHEAD = 0.65, THROW_UP = 0.5;
    private static final int THROWN_STUN = 16;
    /** Бросивший знает, куда кинул: столько тиков догоняет его рывком без чакры в глазах и сквозь туман. */
    public static final int CHASE_THROWN = 40;
    /** Подсечка: сбит с ног на столько тиков (дольше апперкота). */
    private static final int SWEPT = 30;
    /** Захват — две метки разом, на плечах; подсечка — сильный удар ногой поперёк голеней. */
    private static final float[] GRAB_LEFT = {-0.24f, 1.38f, -0.24f, 1.38f}, GRAB_RIGHT = {0.24f, 1.38f, 0.24f, 1.38f};
    private static final float SWEEP_U = 0.4f, SWEEP_V = 0.3f;

    /** Две метки одного захвата: сколько дошло, отбита ли хоть одна. */
    private static final class Grab {
        final long at;
        int missed;
        boolean parried;

        Grab(long at) {
            this.at = at;
        }
    }

    private static final Map<Integer, Grab> GRABS = new HashMap<>();
    /** Оглушение апперкотом (тики): не атакует, не защищается, не ходит. */
    public static final int STUN = 20;
    /** Контратака (точный повтор линии): урон и рана как у обычной линии. */
    private static final float COUNTER_MULT = 1f;

    /** Подброс (AirCombo): откат у новичка и у Санина (тики), плавно между ними. */
    public static final float LAUNCH_COOLDOWN = 400f, LAUNCH_COOLDOWN_SANNIN = 280f;
    /** Метка подброса — на подбородке. */
    private static final float[] CHIN = {0f, 1.55f, 0f, 1.55f};

    private static long launchCooldown(LivingEntity p) {
        return Math.round(Mth.lerp(scale(p.getData(ModAttachments.CHAKRA), Art.TAIJUTSU) / Rank.SANNIN.ordinal(), LAUNCH_COOLDOWN, LAUNCH_COOLDOWN_SANNIN));
    }

    /** RESOLVED с этим значением: не отбил, удар долетит через LAND_DELAY (1 — отбил, 0 — попал). */
    public static final int MISSED = 2;

    /** Линию видно не меньше стольких тиков (0,8 с), даже у новичка. */
    public static final int LINE_WINDOW_MIN = 16;

    private static final Map<Integer, Attack> ATTACKS = new HashMap<>();
    /** Пропущенные атаки: урон приходит через LAND_DELAY тиков; кто за это время вышел из боя (отошёл, убежал) — цел. */
    private static final Map<Attack, Long> LANDING = new HashMap<>();
    public static final int LAND_DELAY = 10;
    /** Удар кунаем — разрез: сперва белая рваная линия, а отбить можно через SLASH_TELL тиков (окно на столько же длиннее). */
    public static final int SLASH_TELL = 10;
    private static int nextId = 1;

    // ------------------------------------------------------------------ числа

    static float scale(ChakraData c, Art a) {
        return Math.min(Rank.controlScale(c.art(a)), Rank.SANNIN.ordinal());
    }

    /** Тиков на очко атаки (или линии) при таком тайдзюцу. */
    public static float period(float base, float taijutsu) {
        return base * (1f - PER_RANK * Math.min(Rank.controlScale(taijutsu), Rank.SANNIN.ordinal()));
    }

    /** Сколько очков атаки и линии можно накопить при таком тайдзюцу: от 3 и 1 у новичка до 6 и 3 у Санина, плавно. */
    public static float mostAttack(float taijutsu) {
        return MOST_ATTACK + EXTRA_ATTACK * Math.min(Rank.controlScale(taijutsu), Rank.SANNIN.ordinal()) / Rank.SANNIN.ordinal();
    }

    public static float mostLine(float taijutsu) {
        return MOST_LINE + EXTRA_LINE * Math.min(Rank.controlScale(taijutsu), Rank.SANNIN.ordinal()) / Rank.SANNIN.ordinal();
    }

    /** Прибавка за тик: очки сверх base копятся медленнее, каждое следующее в SLOWER раз; больше most — нет. */
    public static float grow(float pts, float most, float base, float period) {
        if (pts >= most) return most;
        int filling = (int) Math.floor(pts) + 1;
        float slow = filling > base ? (float) Math.pow(SLOWER, filling - base) : 1f;
        return Math.min(most, pts + 1f / (period * slow));
    }

    /**
     * Линия по силуэту: от места, где она вошла в тело, до места, где вышла из него (или кончилась внутри). null — тела не задела.
     * Начало может быть вне силуэта.
     */
    public static float[] trim(float u0, float v0, float u1, float v1) {
        int steps = 32, first = -1, last = -1;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            if (onSilhouette(Mth.lerp(t, u0, u1), Mth.lerp(t, v0, v1))) {
                if (first < 0) first = i;
                last = i;
            }
        }
        if (first < 0) return null;
        float a = first / (float) steps, b = last / (float) steps;
        return new float[]{Mth.lerp(a, u0, u1), Mth.lerp(a, v0, v1), Mth.lerp(b, u0, u1), Mth.lerp(b, v0, v1)};
    }

    /** Место (u, v) не дальше LINE_REACH от силуэта: отсюда можно начать линию. */
    public static boolean nearSilhouette(float u, float v) {
        return Math.abs(u) <= 0.52f + LINE_REACH && v >= -LINE_REACH && v <= 2.0f + LINE_REACH;
    }

    /**
     * 0.9.1.8 (хозяин 27.12: «скорость — это бег и скорость сведения ударов в тайдзюцу»): нападающий быстрее защитника — окно защиты короче,
     * на долю duelSpeedWindow, когда разница в 4 ранга и больше. Медленнее — окно прежнее. Удержание и задержка разреза не сокращаются; не меньше FAST_FLOOR тиков.
     */
    static int faster(LivingEntity a, LivingEntity d, int window) {
        float k = net.chakrajutsu.chakra.ServerConfig.duelSpeedWindow();
        if (k <= 0 || a == null) return window;
        float gap = Rank.controlScale(a.getData(ModAttachments.CHAKRA).speed()) - Rank.controlScale(d.getData(ModAttachments.CHAKRA).speed());
        float cut = k * Mth.clamp(gap / 4f, 0f, 1f);
        if (cut <= 0) return window;
        return Math.max(Math.min(window, FAST_FLOOR), Math.round(window * (1f - cut)));
    }

    static final int FAST_FLOOR = 8;

    static int window(LivingEntity defender) {
        ChakraData c = defender.getData(ModAttachments.CHAKRA);
        float sannin = Rank.SANNIN.ordinal();
        return Math.round(WINDOW + WINDOW_TAI * scale(c, Art.TAIJUTSU) / sannin + WINDOW_KEN * scale(c, Art.KENJUTSU) / sannin);
    }

    /** Часть тела по месту на ней: u — вбок (вправо от самого тела, блоки), v — высота от ступней. */
    public static int zone(float u, float v) {
        if (v > 1.5f) return HEAD;
        if (v < 0.75f) return u < 0 ? LEFT_LEG : RIGHT_LEG;
        if (Math.abs(u) > 0.25f) return u < 0 ? LEFT_ARM : RIGHT_ARM;
        return TORSO;
    }

    /** Части тела, которые задела прямая от (u0, v0) до (u1, v1). */
    public static int zones(float u0, float v0, float u1, float v1) {
        int mask = 0;
        for (int i = 0; i <= 12; i++) {
            float t = i / 12f;
            mask |= 1 << zone(Mth.lerp(t, u0, u1), Mth.lerp(t, v0, v1));
        }
        return mask;
    }

    /** Самая длинная линия при таком тайдзюцу (блоки на теле): от новичка до Санина. */
    public static float lineLength(float taijutsu) {
        return Mth.lerp(Math.min(Rank.controlScale(taijutsu), Rank.SANNIN.ordinal()) / Rank.SANNIN.ordinal(), 0.4f, 1.0f);
    }

    /** Место (u, v) на силуэте игрока: голова, тело с руками, ноги. Мимо силуэта атаки нет. */
    public static boolean onSilhouette(float u, float v) {
        float a = Math.abs(u);
        if (v >= 1.45f && v <= 2.0f) return a <= 0.27f;
        if (v >= 0.72f && v < 1.45f) return a <= 0.52f;
        return v >= 0f && v < 0.72f && a <= 0.26f;
    }

    public static boolean inDuel(LivingEntity p) {
        return p.getData(ModAttachments.CAST).duelWith >= 0;
    }

    /** Насколько ранена часть тела (0…1). */
    public static float wound(LivingEntity p, int part) {
        return p.getData(ModAttachments.CAST).wounds[part];
    }

    /** Нападающий за спиной: удар по телу попадает в Быка (позвоночник), а не в точки спереди. */
    static boolean behind(LivingEntity a, LivingEntity d) {
        net.minecraft.world.phys.Vec3 to = a.position().subtract(d.position());
        float yaw = d.yBodyRot * Mth.DEG_TO_RAD;
        return to.x * -Mth.sin(yaw) + to.z * Mth.cos(yaw) < 0;
    }

    /** Множитель заряда рук: от раны точки Обезьяны (ладони); полностью раненая не заряжается. */
    public static float armFill(CastState st) {
        float w = st.pointWounds[HandSeal.MONKEY.ordinal()];
        return w >= 1f ? 0f : 1f - w;
    }

    /** Множитель заряда ног от ран ног. */
    public static float legFill(CastState st) {
        float w = st.pointWounds[HandSeal.TIGER.ordinal()];
        return w >= 1f ? 0f : 1f - w;
    }

    // ------------------------------------------------------------------ сообщения

    public static void onPayload(ServerPlayer p, DuelPayload m) {
        switch (m.op()) {
            case DuelPayload.START -> {
                if (m.a() == 2) throwAt(p, m.id());
                start(p, m.id(), m.a() >= 1, m.a() == DuelPayload.START_SURE);
            }
            case DuelPayload.ATTACK -> attack(p, m);
            case DuelPayload.DEFEND -> defend(p, m.id(), m.a() == 1);
            case DuelPayload.GAZE -> DuelBody.gaze(p, m.at(0), m.at(1));
            case DuelPayload.WINDUP -> DuelBody.windup(p, m.a(), m.at(0), m.at(1));
            case DuelPayload.GUARD -> DuelBody.guard(p, m.a() == 1, m.at(0), m.at(1));
            default -> { }
        }
    }

    private static void start(ServerPlayer p, int targetId, boolean dash, boolean sure) {
        CastState st = p.getData(ModAttachments.CAST);
        if (st.duelWith >= 0 || !(fighter(p.level().getEntity(targetId)) instanceof LivingEntity t) || t == p || t instanceof Player other && !p.canHarmPlayer(other) || !t.isAlive() || t.isSpectator()) return;
        if (t.getData(ModAttachments.CAST).duelWith >= 0 && t.getData(ModAttachments.CAST).duelWith != p.getId()) return;
        if (p.distanceTo(t) <= START) {
            begin(p, t, dash, HandStrikeKunai(p));
        } else if (dash) {
            st.duelPending = t.getId();
            st.duelPendingUntil = p.level().getGameTime() + (sure ? SURE : PENDING);
            st.duelSureUntil = sure ? st.duelPendingUntil : 0;
            st.duelPendingKunai = HandStrikeKunai(p);
        }
    }

    /** С кунаем в руке ЛКМ при доступном рывке: кунай летит в противника, а сам — следом рывком. Долетит, когда бой уже начался, — станет меткой. */
    private static void throwAt(ServerPlayer p, int targetId) {
        var stack = p.getMainHandItem();
        if (!(stack.getItem() instanceof KunaiItem kunai) || p.getCooldowns().isOnCooldown(kunai) || !(fighter(p.level().getEntity(targetId)) instanceof LivingEntity t)) return;
        if (p.getData(ModAttachments.CAST).duelWith >= 0 || p.distanceTo(t) > 64) return;
        var k = new net.chakrajutsu.entity.ThrownKunai(p.level(), p, stack.copyWithCount(1));
        Vec3 from = p.getEyePosition(), aim = t.getBoundingBox().getCenter();
        double time = aim.distanceTo(from) / THROW_SPEED;
        aim = aim.add(0, 0.5 * net.chakrajutsu.entity.ThrownKunai.GRAVITY * time * time, 0);
        Vec3 dir = aim.subtract(from);
        k.shoot(dir.x, dir.y, dir.z, THROW_SPEED, 0f);
        p.level().addFreshEntity(k);
        stack.consume(1, p);
        p.getCooldowns().addCooldown(kunai, KunaiItem.THROW_REST);
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        p.level().playSound(null, p, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
    }

    /** Скорость куная, брошенного на ходу перед рывком. */
    private static final float THROW_SPEED = 2.2f;

    private static boolean HandStrikeKunai(LivingEntity p) {
        return net.chakrajutsu.item.Blades.armed(p);
    }

    /** Кто умеет драться тайдзюцу: игрок или тренировочный манекен. Остальные — null. */
    static LivingEntity fighter(net.minecraft.world.entity.Entity e) {
        return e instanceof ServerPlayer p ? p : e instanceof DummyEntity d && !d.level().isClientSide ? d : null;
    }

    /** Сообщение бойцу: игроку — на клиент, манекену — в голову (DummyBrain). */
    static void send(LivingEntity to, DuelPayload m) {
        if (to instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, m);
        else if (to instanceof DummyEntity d) d.brain().on(m);
    }

    static net.minecraft.world.damagesource.DamageSource source(LivingEntity by) {
        return by instanceof Player p ? by.damageSources().playerAttack(p) : by.damageSources().mobAttack(by);
    }

    /** Умение растёт у игрока; у манекена оно задано. */
    private static void train(LivingEntity who, Art art, float amount) {
        if (who instanceof Player) who.getData(ModAttachments.CHAKRA).trainArt(art, amount);
    }

    private static void begin(LivingEntity a, LivingEntity b, boolean firstStrike, boolean kunai) {
        for (LivingEntity x : new LivingEntity[]{a, b}) {
            CastState st = x.getData(ModAttachments.CAST);
            st.duelWith = (x == a ? b : a).getId();
            st.duelPending = -1;
            st.duelAttack = 0f;
            st.duelLine = 0f;
            st.duelDefense = 0f;
            if (x instanceof Player eater) {
                st.duelFood = eater.getFoodData().getFoodLevel();
                st.duelSaturation = eater.getFoodData().getSaturationLevel();
                st.duelExhaustion = eater.getFoodData().getExhaustionLevel();
            }
            sendState(x, st);
            stance(x, st.duelWith);
        }
        a.level().playSound(null, a.getX(), a.getY(), a.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.5f, 0.7f);
        // Удар с налёта — первая атака, даром.
        if (firstStrike) open(a, b, DuelPayload.POINT, new float[]{0f, 1.1f, 0f, 1.1f}, false, kunai);
    }

    /** Бой прерван снаружи (подмена). */
    public static void stop(LivingEntity p) {
        end(p);
    }

    private static void end(LivingEntity p) {
        CastState st = p.getData(ModAttachments.CAST);
        if (st.duelWith < 0) return;
        int other = st.duelWith;
        AirCombo.stop(p);
        DuelBody.forget(p);
        st.duelWith = -1;
        st.duelSureUntil = 0;
        sendState(p, st);
        stance(p, -1);
        ATTACKS.values().removeIf(at -> {
            if (at.attacker() != p && at.defender() != p) return false;
            if (at.shot() != null) at.shot().duelDrop();
            return true;
        });
        // Пропущенные, но ещё не дошедшие удары: вышел из боя — они мимо (проверяются в onServerTick).
        if (fighter(p.level().getEntity(other)) instanceof LivingEntity o && o.getData(ModAttachments.CAST).duelWith == p.getId()) end(o);
    }

    static void attack(LivingEntity p, DuelPayload m) {
        CastState st = p.getData(ModAttachments.CAST);
        if (st.duelWith < 0 || !(fighter(p.level().getEntity(st.duelWith)) instanceof LivingEntity t)) return;
        if (m.a() == DuelPayload.AIR_HIT) { // удар в воздушной серии — без метки и очков
            AirCombo.strike(p);
            return;
        }
        if (AirCombo.holds(p) || stunned(p)) return; // подброс и воздух, оглушение: обычных атак нет
        if (m.a() == DuelPayload.LAUNCH || m.a() == DuelPayload.UPPERCUT || m.a() == DuelPayload.THROW || m.a() == DuelPayload.SWEEP) {
            // Подброс ногой, апперкот (метка на подбородке), захват (на груди), подсечка (на голенях): общий долгий откат.
            long now = p.level().getGameTime();
            if (now < st.launchReadyAt || AirCombo.holds(t)) return;
            st.launchReadyAt = now + launchCooldown(p);
            int special = switch (m.a()) {
                case DuelPayload.LAUNCH -> KICK_UP;
                case DuelPayload.THROW -> THROW;
                case DuelPayload.SWEEP -> SWEEP;
                default -> UPPERCUT;
            };
            if (special == THROW) { // две метки разом: не отбил ни одной — бросок, отбил одну — дойдёт другая, как простой удар
                Grab g = new Grab(now);
                GRABS.put(open(p, t, DuelPayload.POINT, GRAB_LEFT.clone(), false, false, null, special), g);
                GRABS.put(open(p, t, DuelPayload.POINT, GRAB_RIGHT.clone(), false, false, null, special), g);
            } else if (special == SWEEP) { // сильный удар ногой поперёк голеней, с той или другой стороны; отбивают ведя навстречу
                float s = p.getRandom().nextBoolean() ? 1f : -1f;
                open(p, t, DuelPayload.LINE, new float[]{SWEEP_U * s, SWEEP_V, -SWEEP_U * s, SWEEP_V}, true, false, null, special);
            } else open(p, t, DuelPayload.POINT, CHIN.clone(), false, false, null, special);
            sendState(p, st);
            return;
        }
        boolean line = m.a() == DuelPayload.LINE;
        if (line ? st.duelLine < 1f : st.duelAttack < 1f) return;
        float u0 = m.at(0), v0 = m.at(1), u1 = m.at(2), v1 = m.at(3);
        if (line) { // линию ведут и снаружи: в счёт идёт часть по телу, от входа до выхода
            if (!nearSilhouette(u0, v0)) return;
            float[] in = trim(u0, v0, u1, v1);
            if (in == null) return; // тела не задела — атаки нет, очко цело
            u0 = in[0]; v0 = in[1]; u1 = in[2]; v1 = in[3];
        } else if (!onSilhouette(u0, v0)) return; // мимо противника — атаки нет, очко цело
        if (line) st.duelLine -= 1f;
        else st.duelAttack -= 1f;
        u0 = Mth.clamp(u0, -0.6f, 0.6f); v0 = Mth.clamp(v0, 0f, 2f); u1 = Mth.clamp(u1, -0.6f, 0.6f); v1 = Mth.clamp(v1, 0f, 2f);
        if (line) { // не длиннее, чем позволяет тайдзюцу
            float most = lineLength(p.getData(ModAttachments.CHAKRA).art(Art.TAIJUTSU)), du = u1 - u0, dv = v1 - v0, len = Mth.sqrt(du * du + dv * dv);
            if (len > most) {
                u1 = u0 + du * most / len;
                v1 = v0 + dv * most / len;
            }
        } else {
            u1 = u0;
            v1 = v0;
        }
        // Разброс: удар приходит немного не туда, тем точнее, чем выше тайдзюцу; метка защиты стоит там, куда он придёт.
        float[] aimed = net.chakrajutsu.chakra.StancePoints.scattered(new float[]{u0, v0, u1, v1}, line,
                net.chakrajutsu.chakra.StancePoints.scatter(p.getData(ModAttachments.CHAKRA).art(Art.TAIJUTSU)),
                p.getRandom().nextDouble() * Math.PI * 2, Math.sqrt(p.getRandom().nextDouble()));
        DuelBody.struck(p); // замах перешёл в удар: дальше позу ведёт сам удар (ANIM)
        open(p, t, m.a(), aimed, !line && m.at(4) >= STRONG, net.chakrajutsu.item.Blades.armed(p));
        sendState(p, st);
    }

    private static void open(LivingEntity a, LivingEntity d, int kind, float[] at, boolean strong, boolean kunai) {
        open(a, d, kind, at, strong, kunai, null, 0);
    }

    private static int open(LivingEntity a, LivingEntity d, int kind, float[] at, boolean strong, boolean kunai, net.chakrajutsu.entity.ThrownKunai shot, int special) {
        int id = nextId++;
        int zones = kind == DuelPayload.LINE ? zones(at[0], at[1], at[2], at[3]) : 1 << zone(at[0], at[1]);
        int hold = (strong ? STRONG : 0) + (kunai && !net.chakrajutsu.item.Blades.armed(d) ? KUNAI_HOLD : 0);
        boolean slash = kunai && shot == null;
        int window = faster(a, d, Math.max(window(d), kind == DuelPayload.LINE ? LINE_WINDOW_MIN : 0)) + hold + (slash ? SLASH_TELL : 0);
        ATTACKS.put(id, new Attack(id, a, d, kind, at, strong, kunai, zones, d.level().getGameTime() + window, shot, d.level().getGameTime(), special));
        // Последнее число — какой особый приём (0 — обычный удар): подсечку отбивают только навстречу, захват рисуется кулаком.
        send(d, DuelPayload.of(DuelPayload.INCOMING, id, kind, at[0], at[1], at[2], at[3], hold, window, kunai ? 1f : 0f, strong ? 1f : 0f, slash ? 1f : 0f, (float) special));
        // Нападающему — своя метка (полупрозрачная зелёная), чтобы не путать с чужими.
        send(a, DuelPayload.of(DuelPayload.OUTGOING, id, kind, at[0], at[1], at[2], at[3], hold, window, kunai ? 1f : 0f, strong ? 1f : 0f, slash ? 1f : 0f, (float) special));
        if (shot == null) { // точка — рука, линия — нога, с кунаем — разрез
            int anim = look(kunai, kind, special);
            // Разрез: кого режут и каким видом удара — чтобы все видели вспышку клинка на его теле.
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(a, DuelPayload.of(DuelPayload.ANIM, a.getId(), 0, anim, at[0], at[1], at[2], at[3], d.getId(), kind, window * 50f));
        }
        return id;
    }

    /** Для проверок: какие удары сейчас летят в d (id), где их метка и каким видом. */
    static List<Integer> pending(LivingEntity d) {
        List<Integer> out = new ArrayList<>();
        for (Attack at : ATTACKS.values()) if (at.defender() == d) out.add(at.id());
        out.sort(null);
        return out;
    }

    static float[] markOf(int id) {
        Attack at = ATTACKS.get(id);
        return at == null ? null : at.at();
    }

    static int kindOf(int id) {
        Attack at = ATTACKS.get(id);
        return at == null ? -1 : at.kind();
    }

    /** Каким движением бьёт. */
    static int look(boolean kunai, int kind, int special) {
        if (special == KICK_UP) return DuelPayload.ANIM_RISING; // подброс — удар ногой снизу в подбородок
        if (special == UPPERCUT) return DuelPayload.ANIM_UPPERCUT;
        if (special == THROW) return DuelPayload.ANIM_THROW;
        if (special == SWEEP) return DuelPayload.ANIM_SWEEP;
        return kunai ? DuelPayload.ANIM_SLASH : kind == DuelPayload.LINE ? DuelPayload.ANIM_KICK : DuelPayload.ANIM_PUNCH;
    }

    /** Замах переходит в сам удар: попадёт через ms. */
    private static void blow(Attack at, float ms) {
        if (at.shot() != null) return;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(at.attacker(), DuelPayload.of(DuelPayload.ANIM, at.attacker().getId(), 0, DuelPayload.ANIM_BLOW,
                at.at()[0], at.at()[1], at.at()[2], at.at()[3], ms, look(at.kunai(), at.kind(), at.special())));
    }

    /** Стойка боя видна всем рядом; раз в секунду напоминает — и тем, кто подошёл позже. */
    private static void stance(LivingEntity p, int with) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, DuelPayload.of(DuelPayload.ANIM, p.getId(), 0, DuelPayload.ANIM_STANCE, with >= 0 ? 1f : 0f, with, 0f, 0f));
    }

    /**
     * Кунай противника по бою долетел до защитника: не ранит сразу, а повисает перед ним и становится отдельной меткой «кунай»
     * там, куда попал. Отбил — кунай уходит в прицел по кендзюцу; не отбил — урон кунаем и рана.
     */
    @SubscribeEvent
    public static void onKunaiImpact(net.neoforged.neoforge.event.entity.ProjectileImpactEvent event) {
        if (event.isCanceled() || !(event.getProjectile() instanceof net.chakrajutsu.entity.ThrownKunai k) || k.level().isClientSide) return;
        if (!(event.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit) || !(fighter(hit.getEntity()) instanceof LivingEntity d)) return;
        if (!(fighter(k.getOwner()) instanceof LivingEntity a)) return;
        CastState as = a.getData(ModAttachments.CAST);
        boolean pending = as.duelPending == d.getId() && as.duelWith < 0; // кунай обогнал рывок: бой начинается сейчас
        if (d.getData(ModAttachments.CAST).duelWith != a.getId() && !pending) return;
        event.setCanceled(true);
        if (pending) begin(a, d, true, as.duelPendingKunai);
        // Куда войдёт: пересечение пути куная с телом (у попадания по существу точка — его ступни, не место удара).
        Vec3 way = k.getDeltaMovement(), from = k.position().subtract(way.scale(2));
        Vec3 rel = d.getBoundingBox().clip(from, k.position().add(way.scale(2))).orElse(d.getBoundingBox().getCenter()).subtract(d.position());
        float yaw = d.yBodyRot * Mth.DEG_TO_RAD;
        float u = (float) (rel.x * -Mth.cos(yaw) + rel.z * -Mth.sin(yaw)), v = Mth.clamp((float) rel.y, 0.1f, 1.9f);
        u = Mth.clamp(u, -0.45f, 0.45f);
        k.duelHold(d);
        open(a, d, DuelPayload.POINT, new float[]{u, v, u, v}, false, true, k, 0);
    }

    static void defend(LivingEntity p, int id, boolean counter) {
        if (stunned(p)) return; // оглушён: метки не отбить
        if (id == DuelPayload.AIR_PARRY) { // защита в воздушной серии — нажатие в такт удару
            AirCombo.parry(p);
            return;
        }
        Attack at = ATTACKS.get(id);
        if (at == null || at.defender() != p || p.level().getGameTime() > at.deadline() + 2) return;
        if (at.kunai() && at.shot() == null && p.level().getGameTime() < at.opened() + SLASH_TELL) return; // разрез ещё не открылся
        CastState st = p.getData(ModAttachments.CAST);
        if (ModGameRules.duelDefensePoints(p.level())) {
            if (st.duelDefense < 1f) return;
            st.duelDefense -= 1f;
        }
        ATTACKS.remove(id);
        Grab grab = GRABS.remove(id);
        if (grab != null) grab.parried = true; // отбил одну метку захвата — броска не будет
        ServerLevel level = ((ServerLevel) p.level());
        Vec3 mid = p.position().add(at.attacker().position()).scale(0.5).add(0, 1.2, 0);
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CRIT, mid.x, mid.y, mid.z, 8, 0.15, 0.2, 0.15, 0.2);
        boolean metal = at.kunai() || net.chakrajutsu.item.Blades.armed(p);
        if (metal) net.chakrajutsu.effect.Fx.send(level, ParticleTypes.ELECTRIC_SPARK, mid.x, mid.y, mid.z, 8, 0.1, 0.1, 0.1, 0.3);
        level.playSound(null, mid.x, mid.y, mid.z, metal ? SoundEvents.ANVIL_LAND : SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, metal ? 0.3f : 0.7f, metal ? 2f : 1.3f);
        blow(at, 80f);
        anim(p, DuelPayload.ANIM_BLOCK, at.at());
        DuelBody.parried(p); // блок что-то отбил: опускать руку не за что
        ChakraData c = p.getData(ModAttachments.CHAKRA);
        train(p, Art.TAIJUTSU, LEARN_DEFEND);
        if (net.chakrajutsu.item.Blades.armed(p)) train(p, Art.KENJUTSU, LEARN_DEFEND);
        if (at.shot() != null) { // отбитый кунай уходит в прицел с разбросом по кендзюцу
            Vec3 aim = net.chakrajutsu.item.KunaiParry.scatter(p.getLookAngle(), net.chakrajutsu.item.KunaiParry.spread(c.art(Art.KENJUTSU)), p.getRandom());
            at.shot().duelRelease(p, aim);
        }
        resolved(at, true);
        if (counter && at.kind() == DuelPayload.LINE && at.shot() == null && at.special() == 0) counter(p, at);
    }

    /** Контратака: защитник точно повторил линию — ответный удар в ту же часть тела нападающего, сразу, без метки. */
    private static void counter(LivingEntity d, Attack at) {
        LivingEntity a = at.attacker();
        if (!a.isAlive() || d.distanceTo(a) > END) return;
        Attack back = new Attack(nextId++, d, a, DuelPayload.LINE, at.at().clone(), false, net.chakrajutsu.item.Blades.armed(d), at.zones(), -1L, null,
                d.level().getGameTime(), 0);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(d, DuelPayload.of(DuelPayload.ANIM, d.getId(), 0, DuelPayload.ANIM_COUNTER, at.at()[0], at.at()[1], at.at()[2], at.at()[3], a.getId(), DuelPayload.LINE));
        ServerLevel level = ((ServerLevel) a.level());
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.FLASH, a.getX(), a.getY() + 1.2, a.getZ(), 1, 0, 0, 0, 0);
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.END_ROD, a.getX(), a.getY() + 1.2, a.getZ(), 12, 0.2, 0.3, 0.2, 0.12);
        level.playSound(null, a.getX(), a.getY(), a.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1f, 0.7f);
        level.playSound(null, a.getX(), a.getY(), a.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.6f);
        train(d, Art.TAIJUTSU, LEARN_DEFEND);
        hit(back);
    }

    /** Оглушён апперкотом. */
    public static boolean stunned(LivingEntity p) {
        return p.getData(ModAttachments.CAST).stunUntil > p.level().getGameTime();
    }

    /** Апперкот дошёл: секунда оглушения — не атакует, не защищается, не ходит; шатается, над головой искры. */
    private static void stun(LivingEntity d) {
        stun(d, STUN);
    }

    /** Оглушение на ticks (как от апперкота): и для тарана Кабана о стену (SoloSeals). */
    public static void stun(LivingEntity d, int ticks) {
        d.getData(ModAttachments.CAST).stunUntil = d.level().getGameTime() + ticks;
        d.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, ticks, 9, false, false, false));
        send(d, DuelPayload.of(DuelPayload.STUN, d.getId(), ticks * 50));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(d, DuelPayload.of(DuelPayload.ANIM, d.getId(), 0, DuelPayload.ANIM_STAGGER, 0f, 1.6f, 0f, 1.6f));
        d.level().playSound(null, d.getX(), d.getY(), d.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.25f, 1.8f);
    }

    /**
     * Захват дошёл (обе метки): противник летит через плечо туда, куда смотрит бросающий, — за пределы боя, бой кончается. Приземлившись, он
     * недолго оглушён. Бросивший знает, куда кинул: CHASE_THROWN тиков догоняет его рывком без чакры в глазах и сквозь туман.
     */
    private static void thrown(LivingEntity a, LivingEntity d) {
        if (!d.isAlive()) return;
        Vec3 look = a.getLookAngle().multiply(1, 0, 1);
        look = look.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, a.getYRot()) : look.normalize();
        end(a);
        d.setDeltaMovement(look.x * THROW_AHEAD, THROW_UP, look.z * THROW_AHEAD);
        d.hurtMarked = true;
        d.fallDistance = 0;
        CastState as = a.getData(ModAttachments.CAST);
        as.chaseId = d.getId();
        as.chaseUntil = d.level().getGameTime() + CHASE_THROWN;
        send(a, DuelPayload.of(DuelPayload.AIR, a.getId(), 4, d.getId(), CHASE_THROWN * 50f));
        stun(d, THROWN_STUN);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(d, DuelPayload.of(DuelPayload.ANIM, d.getId(), 0, DuelPayload.ANIM_LAUNCHED, 0f, 1.2f, 0f, 1.2f));
        ((ServerLevel) d.level()).sendParticles(ParticleTypes.SWEEP_ATTACK, d.getX(), d.getY() + 1.2, d.getZ(), 1, 0, 0, 0, 0);
        d.level().playSound(null, d.getX(), d.getY(), d.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.9f, 0.7f);
    }

    /** Подсечка дошла: сбит с ног — подлетает чуть вверх и дольше апперкота не может ни бить, ни защищаться. */
    private static void swept(LivingEntity d) {
        if (!d.isAlive()) return;
        d.setDeltaMovement(0, 0.25, 0);
        d.hurtMarked = true;
        stun(d, SWEPT);
        BlockState under = d.level().getBlockState(d.blockPosition().below());
        if (!under.isAir()) ((ServerLevel) d.level()).sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, under),
                d.getX(), d.getY() + 0.1, d.getZ(), 12, 0.3, 0.05, 0.3, 0.05);
    }

    /** Удар или блок виден всем, кто видит игрока (DuelAnim у клиентов). */
    private static void anim(LivingEntity p, int anim, float[] at) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, DuelPayload.of(DuelPayload.ANIM, p.getId(), 0, anim, at[0], at[1], at[2], at[3]));
    }

    /** Двойное S: шуншин за спину отменяет свою подсечку не старше стольких тиков. RESOLVED с CANCELLED — метки снимаются молча. */
    public static final int SWEEP_CANCEL = 10, CANCELLED = 3;
    /** После отмены бой не рвётся из-за расстояния столько тиков: успеть вернуться. */
    private static final int CANCEL_KEEP = 40;

    /** Шуншин за спину: своя неотбитая подсечка не старше SWEEP_CANCEL снимается у обоих, откат возвращается. Нечего снимать — false. */
    public static boolean cancelSweep(LivingEntity a) {
        long now = a.level().getGameTime();
        for (Attack at : java.util.List.copyOf(ATTACKS.values())) {
            if (at.attacker() != a || at.special() != SWEEP || now - at.opened() > SWEEP_CANCEL) continue;
            ATTACKS.remove(at.id());
            DuelPayload m = DuelPayload.of(DuelPayload.RESOLVED, at.id(), CANCELLED);
            send(at.defender(), m);
            send(a, m);
            CastState st = a.getData(ModAttachments.CAST);
            st.launchReadyAt = now;
            st.duelSureUntil = now + CANCEL_KEEP;
            return true;
        }
        return false;
    }

    private static void resolved(Attack at, boolean defended) {
        DuelPayload m = DuelPayload.of(DuelPayload.RESOLVED, at.id(), defended ? 1 : 0);
        send(at.defender(), m);
        send(at.attacker(), m);
    }

    private static void hit(Attack at) {
        LivingEntity a = at.attacker(), d = at.defender();
        if (at.deadline() >= 0) resolved(at, false); // у контратаки метки не было
        if (!d.isAlive() || !a.isAlive()) return;
        if (d instanceof ServerPlayer sp && Substitution.escape(sp, a)) { // взведённая подмена: удар ушёл в бревно, ран нет, бой прерван
            if (at.shot() != null) at.shot().duelDrop();
            return;
        }
        if (StanceEffects.dodge(d)) return; // Змея: удар мимо, без урона и раны
        CastState st = d.getData(ModAttachments.CAST);
        float base = (float) Math.max(1.0, a.getAttributeValue(Attributes.ATTACK_DAMAGE));
        float mult = (at.strong() ? STRONG_MULT : 1f) * (at.kind() == DuelPayload.LINE ? LINE_MULT : 1f) * ((at.zones() & 1 << HEAD) != 0 ? HEAD_MULT : 1f);
        float wound = WOUND * (at.strong() ? WOUND_STRONG : 1f) * (at.kunai() ? WOUND_KUNAI : 1f);
        for (int part = 0; part < 6; part++) if ((at.zones() & 1 << part) != 0) st.wounds[part] = Math.min(1f, st.wounds[part] + wound);
        net.chakrajutsu.chakra.StancePoints.wound(st, at.at(), at.kind() == DuelPayload.LINE, behind(a, d), wound); // механика — по точкам
        if ((at.zones() & 1 << HEAD) != 0) d.getData(ModAttachments.CHAKRA).drainBody(HEAD_BODY * (at.strong() ? WOUND_STRONG : 1f));
        d.invulnerableTime = 0;
        if (at.shot() != null) at.shot().duelHit(d); // кунай ранит в полную силу
        else d.hurt(source(a), base * mult * HP_SHARE);
        d.level().playSound(null, d.getX(), d.getY(), d.getZ(), at.kunai() ? SoundEvents.TRIDENT_HIT : SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.8f, 1.1f);
        legs(d, st);
        if (d.isAlive()) PacketDistributor.sendToPlayersTrackingEntityAndSelf(d, DuelPayload.of(DuelPayload.ANIM, d.getId(), 0, DuelPayload.ANIM_HIT,
                at.at()[0], at.at()[1], at.at()[2], at.at()[3], at.strong() || at.kind() == DuelPayload.LINE ? 1f : 0f));
        train(a, Art.TAIJUTSU, LEARN_HIT);
        if (at.kunai()) train(a, Art.KENJUTSU, LEARN_HIT);
        if (at.special() == KICK_UP) AirCombo.landed(a, d); // подброс дошёл — противник взлетает
        else if (at.special() == UPPERCUT && d.isAlive()) stun(d);
        else if (at.special() == THROW) {
            Grab g = GRABS.remove(at.id());
            if (g != null && ++g.missed == 2 && !g.parried) thrown(a, d); // не отбил ни одной
        }
        else if (at.special() == SWEEP) swept(d);
    }

    // ------------------------------------------------------------------ тики

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        // Удар может убить: смерть кончает бой и чистит ATTACKS, поэтому сначала собирает, потом бьёт.
        List<Attack> due = new ArrayList<>();
        for (Iterator<Attack> it = ATTACKS.values().iterator(); it.hasNext(); ) {
            Attack at = it.next();
            if (at.defender().isRemoved() || at.attacker().isRemoved() || at.shot() != null && at.shot().isRemoved()) {
                if (at.shot() != null) at.shot().duelDrop();
                it.remove();
                continue;
            }
            if (at.defender().level().getGameTime() <= at.deadline()) continue;
            it.remove();
            due.add(at);
        }
        for (Attack at : due) { // не отбил: метка краснеет, урон — через LAND_DELAY
            LANDING.put(at, at.defender().level().getGameTime() + LAND_DELAY);
            blow(at, LAND_DELAY * 50f);
            DuelPayload m = DuelPayload.of(DuelPayload.RESOLVED, at.id(), MISSED);
            send(at.defender(), m);
            send(at.attacker(), m);
        }
        List<Attack> land = new ArrayList<>();
        for (Iterator<Map.Entry<Attack, Long>> it = LANDING.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Attack at = e.getKey();
            if (at.defender().level().getGameTime() < e.getValue()) continue;
            it.remove();
            LivingEntity a = at.attacker(), d = at.defender();
            boolean still = !a.isRemoved() && !d.isRemoved() && a.isAlive() && d.isAlive() && d.getData(ModAttachments.CAST).duelWith == a.getId()
                    && d.distanceTo(a) <= END;
            if (still) land.add(at);
            else { // ушёл из боя — удар мимо
                GRABS.remove(at.id());
                if (at.shot() != null) at.shot().duelDrop();
                resolved(at, true);
            }
        }
        for (Attack at : land) if (at.defender().isAlive() && at.attacker().isAlive()) hit(at);
        long now = event.getServer().overworld().getGameTime();
        GRABS.values().removeIf(g -> now - g.at > 400); // бой оборвался посреди захвата
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) tick(p);
    }

    /** Один тик бойца; манекен зовёт сам (DummyBrain). */
    static void tick(LivingEntity p) {
        CastState st = p.getData(ModAttachments.CAST);
        long now = p.level().getGameTime();
        if (st.duelWith >= 0 && p.tickCount % 20 == 0) stance(p, st.duelWith);
        if (st.duelPending >= 0) {
            if (now > st.duelPendingUntil || !(fighter(p.level().getEntity(st.duelPending)) instanceof LivingEntity t)) st.duelPending = -1;
            else if (p.distanceTo(t) <= (st.duelSureUntil > now ? END : START)) begin(p, t, true, st.duelPendingKunai);
        }
        heal(p, st);
        if (st.stunUntil > now && now % 3 == 0) // звёздочки над головой оглушённого
            ((ServerLevel) p.level()).sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + p.getBbHeight() + 0.25, p.getZ(), 3, 0.25, 0.05, 0.25, 0.02);
        if (st.duelWith < 0) return;
        if (st.duelSureUntil > now && fighter(p.level().getEntity(st.duelWith)) instanceof LivingEntity near && p.distanceTo(near) <= START) st.duelSureUntil = 0; // долетел
        boolean sure = st.duelSureUntil > now || st.duelThrownUntil > now
                || fighter(p.level().getEntity(st.duelWith)) instanceof LivingEntity w && w.getData(ModAttachments.CAST).duelSureUntil > now;
        if (!(fighter(p.level().getEntity(st.duelWith)) instanceof LivingEntity o) || !o.isAlive() || !p.isAlive() || p.distanceTo(o) > END && !sure && !AirCombo.holds(p)
                || o.getData(ModAttachments.CAST).duelWith != p.getId()) {
            end(p);
            return;
        }
        float tai = p.getData(ModAttachments.CHAKRA).art(Art.TAIJUTSU);
        st.duelAttack = grow(st.duelAttack, mostAttack(tai), MOST_ATTACK, period(ATTACK_PERIOD, tai));
        st.duelLine = grow(st.duelLine, mostLine(tai), MOST_LINE, period(LINE_PERIOD, tai));
        if (ModGameRules.duelDefensePoints(p.level())) st.duelDefense = Math.min(MOST_ATTACK, st.duelDefense + 1f / period(ATTACK_PERIOD, tai));
        // Голод в бою стоит.
        if (p instanceof Player eater) {
            eater.getFoodData().setFoodLevel(st.duelFood);
            eater.getFoodData().setSaturation(st.duelSaturation);
            eater.getFoodData().setExhaustion(st.duelExhaustion);
        }
        if (now % 2 == 0) sendState(p, st);
    }

    private static void heal(LivingEntity p, CastState st) {
        float total = 0f;
        float rate = 1f / HEAL_TICKS * (st.concentration || p instanceof ServerPlayer sp && JutsuServer.meditating(sp, st) ? HEAL_CONCENTRATION : 1f);
        boolean changed = false;
        for (int i = 0; i < 6; i++) {
            if (st.wounds[i] <= 0f) continue;
            st.wounds[i] = Math.max(0f, st.wounds[i] - rate);
            total += st.wounds[i];
            changed = true;
        }
        for (int i = 0; i < 12; i++) { // точки заживают так же
            if (st.pointWounds[i] <= 0f) continue;
            st.pointWounds[i] = Math.max(0f, st.pointWounds[i] - rate);
            changed = true;
        }
        if (changed && p.tickCount % 20 == 0) legs(p, st);
        if (Math.abs(total - st.woundsSent) >= 0.02f || changed && total == 0f && st.woundsSent != 0f) {
            st.woundsSent = total;
            send(p, new DuelPayload(DuelPayload.WOUNDS, 0, 0, st.wounds.clone()));
            // Раны видны и другим: из раненой части тела сочится кровь, сломанная — подрагивает (LimbWounds у клиентов).
            PacketDistributor.sendToPlayersTrackingEntity(p, new DuelPayload(DuelPayload.LIMBS, p.getId(), 0, st.wounds.clone()));
        }
    }

    /** Команда /chakra heal: все раны и оглушение сняты, и клиенты узнают об этом сразу (кровь, дрожь и затемнение прекращаются). */
    static void cure(LivingEntity p) {
        CastState st = p.getData(ModAttachments.CAST);
        java.util.Arrays.fill(st.wounds, 0f);
        java.util.Arrays.fill(st.pointWounds, 0f);
        st.woundsSent = 0f;
        legs(p, st);
        send(p, new DuelPayload(DuelPayload.WOUNDS, 0, 0, st.wounds.clone()));
        PacketDistributor.sendToPlayersTrackingEntity(p, new DuelPayload(DuelPayload.LIMBS, p.getId(), 0, st.wounds.clone()));
        if (stunned(p)) {
            p.removeEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
            send(p, DuelPayload.of(DuelPayload.STUN, p.getId(), 0));
        }
        st.stunUntil = 0;
    }

    /** Начал видеть раненого — узнаёт его раны. */
    @SubscribeEvent
    public static void onStartTracking(net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (fighter(event.getTarget()) instanceof LivingEntity t && event.getEntity() instanceof ServerPlayer viewer) {
            float[] w = t.getData(ModAttachments.CAST).wounds;
            for (float x : w) {
                if (x > 0f) {
                    send(viewer, new DuelPayload(DuelPayload.LIMBS, t.getId(), 0, w.clone()));
                    return;
                }
            }
        }
    }

    /** Ранен Тигр (бёдра): бег медленнее, прыжок ниже. */
    private static void legs(LivingEntity p, CastState st) {
        float w = st.pointWounds[HandSeal.TIGER.ordinal()];
        modifier(p.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID, -LEG_SLOW * w);
        modifier(p.getAttribute(Attributes.JUMP_STRENGTH), JUMP_ID, -LEG_JUMP * w);
    }

    private static void modifier(AttributeInstance attr, ResourceLocation id, float amount) {
        if (attr == null) return;
        attr.removeModifier(id);
        if (amount < -0.001f) attr.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** Насколько готов подброс (0…1). */
    private static float launchReady(LivingEntity p, CastState st) {
        long left = st.launchReadyAt - p.level().getGameTime();
        return left <= 0 ? 1f : 1f - left / (float) launchCooldown(p);
    }

    private static void sendState(LivingEntity p, CastState st) {
        float tai = p.getData(ModAttachments.CHAKRA).art(Art.TAIJUTSU);
        send(p, DuelPayload.of(DuelPayload.STATE, st.duelWith, 0, st.duelAttack, st.duelLine, st.duelDefense, mostAttack(tai), mostLine(tai),
                launchReady(p, st)));
    }

    /** В бою здоровье не восстанавливается. */
    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (fighter(event.getEntity()) instanceof LivingEntity p && inDuel(p)) event.setCanceled(true);
    }

    /** В бою удары не отбрасывают: оба остаются на своих двух блоках. */
    @SubscribeEvent
    public static void onKnockback(net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent event) {
        if (fighter(event.getEntity()) instanceof LivingEntity p && inDuel(p)) event.setCanceled(true);
    }

    /** Раненое тело держит удар хуже. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(fighter(event.getEntity()) instanceof LivingEntity p)) return;
        float w = p.getData(ModAttachments.CAST).pointWounds[HandSeal.DOG.ordinal()]; // ранена Собака (живот)
        if (w > 0f) event.setAmount(event.getAmount() * (1f + TORSO_WEAK * w));
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (fighter(event.getEntity()) instanceof LivingEntity p) end(p);
    }

    @SubscribeEvent
    public static void onDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (fighter(event.getEntity()) instanceof LivingEntity p) {
            end(p);
            java.util.Arrays.fill(p.getData(ModAttachments.CAST).wounds, 0f);
            legs(p, p.getData(ModAttachments.CAST));
        }
    }

    private Taijutsu() {}
}