package net.chakrajutsu.jutsu;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.chakra.YinYang;
import net.chakrajutsu.network.DrillPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 0.9.1.9: упражнения на контроль чакры — листик на лбу, дерево, вода (автор 27.12).
 * Начало и конец — как зарядка куная: листва в руке, колесо, ПКМ на Обезьяне (DrillPayload); листик прилипает ко лбу, предмет не тратится.
 * Снимается так же второй раз, ударом и полученным уроном; кончилась чакра или сорвал — листик падает. Вид упражнения — по месту:
 * на земле листик, на стене (Змея) дерево, на воде (Змея) вода; Змея держит без своего расхода. R ведёт поток (JutsuServer.onInfuse):
 * зажата — растёт, отпущена — падает, стойку при этом не заряжает. Поток стоит чакры (drillCost в секунду при полном потоке).
 * Нужный уровень медленно гуляет. Пока поток близко к нему и игрок его правда ведёт (сдвигал за последние drillIdle секунд), растут
 * контроль: drillGrowth в секунду (объём растёт от потраченной чакры), после drillCleanAfter секунд подряд без ошибки — × drillClean; стоит, не ведя поток, —
 * доля drillIdleShare, и тогда не срывается. Ведёт, но ушёл слишком далеко на drillFailSeconds — срыв. Шкал и чисел нет: слабый поток, сильный и ровный видно по миру
 * (DrillPayload.state рассылается видящим; рисует client.DrillLeaf). Пока идёт упражнение, вода, снег и стены не прибавляют контроля
 * и объёма сверх него (ловкость от них как была). Состояние не сохраняется: выход, смерть и смена измерения его снимают.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class ControlDrill {
    private ControlDrill() {
    }

    public enum Kind {
        LEAF(0.6), TREE(0.9), WATER(1.2);

        /** Насколько быстро гуляет нужный уровень: листик (с Академии) спокойнее всех, дерево быстрее, вода быстрее всего. */
        final double wander;

        Kind(double wander) {
            this.wander = wander;
        }
    }

    public enum End {
        STOPPED, FAILED, NO_CHAKRA
    }

    /** Что видно по миру: 1 — поток ровный, 2 — слабый, 3 — сильный. 0 — листика нет (в пакете). */
    public static final int EVEN = 1, WEAK = 2, STRONG = 3;

    /** Сдвиг потока меньше этого (от места прошлого сдвига) — не сдвиг. */
    public static final float MOVE_EPS = 0.002f;
    /** Поток за секунду: R зажата — растёт на столько, отпущена — падает (от нуля до полного за 2 с). */
    public static final float PUSH_PER_SECOND = 0.5f;

    /** Ход одного упражнения. */
    public static final class Drill {
        public Kind kind;
        /** Блок листвы, из которой листик (для вида). */
        public final String leaf;
        private float flow = 0.5f, target = 0.5f, error, cleanSeconds, idleSeconds, anchor = 0.5f;
        private int over, age, shown;
        private boolean pushing, byPlace;
        private final double phaseA, phaseB;

        Drill(Kind kind, String leaf, long seed) {
            this.kind = kind;
            this.leaf = leaf;
            java.util.Random r = new java.util.Random(seed);
            phaseA = r.nextDouble() * Math.PI * 2;
            phaseB = r.nextDouble() * Math.PI * 2;
            target = level(0);
            idleSeconds = ServerConfig.drillIdle(); // пока игрок не тронул поток — растёт только доля «стоя»
        }

        /** Нужный уровень в тик t: две медленные волны (период ~25 и ~9 секунд при wander 1), не выходит за 0,1…0,9. */
        float level(int t) {
            double s = t / 20.0 * kind.wander;
            double v = 0.5 + 0.28 * Math.sin(phaseA + s * 2 * Math.PI / 25.0) + 0.1 * Math.sin(phaseB + s * 2 * Math.PI / 9.0);
            return (float) Math.max(0.1, Math.min(0.9, v));
        }

        public float flow() { return flow; }
        public float target() { return target; }
        public float error() { return error; }
        /** Секунд подряд без ошибки. */
        public float cleanSeconds() { return cleanSeconds; }
        public float idleSeconds() { return idleSeconds; }
        public int shown() { return shown; }

        /** Ровно, слабо или сильно — для вида. */
        int state() {
            if (idleSeconds >= ServerConfig.drillIdle()) return EVEN; // просто стоит: листик лежит спокойно
            if (error <= ServerConfig.drillCleanError()) return EVEN;
            return flow < target ? WEAK : STRONG;
        }
    }

    private static final Map<UUID, Drill> DRILLS = new HashMap<>();

    public static Drill of(Player p) {
        return DRILLS.get(p.getUUID());
    }

    public static boolean active(Player p) {
        return DRILLS.containsKey(p.getUUID());
    }

    /** Вид упражнения по месту: стена (Змея) — дерево, вода (Змея) — вода, иначе листик. */
    static Kind kindAt(ServerPlayer p) {
        CastState st = p.getData(ModAttachments.CAST);
        return st.wallWalking ? Kind.TREE : st.waterWalking ? Kind.WATER : Kind.LEAF;
    }

    /** Начать упражнение (для проверок и команд). false — уже идёт другое (или мёртв). */
    public static boolean start(ServerPlayer p, Kind kind) {
        return start(p, kind, "minecraft:oak_leaves");
    }

    static boolean start(ServerPlayer p, Kind kind, String leaf) {
        if (!p.isAlive() || active(p)) return false;
        Drill d = new Drill(kind, leaf, p.getRandom().nextLong());
        DRILLS.put(p.getUUID(), d);
        d.shown = EVEN;
        send(p, d.leaf, EVEN);
        return true;
    }

    /** Листва в руке: из неё листик. null — в руке не листва. */
    public static String leafOf(ItemStack stack) {
        if (!stack.is(ItemTags.LEAVES) || !(stack.getItem() instanceof BlockItem b)) return null;
        return BuiltInRegistries.BLOCK.getKey(b.getBlock()).toString();
    }

    /** ПКМ на Обезьяне с листвой в руке (DrillPayload с клиента): нет упражнения — начать, есть — снять. */
    public static void toggle(ServerPlayer p) {
        if (active(p)) {
            stop(p, End.STOPPED);
            return;
        }
        String leaf = leafOf(p.getMainHandItem());
        if (leaf == null || p.getData(ModAttachments.CAST).faint) return;
        if (start(p, kindAt(p), leaf)) {
            of(p).byPlace = true; // вид дальше следует за местом: сошёл со стены на землю — снова листик
            p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.AZALEA_LEAVES_PLACE, SoundSource.PLAYERS, 0.5f, 1.3f);
        }
    }

    public static End stop(ServerPlayer p, End why) {
        Drill d = DRILLS.remove(p.getUUID());
        if (d != null) {
            send(p, "", 0);
            if (why != End.STOPPED) fall(p, d); // сорвал или кончилась чакра — листик падает
        }
        return why;
    }

    /** R: зажата — поток растёт, отпущена — падает (JutsuServer.onInfuse передаёт сюда вместо зарядки стойки). */
    public static void push(ServerPlayer p, boolean pressed) {
        Drill d = of(p);
        if (d != null) d.pushing = pressed;
    }

    /** Поток задают прямо (для проверок). */
    public static void setFlow(ServerPlayer p, float flow) {
        Drill d = of(p);
        if (d == null) return;
        flow = Math.max(0f, Math.min(1f, flow));
        // Ведёт поток — он сдвинулся от места, где был при прошлом сдвиге (медленное плавное ведение тоже считается).
        if (Math.abs(flow - d.anchor) >= MOVE_EPS) {
            d.idleSeconds = 0f;
            d.anchor = flow;
        }
        d.flow = flow;
    }

    /** Не ведёт поток дольше drillIdle секунд — просто стоит с листиком. */
    static boolean standing(Drill d) {
        return d.idleSeconds >= ServerConfig.drillIdle();
    }

    /** Сколько роста за тик даёт ход упражнения: стоит, не ведя поток, — доля drillIdleShare; ведёт — полный, если без ошибки, иначе 0. */
    static float step(Drill d) {
        if (standing(d)) return ServerConfig.drillGrowth() * ServerConfig.drillIdleShare() / 20f;
        if (d.error > ServerConfig.drillCleanError()) return 0f;
        float perSecond = ServerConfig.drillGrowth() * (d.cleanSeconds >= ServerConfig.drillCleanAfter() ? ServerConfig.drillClean() : 1f);
        return perSecond / 20f;
    }

    /** Раз в тик на сервере. Возвращает, чем кончилось упражнение в этот тик, иначе null. */
    public static End tick(ServerPlayer p, ChakraData chakra) {
        Drill d = of(p);
        if (d == null) return null;
        d.age++;
        if (d.byPlace) d.kind = kindAt(p);
        // R зажата — поток растёт, и это ведение; отпущена — сам стекает, и это ведением не считается: кто не жмёт R, тот просто стоит.
        if (d.pushing) setFlow(p, d.flow + PUSH_PER_SECOND / 20f);
        else d.flow = Math.max(0f, d.flow - PUSH_PER_SECOND / 20f);
        // Поток стоит чакры; не хватает — листик падает.
        float cost = ServerConfig.drillCost() / 20f * d.flow;
        if (cost > 0f && !p.getAbilities().instabuild) {
            if (!chakra.canGather(cost, YinYang.HAND)) return stop(p, End.NO_CHAKRA);
            chakra.drainChakra(cost, YinYang.HAND);
        }
        d.target = d.level(d.age);
        d.error = Math.abs(d.flow - d.target);
        d.idleSeconds += 0.05f;
        // Срыв — только когда ведёшь поток: кто просто стоит с листиком, тот не срывается (растёт понемногу, step).
        if (d.error > ServerConfig.drillFail() && !standing(d)) {
            if (++d.over >= Math.max(1, Math.round(ServerConfig.drillFailSeconds() * 20f))) return stop(p, End.FAILED);
        } else d.over = 0;
        d.cleanSeconds = d.error <= ServerConfig.drillCleanError() ? d.cleanSeconds + 0.05f : 0f;
        float a = step(d);
        if (a > 0f) chakra.trainControl(a); // объём — от потраченной чакры (JutsuServer), не отсюда
        show(p, d);
        return null;
    }

    /** Вид по миру: состояние рассылается, когда меняется; слабый и сильный поток раз в полсекунды заметны и телу. */
    private static void show(ServerPlayer p, Drill d) {
        int s = d.state();
        if (s != d.shown) {
            d.shown = s;
            send(p, d.leaf, s);
        }
        if (s == EVEN || d.age % 10 != 0 || !(p.level() instanceof ServerLevel level)) return;
        CastState st = p.getData(ModAttachments.CAST);
        switch (d.kind) {
            case LEAF -> {
                if (s == STRONG) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, leafState(d)), p.getX(), p.getEyeY() + 0.15, p.getZ(), 3, 0.12, 0.05, 0.12, 0.02); // края рвутся
            }
            case TREE -> {
                Vec3 out = net.chakrajutsu.chakra.WallState.out(st.wallSide - 1);
                if (s == WEAK) push(p, new Vec3(0, -0.12, 0)); // соскальзывает
                else {
                    BlockPos under = BlockPos.containing(p.position().subtract(out.scale(0.6)));
                    BlockState block = level.getBlockState(under);
                    if (!block.isAir()) {
                        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block), p.getX() - out.x * 0.5, p.getY() + 0.2, p.getZ() - out.z * 0.5, 8, 0.2, 0.2, 0.2, 0.05);
                        level.playSound(null, under, block.getSoundType().getBreakSound(), SoundSource.BLOCKS, 0.4f, 1.4f); // трещит под ногой
                    }
                    push(p, out.scale(0.18)); // и отталкивает
                }
            }
            case WATER -> {
                if (s == WEAK) push(p, new Vec3(0, -0.1, 0)); // проседает
                else {
                    level.sendParticles(ParticleTypes.SPLASH, p.getX(), p.getY() + 0.05, p.getZ(), 14, 0.35, 0.05, 0.35, 0.1);
                    push(p, new Vec3(0, 0.22, 0)); // брызги и подбрасывает
                }
            }
        }
    }

    private static void push(ServerPlayer p, Vec3 v) {
        p.push(v.x, v.y, v.z);
        p.hurtMarked = true;
    }

    private static BlockState leafState(Drill d) {
        ResourceLocation id = ResourceLocation.tryParse(d.leaf);
        Block b = id == null ? Blocks.OAK_LEAVES : BuiltInRegistries.BLOCK.get(id);
        return (b == Blocks.AIR ? Blocks.OAK_LEAVES : b).defaultBlockState();
    }

    /** Листик падает со лба. */
    private static void fall(ServerPlayer p, Drill d) {
        if (!(p.level() instanceof ServerLevel level)) return;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, leafState(d)), p.getX(), p.getEyeY() + 0.1, p.getZ(), 6, 0.1, 0.05, 0.1, 0.0);
        level.playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.AZALEA_LEAVES_FALL, SoundSource.PLAYERS, 0.6f, 1.0f);
    }

    /** Себе и тем, кто его видит. */
    private static void send(ServerPlayer p, String leaf, int state) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new DrillPayload(p.getId(), leaf, state));
    }

    /** Начал видеть игрока с листиком — узнаёт о нём. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer viewer) {
            Drill d = of(target);
            if (d != null) PacketDistributor.sendToPlayer(viewer, new DrillPayload(target.getId(), d.leaf, d.shown));
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p) && event.getNewDamage() > 0f) stop(p, End.FAILED);
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) stop(p, End.STOPPED);
    }

    @SubscribeEvent
    public static void onHitBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) stop(p, End.STOPPED);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        DRILLS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) stop(p, End.FAILED);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) stop(p, End.STOPPED);
    }
}