package net.narutomod.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Огненный шар Гокакю. Состоит из частиц пламени и тем больше, чем больше влито чакры и чем лучше контроль;
 * при слабом контроле шар бесформенный, виляет и бьёт непредсказуемо.
 * По пути поджигает задетых; при попадании — огненный удар (6–16 урона), поджог вокруг, блоки не ломает.
 */
public class FireballJutsuEntity extends SmallFireball {
    /** Сила 0…1 (синхронизируется: клиент рисует шар нужного размера). */
    private static final EntityDataAccessor<Float> POWER =
            SynchedEntityData.defineId(FireballJutsuEntity.class, EntityDataSerializers.FLOAT);

    /** Размер от контроля: лучше контроль — крупнее шар (0.75…1.25). */
    private static final EntityDataAccessor<Float> SCALE =
            SynchedEntityData.defineId(FireballJutsuEntity.class, EntityDataSerializers.FLOAT);
    /** Бесформенность от слабого контроля 0…1: шар рыхлый, виляет, частицы рвутся в стороны. */
    private static final EntityDataAccessor<Float> CHAOS =
            SynchedEntityData.defineId(FireballJutsuEntity.class, EntityDataSerializers.FLOAT);

    public FireballJutsuEntity(EntityType<? extends SmallFireball> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(POWER, 0f);
        builder.define(SCALE, 1f);
        builder.define(CHAOS, 0f);
    }

    public void setPower(float power) {
        entityData.set(POWER, Mth.clamp(power, 0f, 1f));
    }

    public float power() {
        return entityData.get(POWER);
    }

    public void setControl(float scale, float chaos) {
        entityData.set(SCALE, Mth.clamp(scale, 0.5f, 1.5f));
        entityData.set(CHAOS, Mth.clamp(chaos, 0f, 1f));
    }

    public float scale() {
        return entityData.get(SCALE);
    }

    public float chaos() {
        return entityData.get(CHAOS);
    }

    /** Видимый радиус шара. */
    public float visualRadius() {
        return (0.35f + 0.9f * power()) * scale();
    }

    @Override
    protected ParticleOptions getTrailParticle() {
        return ParticleTypes.FLAME;
    }

    @Override
    public void tick() {
        super.tick();
        float chaos = chaos();
        if (chaos > 0 && !level().isClientSide) {
            // Слабый контроль: шар виляет и непредсказуемо меняет курс.
            Vec3 v = getDeltaMovement();
            double k = 0.07 * chaos;
            setDeltaMovement(v.add((random.nextDouble() - 0.5) * 2 * k, (random.nextDouble() - 0.5) * 2 * k, (random.nextDouble() - 0.5) * 2 * k));
            hurtMarked = true;
        }
        if (level().isClientSide) {
            spawnBallParticles();
            return;
        }
        // Поджигает всех, кого задевает по пути.
        AABB reach = getBoundingBox().inflate(visualRadius() * 0.6);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, reach, e -> e != getOwner())) {
            e.igniteForSeconds(3f);
        }
        if (tickCount > 100) discard(); // не летит бесконечно
    }

    private void spawnBallParticles() {
        RandomSource rnd = random;
        float r = visualRadius();
        Vec3 c = getBoundingBox().getCenter();
        float chaos = chaos();
        int count = 3 + (int) (power() * 10 * scale());
        for (int i = 0; i < count; i++) {
            double dx, dy, dz;
            do {
                dx = rnd.nextDouble() * 2 - 1;
                dy = rnd.nextDouble() * 2 - 1;
                dz = rnd.nextDouble() * 2 - 1;
            } while (dx * dx + dy * dy + dz * dz > 1);
            // Бесформенный шар: частицы то сбиваются к центру, то вылетают далеко за край.
            double s = 1.0 + (rnd.nextDouble() - 0.4) * 1.6 * chaos;
            double out = 0.02 + 0.12 * chaos * rnd.nextDouble();
            level().addParticle(ParticleTypes.FLAME, c.x + dx * r * s, c.y + dy * r * s, c.z + dz * r * s,
                    dx * out, dy * out, dz * out);
        }
        if (chaos > 0.3f && rnd.nextFloat() < chaos * 0.5f) {
            level().addParticle(ParticleTypes.SMOKE, c.x, c.y, c.z, (rnd.nextDouble() - 0.5) * 0.2, 0.05, (rnd.nextDouble() - 0.5) * 0.2);
        }
        if (rnd.nextFloat() < 0.3f) level().addParticle(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 0, 0.02, 0);
    }

    @Override
    protected void onHit(HitResult result) {
        if (level().isClientSide || isRemoved()) return;
        ServerLevel level = (ServerLevel) level();
        float t = power();
        float radius = (1.5f + 2.0f * t) * scale();
        float damage = 6f + 10f * t;
        Vec3 c = result.getLocation();
        Entity owner = getOwner();

        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(radius), e -> e != owner)) {
            double dist = e.getBoundingBox().getCenter().distanceTo(c);
            if (dist > radius + 0.5) continue;
            float falloff = (float) (1.0 - 0.5 * Math.min(1.0, dist / radius));
            e.hurt(damageSources().fireball(this, owner), damage * falloff);
            e.igniteForSeconds(4f + 4f * t);
        }

        // Огонь вокруг места удара.
        int fr = Mth.ceil(1.0f + t);
        BlockPos center = BlockPos.containing(c);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-fr, -1, -fr), center.offset(fr, 1, fr))) {
            if (random.nextFloat() < 0.35f && level.getBlockState(pos).isAir()
                    && BaseFireBlock.canBePlacedAt(level, pos, Direction.UP)) {
                level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
            }
        }

        level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, (int) (30 + 40 * t), radius * 0.4, radius * 0.4, radius * 0.4, 0.08);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 8, radius * 0.3, radius * 0.3, radius * 0.3, 0.02);
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6f + 0.6f * t, 1.3f);
        discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Power", power());
        tag.putFloat("Scale", scale());
        tag.putFloat("Chaos", chaos());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Power")) setPower(tag.getFloat("Power"));
        if (tag.contains("Scale")) setControl(tag.getFloat("Scale"), tag.getFloat("Chaos"));
    }
}
