package net.chakrajutsu.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Двойник из Бушин но Дзюцу: выглядит как хозяин (скин и имя), отвлекает противника (DistractGoal), складывает печати
 * вместе с хозяином и повторяет вид его чакры (CloneRenderer, CloneEcho): самой чакры в нём нет, сенсорика его не чувствует. Исчезает в облаке дыма
 * от любого удара или по истечении времени.
 */
public class CloneEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    /** Живые двойники по хозяевам, только на сервере: чтобы каждый тик не искать их по миру. */
    private static final Map<UUID, List<CloneEntity>> BY_OWNER = new HashMap<>();

    private int lifetime = 400;

    public CloneEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
    }

    public void setup(Player owner, int lifetime) {
        entityData.set(OWNER, Optional.of(owner.getUUID()));
        setCustomName(owner.getName());
        setItemSlot(EquipmentSlot.MAINHAND, owner.getMainHandItem().copy());
        setItemSlot(EquipmentSlot.OFFHAND, owner.getOffhandItem().copy());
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
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new DistractGoal(this));
        // Хозяин погиб или далеко — просто бродит.
        goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8f));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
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
        if (level().isClientSide) return;
        if (--lifetime <= 0) poof();
        else copyHands();
    }

    /** Хозяин сменил предмет в руке — у двойника в руке тот же. Это только вид: предмет из двойника не выпадает. */
    private void copyHands() {
        Player owner = ownerId().map(level()::getPlayerByUUID).orElse(null);
        if (owner == null) return;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
            ItemStack held = owner.getItemBySlot(slot);
            if (!ItemStack.matches(held, getItemBySlot(slot))) setItemSlot(slot, held.copy());
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) return false;
        poof();
        return true;
    }

    private void poof() {
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1.0, getZ(), 20, 0.3, 0.6, 0.3, 0.02);
        }
        playSound(SoundEvents.PUFFER_FISH_BLOW_OUT, 1.0f, 1.2f);
        discard();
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
