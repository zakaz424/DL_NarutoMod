package net.chakrajutsu.jutsu;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.network.SoloSealFxPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Одиночная печать по ЛКМ (0.9.1.5, хозяин 25.12: «сейчас вообще нет соло печати через лкм… это просто показывает прошлую стойку»).
 * ЛКМ по печати в колесе, зажал: колесо закрывается, рука складывает эту печать и держит, пока держишь ЛКМ (бегать можно, чакру удержание
 * не тратит, другие видят печать, кроме уровня Бога шиноби). Отпустил — эффект печати, потом её откат. В тайдзюцу не работает.
 * Цена и эффекты фиксированные (по принципу хозяина: заметно новичку, слабо мастеру), с освоением печати короче только откат.
 * Все числа — в настройках мира (ServerConfig, раздел soloSeals). Навыки — таблица, принятая 25.12.
 */
@EventBusSubscriber(modid = net.chakrajutsu.ChakraJutsuMod.MODID)
public final class SoloSeals {
    /** Меньше столько держал — печать не успела сложиться, ничего не будет. */
    public static final long FOLD_MS = 200;

    /** Что сейчас действует у игрока (по времени мира, тики). Не сохраняется: перезашёл — эффекты кончились. */
    static final class Active {
        final long[] until = new long[HandSeal.values().length];
        final long[] ready = new long[HandSeal.values().length];
        boolean snakeExtra;
        double ramX, ramZ;
        long oxKnockAt = -10;
        boolean ratSilenced, wasSilent;
        double oxX, oxY, oxZ;
        /** Таран Кабана: кого отбросил, куда, до какого тика следить за ударом о стену, где он был тиком раньше. */
        int boarTarget = -1;
        long boarWatch;
        double boarDirX, boarDirZ, boarLastX, boarLastZ;
        /** D (0.9.1.9): до какого тика ждёт усиление одиночного Тигра (оно же пускает Генина на одну технику ранга C); какую технику уже пустило и до какого тика. */
        long tigerRankUntil;
        net.chakrajutsu.jutsu.Jutsu tigerLifted;
        long tigerLiftedUntil;
    }

    /** Ранг техники, до которого поднимает одиночный Тигр (C). */
    public static final int TIGER_LIFT_RANK = 3;
    /** Сколько тиков после складывания пущенная техника может вливаться и сформироваться. */
    static final long TIGER_LIFT_HOLD = 600;

    /**
     * Одиночный Тигр перед техникой: Генин по контролю (ниже Чунина) с открытой стихией этой техники складывает одну технику ранга C.
     * Цена и осечка обычные; усиление тратится. Ранг B и выше, Академия и закрытая стихия — нет. Без исключений для геномов.
     */
    public static boolean tigerLifts(ServerPlayer p, net.chakrajutsu.jutsu.Jutsu j) {
        Active a = ACTIVE.get(p.getUUID());
        long now = p.level().getGameTime();
        if (a == null || now >= a.tigerRankUntil || j.rank() != TIGER_LIFT_RANK) return false;
        if (p.getData(ModAttachments.CHAKRA).controlNow() + 1e-6f < net.chakrajutsu.chakra.Rank.controlMark(net.chakrajutsu.chakra.Rank.GENIN)) return false;
        var n = j.nature();
        if (n != net.chakrajutsu.chakra.Nature.NONE && !net.chakrajutsu.chakra.Nature.isOpen(net.chakrajutsu.chakra.Nature.open(p.getData(ModAttachments.NATURE)), n)) return false;
        a.tigerRankUntil = 0; // усиление потрачено
        a.until[HandSeal.TIGER.ordinal()] = Math.min(a.until[HandSeal.TIGER.ordinal()], now);
        a.tigerLifted = j;
        a.tigerLiftedUntil = now + TIGER_LIFT_HOLD;
        return true;
    }

