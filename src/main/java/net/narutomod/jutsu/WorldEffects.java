package net.narutomod.jutsu;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.narutomod.NarutoMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Временные следы техник в мире: блоки земляной стены (поднимаются по рядам и потом осыпаются)
 * и облака тумана. Живут только пока сервер запущен; при остановке стены убираются.
 */
@EventBusSubscriber(modid = NarutoMod.MODID)
public final class WorldEffects {
    private static final class TempBlock {
        final ResourceKey<Level> dim;
        final BlockPos pos;
        final BlockState state;
        final long placeAt, removeAt;
        boolean placed;

        TempBlock(ResourceKey<Level> dim, BlockPos pos, BlockState state, long placeAt, long removeAt) {
            this.dim = dim;
            this.pos = pos;
            this.state = state;
            this.placeAt = placeAt;
            this.removeAt = removeAt;
        }
    }

    private record Mist(ResourceKey<Level> dim, Vec3 center, double radius, long from, long until, UUID owner) {
        /** Облако расползается от создателя первые секунды. */
        double radiusAt(long now) {
            return radius * mistGrowth(now - from);
        }
    }

    /** Доля полного радиуса тумана через age тиков (общая для клиента и сервера). */
    public static double mistGrowth(double age) {
        return Math.min(1.0, 0.25 + age / 50.0);
    }

    private static final List<TempBlock> BLOCKS = new ArrayList<>();
    private static final List<Mist> MISTS = new ArrayList<>();

    public static void addTempBlock(ServerLevel level, BlockPos pos, BlockState state, long placeAt, long removeAt) {
        BLOCKS.add(new TempBlock(level.dimension(), pos.immutable(), state, placeAt, removeAt));
    }

    public static void addMist(ServerLevel level, Vec3 center, double radius, int ticks, UUID owner) {
        MISTS.add(new Mist(level.dimension(), center, radius, level.getGameTime(), level.getGameTime() + ticks, owner));
        syncMists(level);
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
        List<net.narutomod.network.MistPayload.Cloud> list = new ArrayList<>();
        for (Mist m : MISTS) {
            if (!m.dim.equals(p.level().dimension())) continue;
            list.add(new net.narutomod.network.MistPayload.Cloud(m.center.x, m.center.y, m.center.z, (float) m.radius, (int) (now - m.from),
                    m.owner.equals(p.getUUID())));
        }
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new net.narutomod.network.MistPayload(list));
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
            if (b.placed && now >= b.removeAt) {
                crumble(level, b);
                it.remove();
            }
        }
    }

    private static void crumble(ServerLevel level, TempBlock b) {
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
