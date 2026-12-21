package net.chakrajutsu.course;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Ворота на блоке: размер зоны (его видят и клиенты — рамка в творческом) и трасса, к которой блок относится. */
public final class CourseBlockEntity extends BlockEntity {
    public int width = Gate.WIDTH_DEFAULT, height = Gate.HEIGHT_DEFAULT;
    public UUID course;

    public CourseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.COURSE_GATE.get(), pos, state);
    }

    /** Новый размер: сохранить и показать клиентам. */
    public void resize(int width, int height) {
        this.width = width;
        this.height = height;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        tag.putInt("width", width);
        tag.putInt("height", height);
        if (course != null) tag.putUUID("course", course);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        if (tag.contains("width")) width = tag.getInt("width");
        if (tag.contains("height")) height = tag.getInt("height");
        course = tag.hasUUID("course") ? tag.getUUID("course") : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("width", width);
        tag.putInt("height", height);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
