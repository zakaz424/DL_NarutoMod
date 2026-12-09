package net.narutomod.entity;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/**
 * Огненный шар Гокакю. Летит как файрбол, при попадании — огненный взрыв,
 * который поджигает и ранит, но не ломает блоки. Радиус зависит от влитой чакры.
 */
public class FireballJutsuEntity extends SmallFireball {
    private float power = 1.0f;

    public FireballJutsuEntity(EntityType<? extends SmallFireball> type, Level level) {
        super(type, level);
    }

    public void setPower(float power) {
        this.power = power;
    }

    @Override
    protected ParticleOptions getTrailParticle() {
        return ParticleTypes.FLAME;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount > 100) {
            discard(); // не летит бесконечно
        }
    }

    @Override
    protected void onHit(HitResult result) {
        if (!level().isClientSide) {
            float radius = 1.0f + 1.0f * power;
            level().explode(this, getX(), getY(), getZ(), radius, true, Level.ExplosionInteraction.NONE);
            discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Power", power);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Power")) power = tag.getFloat("Power");
    }
}
