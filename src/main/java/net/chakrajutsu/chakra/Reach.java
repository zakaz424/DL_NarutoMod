package net.chakrajutsu.chakra;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Куда достаёт движение. Общее для клиента (рывок, прыжок на цель, магнит к земле) и автотестов.
 * <ul>
 *   <li>Вниз рваться легче, чем вверх: спуск помогает падение, и в длину пути идёт только его доля (DOWN_SHARE).</li>
 *   <li>Блок ниже ног тоже цель прыжка и рывка, если смотришь на него сверху (LOWER, LOWER_PITCH).</li>
 *   <li>Магнит к земле на бегу (сошёл с края) работает, только если опора не глубже MAGNET_DEPTH блоков и под ногами не лава,
 *   не огонь и не магма: туда по своей воле не прыгают.</li>
 * </ul>
 */
public final class Reach {
    /** Магнит к земле: опора не глубже стольких блоков под ступнями. */
    public static final int MAGNET_DEPTH = 5;
    /** Какая доля спуска идёт в длину рывка. */
    public static final double DOWN_SHARE = 0.35;
    /** Цель ниже ног хотя бы на столько блоков — спуск, а не пол под ногами; смотреть вниз хотя бы на столько градусов. */
    public static final double LOWER = 0.9;
    public static final float LOWER_PITCH = 20f;

    /** Длина пути для рывка из from в to: подъём — полностью, спуск — долей DOWN_SHARE. */
    public static double cost(Vec3 from, Vec3 to) {
        double h = to.subtract(from).horizontalDistance(), dy = to.y - from.y;
        double up = dy >= 0 ? dy : -dy * DOWN_SHARE;
        return Math.sqrt(h * h + up * up);
    }

    /** Блок, верх которого на dy ниже ступней, — цель спуска, если взгляд опущен на pitch градусов. */
    public static boolean lower(double dy, float pitch) {
        return dy <= -LOWER && pitch >= LOWER_PITCH;
    }

    /** Опасно ступать: лава, огонь, магма, кактус, ягодный куст. */
    public static boolean hazard(BlockState state) {
        return state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES) || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE);
    }

    /**
     * Можно ли тянуть к земле: под ступнями feet не глубже depth блоков есть опора (блок или вода), и это не лава, огонь или магма.
     * Пусто на всю глубину — обычное падение.
     */
    public static boolean magnetSafe(Level level, Vec3 feet, int depth) {
        for (int i = 0; i <= depth; i++) {
            BlockPos pos = BlockPos.containing(feet.x, feet.y - 0.01 - i, feet.z);
            BlockState state = level.getBlockState(pos);
            if (hazard(state)) return false;
            if (!state.getFluidState().isEmpty() || !state.getCollisionShape(level, pos).isEmpty()) return true;
        }
        return false;
    }

    private Reach() {}
}
