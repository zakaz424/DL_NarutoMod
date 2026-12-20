package net.chakrajutsu.item;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.entity.DummyEntity;
import net.chakrajutsu.entity.ModEntities;

/** Тренировочный манекен в руках: ставится, как стойка для брони, лицом к тому, кто ставит. */
public class DummyItem extends Item {
    public DummyItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = level.getBlockState(ctx.getClickedPos()).canBeReplaced() ? ctx.getClickedPos() : ctx.getClickedPos().relative(ctx.getClickedFace());
        Vec3 at = Vec3.atBottomCenterOf(pos);
        AABB body = ModEntities.DUMMY.get().getDimensions().makeBoundingBox(at);
        if (!level.noCollision(null, body.deflate(0.01)) || !level.getEntities(null, body).isEmpty()) return InteractionResult.FAIL;
        if (!level.isClientSide) {
            DummyEntity dummy = new DummyEntity(ModEntities.DUMMY.get(), level);
            dummy.setPos(at);
            Player p = ctx.getPlayer();
            dummy.face(p == null ? 0f : Math.round((p.getYRot() + 180f) / 45f) * 45f);
            level.addFreshEntity(dummy);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.ARMOR_STAND_PLACE, SoundSource.BLOCKS, 0.75f, 0.8f);
            if (p != null) p.displayClientMessage(dummy.describe(), true);
            ctx.getItemInHand().consume(1, p);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 4; i++) lines.add(Component.translatable("item.chakrajutsu.training_dummy.tip" + i).withStyle(ChatFormatting.GRAY));
    }
}
