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
 * С Джонина в сюрикендзюцу, пока держит стойку с кунаем, прицел понемногу сводится на ближайшего к перекрестью, а с Shift — на всех, кто перед ним (у каждой цели — красная
 * рамка, сама цель чует красные штрихи оттуда, откуда в неё целятся). Бросок пускает по кунаю в каждую цель, пока кунаи в руке есть.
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
    private static final float CONE = 30f, LOCK_TICKS = 40f, DROP_TICKS = 15f, LOCK_MIN = 0.25f;
    private static final int MOST = 5;
    /** Промах уводит кунай от цели на столько блоков. */
    private static final double MISS_LOW = 0.9, MISS_HIGH = 2.4;
    /** Веер Санина: сколько кунаев и как широко (градусы). */
    private static final int FAN = 4;
    private static final float FAN_WIDTH = 34f;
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
        if (st.airThrows > 0 && (p.onGround() || p.isInWater()) && st.throwAt == 0) st.airThrows = 0;
        // С Джонина стойка сама сводит прицел на одного — ближайшего к перекрестью. Shift нужен только для нескольких целей.
        float shuriken = p.getData(ModAttachments.CHAKRA).shuriken();
        boolean stance = Mobility.kunaiStance(p), aiming = stance && chance(shuriken) > 0f;
        if (stance && p.tickCount % 6 == 3) watch(p, st);
        // Куная в руках нет (сменил слот, выронил) — прицел пропадает сразу. Замах броска уже идёт — не трогает.
        if (!stance && st.throwAt == 0 && !(p.getMainHandItem().getItem() instanceof KunaiItem) && !(p.getOffhandItem().getItem() instanceof KunaiItem)) st.locks.clear();
        if (!aiming && st.locks.isEmpty()) {
            if (st.locksSent != 0) send(p, st); // рамки у клиента не должны пережить сам прицел
            return;
        }
        // Цель ушла в туман, а в глазах чакры нет: рамка пропадает сразу, а не догорает.
        st.locks.keySet().removeIf(id -> p.level().getEntity(id) instanceof LivingEntity e && net.chakrajutsu.jutsu.WorldEffects.hidden(p, e));
        List<LivingEntity> cone = aiming ? inCone(p) : List.of();
        // Несколько целей — только с зажатым Shift (у всех, и у Санина). Без Shift сводится одна — ближайшая к прицелу,
        // а прицел, сведённый раньше на других, сразу пропадает.
        if (aiming && !p.isShiftKeyDown()) {
            Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
            LivingEntity best = cone.stream().max(java.util.Comparator.comparingDouble(
                    (LivingEntity e) -> e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look))).orElse(null);
            cone = best == null ? List.of() : List.of(best);
            int keep = best == null ? -1 : best.getId();
            st.locks.keySet().removeIf(id -> id != keep);
        } else if (!aiming && !p.isShiftKeyDown()) only(st); // отпустил Shift или стойку: догорает один прицел, а не все
        List<LivingEntity> seen = cone;
        for (LivingEntity e : seen) st.locks.merge(e.getId(), 1f / LOCK_TICKS, (a, b) -> Math.min(1f, a + b));
        st.locks.replaceAll((id, v) -> seen.stream().anyMatch(e -> e.getId() == id) ? v : v - 1f / DROP_TICKS);
        st.locks.values().removeIf(v -> v <= 0f);
        while (st.locks.size() > MOST) st.locks.remove(st.locks.entrySet().stream().min(Map.Entry.comparingByValue()).get().getKey());
        if (p.tickCount % 2 == 0 || st.locks.size() != st.locksSent) send(p, st);
        if (p.tickCount % 6 == 0) for (var e : st.locks.entrySet()) {
            if (p.level().getEntity(e.getKey()) instanceof ServerPlayer target && e.getValue() >= LOCK_MIN && target.distanceTo(p) <= feel(target)) {
                Vec3 me = p.position().subtract(target.position());
                PacketDistributor.sendToPlayer(target, new KunaiSensePayload((float) Math.toDegrees(Math.atan2(me.x, -me.z)), 0.25f + 0.4f * e.getValue(),
                        Clans.same(p, target)));
            }
        }
    }

    /** Оставляет одну цель — ту, на которой прицел свёлся сильнее. */
    private static void only(CastState st) {
        if (st.locks.size() < 2) return;
        int keep = st.locks.entrySet().stream().max(Map.Entry.comparingByValue()).get().getKey();
        st.locks.keySet().removeIf(id -> id != keep);
    }

    /** Насколько близко к прицелу (1 — ровно в нём). */
    private static double facing(ServerPlayer p, LivingEntity t) {
        return t.getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize().dot(p.getLookAngle());
    }

    private static void send(ServerPlayer p, CastState st) {
        int[] ids = new int[st.locks.size()];
        float[] v = new float[ids.length];
        int i = 0;
        for (var e : st.locks.entrySet()) {
            ids[i] = e.getKey();
            v[i++] = e.getValue();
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
        for (var e : p.level().getEntities(p, p.getBoundingBox().inflate(aimRange(p)), e -> Targeting.valid(p, e))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > aimRange(p) || to.normalize().dot(look) < cos || !Targeting.sees(p, (LivingEntity) e)
                    || net.chakrajutsu.jutsu.WorldEffects.hidden(p, e)) continue;
            out.add((LivingEntity) e);
        }
        return out;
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
        boolean air = st0.throwAir || !p.onGround();
        if (air && chance > 0f) { // в прыжке кунаи делятся на несколько бросков
            int rest = Math.max(1, airThrows(shuriken) - st0.airThrows);
            st0.airThrows++;
            int budget = (pool.size() + rest - 1) / rest;
            if (pool.size() > budget) pool = new ArrayList<>(pool.subList(0, budget));
        }
        if (chance <= 0f || pool.size() < 2 && p.getData(ModAttachments.CAST).locks.isEmpty()) return false;
        CastState st = p.getData(ModAttachments.CAST);
        ServerLevel level = p.serverLevel();
        int left = pool.size(), thrown = 0;
        boolean sannin = KunaiThrow.styleMost(shuriken) >= 2, around = sannin && air, behind = false;
        java.util.Set<Integer> aimed = new java.util.HashSet<>();
        // Без Shift бросок целится только в одного: в того, на ком сведён прицел, а нет такого — в ближайшего к прицелу.
        boolean several = p.isShiftKeyDown();
        if (!several) only(st);
        boolean locked = !several && st.locks.entrySet().stream().anyMatch(e -> e.getValue() >= LOCK_MIN && level.getEntity(e.getKey()) instanceof LivingEntity t && t.isAlive());
        List<ServerPlayer> near = new ArrayList<>(level.players());
        near.sort(Comparator.comparingDouble((ServerPlayer t) -> t == p ? 2 : -facing(p, t)));
        // Рикошет: в каждого, чью чакру видно за стеной (впереди), уходит пара.
        if (sannin && !locked) {
            for (Player t : near) {
                if (!several && !aimed.isEmpty()) break;
                if (left < 2 || t == p || !t.isAlive() || t.isSpectator() || !Targeting.valid(p, t) || Targeting.sees(p, t) || !senses(p, t)) continue;
                Vec3 to = t.getBoundingBox().getCenter().subtract(p.getEyePosition());
                if (to.length() > RANGE || !(around && several) && to.normalize().dot(p.getLookAngle()) < Math.cos(Math.toRadians(75))) continue;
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
            if (!several && !aimed.isEmpty()) break;
            if (left < 1 || e.getValue() < LOCK_MIN || !(level.getEntity(e.getKey()) instanceof LivingEntity t) || !t.isAlive()) continue;
            boolean hit = p.getRandom().nextFloat() < chance * e.getValue();
            Vec3 aim = lead(p, t, speed);
            if (!hit && !several) { // один под прицелом, но не повезло: обычный бросок по взгляду, не хуже, чем без сведения
                shoot(p, pool.get(thrown), p.getLookAngle(), speed, spread, false);
                order++;
                aimed.add(t.getId());
                left--;
                thrown++;
                continue;
            }
            if (!hit) {
                Vec3 side = new Vec3(p.getRandom().nextGaussian(), p.getRandom().nextGaussian() * 0.5, p.getRandom().nextGaussian()).normalize();
                aim = aim.add(side.scale(Mth.lerp(p.getRandom().nextFloat(), MISS_LOW, MISS_HIGH)));
            }
            shoot(p, pool.get(thrown), aim.subtract(p.getEyePosition()), speed, 0f, false);
            order++;
            aimed.add(t.getId());
            left--;
            thrown++;
        }
        // Санин в прыжке бьёт и по всем вокруг, чью чакру видит, — и за спину, рукой из-за спины.
        if (around) {
            for (Player t : near) {
                if (!several && (!aimed.isEmpty() || t != p && facing(p, t) < Math.cos(Math.toRadians(CONE)))) break;
                if (left < 1 || t == p || aimed.contains(t.getId()) || !t.isAlive() || t.isSpectator() || !Targeting.valid(p, t) || !Targeting.sees(p, t) || !senses(p, t)) continue;
                Vec3 to = t.getBoundingBox().getCenter().subtract(p.getEyePosition());
                if (to.length() > RANGE) continue;
                Vec3 aim = lead(p, t, speed);
                if (p.getRandom().nextFloat() >= chance) {
                    Vec3 side = new Vec3(p.getRandom().nextGaussian(), p.getRandom().nextGaussian() * 0.5, p.getRandom().nextGaussian()).normalize();
                    aim = aim.add(side.scale(Mth.lerp(p.getRandom().nextFloat(), MISS_LOW, MISS_HIGH)));
                }
                shoot(p, pool.get(thrown), aim.subtract(p.getEyePosition()), speed, 0f, false);
                order++;
                aimed.add(t.getId());
                behind |= to.normalize().dot(p.getLookAngle()) < 0;
                left--;
                thrown++;
            }
        }
        // Веер: Санин в воздухе выпускает все оставшиеся кунаи из пальцев.
        if (around && (thrown > 0 ? left > 0 : left >= 2)) {
            int n = left;
            for (int i = 0; i < n; i++) {
                float yaw = p.getYRot() + FAN_WIDTH * ((i + 0.5f) / n - 0.5f);
                shoot(p, pool.get(thrown + i), Vec3.directionFromRotation(p.getXRot() + 4f * (i % 2), yaw), speed, spread, false);
                order++;
            }
            thrown += n;
        }
        if (thrown == 0) return false;
        if (behind) PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new net.chakrajutsu.network.KunaiThrowPayload(p.getId(), KunaiThrow.BEHIND));
        st.locks.clear();
        send(p, st);
        take(p, held, thrown);
        return true;
    }

    /** Сколько кунаев Санин держит веером: все из хотбара, но не больше этого. */
    public static final int FAN_MOST = 8;

    /** Кунаи в хотбаре (сначала тот, что в руке) по одному: какие полетят, если бросать все. */
    private static List<net.minecraft.world.item.ItemStack> pool(ServerPlayer p, net.minecraft.world.item.ItemStack held) {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        for (var s : stacks(p, held)) for (int i = 0; i < s.getCount() && out.size() < FAN_MOST; i++) out.add(s.copyWithCount(1));
        return out;
    }

    private static List<net.minecraft.world.item.ItemStack> stacks(Player p, net.minecraft.world.item.ItemStack held) {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        if (held.getItem() instanceof KunaiItem) out.add(held);
        for (int i = 0; i < 9; i++) {
            var s = p.getInventory().getItem(i);
            if (s.getItem() instanceof KunaiItem && s != held) out.add(s);
        }
        return out;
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
        if (order == 0) p.level().addFreshEntity(k);
        else QUEUE.add(new Queued(k, p, p.getEyePosition(), p.serverLevel().getGameTime() + (long) order * STAGGER));
        return k;
    }

    /** Несколько кунаев за один бросок вылетают друг за другом, а не разом: столько тиков между соседними. */
    public static final int STAGGER = 2;
    /** Который по счёту кунай этого броска (0 — летит сразу). */
    private static int order;
    private record Queued(ThrownKunai k, ServerPlayer owner, Vec3 eye, long due) {}
    private static final List<Queued> QUEUE = new ArrayList<>();

    /** Выпускает кунаи из очереди, когда подошёл их тик: из того места, где бросающий сейчас (направление прежнее). */
    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (QUEUE.isEmpty()) return;
        var it = QUEUE.iterator();
        while (it.hasNext()) {
            Queued q = it.next();
            if (q.k().level().getGameTime() < q.due()) continue;
            it.remove();
            // Ушёл из мира — кунай всё равно летит (уже списан), но с того места, где был бросок.
            if (!q.owner().isRemoved() && q.owner().level() == q.k().level())
                q.k().setPos(q.k().position().add(q.owner().getEyePosition().subtract(q.eye())));
            q.k().level().addFreshEntity(q.k());
        }
    }

    /** Пара для рикошета: первый летит к точке и оттуда — к цели, второй встречает его там и отлетает в сторону. */
    private static void ThrownKunai_bounce(ServerPlayer p, net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ItemStack second, Vec3 at, Player t, float speed) {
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
    private static Vec3 bounce(ServerPlayer p, Player t) {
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

    private KunaiVolley() {}
}