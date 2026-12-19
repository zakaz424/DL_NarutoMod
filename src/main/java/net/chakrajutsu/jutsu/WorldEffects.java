package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Временные следы техник в мире: блоки земляной стены (поднимаются по рядам и потом осыпаются)
 * и облака тумана. Живут только пока сервер запущен; при остановке стены убираются.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class WorldEffects {
    private static final class TempBlock {
        final ResourceKey<Level> dim;
        final BlockPos pos;
        final BlockState state;
        final long placeAt, removeAt;
        final Wall wall;
        long crumbleAt = Long.MAX_VALUE;
        int crack; // номер «шахтёра» показанных трещин, 0 — их нет
        boolean placed;

        TempBlock(ResourceKey<Level> dim, BlockPos pos, BlockState state, long placeAt, long removeAt, Wall wall) {
            this.wall = wall;
            this.dim = dim;
            this.pos = pos;
            this.state = state;
            this.placeAt = placeAt;
            this.removeAt = removeAt;
        }
    }

    /** Земляная стена целиком: чья и сколько ещё выдержит. Прочность общая — трещины видны на всех блоках. */
    public static final class Wall {
        private static int next = 1;
        final UUID owner;
        final int id = next++;
        final float maxStrength;
        float strength;

        public Wall(UUID owner, float strength) {
            this.owner = owner;
            this.maxStrength = this.strength = strength;
        }
    }

    private static final class Mist {
        final ResourceKey<Level> dim;
        final Vec3 center;
        final double radius;
        final long from;
        final UUID owner;
        long until;

        Mist(ResourceKey<Level> dim, Vec3 center, double radius, long from, long until, UUID owner) {
            this.dim = dim;
            this.center = center;
            this.radius = radius;
            this.from = from;
            this.until = until;
            this.owner = owner;
        }

        /** Облако расползается от создателя первые секунды. */
        double radiusAt(long now) {
            return radius * mistGrowth(now - from);
        }

        boolean covers(Level level, Vec3 at) {
            double dy = at.y + 1 - center.y, dx = at.x - center.x, dz = at.z - center.z, r = radiusAt(level.getGameTime());
            return dim.equals(level.dimension()) && dy > -3 && dy < 5 && dx * dx + dz * dz < r * r;
        }
    }

    /** Доля полного радиуса тумана через age тиков (общая для клиента и сервера). */
    public static double mistGrowth(double age) {
        return Math.min(1.0, 0.25 + age / 50.0);
    }

    private static final List<TempBlock> BLOCKS = new ArrayList<>();
    private static final List<Mist> MISTS = new ArrayList<>();

    public static void addTempBlock(ServerLevel level, BlockPos pos, BlockState state, long placeAt, long removeAt, Wall wall) {
        BLOCKS.add(new TempBlock(level.dimension(), pos.immutable(), state, placeAt, removeAt, wall));
    }

    /** Ближе этого создатель может рассеять свою стену. */
    public static final double DISPEL_RANGE = 10;

    /** Кнопка рассеивания рядом со своей стеной: она осыпается сверху вниз. true — нашлась хоть одна. */
    public static boolean dispelWalls(ServerPlayer p) {
        Set<Wall> near = new HashSet<>();
        for (TempBlock b : BLOCKS) {
            if (b.dim.equals(p.level().dimension()) && b.wall.owner.equals(p.getUUID())
                    && Vec3.atCenterOf(b.pos).distanceTo(p.position()) <= DISPEL_RANGE) near.add(b.wall);
        }
        for (Wall w : near) collapse(p.serverLevel(), w);
        return !near.isEmpty();
    }

    private static void collapse(ServerLevel level, Wall wall) {
        int top = Integer.MIN_VALUE;
        Vec3 at = null;
        for (TempBlock b : BLOCKS) {
            if (b.wall != wall) continue;
            top = Math.max(top, b.pos.getY());
            at = Vec3.atCenterOf(b.pos);
        }
        if (at == null) return;
        long now = level.getGameTime();
        for (TempBlock b : BLOCKS) {
            if (b.wall == wall) b.crumbleAt = Math.min(b.crumbleAt, now + (top - b.pos.getY()) * 2L + level.random.nextInt(2));
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 1.4f, 0.5f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.BLOCKS, 1.2f, 0.6f);
    }

    /**
     * Удар по стенам в шаре (center, radius): техника, взрыв, кулак. Прочность снимается раз за вызов с каждой задетой
     * стены, по блокам ползут трещины; кончилась — стена рушится. true — хоть одну задело.
     */
    public static boolean damageWalls(ServerLevel level, Vec3 center, double radius, float amount) {
        Set<Wall> hit = new HashSet<>();
        for (TempBlock b : BLOCKS) {
            if (!b.placed || !b.dim.equals(level.dimension())) continue;
            if (new AABB(b.pos).distanceToSqr(center) <= radius * radius) hit.add(b.wall);
        }
        for (Wall w : hit) damageWall(level, w, amount);
        return !hit.isEmpty();
    }

    private static void damageWall(ServerLevel level, Wall w, float amount) {
        if (w.strength <= 0f || amount <= 0f) return;
        w.strength -= amount;
        if (w.strength <= 0f) {
            collapse(level, w);
            return;
        }
        showCracks(level, w);
    }

    /** Трещины — как при добыче блока, у каждого блока свой номер «шахтёра». */
    private static void showCracks(ServerLevel level, Wall w) {
        int stage = (int) (10 * (1f - w.strength / w.maxStrength)) - 1;
        int i = 0;
        for (TempBlock b : BLOCKS) {
            if (b.wall != w) continue;
            if (b.placed) {
                b.crack = crackId(w, i);
                level.destroyBlockProgress(b.crack, b.pos, stage);
            }
            i++;
        }
    }

    private static int crackId(Wall w, int i) {
        return -(w.id * 100 + i) - 1000;
    }

    private static TempBlock tempBlock(Level level, BlockPos pos) {
        for (TempBlock b : BLOCKS) if (b.placed && b.pos.equals(pos) && b.dim.equals(level.dimension())) return b;
        return null;
    }

    /** Удар рукой или оружием по стене: урон атаки, с чакрой в руке — намного сильнее (она тратится). */
    @SubscribeEvent
    public static void onPunch(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        TempBlock b = tempBlock(p.level(), event.getPos());
        if (b == null) return;
        var st = p.getData(net.chakrajutsu.chakra.ModAttachments.CAST);
        float amount = (float) p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * 0.5f;
        float chakra = HandStrike.take(p, st);
        if (chakra > 0f) {
            amount += chakra;
            Vec3 at = Vec3.atCenterOf(event.getPos());
            p.serverLevel().sendParticles(net.chakrajutsu.effect.ModParticles.CHAKRA.get(), at.x, at.y, at.z, 8 + (int) chakra / 3, 0.5, 0.5, 0.5, 0.08);
            p.serverLevel().playSound(null, at.x, at.y, at.z, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.5f, 1.2f);
        }
        damageWall(p.serverLevel(), b.wall, amount);
    }

    /** Взрыв не выбивает блоки по одному, а бьёт по прочности стены. */
    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Map<Wall, Integer> hit = new HashMap<>();
        event.getAffectedBlocks().removeIf(pos -> {
            TempBlock b = tempBlock(level, pos);
            if (b == null) return false;
            hit.merge(b.wall, 1, Integer::sum);
            return true;
        });
        hit.forEach((w, n) -> damageWall(level, w, 8f * n));
    }

    /** Снаряд в стену: слабый, но урон. */
    @SubscribeEvent
    public static void onProjectile(ProjectileImpactEvent event) {
        if (!(event.getProjectile().level() instanceof ServerLevel level)
                || !(event.getRayTraceResult() instanceof net.minecraft.world.phys.BlockHitResult hit)) return;
        TempBlock b = tempBlock(level, hit.getBlockPos());
        if (b != null) damageWall(level, b.wall, 2f);
    }

    public static void addMist(ServerLevel level, Vec3 center, double radius, int ticks, UUID owner) {
        MISTS.add(new Mist(level.dimension(), center, radius, level.getGameTime(), level.getGameTime() + ticks, owner));
        syncMists(level);
    }

    /** Хоть один из них в чужом для p тумане: там только хозяин тумана заходит за спину и бьёт с налёта. */
    public static boolean hinders(ServerPlayer p, net.minecraft.world.entity.Entity target) {
        return foreignMist(p, p.position()) || foreignMist(p, target.position());
    }

    /** Видна ли цель сквозь туман: без чакры в глазах за пеленой (и в своём тумане) её не выделить и не выбрать. Клиент — MistClient.hidden. */
    public static boolean hidden(ServerPlayer p, net.minecraft.world.entity.Entity target) {
        return !MISTS.isEmpty() && p.getData(net.chakrajutsu.chakra.ModAttachments.CAST).eyes < Mobility.EYES_MIN
                && Targeting.veiled(p.getEyePosition(), target.getBoundingBox().getCenter(), at -> inMist(p.level(), at.add(0, -1, 0)));
    }

    private static boolean foreignMist(ServerPlayer p, Vec3 at) {
        for (Mist m : MISTS) if (!m.owner.equals(p.getUUID()) && m.covers(p.level(), at)) return true;
        return false;
    }

    /** Есть ли в этом месте туман, чей угодно. */
    static boolean inMist(Level level, Vec3 at) {
        for (Mist m : MISTS) if (m.covers(level, at)) return true;
        return false;
    }

    /** Какая доля оставшегося времени тумана выгорает от одного огненного шара. */
    private static final float MIST_BURN = 0.3f;

    /** Огненный шар в тумане: каждому облаку, которого он коснулся впервые (burnt — уже задетые), остаётся меньше времени. */
    static void burnMists(ServerLevel level, Vec3 at, Set<Object> burnt) {
        long now = level.getGameTime();
        for (Mist m : MISTS) if (m.covers(level, at) && burnt.add(m)) m.until = now + Math.round((m.until - now) * (1f - MIST_BURN));
    }

    /** Рассеивает весь туман, выпущенный игроком. */
    public static void removeMists(ServerLevel level, UUID owner) {
        if (MISTS.removeIf(m -> m.owner.equals(owner) && m.dim.equals(level.dimension()))) syncMists(level);
    }

    /** Туман рисует клиент (густая пелена внутри, клубы снаружи) — рассылаем облака измерения. */
    private static void syncMists(ServerLevel level) {
        for (ServerPlayer p : level.players()) sendMists(p);
    }

    public static void sendMists(ServerPlayer p) {
        long now = p.level().getGameTime();
        List<net.chakrajutsu.network.MistPayload.Cloud> list = new ArrayList<>();
        for (Mist m : MISTS) {
            if (!m.dim.equals(p.level().dimension())) continue;
            list.add(new net.chakrajutsu.network.MistPayload.Cloud(m.center.x, m.center.y, m.center.z, (float) m.radius, (int) (now - m.from),
                    m.owner.equals(p.getUUID())));
        }
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new net.chakrajutsu.network.MistPayload(list));
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        tickBlocks(level, now);
        tickMists(level, now);
    }

    private static void tickBlocks(ServerLevel level, long now) {
        Iterator<TempBlock> it = BLOCKS.iterator();
        while (it.hasNext()) {
            TempBlock b = it.next();
            if (!b.dim.equals(level.dimension())) continue;
            if (!b.placed && b.crumbleAt != Long.MAX_VALUE) {
                it.remove(); // стену сняли раньше, чем она доросла
                continue;
            }
            if (!b.placed && now >= b.placeAt) {
                if (!level.getBlockState(b.pos).canBeReplaced()) {
                    it.remove();
                    continue;
                }
                level.setBlockAndUpdate(b.pos, b.state);
                // Тех, кто стоял на месте стены, выталкивает вверх.
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(b.pos))) {
                    e.teleportTo(e.getX(), b.pos.getY() + 1.0, e.getZ());
                }
                b.placed = true;
            }
            if (b.placed && now >= Math.min(b.removeAt, b.crumbleAt)) {
                crumble(level, b);
                it.remove();
            }
        }
    }

    private static void crumble(ServerLevel level, TempBlock b) {
        if (b.crack != 0) level.destroyBlockProgress(b.crack, b.pos, -1);
        if (!level.getBlockState(b.pos).is(b.state.getBlock())) return;
        level.setBlockAndUpdate(b.pos, Blocks.AIR.defaultBlockState());
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, b.state),
                b.pos.getX() + 0.5, b.pos.getY() + 0.5, b.pos.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.05);
    }

    private static void tickMists(ServerLevel level, long now) {
        boolean expired = false;
        Iterator<Mist> it = MISTS.iterator();
        while (it.hasNext()) {
            Mist m = it.next();
            if (!m.dim.equals(level.dimension())) continue;
            if (now > m.until) {
                it.remove();
                expired = true;
                continue;
            }
            Vec3 c = m.center;
            double r = m.radiusAt(now);
            AABB area = new AABB(c, c).inflate(r, 3, r);
            // Мобы теряют цель, если цель в тумане или если они сами в нём.
            for (Mob mob : level.getEntitiesOfClass(Mob.class, area.inflate(16))) {
                LivingEntity target = mob.getTarget();
                if (target == null) continue;
                if (inside(target, c, r) || inside(mob, c, r)) mob.setTarget(null);
            }
            // Игроков туман слепит на их стороне: MistClient сжимает видимость до нескольких блоков.
        }
        if (expired) syncMists(level);
    }

    private static boolean inside(LivingEntity e, Vec3 c, double r) {
        double dx = e.getX() - c.x, dz = e.getZ() - c.z, dy = e.getY() - c.y;
        return dx * dx + dz * dz <= r * r && dy > -3 && dy < 4;
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (TempBlock b : BLOCKS) {
            if (!b.placed) continue;
            ServerLevel level = event.getServer().getLevel(b.dim);
            if (level != null) crumble(level, b);
        }
        BLOCKS.clear();
        MISTS.clear();
    }

    private WorldEffects() {}
}
