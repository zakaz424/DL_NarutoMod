package net.chakrajutsu.chakra;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;

/** Поверхность воды под точкой (след на воде, client.WaterWake): сервер и автотесты считают так же. */
public final class WaterSurface {
    private WaterSurface() {}

    /** Высота открытой поверхности воды под (x, y, z) на глубину до блока или NaN: под водой и над сушей — NaN. */
    public static double at(Level level, double x, double y, double z) {
        for (int i = 0; i < 2; i++) {
            BlockPos pos = BlockPos.containing(x, y - 0.2 - i, z);
            FluidState f = level.getFluidState(pos);
            if (f.is(FluidTags.WATER) && level.getFluidState(pos.above()).isEmpty()) return pos.getY() + f.getHeight(level, pos);
        }
        return Double.NaN;
    }
}