package net.chakrajutsu.item;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.jutsu.Clans;
import net.chakrajutsu.jutsu.Mobility;
import net.chakrajutsu.jutsu.Targeting;
import net.chakrajutsu.network.AimLocksPayload;
import net.chakrajutsu.network.KunaiSensePayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Мастерские броски нескольких кунаев.
 * С Джонина в сюрикендзюцу, пока держит стойку с кунаем и Shift, прицел понемногу сводится на всех, кто перед ним (у каждой цели — красная
 * рамка, сама цель чует красные штрихи оттуда, откуда в неё целятся). Бросок пускает по кунаю в каждую цель, пока кунаи в руке есть.
 * Без Shift кунай ни на кого и никогда не сводится: летит туда, куда смотрит игрок.
 * Попадание не гарантировано: шанс растёт от 10% на Джонине до 90% на Санине и 100% у Бога шиноби и от того, насколько свёлся прицел.
 * Санин в воздухе бросает веером, а в того, чью чакру видит за стеной, — двумя кунаями: второй бьёт в первый и рикошетом уводит его за укрытие.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class KunaiVolley {
    /** Сводить прицел можно с этого места шкалы (Джонин); шанс попасть полностью сведённым прицелом у меток Джонина, Санина и Бога шиноби, между ними плавно. */
    public static final float FROM = 3f;
    private static final float[] CHANCE = {0.1f, 0.9f, 1f};
    /** Как далеко и в каком конусе от взгляда (градусы) берёт цели; за сколько тиков прицел сводится полностью; сколько целей сразу. */
    private static final double RANGE = 32;
    private static final float CONE = 30f, LOCK_TICKS = 40f, LOCK_MIN = 0.1f;
    /** Дальше стольких блоков сведённая метка пропадает (0.9.1.7). */
    static final double LOCK_RANGE = 48;
    /** Сколько целей сразу: без чакры в глазах MOST, и ещё по одной за каждые EYES_EACH чакры в них. Кунаев у игрока может быть сколько угодно. */
    private static final int MOST = 5;
    private static final float EYES_EACH = 5f;

    public static int most(float eyes) {
        return MOST + (int) (Math.max(0f, eyes) / EYES_EACH + 1e-3f);
    }
    /** Промах уводит кунай от цели на столько блоков. */
    private static final double MISS_LOW = 0.9, MISS_HIGH = 2.4;
    /** Ищет точку рикошета не дальше стольких блоков от цели. */
    private static final int[] BOUNCE_R = {2, 3, 5, 7};
    private static final double[] BOUNCE_UP = {0.5, 1.5, 3, 4.5};

    /** Сколько бросков за один прыжок: с Джонина 1, плавно до 3 у Санина. */
    private static final int AIR_MOST = 3;

    static int airThrows(float shuriken) {
        return 1 + (int) ((AIR_MOST - 1) * Mth.clamp(Rank.controlScale(shuriken) - FROM, 0f, 1f) + 1e-4f);
    }

    static float chance(float shuriken) {
        float s = Rank.controlScale(shuriken);
        return s < FROM ? 0f : Rank.along(s - FROM, CHANCE);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (st.airThrows > 0 && (net.chakrajutsu.chakra.WallState.stands(p) || p.isInWater()) && st.throwAt == 0) st.airThrows = 0;
        // Сводит только стойка с кунаем и зажатый Shift.
        float shuriken = p.getData(ModAttachments.CHAKRA).shuriken();
        boolean stance = Mobility.kunaiStance(p), aiming = stance && p.isShiftKeyDown() && chance(shuriken) > 0f;
        if (stance && p.tickCount % 6 == 3) watch(p, st);
        // Отпустил Shift или куная в руках нет (сменил слот, выронил) — прицел пропадает сразу. Замах броска уже идёт — не трогает.
        if (st.throwAt == 0 && (!p.isShiftKeyDown()
                || !stance && !(p.getMainHandItem().getItem() instanceof KunaiItem) && !(p.getOffhandItem().getItem() instanceof KunaiItem))) st.locks.clear();
        if (!aiming && st.locks.isEmpty()) {
            if (st.locksSent != 0) send(p, st); // рамки у клиента не должны пережить сам прицел
            return;
        }
        // 0.9.1.7 (автор 26.12: «сведение больше не должно пропадать если цель далеко от твоего взгляда»): начатая метка держится, пока зажат Shift,
        // куда бы ни смотрел. Пропадает: цель умерла или ушла из мира, дальше LOCK_RANGE, в тумане без чакры в глазах, под одиночной Крысой.
        st.locks.keySet().removeIf(id -> !(p.level().getEntity(id) instanceof LivingEntity e) || !e.isAlive() || e.isRemoved() || e.distanceTo(p) > LOCK_RANGE
                || net.chakrajutsu.jutsu.WorldEffects.hidden(p, e) || e instanceof ServerPlayer sp && net.chakrajutsu.jutsu.SoloSeals.on(sp, net.chakrajutsu.jutsu.HandSeal.RAT));
        List<LivingEntity> seen = aiming ? inCone(p) : List.of();
        // 0.9.1.6 (автор: «чтоб оно запускалось только после того как ты навел на моба»): новая цель начинает сводиться, только когда прицел
        // прошёл по ней (underAim, луч с запасом AIM_MARGIN); начатая досводится, пока в конусе. Несколько целей — провести прицелом по каждой.
        LivingEntity hover = aiming ? underAim(p) : null;
        int most = most(st.eyes);
        for (LivingEntity e : seen) {
            if (st.locks.containsKey(e.getId())) st.locks.merge(e.getId(), 1f / LOCK_TICKS, (a, b) -> Math.min(1f, a + b)); // в конусе — растёт
            else if (e == hover) { // новая: сверх предела вытесняет самую слабую из прежних
                if (st.locks.size() >= most) st.locks.remove(st.locks.entrySet().stream().min(Map.Entry.comparingByValue()).get().getKey());
                st.locks.put(e.getId(), 1f / LOCK_TICKS);
            }
        }
        // Вне конуса метка стоит на месте, не гаснет (DROP_TICKS больше не гасит).
        if (p.tickCount % 2 == 0 || st.locks.size() != st.locksSent) send(p, st);
        if (p.tickCount % 6 == 0) for (var e : st.locks.entrySet()) {
            if (p.level().getEntity(e.getKey()) instanceof ServerPlayer target && e.getValue() >= LOCK_MIN && target.distanceTo(p) <= feel(target)) {
                Vec3 me = p.position().subtract(target.position());
                PacketDistributor.sendToPlayer(target, new KunaiSensePayload((float) Math.toDegrees(Math.atan2(me.x, -me.z)), 0.25f + 0.4f * e.getValue(),
                        Clans.same(p, target)));
            }
        }
    }


    /**
     * На кого можно сводить прицел (0.9.1.7, автор 26.12: «с чакрой в глазах должно быть можно наводиться таким образом на врагов за стенами»):
     * на виду — всегда; за стеной — с чакрой в глазах, если видно пятно его чакры (senses), не дальше LOCK_RANGE.
     */
    /** На кого вообще можно свести: противник (Targeting.valid) или пятно чакры тренировочной мишени. */
    static boolean lockCandidate(ServerPlayer p, net.minecraft.world.entity.Entity e) {
        return Targeting.valid(p, e) || e instanceof net.chakrajutsu.entity.TargetMark;
    }

    public static boolean lockable(ServerPlayer p, LivingEntity e) {
        return Targeting.sees(p, e) || senses(p, e) && e.distanceTo(p) <= LOCK_RANGE;
    }

    /**
     * Достанет ли бросок эту метку прямо сейчас: с земли за спину (дальше 90°) — только Санин; в прыжке за спину — все, кто сводит.
     * За стеной — только Санин рикошетом (есть точка отскока); ниже Санина — только если стены в этот миг нет. Недостижимая метка у клиента бледная.
     */
    static boolean reachable(ServerPlayer p, LivingEntity t, boolean air) {
        boolean sannin = KunaiThrow.styleMost(p.getData(ModAttachments.CHAKRA).shuriken()) >= 2;
        Vec3 to = t.getBoundingBox().getCenter().subtract(p.getEyePosition());
        if (!air && !sannin && to.normalize().dot(p.getLookAngle()) < 0) return false;
        if (Targeting.sees(p, t)) return true;
        return sannin && bounce(p, t) != null;
    }

    /** Насколько близко к прицелу (1 — ровно в нём). */
    private static double facing(ServerPlayer p, LivingEntity t) {
        return t.getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize().dot(p.getLookAngle());
    }

    private static void send(ServerPlayer p, CastState st) {
        int[] ids = new int[st.locks.size()];
        float[] v = new float[ids.length];
        int i = 0;
        boolean air = !net.chakrajutsu.chakra.WallState.stands(p);
        for (var e : st.locks.entrySet()) {
            ids[i] = e.getKey();
            // Недостижимая сейчас метка уходит со знаком минус: клиент рисует её бледной (AimMarks).
            boolean ok = p.level().getEntity(e.getKey()) instanceof LivingEntity t && reachable(p, t, air);
            v[i++] = ok ? e.getValue() : -e.getValue();
        }
        if (ids.length == 0 && st.locksSent == 0) return;
        st.locksSent = ids.length;
        PacketDistributor.sendToPlayer(p, new AimLocksPayload(ids, v));
    }

    /**
     * Красная виньетка угрозы. Стойка с кунаем, взгляд в сторону игрока (WATCH_CONE) — он чует слабо (WATCH); прицел свёлся — сильнее;
     * бросок — во всю силу, с чёрными полосами и звуком. Чует на FEEL_RANGE блоков, с чакрой в глазах в EYES_REACH раз дальше;
     * сводит прицел на AIM_RANGE, тоже с чакрой в глазах дальше. Свои по клану — белые штрихи.
     */
    public static final double AIM_RANGE = 32, FEEL_RANGE = 24, EYES_REACH = 1.5;
    private static final float WATCH_CONE = 18f, WATCH = 0.15f, THROW = 1f;

    private static boolean eyes(ServerPlayer p) {
        return p.getData(ModAttachments.CAST).eyes >= Mobility.EYES_MIN;
    }

    /** Докуда этот игрок чует стойку, сведение и бросок. */
    static double feel(ServerPlayer target) {
        return FEEL_RANGE * (eyes(target) ? EYES_REACH : 1);
    }

    private static double aimRange(ServerPlayer p) {
        return AIM_RANGE * (eyes(p) ? EYES_REACH : 1);
    }

    /** Кого стойка p держит под взглядом: в конусе WATCH_CONE и в пределах их чутья. */
    private static List<ServerPlayer> watched(ServerPlayer p) {
        List<ServerPlayer> out = new ArrayList<>();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        double cos = Math.cos(Math.toRadians(WATCH_CONE));
        for (ServerPlayer t : p.serverLevel().players()) {
            if (t == p || !t.isAlive() || t.isSpectator()) continue;
            Vec3 to = t.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > feel(t) || to.normalize().dot(look) < cos) continue;
            out.add(t);
        }
        return out;
    }

    private static void watch(ServerPlayer p, CastState st) {
        for (ServerPlayer t : watched(p)) {
            Float lock = st.locks.get(t.getId());
            if (lock != null && lock >= LOCK_MIN) continue; // сведение чуется сильнее, отдельно
            Vec3 me = p.position().subtract(t.position());
            PacketDistributor.sendToPlayer(t, new KunaiSensePayload((float) Math.toDegrees(Math.atan2(me.x, -me.z)), WATCH, Clans.same(p, t)));
        }
    }

    /** Бросок: всем, кого держал под взглядом или на прицеле, — вспышка во всю силу, чёрные полосы и звук. */
    public static void warnThrow(ServerPlayer p) {
        CastState st = p.getData(ModAttachments.CAST);
        java.util.Set<ServerPlayer> warn = new java.util.HashSet<>(watched(p));
        for (var e : st.locks.entrySet())
            if (e.getValue() >= LOCK_MIN && p.level().getEntity(e.getKey()) instanceof ServerPlayer t && t.distanceTo(p) <= feel(t)) warn.add(t);
        for (ServerPlayer t : warn) {
            Vec3 me = p.position().subtract(t.position());
            boolean ally = Clans.same(p, t);
            PacketDistributor.sendToPlayer(t, new KunaiSensePayload((float) Math.toDegrees(Math.atan2(me.x, -me.z)), THROW, ally, !ally));
        }
    }

    private static List<LivingEntity> inCone(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        double cos = Math.cos(Math.toRadians(CONE));
        List<LivingEntity> out = new ArrayList<>();
        for (var e : p.level().getEntities(p, p.getBoundingBox().inflate(aimRange(p)), e -> lockCandidate(p, e))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > aimRange(p) || to.normalize().dot(look) < cos || !lockable(p, (LivingEntity) e)
                    || net.chakrajutsu.jutsu.WorldEffects.hidden(p, e)) continue;
            out.add((LivingEntity) e);
        }
        return out;
    }

    /** Сколько ближайших мобов проверять для рикошета: дальше RANGE и сверх этого числа не смотрим, чтобы бросок не тормозил. */
    static final int RICOCHET_MOBS = 16;

    /**
     * Кого можно достать рикошетом за укрытием (0.9.0.14): игроки и, с тех пор как у мобов есть чакра, мобы — не дальше RANGE,
     * мобов не больше RICOCHET_MOBS ближайших. Свои клоны и запрещённые отсекает Targeting.valid, своих питомцев — здесь.
     * Порядок — сначала те, кто ближе к взгляду.
     */
    static List<LivingEntity> ricochetTargets(ServerPlayer p, ServerLevel level) {
        List<LivingEntity> out = new ArrayList<>(level.players());
        List<net.minecraft.world.entity.Mob> mobs = level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(RANGE),
                m -> m.isAlive() && !(m instanceof net.minecraft.world.entity.OwnableEntity o && p.getUUID().equals(o.getOwnerUUID())));
        mobs.sort(Comparator.comparingDouble(m -> m.distanceToSqr(p)));
        out.addAll(mobs.subList(0, Math.min(RICOCHET_MOBS, mobs.size())));
        out.sort(Comparator.comparingDouble((LivingEntity t) -> t == p ? 2 : -facing(p, t)));
        return out;
    }

    /** Санин видит чакру этой цели: у игрока — заряженные ноги, рука или тело в радиусе чутья; у моба — его запас (одно пятно у сердца). */
    static boolean senses(ServerPlayer p, LivingEntity target) {
        if (target instanceof Player t) return senses(p, t);
        CastState st = p.getData(ModAttachments.CAST);
        if (st.eyes < Mobility.EYES_MIN || net.chakrajutsu.chakra.MobChakra.of(target) <= 0f) return false;
        return p.distanceTo(target) <= Mobility.senseRadius(st.eyes, p.getData(ModAttachments.CHAKRA).control(), false, true, false);
    }

    /** Санин видит чакру этого игрока: у того заряжены ноги, рука или тело, и он в радиусе чутья. */
    static boolean senses(ServerPlayer p, Player target) {
        CastState st = p.getData(ModAttachments.CAST), them = target.getData(ModAttachments.CAST);
        if (st.eyes < Mobility.EYES_MIN) return false;
        boolean legs = them.legs > 0f, torso = them.torso > 0f, hand = them.hand > 0f;
        if (!legs && !torso && !hand) return false;
        return p.distanceTo(target) <= Mobility.senseRadius(st.eyes, p.getData(ModAttachments.CHAKRA).control(), legs, torso, hand);
    }

    /**
     * Бросок, когда в руке больше одного куная, а мастерства хватает: залп по целям, рикошет за стену или веер. true — бросил сам
     * (кунаи уже списаны); false — обычный бросок одного.
     */
    static boolean release(ServerPlayer p, net.minecraft.world.item.ItemStack held, float speed, float spread) {
        float shuriken = p.getData(ModAttachments.CHAKRA).shuriken();
        float chance = chance(shuriken);
        List<net.minecraft.world.item.ItemStack> pool = pool(p, held);
        CastState st0 = p.getData(ModAttachments.CAST);
        order = 0;
        boolean air = st0.throwAir || !net.chakrajutsu.chakra.WallState.stands(p);
        // По кунаю в каждую цель, на которой свёлся, — сколько бы их ни было; веером без прицела — не больше FAN_MOST.
        int marked = (int) st0.locks.values().stream().filter(v -> v >= LOCK_MIN).count(), budget = Math.min(pool.size(), FAN_MOST);
        if (air && chance > 0f) { // в прыжке кунаи делятся на несколько бросков
            int rest = Math.max(1, airThrows(shuriken) - st0.airThrows);
            st0.airThrows++;
            budget = (budget + rest - 1) / rest;
        }
        budget = Math.max(budget, marked);
        if (pool.size() > budget) pool = new ArrayList<>(pool.subList(0, budget));
        if (chance <= 0f || pool.size() < 2 && p.getData(ModAttachments.CAST).locks.isEmpty()) return false;
        CastState st = p.getData(ModAttachments.CAST);
        ServerLevel level = p.serverLevel();
        int left = pool.size(), thrown = 0;
        boolean sannin = KunaiThrow.styleMost(shuriken) >= 2, around = sannin && air, behind = false;
        java.util.Set<Integer> aimed = new java.util.HashSet<>();
        // Без Shift бросок не целится ни в кого: ни залпа, ни рикошета, ни броска за спину — только по взгляду (у Санина в прыжке — веером).
        // Сведённый прицел мог остаться, если Shift отпущен уже во время замаха, — он ещё в счёт.
        boolean aims = p.isShiftKeyDown() || !st.locks.isEmpty();
        List<ServerPlayer> near = new ArrayList<>(level.players());
        near.sort(Comparator.comparingDouble((ServerPlayer t) -> t == p ? 2 : -facing(p, t)));
        // Рикошет: в каждого, чью чакру видно за стеной (впереди), уходит пара — из тех кунаев, что не нужны целям на виду.
        if (sannin && aims) {
            for (LivingEntity t : ricochetTargets(p, level)) {
                if (left - marked < 2 || t == p || !t.isAlive() || t.isSpectator() || !Targeting.valid(p, t) || Targeting.sees(p, t) || !senses(p, t)) continue;
                Vec3 to = t.getBoundingBox().getCenter().subtract(p.getEyePosition());
                if (to.length() > RANGE || !around && to.normalize().dot(p.getLookAngle()) < Math.cos(Math.toRadians(75))) continue;
                Vec3 bounce = bounce(p, t);
                if (bounce == null) continue;
                ThrownKunai_bounce(p, pool.get(thrown), pool.get(thrown + 1), bounce, t, speed);
                order++;
                aimed.add(t.getId());
                behind |= to.normalize().dot(p.getLookAngle()) < 0;
                left -= 2;
                thrown += 2;
            }
        }
        // Залп: по кунаю в каждую цель, на которой свёлся прицел.
        List<Map.Entry<Integer, Float>> locks = new ArrayList<>(st.locks.entrySet());
        locks.sort(Map.Entry.<Integer, Float>comparingByValue(Comparator.reverseOrder()));
        for (var e : locks) {
            if (left < 1 || e.getValue() < LOCK_MIN || aimed.contains(e.getKey()) || !(level.getEntity(e.getKey()) instanceof LivingEntity t) || !t.isAlive()) continue;
            // 0.9.1.7: метка держится и вне взгляда. За спиной (дальше 90°) бьёт только Санин своим броском из-за спины; за стеной без рикошета — никто.
            // Такой кунай не тратится.
            Vec3 to = t.getBoundingBox().getCenter().subtract(p.getEyePosition());
            boolean back = to.normalize().dot(p.getLookAngle()) < 0;
            if (back && !sannin || !Targeting.sees(p, t)) continue;
            behind |= back;
            shootAt(p, pool.get(thrown), t, p.getRandom().nextFloat() < chance * e.getValue(), speed);
            order++;
            aimed.add(t.getId());
            left--;
            thrown++;
        }
        // Санин в прыжке бьёт и по всем вокруг, чью чакру видит, — и за спину, рукой из-за спины.
        if (around && aims) {
            for (Player t : near) {
                if (left < 1 || t == p || aimed.contains(t.getId()) || !t.isAlive() || t.isSpectator() || !Targeting.valid(p, t) || !Targeting.sees(p, t) || !senses(p, t)) continue;
                Vec3 to = t.getBoundingBox().getCenter().subtract(p.getEyePosition());
                if (to.length() > RANGE) continue;
                shootAt(p, pool.get(thrown), t, p.getRandom().nextFloat() < chance, speed);
                order++;
                aimed.add(t.getId());
                behind |= to.normalize().dot(p.getLookAngle()) < 0;
                left--;
                thrown++;
            }
        }
        // Россыпь: Санин в воздухе выпускает все оставшиеся кунаи из пальцев — случайно в поле зрения, вокруг того, кто под прицелом.
        if (around && (thrown > 0 ? left > 0 : left >= 2)) {
            int n = left;
            scatter(p, pool.subList(thrown, thrown + n), speed, spread, thrown == 0);
            thrown += n;
        }
        if (thrown == 0) return false;
        if (behind) PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new net.chakrajutsu.network.KunaiThrowPayload(p.getId(), KunaiThrow.BEHIND));
        st.locks.clear();
        send(p, st);
        take(p, held, thrown);
        return true;
    }

    /** Сколько кунаев Санин держит веером: все, что под рукой, но не больше этого. Залпа по целям это не ограничивает. */
    public static final int FAN_MOST = 8;

    /** Все кунаи под рукой по одному, в том порядке, в каком летят. */
    private static List<net.minecraft.world.item.ItemStack> pool(ServerPlayer p, net.minecraft.world.item.ItemStack held) {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        for (var s : stacks(p, held)) for (int i = 0; i < s.getCount(); i++) out.add(s.copyWithCount(1));
        return out;
    }

    /** Откуда берутся кунаи: тот, которым замахнулся, вторая рука, хотбар, а последним — из ведущей руки. Подсумок, когда появится, — сюда же. */
    private static List<net.minecraft.world.item.ItemStack> stacks(Player p, net.minecraft.world.item.ItemStack held) {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        if (held.getItem() instanceof KunaiItem) out.add(held);
        var off = p.getOffhandItem();
        var main = p.getMainHandItem();
        if (same(held, off) && off != held) out.add(off);
        for (int i = 0; i < 9; i++) {
            var s = p.getInventory().getItem(i);
            if (same(held, s) && s != held && s != main) out.add(s);
        }
        if (same(held, main) && main != held) out.add(main);
        return out;
    }

    /** Того же рода, что брошенное: сюрикены летят с сюрикенами, кунаи с кунаями (кунай Кирико — тоже кунай). */
    private static boolean same(net.minecraft.world.item.ItemStack held, net.minecraft.world.item.ItemStack s) {
        if (!(s.getItem() instanceof KunaiItem)) return false;
        return !(held.getItem() instanceof KunaiItem) || (held.getItem() instanceof ShurikenItem) == (s.getItem() instanceof ShurikenItem);
    }

    /**
     * Бросок веером — общий для любого метательного (сюрикен в каждом броске; кунай — когда для него решат, как включать): n штук из того,
     * что под рукой, расходятся по горизонтали на (n−1)·шаг градусов вокруг взгляда. Возвращает, сколько ушло; меньше двух — ничего не бросает.
     */
    public static int fan(ServerPlayer p, net.minecraft.world.item.ItemStack held, int n, float speed, float spread) {
        List<net.minecraft.world.item.ItemStack> pool = pool(p, held);
        n = Math.min(n, Math.min(pool.size(), FAN_MOST));
        if (n < 2) return n;
        order = 0;
        scatter(p, pool.subList(0, n), speed, spread, true);
        take(p, held, n);
        return n;
    }

    /**
     * Россыпь (0.9.1.6, автор: «не именно веером, а просто рандомно в поле зрения, вокруг противника»): вместо ровной дуги — случайно в эллипсе
     * вокруг прицела (SCATTER_YAW × SCATTER_PITCH градусов), а если под прицелом цель — в эллипсе вокруг неё (SCATTER_WIDE × SCATTER_TALL блоков,
     * так что вдали разброс уже). Первый (если exactFirst) — точно в прицел. У каждого скорость чуть своя, вылет — через 0…SCATTER_DELAY тиков.
     */
    public static final float SCATTER_YAW = 14f, SCATTER_PITCH = 7f;
    private static final float SCATTER_SPEED = 0.08f;
    public static final double SCATTER_WIDE = 1.6, SCATTER_TALL = 0.9;
    private static final int SCATTER_DELAY = 2;

    public static void scatter(ServerPlayer p, List<net.minecraft.world.item.ItemStack> stacks, float speed, float spread, boolean exactFirst) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity aim = underAim(p);
        Vec3 side = look.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(look).normalize();
        var r = p.getRandom();
        long now = p.serverLevel().getGameTime();
        for (int i = 0; i < stacks.size(); i++) {
            boolean exact = exactFirst && i == 0;
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble());
            double sx = exact ? 0 : Math.cos(a) * d, sy = exact ? 0 : Math.sin(a) * d;
            float sp = exact ? speed : speed * (1f + SCATTER_SPEED * (r.nextFloat() * 2f - 1f));
            Vec3 dir;
            if (aim != null) {
                Vec3 at = lead(p, aim, sp).add(side.scale(sx * SCATTER_WIDE)).add(0, sy * SCATTER_TALL, 0);
                dir = at.subtract(eye);
            } else {
                dir = Vec3.directionFromRotation(p.getXRot() - (float) (sy * SCATTER_PITCH), p.getYRot() + (float) (sx * SCATTER_YAW));
            }
            ThrownKunai k = new ThrownKunai(p.level(), p, stacks.get(i).copyWithCount(1));
            k.shoot(dir.x, dir.y, dir.z, sp, exact ? 0f : spread);
            Vec3 run = p.getKnownMovement();
            k.setDeltaMovement(k.getDeltaMovement().add(run.x, 0, run.z));
            k.syncLaunch();
            int wait = exact ? 0 : r.nextInt(SCATTER_DELAY + 1);
            if (wait == 0) p.level().addFreshEntity(k);
            else QUEUE.add(new Queued(k, p, eye, now + wait, null, Vec3.ZERO, sp));
        }
    }

    /** Кто сейчас прямо под прицелом (луч по хитбоксу с небольшим запасом), не дальше RANGE и на виду; нет — null. */
    public static LivingEntity underAim(ServerPlayer p) {
        return underAim(p, AIM_MARGIN);
    }

    /** Запас луча прицела по хитбоксу, градусы. */
    static final float AIM_MARGIN = 2f;

    public static LivingEntity underAim(ServerPlayer p, float marginDeg) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (var e : p.level().getEntities(p, p.getBoundingBox().expandTowards(look.scale(RANGE)).inflate(2), e -> lockCandidate(p, e))) {
            if (!(e instanceof LivingEntity l) || !l.isAlive()) continue;
            double dist = l.getBoundingBox().getCenter().distanceTo(eye);
            if (dist > RANGE || dist >= bestDist) continue;
            AABB box = l.getBoundingBox().inflate(Math.tan(Math.toRadians(marginDeg)) * dist);
            if (box.clip(eye, eye.add(look.scale(RANGE))).isEmpty() && !box.contains(eye)) continue;
            if (!lockable(p, l) || net.chakrajutsu.jutsu.WorldEffects.hidden(p, e)) continue;
            best = l;
            bestDist = dist;
        }
        return best;
    }

    /** То же, что underAim, глазами клиента (для прицела KunaiSight): ближняя живая цель на луче взгляда с запасом AIM_MARGIN. */
    public static LivingEntity aimedClient(Player p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (var e : p.level().getEntities(p, p.getBoundingBox().expandTowards(look.scale(RANGE)).inflate(2), e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
            LivingEntity l = (LivingEntity) e;
            double dist = l.getBoundingBox().getCenter().distanceTo(eye);
            if (dist > RANGE || dist >= bestDist) continue;
            AABB box = l.getBoundingBox().inflate(Math.tan(Math.toRadians(AIM_MARGIN)) * dist);
            if (box.clip(eye, eye.add(look.scale(RANGE))).isEmpty() && !box.contains(eye)) continue;
            best = l;
            bestDist = dist;
        }
        return best;
    }

    /** Сколько кунаев в хотбаре (для веера в руках и проверки броска; не больше FAN_MOST). */
    public static int inHotbar(Player p) {
        var held = p.getMainHandItem().getItem() instanceof KunaiItem ? p.getMainHandItem() : p.getOffhandItem();
        int n = 0;
        for (var s : stacks(p, held)) n += s.getCount();
        return Math.min(n, FAN_MOST);
    }

    private static void take(ServerPlayer p, net.minecraft.world.item.ItemStack held, int n) {
        for (var s : stacks(p, held)) {
            int k = Math.min(n, s.getCount());
            s.consume(k, p);
            n -= k;
            if (n <= 0) return;
        }
    }

    /** Куда целиться, чтобы кунай со скоростью speed встретил цель: с упреждением на её ход и с поправкой на падение. */
    private static Vec3 lead(ServerPlayer p, LivingEntity t, float speed) {
        Vec3 at = t.getBoundingBox().getCenter();
        double time = at.distanceTo(p.getEyePosition()) / speed;
        at = at.add(t.getDeltaMovement().multiply(1, 0, 1).scale(time));
        return at.add(0, 0.5 * ThrownKunai.GRAVITY * time * time, 0);
    }

    private static ThrownKunai shoot(ServerPlayer p, net.minecraft.world.item.ItemStack stack, Vec3 dir, float speed, float spread, boolean straight) {
        ThrownKunai k = new ThrownKunai(p.level(), p, stack.copyWithCount(1));
        k.shoot(dir.x, dir.y, dir.z, speed, spread);
        if (straight) k.setNoGravity(true);
        if (launchShift != Vec3.ZERO) k.setPos(k.position().add(launchShift));
        if (order == 0) p.level().addFreshEntity(k);
        else QUEUE.add(new Queued(k, p, p.getEyePosition(), p.serverLevel().getGameTime() + (long) order * STAGGER, null, Vec3.ZERO, speed));
        return k;
    }

    /** В цель, на которой свёлся; hit — точно, иначе рядом с ней. Вылетает не первым — прицелится заново, когда полетит. */
    private static void shootAt(ServerPlayer p, net.minecraft.world.item.ItemStack stack, LivingEntity t, boolean hit, float speed) {
        Vec3 off = hit ? Vec3.ZERO : new Vec3(p.getRandom().nextGaussian(), p.getRandom().nextGaussian() * 0.5, p.getRandom().nextGaussian()).normalize()
                .scale(Mth.lerp(p.getRandom().nextFloat(), MISS_LOW, MISS_HIGH));
        Vec3 dir = lead(p, t, speed).add(off).subtract(p.getEyePosition());
        if (order == 0) {
            shoot(p, stack, dir, speed, 0f, false);
            return;
        }
        ThrownKunai k = new ThrownKunai(p.level(), p, stack.copyWithCount(1));
        k.shoot(dir.x, dir.y, dir.z, speed, 0f);
        if (launchShift != Vec3.ZERO) k.setPos(k.position().add(launchShift));
        QUEUE.add(new Queued(k, p, p.getEyePosition(), p.serverLevel().getGameTime() + (long) order * STAGGER, t, off, speed));
    }

    /** Несколько кунаев за один бросок вылетают друг за другом, а не разом: столько тиков между соседними. */
    public static final int STAGGER = 2;
    /** Который по счёту кунай этого броска (0 — летит сразу). */
    private static int order;
    private record Queued(ThrownKunai k, ServerPlayer owner, Vec3 eye, long due, LivingEntity at, Vec3 off, float speed) {}
    private static final List<Queued> QUEUE = new ArrayList<>();

    /** Выпускает кунаи из очереди, когда подошёл их тик: из того места, где бросающий сейчас; летящий в цель — туда, где она теперь. */
    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (QUEUE.isEmpty()) return;
        var it = QUEUE.iterator();
        while (it.hasNext()) {
            Queued q = it.next();
            if (q.k().level().getGameTime() < q.due()) continue;
            it.remove();
            // Ушёл из мира — кунай всё равно летит (уже списан), но с того места, где был бросок.
            if (!q.owner().isRemoved() && q.owner().level() == q.k().level()) {
                q.k().setPos(q.k().position().add(q.owner().getEyePosition().subtract(q.eye())));
                if (q.at() != null && q.at().isAlive() && q.at().level() == q.k().level()) {
                    Vec3 dir = lead(q.owner(), q.at(), q.speed()).add(q.off()).subtract(q.owner().getEyePosition());
                    q.k().shoot(dir.x, dir.y, dir.z, q.speed(), 0f);
                }
            }
            q.k().level().addFreshEntity(q.k());
        }
    }

    /** Пара для рикошета: первый летит к точке и оттуда — к цели, второй встречает его там и отлетает в сторону. */
    private static void ThrownKunai_bounce(ServerPlayer p, net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ItemStack second, Vec3 at, LivingEntity t, float speed) {
        Vec3 eye = p.getEyePosition(), to = at.subtract(eye);
        Vec3 side = to.cross(new Vec3(0, 1, 0)).normalize().scale(0.35);
        ThrownKunai lead = shoot(p, stack, to, speed, 0f, true);
        ThrownKunai partner = shoot(p, second, at.subtract(eye.add(side)), speed, 0f, true);
        partner.setPos(partner.position().add(side));
        // Второй летит так же быстро, как первый (заряд руки достаётся первому).
        partner.setDeltaMovement(at.subtract(partner.position()).normalize().scale(lead.getDeltaMovement().length()));
        lead.bounce(at, t, partner);
    }

    /** Точка, видная и бросающему, и цели: ближайшая по сумме путей. null — такой нет. */
    private static Vec3 bounce(ServerPlayer p, LivingEntity t) {
        Vec3 eye = p.getEyePosition(), aim = t.getBoundingBox().getCenter();
        Vec3 best = null;
        double shortest = Double.MAX_VALUE;
        for (int r : BOUNCE_R) {
            for (int a = 0; a < 16; a++) {
                double ang = Math.PI * 2 * a / 16;
                for (double up : BOUNCE_UP) {
                    Vec3 at = aim.add(Math.cos(ang) * r, up, Math.sin(ang) * r);
                    double way = eye.distanceTo(at) + at.distanceTo(aim);
                    if (way >= shortest || !p.level().getBlockState(net.minecraft.core.BlockPos.containing(at)).isAir()) continue;
                    if (!open(p, eye, at) || !open(p, at, aim)) continue;
                    shortest = way;
                    best = at;
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    private static boolean open(ServerPlayer p, Vec3 from, Vec3 to) {
        return p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    // ------------------------------------------------------------------ бросок Итачи в прыжке (0.9.1.7)

    /*
     * Автор 26.12: «ты подпрыгиваешь, и бросаешь поочереди, сначала в тех что перед тобой, а потом по сторонам и сзади». Как устроено
     * (подробно для аниматора — itachi-throw-spec.md):
     * - Переворот вниз головой начинается сам, как только игрок в воздухе, в стойке с кунаем и с годной сведённой меткой (FLIP).
     * - ЛКМ в этот миг — план волн: цели делятся по направлению от взгляда — впереди (до 45°), справа, слева (45–135°), сзади. Первая волна
     *   не раньше FLIP_READY от начала переворота и не раньше 2 тиков после ЛКМ, дальше через kunaiWaveGap. Весь план уходит клиентам сразу (START).
     * - Направление каждого куная считается в миг вылета; угол волны сдвинулся больше FIX_DEG — поправка (FIX). Кунай вылетает со стороны угла.
     * - Падение замедлено (клиент) от переворота до последней волны + CROUCH, не дольше SLOW_MOST; волны, что туда не влезли, сжимаются к концу.
     * - Приземлился — остаток волн сразу. Урон, смерть, обморок — обрыв (END), недоброшенные кунаи остаются у игрока.
     * - Сзади в прыжке достают все, кто сводит; за стеной — рикошет парой у Санина, у остальных — если стены в этот миг нет.
     *   Санин вдобавок бьёт по всем вокруг, чью чакру видит (как раньше), — после сведённых.
     */
    public static final int FLIP_READY = 10, FIRST_AFTER_CLICK = 2, CROUCH = 9, SLOW_MOST = 36;
    private static final double FIX_DEG = 20;

    private static final class Waves {
        final List<List<Integer>> waves = new ArrayList<>();
        final List<Long> due = new ArrayList<>();
        final List<Integer> yaw = new ArrayList<>();
        final ItemStack held;
        final float speed;
        int next;
        boolean landed;

        Waves(ItemStack held, float speed) {
            this.held = held;
            this.speed = speed;
        }
    }

    private static final Map<java.util.UUID, Waves> WAVES = new java.util.HashMap<>();
    /** Когда начался переворот (игровой тик), пока он идёт. */
    private static final Map<java.util.UUID, Long> FLIP = new java.util.HashMap<>();

    public static boolean throwingWaves(ServerPlayer p) {
        return WAVES.containsKey(p.getUUID());
    }

    /** Переворот готов начаться: в воздухе, в стойке с кунаем, есть годная сведённая метка. */
    private static boolean flipReady(ServerPlayer p) {
        if (net.chakrajutsu.chakra.WallState.stands(p) || p.isInWater() || !p.isUsingItem() || !(p.getUseItem().getItem() instanceof KunaiItem) || p.getUseItem().getItem() instanceof ShurikenItem) return false;
        for (var e : p.getData(ModAttachments.CAST).locks.entrySet())
            if (e.getValue() >= LOCK_MIN && p.level().getEntity(e.getKey()) instanceof LivingEntity t && t.isAlive() && reachable(p, t, true)) return true;
        return false;
    }

    /** Угол цели относительно тела, градусы −180…180 (плюс — вправо: рысканье в Minecraft растёт по часовой). */
    private static int bodyYaw(ServerPlayer p, Vec3 at) {
        Vec3 to = at.subtract(p.getEyePosition());
        return (int) Math.round(Mth.wrapDegrees(Math.toDegrees(Math.atan2(-to.x, to.z)) - p.yBodyRot));
    }

    private static int waveYaw(ServerPlayer p, List<Integer> ids) {
        double sx = 0, sz = 0;
        for (int id : ids) if (p.level().getEntity(id) instanceof LivingEntity t) {
            double a = Math.toRadians(bodyYaw(p, t.getBoundingBox().getCenter()));
            sx += Math.cos(a);
            sz += Math.sin(a);
        }
        return (int) Math.round(Math.toDegrees(Math.atan2(sz, sx)));
    }

    /** ЛКМ в воздухе со сведёнными целями: составить план волн. true — бросок взяли волны. */
    public static boolean startWaves(ServerPlayer p, ItemStack held, float speed) {
        CastState st = p.getData(ModAttachments.CAST);
        float shuriken = p.getData(ModAttachments.CHAKRA).shuriken();
        if (chance(shuriken) <= 0f || held.getItem() instanceof ShurikenItem || WAVES.containsKey(p.getUUID())) return false;
        List<LivingEntity> targets = new ArrayList<>();
        List<Map.Entry<Integer, Float>> locks = new ArrayList<>(st.locks.entrySet());
        locks.sort(Map.Entry.<Integer, Float>comparingByValue(Comparator.reverseOrder()));
        for (var e : locks) if (e.getValue() >= LOCK_MIN && p.level().getEntity(e.getKey()) instanceof LivingEntity t && t.isAlive() && reachable(p, t, true)) targets.add(t);
        if (targets.isEmpty()) return false;
        boolean sannin = KunaiThrow.styleMost(shuriken) >= 2;
        if (sannin) for (Player t : p.serverLevel().players()) { // как раньше: Санин в прыжке — и по всем вокруг, чью чакру видит
            if (t == p || targets.contains(t) || !t.isAlive() || t.isSpectator() || !Targeting.valid(p, t) || !Targeting.sees(p, t) || !senses(p, t)) continue;
            if (t.distanceTo(p) <= RANGE) targets.add(t);
        }
        List<List<LivingEntity>> sides = new ArrayList<>(List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
        for (LivingEntity t : targets) {
            int ang = bodyYaw(p, t.getBoundingBox().getCenter()) + (int) Mth.wrapDegrees(p.yBodyRot - p.getYHeadRot()); // от взгляда, а не от тела
            ang = (int) Mth.wrapDegrees(ang);
            sides.get(Math.abs(ang) <= 45 ? 0 : Math.abs(ang) >= 135 ? 3 : ang > 0 ? 1 : 2).add(t); // 1 — справа, 2 — слева
        }
        List<List<LivingEntity>> order = new ArrayList<>();
        for (var s : sides) if (!s.isEmpty()) order.add(s);
        if (net.chakrajutsu.chakra.ServerConfig.kunaiWaveRandom()) java.util.Collections.shuffle(order, new java.util.Random(p.getRandom().nextLong()));
        if (order.size() == 1 && order.get(0).size() > 3) { // все в одной стороне — две волны
            var all = order.remove(0);
            order.add(new ArrayList<>(all.subList(0, all.size() / 2)));
            order.add(new ArrayList<>(all.subList(all.size() / 2, all.size())));
        }
        long now = p.serverLevel().getGameTime();
        long flip = FLIP.computeIfAbsent(p.getUUID(), u -> now);
        long first = Math.max(flip + FLIP_READY, now + FIRST_AFTER_CLICK), last = flip + SLOW_MOST - CROUCH;
        int gap = net.chakrajutsu.chakra.ServerConfig.kunaiWaveGap();
        Waves w = new Waves(held, speed);
        it.unimi.dsi.fastutil.ints.IntArrayList data = new it.unimi.dsi.fastutil.ints.IntArrayList();
        data.add(gap);
        data.add(order.size());
        for (int i = 0; i < order.size(); i++) {
            List<Integer> ids = order.get(i).stream().map(LivingEntity::getId).toList();
            long due = Math.min(first + (long) i * gap, Math.max(first, last)); // не влезли в замедление — сжимаются к концу
            w.waves.add(ids);
            w.due.add(due);
            w.yaw.add(waveYaw(p, ids));
            data.add(i);
            data.add(w.yaw.get(i));
            data.add(ids.size());
            data.add((int) (due - now)); // через сколько тиков от этого сообщения
        }
        WAVES.put(p.getUUID(), w);
        st.locks.clear();
        send(p, st);
        anim(p, net.chakrajutsu.network.KunaiWavePayload.START, data);
        return true;
    }

    private static void anim(ServerPlayer p, int kind, it.unimi.dsi.fastutil.ints.IntArrayList data) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new net.chakrajutsu.network.KunaiWavePayload(p.getId(), kind, data));
    }

    private static void anim(ServerPlayer p, int kind, int... data) {
        anim(p, kind, new it.unimi.dsi.fastutil.ints.IntArrayList(data));
    }

    /** Откуда вылетает кунай этой волны: со стороны её угла (shoot добавляет к точке у глаз). */
    private static Vec3 launchShift = Vec3.ZERO;

    /** Одна волна: по кунаю в каждую цель (за стеной у Санина — парой рикошетом), направление — в миг вылета. */
    private static void wave(ServerPlayer p, Waves w, int index) {
        List<ItemStack> pool = pool(p, w.held);
        float chance = chance(p.getData(ModAttachments.CHAKRA).shuriken());
        boolean sannin = KunaiThrow.styleMost(p.getData(ModAttachments.CHAKRA).shuriken()) >= 2;
        int yaw = waveYaw(p, w.waves.get(index));
        double side = Math.toRadians(p.yBodyRot + 90 * Math.signum(yaw)); // рука той стороны, куда волна
        launchShift = yaw == 0 ? Vec3.ZERO : new Vec3(-Math.sin(side), 0, Math.cos(side)).scale(0.3);
        int thrown = 0, k = 0;
        for (int id : w.waves.get(index)) {
            if (!(p.level().getEntity(id) instanceof LivingEntity t) || !t.isAlive()) continue;
            order = k++ % 2; // внутри взмаха — через 0–1 шаг
            if (Targeting.sees(p, t)) {
                if (thrown >= pool.size()) break;
                shootAt(p, pool.get(thrown++), t, p.getRandom().nextFloat() < chance, w.speed);
            } else if (sannin && thrown + 2 <= pool.size()) {
                Vec3 at = bounce(p, t);
                if (at == null) continue;
                ThrownKunai_bounce(p, pool.get(thrown), pool.get(thrown + 1), at, t, w.speed);
                thrown += 2;
            } // ниже Санина за стеной — не бросает и не тратит
        }
        order = 0;
        launchShift = Vec3.ZERO;
        if (thrown > 0) {
            take(p, w.held, thrown);
            p.level().playSound(null, p, net.minecraft.sounds.SoundEvents.TRIDENT_THROW.value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.5f);
        }
        anim(p, net.chakrajutsu.network.KunaiWavePayload.WAVE, index, yaw, thrown);
    }

    @SubscribeEvent
    public static void onWaveTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        long now = p.serverLevel().getGameTime();
        Waves w = WAVES.get(p.getUUID());
        if (w == null) { // переворот: сам, пока в воздухе, в стойке и со сведённой меткой
            boolean ready = flipReady(p);
            if (ready && !FLIP.containsKey(p.getUUID())) {
                FLIP.put(p.getUUID(), now);
                anim(p, net.chakrajutsu.network.KunaiWavePayload.FLIP);
            } else if (!ready && FLIP.remove(p.getUUID()) != null) anim(p, net.chakrajutsu.network.KunaiWavePayload.END, 0);
            return;
        }
        CastState st = p.getData(ModAttachments.CAST);
        if (!p.isAlive() || st.faint || inHotbar(p) == 0) {
            stopWaves(p, true);
            return;
        }
        boolean landed = net.chakrajutsu.chakra.WallState.stands(p) || p.isInWater();
        if (landed && !w.landed) { w.landed = true; anim(p, net.chakrajutsu.network.KunaiWavePayload.LAND); }
        while (w.next < w.waves.size() && (w.landed || now >= w.due.get(w.next))) {
            int i = w.next;
            if (!w.landed && i + 1 < w.waves.size()) { // угол следующей волны уехал — поправка
                int yaw = waveYaw(p, w.waves.get(i + 1));
                if (Math.abs(Mth.wrapDegrees(yaw - w.yaw.get(i + 1))) > FIX_DEG) {
                    w.yaw.set(i + 1, yaw);
                    anim(p, net.chakrajutsu.network.KunaiWavePayload.FIX, i + 1, yaw);
                }
            }
            wave(p, w, w.next++);
        }
        if (w.next >= w.waves.size()) stopWaves(p, false);
    }

    /** Волны кончились или оборвались (broken): клиенту — конец, замедление падения снимается после приседа. */
    public static void stopWaves(ServerPlayer p, boolean broken) {
        FLIP.remove(p.getUUID());
        if (WAVES.remove(p.getUUID()) == null) return;
        anim(p, net.chakrajutsu.network.KunaiWavePayload.END, broken ? 1 : 0);
    }

    @SubscribeEvent
    public static void onWaveHurt(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getNewDamage() > 0) stopWaves(p, true);
    }

    @SubscribeEvent
    public static void onWaveLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        WAVES.remove(event.getEntity().getUUID());
        FLIP.remove(event.getEntity().getUUID());
    }
    // ------------------------------------------------------------------ пачка на зажатую ЛКМ (0.9.1.7)

    /**
     * Пачка (автор 26.12: «зажал ЛКМ — набираешь пачку», «в этом окне… показывало точно куда полетят твои кунаи»). Пока ЛКМ зажата в стойке,
     * клиент говорит, сколько кунаев между пальцами; сервер на каждый новый сразу выбирает его смещение от взгляда и скорость и шлёт хозяину.
     * Бросок берёт ровно эти числа, без новой случайности: точки у клиента — туда, куда кунаи правда прилетят, если цель стоит.
     */
    private static final class Pack {
        final List<float[]> offs = new ArrayList<>();
        float speed;
    }

    private static final Map<java.util.UUID, Pack> PACKS = new java.util.HashMap<>();

    /** Сколько кунаев можно держать пачкой: по рангу (ShurikenItem.fan), не больше FAN_MOST и не больше, чем под рукой. */
    public static int packMost(Player p, float shuriken) {
        return Math.min(ShurikenItem.fan(shuriken), inHotbar(p));
    }

    /** Клиент: между пальцами want кунаев (0 — отмена). */
    public static void gather(ServerPlayer p, int want) {
        ItemStack held = p.getOffhandItem().getItem() instanceof KunaiItem ? p.getOffhandItem() : p.getMainHandItem();
        if (want < 2 || !(held.getItem() instanceof KunaiItem) || held.getItem() instanceof ShurikenItem || !Mobility.kunaiStance(p)) {
            if (PACKS.remove(p.getUUID()) != null) PacketDistributor.sendToPlayer(p, new net.chakrajutsu.network.KunaiPackPayload(0, 0f, new float[0]));
            return;
        }
        var chakra = p.getData(ModAttachments.CHAKRA);
        int most = packMost(p, chakra.shuriken());
        Pack pack = PACKS.computeIfAbsent(p.getUUID(), u -> new Pack());
        pack.speed = ((KunaiItem) held.getItem()).throwSpeed() * net.chakrajutsu.chakra.Access.throwSpeed(chakra.shuriken())
                * net.chakrajutsu.jutsu.StanceEffects.throwBoost(p, true);
        float spreadDeg = KunaiItem.THROW_SPREAD * net.chakrajutsu.chakra.Access.throwSpread(chakra.shuriken()) * VANILLA_DEG;
        var r = p.getRandom();
        while (pack.offs.size() < Math.min(want, most)) {
            if (pack.offs.isEmpty()) { pack.offs.add(new float[]{0f, 0f, 1f}); continue; } // первый — точно в прицел
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble());
            pack.offs.add(new float[]{(float) (Math.cos(a) * d * SCATTER_YAW + r.nextGaussian() * spreadDeg),
                    (float) (Math.sin(a) * d * SCATTER_PITCH + r.nextGaussian() * spreadDeg), 1f + SCATTER_SPEED * (r.nextFloat() * 2f - 1f)});
        }
        while (pack.offs.size() > Math.max(2, Math.min(want, most))) pack.offs.remove(pack.offs.size() - 1);
        float[] flat = new float[pack.offs.size() * 3];
        for (int i = 0; i < pack.offs.size(); i++) System.arraycopy(pack.offs.get(i), 0, flat, i * 3, 3);
        PacketDistributor.sendToPlayer(p, new net.chakrajutsu.network.KunaiPackPayload(pack.offs.size(), pack.speed, flat));
    }

    /** Ванильная неточность (Projectile.shoot): гауссово отклонение 0,0172275·inaccuracy по каждой оси, в градусах — примерно столько на единицу. */
    static final float VANILLA_DEG = (float) Math.toDegrees(0.0172275);

    /** Набранная пачка этого игрока (сколько кунаев); 0 — нет. */
    public static int packed(ServerPlayer p) {
        Pack pack = PACKS.get(p.getUUID());
        return pack == null ? 0 : pack.offs.size();
    }

    public static void dropPack(ServerPlayer p) {
        PACKS.remove(p.getUUID());
    }

    /** Смещение i-го куная набранной пачки (для автотестов): рысканье, тангаж, множитель скорости; и скорость. */
    public static float[] packOffset(ServerPlayer p, int i) {
        Pack pack = PACKS.get(p.getUUID());
        return pack == null || i >= pack.offs.size() ? null : new float[]{pack.offs.get(i)[0], pack.offs.get(i)[1], pack.offs.get(i)[2], pack.speed};
    }

    /** Бросок набранной пачки: все кунаи разом, каждый по своему смещению от взгляда в этот миг. Сколько ушло; меньше двух — ничего. */
    static int throwPack(ServerPlayer p, ItemStack held) {
        Pack pack = PACKS.remove(p.getUUID());
        if (pack == null) return 0;
        List<ItemStack> pool = pool(p, held);
        int n = Math.min(pack.offs.size(), pool.size());
        if (n < 2) return 0;
        Vec3 run = p.getKnownMovement();
        for (int i = 0; i < n; i++) {
            float[] o = pack.offs.get(i);
            Vec3 dir = Vec3.directionFromRotation(p.getXRot() - o[1], p.getYRot() + o[0]);
            ThrownKunai k = new ThrownKunai(p.level(), p, pool.get(i).copyWithCount(1));
            k.shoot(dir.x, dir.y, dir.z, pack.speed * o[2], 0f);
            k.setDeltaMovement(k.getDeltaMovement().add(run.x, 0, run.z));
            k.syncLaunch();
            p.level().addFreshEntity(k);
        }
        take(p, held, n);
        return n;
    }

    /**
     * Куда прилетит кунай (тот же полёт, что у AbstractArrow: шаг, сопротивление 0,99, падение): из глаза (вылет на 0,1 ниже), направление dir,
     * скорость speed, ход бросающего run (по горизонтали). До первого блока или существа (кроме self), не дольше 120 тиков. Клиент и сервер считают одинаково.
     */
    public static Vec3 predict(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity self, Vec3 eye, Vec3 dir, double speed, Vec3 run, double gravity) {
        Vec3 pos = eye.subtract(0, 0.1, 0), v = dir.normalize().scale(speed).add(run.x, 0, run.z);
        for (int t = 0; t < 120; t++) {
            Vec3 next = pos.add(v);
            var hit = level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self));
            Vec3 end = hit.getType() == HitResult.Type.MISS ? next : hit.getLocation();
            Vec3 best = null;
            double bestD = Double.MAX_VALUE;
            for (var e : level.getEntities(self, new AABB(pos, end).inflate(1), e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e.isPickable())) {
                var c = e.getBoundingBox().inflate(0.3).clip(pos, end);
                if (c.isPresent() && c.get().distanceToSqr(pos) < bestD) { bestD = c.get().distanceToSqr(pos); best = c.get(); }
            }
            if (best != null) return best;
            if (hit.getType() != HitResult.Type.MISS) return end;
            pos = next;
            v = v.scale(0.99).subtract(0, gravity, 0);
        }
        return pos;
    }

    @SubscribeEvent
    public static void onLogoutPack(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        PACKS.remove(event.getEntity().getUUID());
    }

    private KunaiVolley() {}
}
