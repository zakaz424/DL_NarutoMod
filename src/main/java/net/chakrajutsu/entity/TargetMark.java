package net.chakrajutsu.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Пятно чакры тренировочной мишени (0.9.1.7, автор: «мишень должна иметь чарку в таком случае»): невидимое, неуязвимое, без ИИ и без физики.
 * Птица видит его как моба (MobChakra — по здоровью), и сквозь стены; на него сводится прицел кунаев (KunaiVolley) — бросок летит в лицо диска.
 * Снаряды сквозь него пролетают (не isPickable) и втыкаются в сам диск. Клоны, мобы и тайдзюцу его врагом не считают: он не Enemy, никого не бьёт,
 * под прицел тайдзюцу (Targeting.valid) не попадает. Не сохраняется — его ставит блок (TrainingTargetBlockEntity); блока нет — пропадает.
 */
public class TargetMark extends Mob {
    private BlockPos block = BlockPos.ZERO;

    public TargetMark(EntityType<? extends TargetMark> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
        setInvulnerable(true);
        setSilent(true);
        setNoAi(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0);
    }

    public static TargetMark at(ServerLevel level, BlockPos block, Vec3 at) {
        TargetMark m = new TargetMark(ModEntities.TARGET_MARK.get(), level);
        m.block = block;
        m.setPos(at.x, at.y - m.getBbHeight() / 2, at.z);
        level.addFreshEntity(m);
        return m;
    }

    @Override
    public void tick() {
        // Почти ничего: раз в секунду проверить, что мишень на месте (без ИИ, физики, огня и прочего, что тикает у живых).
        if (!level().isClientSide && ++tickCount % 20 == 0 && !(level().getBlockState(block).getBlock() instanceof net.chakrajutsu.course.TrainingTargetBlock)) discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean isEffectiveAi() {
        return false;
    }

    @Override
    public boolean attackable() {
        return false;
    }
}
