package net.chakrajutsu.course;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ворота трассы: блок старта, отметки или финиша и зона над ним, которую надо пересечь. Ширина — поперёк направления блока (куда бежать),
 * высота — над блоком; толщина зоны — один блок. Блок повернули — повернулись и ворота.
 */
public record Gate(BlockPos pos, Direction facing, int width, int height) {
    public static final int WIDTH_MIN = 1, WIDTH_MAX = 32, HEIGHT_MIN = 1, HEIGHT_MAX = 16;
    /** Новые ворота: три блока в ширину и в высоту. */
    public static final int WIDTH_DEFAULT = 3, HEIGHT_DEFAULT = 3;

    public Gate {
        facing = facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
        width = Mth.clamp(width, WIDTH_MIN, WIDTH_MAX);
        height = Mth.clamp(height, HEIGHT_MIN, HEIGHT_MAX);
    }

    /** Зона ворот в мире: от самого блока вверх на height блоков над ним, по ширине — поровну в обе стороны от блока. */
    public AABB zone() {
        return zone(pos, facing, width, height);
    }

    public static AABB zone(BlockPos pos, Direction facing, int width, int height) {
        Direction side = facing.getClockWise();
        double half = width / 2.0;
        double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5;
        double hx = side.getAxis() == Direction.Axis.X ? half : 0.5, hz = side.getAxis() == Direction.Axis.Z ? half : 0.5;
        return new AABB(cx - hx, pos.getY(), cz - hz, cx + hx, pos.getY() + 1 + height, cz + hz);
    }

    /** Куда ставить бегущего заново (ступни): на блок, лицом по ходу трассы. */
    public Vec3 spawn() {
        return new Vec3(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
    }

    public float yaw() {
        return facing.toYRot();
    }

    public Gate withSize(int width, int height) {
        return new Gate(pos, facing, width, height);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putLong("pos", pos.asLong());
        t.putInt("facing", facing.get2DDataValue());
        t.putInt("width", width);
        t.putInt("height", height);
        return t;
    }

    public static Gate load(CompoundTag t) {
        return new Gate(BlockPos.of(t.getLong("pos")), Direction.from2DDataValue(t.getInt("facing")), t.getInt("width"), t.getInt("height"));
    }
}
