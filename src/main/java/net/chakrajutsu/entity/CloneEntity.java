package net.chakrajutsu.entity;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.chakrajutsu.chakra.ModAttachments;

/**
 * Двойник из Бушин но Дзюцу: выглядит как хозяин (скин и имя), отвлекает противника (DistractGoal), складывает печати
 * вместе с хозяином и повторяет вид его чакры (CloneRenderer, CloneEcho): самой чакры в нём нет, сенсорика его не чувствует. Исчезает в облаке дыма
 * от любого удара или по истечении времени. Хозяин медитирует — двойники сидят в той же позе.
 */
public class CloneEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    /** Сидит в позе лотоса: хозяин медитирует. */
    private static final EntityDataAccessor<Boolean> SITS = SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.BOOLEAN);
    /** За сколько тиков садится и встаёт; как у самого игрока (BodyPose.SIT_TIME). */
    private static final float SIT_TICKS = 9f;
    /** Насколько сел (0…1) в этом тике и в прошлом — только на клиенте. */
    private float sit, sitO;

    /** Живые двойники по хозяевам, только на сервере: чтобы каждый тик не искать их по миру. */
    private static final Map<UUID, List<CloneEntity>> BY_OWNER = new HashMap<>();

    private int lifetime = 400;
    /** Теневой клон (Кагэ Бушин): плотный, бьёт, несёт свою долю чакры хозяина; при рассеивании остаток возвращается. */
    private boolean shadow;
    private float share;

    private static final EntityDataAccessor<Boolean> SHADOW = SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.BOOLEAN);

    public boolean shadow() {
        return entityData.get(SHADOW);
    }

    public float share() {
        return share;
    }

    /** Сделать теневым: удар damage, доля чакры share (уже снята с хозяина). */
    public void makeShadow(float damage, float share) {
        shadow = true;
        this.share = share;
        entityData.set(SHADOW, true);
        var a = getAttribute(Attributes.ATTACK_DAMAGE);
        if (a != null) a.setBaseValue(damage);
        goalSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.MeleeAttackGoal(this, 1.25, true));
        targetSelector.addGoal(1, new ShadowTargetGoal());
    }

    /** Цель теневого клона: тот, кто бил хозяина, или кого бил хозяин; не хозяин и не его клоны. */
    private final class ShadowTargetGoal extends Goal {
        @Override
        public boolean canUse() {
            if (!(ownerId().map(level()::getPlayerByUUID).orElse(null) instanceof Player owner)) return false;
            net.minecraft.world.entity.LivingEntity t = owner.getLastHurtByMob();
            if (!fits(owner, t)) t = owner.getLastHurtMob();
            if (!fits(owner, t)) return false;
            setTarget(t);
            return true;
        }

        private boolean fits(Player owner, net.minecraft.world.entity.LivingEntity t) {
            return t != null && t.isAlive() && t != owner && !(t instanceof CloneEntity c && c.ownerId().equals(ownerId())) && t.distanceToSqr(CloneEntity.this) < 24 * 24;
        }

        @Override
        public boolean canContinueToUse() {
            var t = getTarget();
            return t != null && t.isAlive() && t.distanceToSqr(CloneEntity.this) < 32 * 32;
        }
    }

    public CloneEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(SITS, false);
        builder.define(SHADOW, false);
    }

    public void setup(Player owner, int lifetime) {
        entityData.set(OWNER, Optional.of(owner.getUUID()));
        setCustomName(owner.getName());
        copyLook(owner);
        for (EquipmentSlot slot : EquipmentSlot.values()) setDropChance(slot, 0f);
        this.lifetime = lifetime;
        BY_OWNER.values().removeIf(list -> {
            list.removeIf(c -> c.isRemoved() || c.getServer() != getServer());
            return list.isEmpty();
        });
        BY_OWNER.computeIfAbsent(owner.getUUID(), id -> new ArrayList<>()).add(this);
    }

    /** Двойники игрока в его мире. */
    public static List<CloneEntity> of(ServerPlayer owner) {
        List<CloneEntity> all = BY_OWNER.get(owner.getUUID());
        if (all == null) return List.of();
        List<CloneEntity> here = new ArrayList<>(all.size());
        for (CloneEntity c : all) if (!c.isRemoved() && c.level() == owner.level()) here.add(c);
        return here;
    }

    public Optional<UUID> ownerId() {
        return entityData.get(OWNER);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new SitGoal());
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new DistractGoal(this));
        // Хозяин погиб или далеко — просто бродит.
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    /** Хозяин медитирует — двойник садится на своём месте так же (на воде — на её поверхности) и встаёт вместе с ним. Это только вид. */
    private final class SitGoal extends Goal {
        SitGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return ownerId().map(level()::getPlayerByUUID).orElse(null) instanceof ServerPlayer owner && owner.getData(ModAttachments.CAST).lotus;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            getNavigation().stop();
            setTarget(null);
        }

        @Override
        public void tick() {
            double surface = surface();
            boolean water = !Double.isNaN(surface);
            setNoGravity(water);
            if (water) setPos(getX(), getY() + Mth.clamp(surface - getY(), -0.15, 0.15), getZ());
            if (water || onGround()) setDeltaMovement(0, Math.min(0, water ? 0 : getDeltaMovement().y), 0);
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            setXRot(0f);
            entityData.set(SITS, water ? Math.abs(surface - getY()) < 0.2 : onGround() || entityData.get(SITS));
        }

        @Override
        public void stop() {
            setNoGravity(false);
            entityData.set(SITS, false);
        }

        /** Поверхность воды, в которой или над самой которой он стоит, или NaN. */
        private double surface() {
            BlockPos at = BlockPos.containing(getX(), getY() - 0.1, getZ());
            double top = Double.NaN;
            for (int up = 0; up < 4; up++, at = at.above()) {
                FluidState fluid = level().getFluidState(at);
                if (!fluid.is(FluidTags.WATER)) break;
                top = at.getY() + fluid.getHeight(level(), at);
            }
            return top;
        }
    }

    /** Насколько сел, плавно (0…1). */
    public float sit(float partialTick) {
        float t = Mth.lerp(partialTick, sitO, sit);
        return t * t * (3f - 2f * t);
    }

    /** Замахи: у обычных мобов взмах руки сам не идёт. */
    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            sitO = sit;
            sit = Mth.clamp(sit + (entityData.get(SITS) ? 1f : -1f) / SIT_TICKS, 0f, 1f);
            return;
        }
        if (--lifetime <= 0) poof();
        else ownerId().map(level()::getPlayerByUUID).ifPresent(this::copyLook);
    }

    private static final EquipmentSlot[] LOOK = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** Что из этого у хозяина уже повторено (его предметы, а не наши копии). */
    private final Map<EquipmentSlot, ItemStack> copied = new EnumMap<>(EquipmentSlot.class);

    /**
     * Хозяин сменил предмет в руке или броню — у двойника то же. Это только вид: предмет из двойника не выпадает, а чары
     * на броне лишь блестят, но не работают.
     */
    private void copyLook(Player owner) {
        for (EquipmentSlot slot : LOOK) {
            ItemStack worn = owner.getItemBySlot(slot);
            if (ItemStack.matches(worn, copied.getOrDefault(slot, ItemStack.EMPTY))) continue;
            copied.put(slot, worn.copy());
            ItemStack look = worn.copy();
            if (slot.isArmor() && look.hasFoil()) {
                look.remove(DataComponents.ENCHANTMENTS);
                look.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            setSilent(true); // без звука надевания
            setItemSlot(slot, look);
            setSilent(false);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) return false;
        // Теневой клон приземляется, как хозяин: падение его не рассеивает.
        if (shadow && source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) return false;
        poof();
        return true;
    }

    private void poof() {
        giveBack();
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1.0, getZ(), 20, 0.3, 0.6, 0.3, 0.02);
        }
        playSound(SoundEvents.PUFFER_FISH_BLOW_OUT, 1.0f, 1.2f);
        discard();
    }

    /** Остаток чакры теневого клона возвращается хозяину (один раз). */
    private void giveBack() {
        if (!shadow || share <= 0f || level().isClientSide) return;
        if (ownerId().map(level()::getPlayerByUUID).orElse(null) instanceof ServerPlayer owner) {
            var c = owner.getData(ModAttachments.CHAKRA);
            c.setBody(c.body() + share);
        }
        share = 0f;
    }

    @Override
    public void remove(RemovalReason reason) {
        giveBack();
        super.remove(reason);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }
}