    /** Эту технику уже пустил Тигр (для проверки порога при формировании). */
    public static boolean tigerLifted(ServerPlayer p, net.chakrajutsu.jutsu.Jutsu j) {
        Active a = ACTIVE.get(p.getUUID());
        return a != null && a.tigerLifted == j && p.level().getGameTime() < a.tigerLiftedUntil;
    }

    /** Для проверки: ждёт ли усиление Тигра. */
    public static boolean tigerPending(ServerPlayer p) {
        Active a = ACTIVE.get(p.getUUID());
        return a != null && p.level().getGameTime() < a.tigerRankUntil;
    }

    private static final Map<UUID, Active> ACTIVE = new ConcurrentHashMap<>();

    static Active of(ServerPlayer p) {
        return ACTIVE.computeIfAbsent(p.getUUID(), k -> new Active());
    }

    /** Действует ли сейчас навык печати. */
    public static boolean on(ServerPlayer p, HandSeal seal) {
        Active a = ACTIVE.get(p.getUUID());
        return a != null && p.level().getGameTime() < a.until[seal.ordinal()];
    }

    static void end(ServerPlayer p, HandSeal seal) {
        Active a = ACTIVE.get(p.getUUID());
        if (a != null) a.until[seal.ordinal()] = 0;
    }

    /** Откат с освоением печати: от полного у новичка до доли godCooldown у Бога шиноби. */
    static long cooldownTicks(ServerPlayer p, HandSeal seal) {
        var rank = net.chakrajutsu.chakra.Rank.forSeal(p.getData(ModAttachments.SKILL).sealUses(seal));
        float t = rank.ordinal() / (float) net.chakrajutsu.chakra.Rank.GOD.ordinal();
        float share = 1f - (1f - ServerConfig.soloGodCooldown()) * t;
        return Math.round(ServerConfig.soloCooldown(seal.ordinal()) * 20 * share);
    }

