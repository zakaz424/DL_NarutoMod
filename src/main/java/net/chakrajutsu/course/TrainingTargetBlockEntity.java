package net.chakrajutsu.course;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.entity.TargetMark;

/**
 * Мишень держит своё пятно чакры (TargetMark) у лица диска: появляется, когда блок загружен, пропадает с ним. Само пятно не сохраняется —
 * его каждый раз ставит блок, так что дублей не бывает. Ничего не тикает: 100 мишеней не грузят сервер.
 */
public final class TrainingTargetBlockEntity extends BlockEntity {
    private TargetMark mark;

    public TrainingTargetBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.TRAINING_TARGET_BE.get(), pos, state);
    }

    /** Где пятно: чуть перед лицом диска, чтобы луч к нему не упирался в сам диск. */
    public static Vec3 markAt(BlockPos pos, BlockState state) {
        var m = state.getValue(TrainingTargetBlock.MOUNT);
        var f = state.getValue(TrainingTargetBlock.FACING);
        boolean d = state.getValue(TrainingTargetBlock.DIAG);
        return Vec3.atLowerCornerOf(pos).add(TargetDisc.center(m, f, d)).add(TargetDisc.normal(m, f, d).scale(0.12));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) server.getServer().tell(new net.minecraft.server.TickTask(server.getServer().getTickCount() + 1, this::place));
    }

    /** Мишень повернули: пятно переезжает к новому лицу. */
    public void moved() {
        if (mark != null && !mark.isRemoved()) { Vec3 at = markAt(worldPosition, getBlockState()); mark.setPos(at.x, at.y - mark.getBbHeight() / 2, at.z); }
    }

    private void place() {
        if (!(level instanceof ServerLevel server) || isRemoved() || mark != null && !mark.isRemoved()) return;
        if (!(getBlockState().getBlock() instanceof TrainingTargetBlock)) return;
        mark = TargetMark.at(server, worldPosition, markAt(worldPosition, getBlockState()));
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (mark != null) mark.discard();
        mark = null;
    }
}
