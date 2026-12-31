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
    /**
     * Теневой клон (Кагэ Бушин, 0.9.1.3, хозяин 25.12: «в клона можно запихнуть больше чакры и он выдерживал больше ударов»).
     * Несёт свою долю влитой в технику чакры: пополам ян (здоровье: удар списывает CHAKRA_PER_DAMAGE за единицу урона, кончилась — рассеялся)
     * и инь (техники и движение на чакре: кончилась — жив, но без чакры);
     * рассеялся сам (H, G, время) — остаток возвращается хозяину. У каждого свой приказ (Order), флаг техник и поведение — решает мозг (Brain).
     */
    private boolean shadow;
    /** Ян — здоровье клона (удары списывают её), инь — его чакра на техники и движение. */
    private float yang, yin;
    private boolean jutsuAllowed;
    /** Своя стойка клона (печати по порядку, -1 — нет); настройка — позже. */
    private int[] stance = new int[0];
    private net.chakrajutsu.brain.Order order = net.chakrajutsu.brain.Order.GUARD;
    private final net.chakrajutsu.brain.Brain brain = new net.chakrajutsu.brain.Brain();
    /** Удар в 1 урона списывает столько чакры клона. */
    public static final float CHAKRA_PER_DAMAGE = 2f;

    private static final EntityDataAccessor<Boolean> SHADOW = SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.BOOLEAN);
    /** Приказ и инь теневого клона — хозяину на клиенте: Подброс предсказывается без ожидания сервера (CloneToss). */
    private static final EntityDataAccessor<Integer> ORDER_ID = SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> YIN_LEFT = SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.FLOAT);

    /** Приказ, как его видит клиент. */
    public net.chakrajutsu.brain.Order syncedOrder() {
        return net.chakrajutsu.brain.Order.byId(entityData.get(ORDER_ID));
    }

    /** Инь клона, как её видит клиент. */
    public float syncedYin() {
        return entityData.get(YIN_LEFT);
    }

    public boolean shadow() {
        return entityData.get(SHADOW);
    }

    /** Сколько чакры ещё в клоне (ян + инь). */
    public float share() {
        return yang + yin;
    }

    public float yang() {
        return yang;
    }

    public float yin() {
        return yin;
    }

    /** Потратить инь клона (техники, движение на чакре): нет — false, клон жив, но без чакры. */
    public boolean spendYin(float v) {
        if (yin < v) return false;
        yin -= v;
        entityData.set(YIN_LEFT, yin);
        return true;
    }

    public int[] stance() {
        return stance;
    }

    public void stance(int[] seals) {
        stance = seals.clone();
    }

    public net.chakrajutsu.brain.Order order() {
        return order;
    }

    /** Приказ этому клону (не всем). */
    public void order(net.chakrajutsu.brain.Order o) {
        order = o;
        entityData.set(ORDER_ID, o.ordinal());
        brain.ordered(level().getGameTime());
        setPose(net.minecraft.world.entity.Pose.STANDING);
        getNavigation().stop();
    }

    public boolean jutsuAllowed() {
        return jutsuAllowed;
    }

    public void jutsuAllowed(boolean v) {
        jutsuAllowed = v;
    }

    private BrainGoal goal;

    /** Тело для мозга (тесты: цена тика). */
    public net.chakrajutsu.brain.Body body() {
        return goal;
    }

    public net.chakrajutsu.brain.Brain brain() {
        return brain;
    }

    /** Сделать теневым: удар damage, чакра (уже влита хозяином в технику), приказ и флаг техник сразу после появления. */
    public void makeShadow(float damage, float yang, float yin, net.chakrajutsu.brain.Order order, boolean jutsu) {
        shadow = true;
        this.yang = yang;
        this.yin = yin;
        this.order = order;
        this.jutsuAllowed = jutsu;
        entityData.set(SHADOW, true);
        entityData.set(ORDER_ID, order.ordinal());
        entityData.set(YIN_LEFT, yin);
        var a = getAttribute(Attributes.ATTACK_DAMAGE);
        if (a != null) a.setBaseValue(damage);
        goalSelector.addGoal(1, goal = new BrainGoal());
    }

    /** Мозгу — тело: этот клон. */
    private final class BrainGoal extends Goal implements net.chakrajutsu.brain.Body {
        private int attackCooldown;

        BrainGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return shadow;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (attackCooldown > 0) attackCooldown--;
            brain.tick(this);
            setTarget(brain.target());
        }

        @Override public net.minecraft.world.entity.LivingEntity self() { return CloneEntity.this; }

        @Override public net.minecraft.world.entity.LivingEntity leader() {
            return ownerId().map(level()::getPlayerByUUID).orElse(null);
        }

        @Override public int slot() {
            if (!(leader() instanceof ServerPlayer o)) return 0;
            int i = 0;
            for (CloneEntity c : of(o)) {
                if (c == CloneEntity.this) return i;
                if (c.shadow && c.order == order) i++; // строй — среди тех, у кого тот же приказ
            }
            return i;
        }

        @Override public int slots() {
            if (!(leader() instanceof ServerPlayer o)) return 1;
            int n = 0;
            for (CloneEntity c : of(o)) if (c.shadow && c.order == order) n++;
            return Math.max(1, n);
        }

        @Override public net.chakrajutsu.brain.Order order() { return order; }

        @Override public void reorder(net.chakrajutsu.brain.Order o) { CloneEntity.this.order(o); }

        @Override public boolean jutsuAllowed() { return jutsuAllowed; }

        /** Куда последний раз прокладывали путь и когда: место сдвинулось мало и путь ещё идёт — не пересчитывать каждый тик. */
        private net.minecraft.world.phys.Vec3 pathTo;
        private int pathAt;

        @Override public void moveTo(net.minecraft.world.phys.Vec3 to, double speed) {
            boolean fresh = pathTo != null && pathTo.distanceToSqr(to) < 0.5 && tickCount - pathAt < 20 && !getNavigation().isDone();
            if (fresh) { getNavigation().setSpeedModifier(speed); return; }
            pathTo = to;
            pathAt = tickCount;
            if (!getNavigation().moveTo(to.x, to.y, to.z, speed)) getMoveControl().setWantedPosition(to.x, to.y, to.z, speed); // путь не нашёлся вплотную — шаг напрямую
        }

        @Override public void stop() {
            pathTo = null;
            getNavigation().stop();
        }

        @Override public void attack(net.minecraft.world.entity.LivingEntity t) {
            double reach = getBbWidth() * 2f * getBbWidth() * 2f + t.getBbWidth() + 0.6;
            if (distanceToSqr(t) > reach) { if (getNavigation().isDone() || tickCount - pathAt >= 10) { pathAt = tickCount; pathTo = null; getNavigation().moveTo(t, 1.3); } }
            else {
                getNavigation().stop();
                if (attackCooldown <= 0) {
                    attackCooldown = 12;
                    swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    doHurtTarget(t);
                }
            }
        }

        @Override public void lookAt(net.minecraft.world.entity.LivingEntity t) {
            getLookControl().setLookAt(t, 30f, 30f);
        }

        @Override public java.util.List<net.minecraft.world.entity.LivingEntity> mates() {
            if (!(leader() instanceof ServerPlayer o)) return java.util.List.of(CloneEntity.this);
            java.util.List<net.minecraft.world.entity.LivingEntity> out = new ArrayList<>();
            for (CloneEntity c : of(o)) if (c.shadow && c.order == order) out.add(c);
            return out;
        }

        @Override public void crouch(boolean on) {
            var want = on ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING;
            if (getPose() != want && (getPose() == net.minecraft.world.entity.Pose.STANDING || getPose() == net.minecraft.world.entity.Pose.CROUCHING)) setPose(want);
            setShiftKeyDown(on);
        }
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Shadow", shadow);
        tag.putFloat("Yang", yang);
        tag.putFloat("Yin", yin);
        tag.putIntArray("Stance", stance);
        tag.putBoolean("Jutsu", jutsuAllowed);
        tag.putInt("Order", order.ordinal());
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.getBoolean("Shadow")) makeShadow((float) getAttributeValue(Attributes.ATTACK_DAMAGE), tag.getFloat("Yang"), tag.getFloat("Yin"),
                net.chakrajutsu.brain.Order.byId(tag.getInt("Order")), tag.getBoolean("Jutsu"));
        stance = tag.getIntArray("Stance");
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
        builder.define(ORDER_ID, 0);
        builder.define(YIN_LEFT, 0f);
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
        if (shadow) {
            // Удар списывает ян клона; кончилась — рассеялся (его инь вернётся хозяину).
            if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity by) brain.hurtBy(by);
            yang -= Math.max(1f, amount) * CHAKRA_PER_DAMAGE;
            if (yang > 0f) {
                playSound(SoundEvents.PLAYER_HURT, 0.6f, 1.2f);
                if (source.getEntity() != null) knockback(0.3, source.getEntity().getX() - getX(), source.getEntity().getZ() - getZ());
                return true;
            }
            yang = 0f;
        }
        poof();
        return true;
    }

    /** Рассеять по воле хозяина (H, G): остаток чакры возвращается. */
    public void dispel() {
        if (!level().isClientSide && !isRemoved()) poof();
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
        if (!shadow || yang + yin <= 0f || level().isClientSide) return;
        if (ownerId().map(level()::getPlayerByUUID).orElse(null) instanceof ServerPlayer owner) {
            owner.getData(ModAttachments.CHAKRA).regenSpirit(yang + yin); // платил инь — инь и возвращается
        }
        yang = 0f;
        yin = 0f;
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
