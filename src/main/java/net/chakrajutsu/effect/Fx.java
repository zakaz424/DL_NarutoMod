package net.chakrajutsu.effect;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.chakrajutsu.network.FxPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Свои пиксельные частицы вместо ванильных (хозяин 23.12: «от ванильных частиц стоит отказаться … все эффекты должны быть пиксельными,
 * как свет глаз»). Те же аргументы, что у sendParticles / addParticle: вызов меняется на Fx.send / Fx.add, а клиент рисует квадратные
 * пиксели своим рендером (client.PixelFx). Тип частицы задаёт только вид: облачко, крошка блока, капля, искра, огонёк, чакра, удар, вспышка.
 * Техники (огонь, туман, дым двойника и т. п.) этим не переведены — их вид пока не трогаем.
 */
public final class Fx {
    public static final int PUFF = 0, BLOCK = 1, WATER = 2, SPARK = 3, FIRE = 4, CHAKRA = 5, HIT = 6, FLASH = 7, SMOKE = 8,
            /** Клочья чакры: стягиваются к точке; рвутся от неё (client.ChakraScraps). */
            GATHER = 9, BURST = 10;
    private static final double RANGE = 64.0;

    private Fx() {}

    /** Вид пикселя для этого типа частицы и его цвет: {вид, 0xRRGGBB}; null — своего вида нет, остаётся как было. */
    static int[] style(ParticleOptions t, Level level, double x, double y, double z) {
        var type = t.getType();
        if (t instanceof BlockParticleOption b) {
            int c = b.getState().getMapColor(level, net.minecraft.core.BlockPos.containing(x, y, z)).col;
            return new int[]{BLOCK, c == 0 ? 0x8A7B66 : c};
        }
        if (type == ParticleTypes.CLOUD || type == ParticleTypes.POOF || type == ParticleTypes.GUST || type == ParticleTypes.WHITE_ASH) return new int[]{PUFF, 0xEDEDED};
        if (type == ParticleTypes.SMOKE || type == ParticleTypes.LARGE_SMOKE) return new int[]{SMOKE, 0x6E6E6E};
        if (type == ParticleTypes.SPLASH || type == ParticleTypes.DRIPPING_WATER || type == ParticleTypes.FALLING_WATER || type == ParticleTypes.BUBBLE_POP
                || type == ParticleTypes.FISHING || type == ParticleTypes.BUBBLE) return new int[]{WATER, 0x5A8FF0};
        if (type == ParticleTypes.ELECTRIC_SPARK) return new int[]{SPARK, 0xE6F4FF};
        if (type == ParticleTypes.FLAME || type == ParticleTypes.SMALL_FLAME || type == ParticleTypes.LAVA) return new int[]{FIRE, 0xFF7A1E};
        if (type == ParticleTypes.END_ROD || type == ModParticles.CHAKRA.get()) return new int[]{CHAKRA, 0x4AA8FF};
        if (type == ParticleTypes.CRIT || type == ParticleTypes.SWEEP_ATTACK || type == ParticleTypes.ENCHANTED_HIT) return new int[]{HIT, 0xFFFFFF};
        if (type == ParticleTypes.DAMAGE_INDICATOR) return new int[]{HIT, 0xC23B3B};
        if (type == ParticleTypes.EXPLOSION || type == ParticleTypes.FLASH || type == ParticleTypes.EXPLOSION_EMITTER) return new int[]{FLASH, 0xFFFFFF};
        return null;
    }

    /** Как ServerLevel.sendParticles: всем рядом. */
    public static int send(ServerLevel level, ParticleOptions type, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        int[] s = style(type, level, x, y, z);
        if (s == null) return level.sendParticles(type, x, y, z, count, dx, dy, dz, speed);
        FxPayload msg = new FxPayload((byte) s[0], s[1], x, y, z, (short) Math.min(count, 512), (float) dx, (float) dy, (float) dz, (float) speed);
        // Как ванильные частицы: каждому игроку этого мира рядом (по level.players(), а не по списку сервера).
        for (net.minecraft.server.level.ServerPlayer to : level.players())
            if (to.distanceToSqr(x, y, z) <= RANGE * RANGE) PacketDistributor.sendToPlayer(to, msg);
        return 1;
    }

    /**
     * Клочья чакры стягиваются к точке: radius — откуда летят (блоков), length — длина в пикселях, seconds — сколько летят. Точка держится за who.
     * В FxPayload поле color здесь — номер сущности, dx и dy — радиус и длина, speed — секунды.
     */
    public static void gather(ServerLevel level, net.minecraft.world.entity.Entity who, double x, double y, double z, int count, double radius, double length, double seconds) {
        near(level, new FxPayload((byte) GATHER, who.getId(), x, y, z, (short) count, (float) radius, (float) length, 0f, (float) seconds));
    }

    /** Выплеск: клочья рвутся от точки на reach блоков, тормозят и рассыпаются. */
    public static void burst(ServerLevel level, double x, double y, double z, int count, double reach, double length) {
        near(level, new FxPayload((byte) BURST, 0, x, y, z, (short) count, (float) reach, (float) length, 0f, 0f));
    }

    private static void near(ServerLevel level, FxPayload msg) {
        for (ServerPlayer to : level.players()) if (to.distanceToSqr(msg.x(), msg.y(), msg.z()) <= RANGE * RANGE) PacketDistributor.sendToPlayer(to, msg);
    }

    /** Как ServerLevel.sendParticles для одного игрока. */
    public static boolean send(ServerLevel level, ServerPlayer to, ParticleOptions type, boolean force, double x, double y, double z, int count,
                               double dx, double dy, double dz, double speed) {
        int[] s = style(type, level, x, y, z);
        if (s == null) return level.sendParticles(to, type, force, x, y, z, count, dx, dy, dz, speed);
        if (to.level() != level || to.distanceToSqr(x, y, z) > (force ? 512 * 512 : RANGE * RANGE)) return false;
        PacketDistributor.sendToPlayer(to, new FxPayload((byte) s[0], s[1], x, y, z, (short) Math.min(count, 512), (float) dx, (float) dy, (float) dz, (float) speed));
        return true;
    }

    /** Как Level.addParticle на клиенте: один пиксель с этой скоростью. */
    public static void add(Level level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
        if (!level.isClientSide()) return;
        int[] s = style(type, level, x, y, z);
        if (s == null) {
            level.addParticle(type, x, y, z, vx, vy, vz);
            return;
        }
        net.chakrajutsu.client.PixelFx.spawn(new FxPayload((byte) s[0], s[1], x, y, z, (short) 0, (float) vx, (float) vy, (float) vz, 1f));
    }
}