    /** Клиент отпустил ЛКМ с одиночной печатью. */
    public static void onRelease(ServerPlayer p, int id) {
        if (id < 0 || id >= HandSeal.values().length || p.isSpectator()) return;
        var st = p.getData(ModAttachments.CAST);
        if (st.faint) return;
        HandSeal seal = HandSeal.values()[id];
        long now = p.level().getGameTime();
        Active a = of(p);
        if (!has(seal)) return;
        if (now < a.ready[id]) { refuse(p, id); return; }
        var chakra = p.getData(ModAttachments.CHAKRA);
        float cost = p.isCreative() ? 0f : ServerConfig.soloCost(id);
        if (cost > 0f && chakra.drainable(net.chakrajutsu.chakra.YinYang.STANCE) < cost) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.chakrajutsu.solo_no_chakra"), true);
            refuse(p, id);
            return;
        }
        int ticks = Math.round(ServerConfig.soloSeconds(id) * 20);
        int extra = apply(p, seal, a, now, ticks);
        if (extra < 0) { refuse(p, id); return; } // не вышло (некуда, не на чем)
        if (cost > 0f) chakra.drainChakra(cost, net.chakrajutsu.chakra.YinYang.STANCE);
        long cd = cooldownTicks(p, seal);
        a.ready[id] = now + cd;
        if (ticks > 0) a.until[id] = now + ticks;
        PacketDistributor.sendToPlayer(p, new SoloSealFxPayload(id, (int) (cd * 50), ticks, extra));
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6f, 1.6f);
    }

    /** Печать не сработала: клиенту — вздрогнуть значком (ticks -1). */
    private static void refuse(ServerPlayer p, int id) {
        PacketDistributor.sendToPlayer(p, new SoloSealFxPayload(id, 0, -1, 0));
    }

    /** Есть ли у печати навык (у Обезьяны нет). */
    static boolean has(HandSeal seal) {
        return switch (seal) {
            case TIGER -> true;
            case BOAR -> true;
            case RAM -> true;
            case HORSE -> true;
            case OX -> true;
            case DOG -> true;
            case SNAKE -> true;
            case BIRD -> true;
            case HARE -> true;
            case RAT -> true;
            case DRAGON -> true;
            // has+
            default -> false;
        };
    }

    /** Эффект; число для клиента (SoloSealFxPayload.extra) или −1, если не вышло. */
    private static int apply(ServerPlayer p, HandSeal seal, Active a, long now, int ticks) {
        return switch (seal) {
            case TIGER -> {
                p.resetFallDistance();
                a.until[HandSeal.TIGER.ordinal()] = now + 30; // рывок и приземление без урона от падения
                a.tigerRankUntil = now + Math.round(ServerConfig.soloTigerBoostSeconds() * 20); // столько же ждёт и подъём на технику ранга C (D)
                yield Math.round(ServerConfig.soloTigerDistance() * 100);
            }
            case BOAR -> {
                double dist = ServerConfig.soloBoarDistance();
                var look = p.getLookAngle();
                var dir = new net.minecraft.world.phys.Vec3(look.x, Math.max(-0.2, look.y), look.z).normalize();
                var from = p.position().add(0, p.getBbHeight() * 0.5, 0);
                var box = p.getBoundingBox().expandTowards(dir.scale(dist)).inflate(0.6);
                net.minecraft.world.entity.LivingEntity first = null;
                double best = Double.MAX_VALUE;
                for (var e : p.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box, e -> e != p && e.isAlive() && !e.isSpectator())) {
                    var to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(from);
                    double along = to.dot(dir);
                    if (along < 0 || along > dist + 0.8 || to.subtract(dir.scale(along)).length() > 0.6 + e.getBbWidth()) continue;
                    if (along < best) { best = along; first = e; }
                }
                if (first != null) {
                    first.hurt(p.damageSources().playerAttack(p), ServerConfig.soloBoarDamage());
                    first.knockback(ServerConfig.soloBoarKnock(), -dir.x, -dir.z);
                    // Врежется в стену в полёте — оглушён (хозяин 25.12). Следим, пока летит.
                    double flat = Math.hypot(dir.x, dir.z);
                    if (flat > 1.0E-3) {
                        a.boarTarget = first.getId(); a.boarWatch = now + BOAR_WATCH;
                        a.boarDirX = dir.x / flat; a.boarDirZ = dir.z / flat;
                        a.boarLastX = first.getX(); a.boarLastZ = first.getZ();
                    }
                    p.level().playSound(null, first.getX(), first.getY(), first.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1f, 0.7f);
                }
                a.until[HandSeal.BOAR.ordinal()] = now + 30;
                p.resetFallDistance();
                // Добегает до цели, а не сквозь неё.
                yield (int) Math.round((first != null ? Math.max(0.5, best - 1.0) : dist) * 100);
            }
            case RAM -> {
                            a.ramX = p.getX(); a.ramZ = p.getZ();
                yield 0;
            }
            case HORSE -> 0;
            case OX -> {
                a.oxX = p.getX(); a.oxY = p.getY(); a.oxZ = p.getZ();
                net.chakrajutsu.effect.Fx.send(p.serverLevel(), net.minecraft.core.particles.ParticleTypes.ASH, p.getX(), p.getY() + 1.0, p.getZ(), 30, 0.35, 0.6, 0.35, 0.01);
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.STONE_PLACE, SoundSource.PLAYERS, 1f, 0.6f);
                yield 0;
            }
            case DOG -> {
                double r = ServerConfig.soloDogRadius();
                for (var e : p.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(r), e -> e != p && e.isAlive() && !e.isSpectator() && e.distanceToSqr(p) <= r * r)) {
                    double dx = p.getX() - e.getX(), dz = p.getZ() - e.getZ();
                    if (dx * dx + dz * dz < 1.0E-4) dx = 0.01;
                    e.knockback(ServerConfig.soloDogKnock(), dx, dz);
                }
                net.chakrajutsu.effect.Fx.send(p.serverLevel(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX(), p.getY() + 1.0, p.getZ(), 40, r * 0.5, 0.5, r * 0.5, 0.15);
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1f, 1.3f);
                yield 0;
            }
            case SNAKE -> {
                a.snakeExtra = true;
                yield 0;
            }
            case BIRD -> Math.round(ServerConfig.soloBirdRadius());
            case HARE -> Math.round(ServerConfig.soloHareRange()) * 1000 + Math.round(ServerConfig.soloHareCone());
            case RAT -> {
                if (!a.ratSilenced) a.wasSilent = p.isSilent();
                a.ratSilenced = true;
                p.setSilent(true); // шагов не слышно ни игрокам, ни мобам
                yield 0;
            }
            case DRAGON -> 0;
            // apply+
            default -> -1;
        };
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Active a = ACTIVE.get(p.getUUID());
        if (a == null) return;
        long now = p.level().getGameTime();
        tick(p, a, now);
    }

    /** Сколько тиков после тарана следить, не врезался ли отброшенный в стену. */
    static final int BOAR_WATCH = 15;

    /**
     * Отброшенный тараном врезался боком в стену на заметной скорости — оглушён, как от апперкота (один раз за таран). Пол и потолок не в счёт:
     * стена — только твёрдое на пути отброса по горизонтали.
     */
    private static void boarWall(ServerPlayer p, Active a, long now) {
        if (a.boarTarget < 0) return;
        if (now > a.boarWatch || !(p.level().getEntity(a.boarTarget) instanceof net.minecraft.world.entity.LivingEntity t) || !t.isAlive()) { a.boarTarget = -1; return; }
        double speed = Math.hypot(t.getX() - a.boarLastX, t.getZ() - a.boarLastZ);
        boolean fresh = now - (a.boarWatch - BOAR_WATCH) <= 2; // отбросило прямо у стены: удар сразу
        a.boarLastX = t.getX(); a.boarLastZ = t.getZ();
        var ahead = t.getBoundingBox().deflate(0.02, 0.1, 0.02).move(a.boarDirX * 0.3, 0.05, a.boarDirZ * 0.3);
        if (p.level().noCollision(t, ahead)) return;
        if (speed < ServerConfig.soloBoarWallSpeed() && !fresh) return;
        a.boarTarget = -1;
        int ticks = Math.round(ServerConfig.soloBoarWallStun() * 20);
        if (ticks <= 0) return;
        Taijutsu.stun(t, ticks);
        if (p.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            var wall = net.minecraft.core.BlockPos.containing(t.getX() + a.boarDirX * (t.getBbWidth() / 2 + 0.3), t.getY() + 0.5, t.getZ() + a.boarDirZ * (t.getBbWidth() / 2 + 0.3));
            sl.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, sl.getBlockState(wall)),
                    t.getX() + a.boarDirX * t.getBbWidth() / 2, t.getY() + t.getBbHeight() * 0.5, t.getZ() + a.boarDirZ * t.getBbWidth() / 2, 24, 0.3, 0.5, 0.3, 0.1);
            sl.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 1f, 0.6f);
        }
        t.hurtMarked = true;
        stunned++;
    }

    /** Сколько раз таран оглушил о стену (для проверки). */
    static int stunned;

    private static void tick(ServerPlayer p, Active a, long now) {
        boarWall(p, a, now);
        if (now < a.until[HandSeal.TIGER.ordinal()] || now < a.until[HandSeal.BOAR.ordinal()]) p.resetFallDistance();
        if (now < a.until[HandSeal.RAM.ordinal()]) {
            if (Math.abs(p.getX() - a.ramX) > 0.15 || Math.abs(p.getZ() - a.ramZ) > 0.15) a.until[HandSeal.RAM.ordinal()] = 0; // пошёл — сбилось
            else {
                var ch = p.getData(ModAttachments.CHAKRA);
                ch.regenSpirit(ch.spiritMax() * ServerConfig.soloRamShare() / 20f); // доля запаса инь в секунду (0.9.1.9)
                if (now % 5 == 0) net.chakrajutsu.effect.Fx.send(p.serverLevel(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX(), p.getY() + 1.0, p.getZ(), 2, 0.4, 0.4, 0.4, 0.01);
            }
        }
        if (now < a.until[HandSeal.OX.ordinal()] && p.distanceToSqr(a.oxX, a.oxY, a.oxZ) > 0.3 * 0.3) a.until[HandSeal.OX.ordinal()] = 0; // сдвинулся — окаменение спало
        if (a.ratSilenced && now >= a.until[HandSeal.RAT.ordinal()]) {
            a.ratSilenced = false;
            p.setSilent(a.wasSilent);
        }
        // tick+
    }

    /** Удар по игроку: окаменение Быка, вспышка Собаки, уклонение Змеи; Баран сбивается. После стоячего уклонения Змеи (HIGH). */
    @SubscribeEvent
    public static void onHurt(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (event.isCanceled()) return;
        var src = event.getSource();
        if (src.getEntity() instanceof ServerPlayer hitter && hitter != event.getEntity()) onHit(hitter);
        if (!(event.getEntity() instanceof ServerPlayer p) || !ACTIVE.containsKey(p.getUUID())) return;
        Active a = ACTIVE.get(p.getUUID());
        a.until[HandSeal.RAM.ordinal()] = 0; // удар сбивает набор Барана
        if (p.level().getGameTime() < a.until[HandSeal.OX.ordinal()] && src.getEntity() != null) {
            event.setCanceled(true); // окаменевший держит один удар целиком
            a.until[HandSeal.OX.ordinal()] = 0;
            a.oxKnockAt = p.level().getGameTime();
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 1f, 0.8f);
            return;
        }
        if (p.level().getGameTime() < a.until[HandSeal.DOG.ordinal()]) event.setAmount(event.getAmount() * (1f - ServerConfig.soloDogGuard())); // вспышка щита Собаки
        if (a.snakeExtra && p.level().getGameTime() < a.until[HandSeal.SNAKE.ordinal()] && src.getEntity() instanceof net.minecraft.world.entity.LivingEntity
                && !src.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) && !src.is(net.minecraft.tags.DamageTypeTags.IS_FALL) && !src.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)
                && !src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            // Второе уклонение (одиночная Змея): стоячее уже потрачено или его нет — этот удар соскальзывает.
            event.setCanceled(true);
            a.snakeExtra = false;
            a.until[HandSeal.SNAKE.ordinal()] = 0;
            net.chakrajutsu.effect.Fx.send(p.serverLevel(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX(), p.getY() + 0.9, p.getZ(), 10, 0.3, 0.5, 0.3, 0.05);
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.6f, 1.8f);
            return;
        }
        // hurt+
    }

    /** Окаменевший не отлетает (и от того удара, что принял). */
    @SubscribeEvent
    public static void onKnock(net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Active a = ACTIVE.get(p.getUUID());
        if (a == null) return;
        long now = p.level().getGameTime();
        if (now < a.until[HandSeal.OX.ordinal()] || now - a.oxKnockAt <= 1) event.setCanceled(true);
    }

    /** Мобы не замечают спрятанного Крысой, если он их сам не трогал. */
    @SubscribeEvent
    public static void onTarget(net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer p && on(p, HandSeal.RAT) && event.getEntity().getLastHurtByMob() != p) event.setCanceled(true);
    }

    /** Игрок ударил кого-то. */
    private static void onHit(ServerPlayer p) {
        end(p, HandSeal.RAT); // ударил — Крыса спала
        // hit+
    }

    /** Применена техника: кончается то, что действует «до первой техники». */
    public static void onTechnique(ServerPlayer p) {
        end(p, HandSeal.RAT); // применил технику — Крыса спала
        end(p, HandSeal.DRAGON); // идеальный контроль Дракона — на одну технику
        // tech+
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity().getUUID());
    }

    private SoloSeals() {}
}