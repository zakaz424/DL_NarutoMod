package net.chakrajutsu.entity;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.item.KunaiItem;
import net.chakrajutsu.item.ModItems;
import net.neoforged.neoforge.event.EventHooks;
import org.joml.Vector3f;

/**
 * Брошенный кунай: летит быстро и почти прямо, врагов ранит и пролетает насквозь, не теряя скорости, втыкается в первый
 * блок. Воткнутый подбирают только рукой: ПКМ по нему с пустой рукой.
 */
public class ThrownKunai extends AbstractArrow {
    private static final float DAMAGE = 6f;
    /** Воткнутый лежит столько тиков (5 минут, как обычный предмет). */
    private static final int LIE_TICKS = 6000;

    /** Какой именно кунай летит — для отрисовки (обычный, Кирико). */
    private static final EntityDataAccessor<ItemStack> SHOWN = SynchedEntityData.defineId(ThrownKunai.class, EntityDataSerializers.ITEM_STACK);

    /** Скорость, с которой вылетел заряженный чакрой (ноль — обычный бросок): ванильный пакет быстрее 3,9 по оси не передаёт. */
    private static final EntityDataAccessor<Vector3f> LAUNCH = SynchedEntityData.defineId(ThrownKunai.class, EntityDataSerializers.VECTOR3);

    /** Кого этим броском уже задел: второй раз не ранит. */
    private final IntOpenHashSet struck = new IntOpenHashSet();
    private int lying;
    /** Грань блока, в которую воткнулся (знает только клиент, который видел удар) — чтобы наклон не вытащил остриё. */
    private net.minecraft.core.Direction face;

    public ThrownKunai(EntityType<? extends ThrownKunai> type, Level level) {
        super(type, level);
    }

    public ThrownKunai(Level level, LivingEntity owner, ItemStack stack) {
        super(ModEntities.KUNAI.get(), owner, level, stack, null);
        pickup = owner instanceof Player p && p.hasInfiniteMaterials() ? Pickup.CREATIVE_ONLY : Pickup.ALLOWED;
        entityData.set(SHOWN, getPickupItemStackOrigin().copy());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SHOWN, new ItemStack(ModItems.KUNAI.get()));
        builder.define(LAUNCH, new Vector3f());
    }

    /**
     * Чакра руки разгоняет кунай настолько, чтобы от одной скорости он бил на more сильнее: урон растёт как квадрат скорости.
     */
    public void hasten(float more) {
        if (more <= 0f) return;
        setDeltaMovement(getDeltaMovement().scale(Math.sqrt(1 + more / DAMAGE)));
        entityData.set(LAUNCH, getDeltaMovement().toVector3f());
    }

    private boolean hastened() {
        return entityData.get(LAUNCH).lengthSquared() > 0f;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (LAUNCH.equals(key) && level().isClientSide && tickCount == 0 && hastened()) setDeltaMovement(new Vec3(entityData.get(LAUNCH)));
    }

    /** Скорость с сервера урезана: пока летит туда же, своя точнее. Отбили — летит обычной. */
    @Override
    public void lerpMotion(double x, double y, double z) {
        if (hastened() && !inGround && getDeltaMovement().dot(new Vec3(x, y, z)) > 0) return;
        super.lerpMotion(x, y, z);
    }

    /** Быстрее броска от руки — бьёт сильнее, как квадрат скорости; медленнее — как обычно. */
    private float damage() {
        double pace = getDeltaMovement().length() / KunaiItem.THROW_SPEED;
        return DAMAGE * (float) Math.max(1, pace * pace);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(SHOWN, getPickupItemStackOrigin().copy());
    }

    public ItemStack shown() {
        return entityData.get(SHOWN);
    }

    /**
     * Врагов на пути этого тика ищет сам, до стены: ванильная стрела, пробив кого-то, в тот же тик забывает про блок за ним
     * и пролетает сквозь стену. Остальной полёт и блоки — ванильные (findHitEntity пуст).
     */
    @Override
    public void tick() {
        if (!level().isClientSide && !inGround && !isNoPhysics()) strikeThrough();
        if (!isRemoved()) super.tick();
    }

    private void strikeThrough() {
        Vec3 from = position(), way = getDeltaMovement(), to = from.add(way);
        HitResult wall = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
        while (!isRemoved()) {
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(level(), this, from, to, getBoundingBox().expandTowards(way).inflate(1.0), this::canHitEntity);
            if (hit == null) return;
            // Отбили кунаем или отразило само существо — дальше летит уже в другую сторону.
            if (EventHooks.onProjectileImpact(this, hit) || hitTargetOrDeflectSelf(hit) != ProjectileDeflection.NONE) return;
            if (getDeltaMovement() != way && !getDeltaMovement().equals(way)) return; // щит остановил
        }
    }

    @Override
    protected EntityHitResult findHitEntity(Vec3 start, Vec3 end) {
        return null;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && !struck.contains(target.getId())
                && !(target instanceof Player p && getOwner() instanceof Player owner && !owner.canHarmPlayer(p));
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity(), owner = getOwner();
        struck.add(target.getId());
        DamageSource source = damageSources().trident(this, owner == null ? this : owner);
        boolean shield = target instanceof LivingEntity l && l.isDamageSourceBlocked(source);
        if (owner instanceof LivingEntity l) l.setLastHurtMob(target);
        target.hurt(source, damage());
        if (shield) {
            setDeltaMovement(getDeltaMovement().scale(-0.1));
            hasImpulse = true;
        } else {
            playSound(SoundEvents.TRIDENT_HIT, 0.8f, 1.5f);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        face = result.getDirection();
        struck.clear();
        if (!level().isClientSide) entityData.set(LAUNCH, new Vector3f());
    }

    @Override
    protected void tickDespawn() {
        if (++lying >= LIE_TICKS) discard();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.02;
    }

    @Override
    protected float getWaterInertia() {
        return 0.85f;
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.TRIDENT_HIT_GROUND;
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(ModItems.KUNAI.get());
    }

    // ------------------------------------------------------------------ подобрать

    /** Пробежал рядом — не подобрал: только рукой. */
    @Override
    public void playerTouch(Player player) {}

    public boolean stuck() {
        return inGround;
    }

    /** Грань, в которую он воткнут, или null. */
    public net.minecraft.core.Direction face() {
        return face;
    }

    /** Воткнутый виден прицелу. */
    @Override
    public boolean isPickable() {
        return inGround;
    }

    @Override
    public float getPickRadius() {
        return inGround ? 0.25f : 0f;
    }

    /** Удар по кунаю ничего не делает; «не атакуемую» стрелу сервер счёл бы взломом и отключил бы игрока. */
    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        return true;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!inGround || hand != InteractionHand.MAIN_HAND || pickup != Pickup.ALLOWED && !player.hasInfiniteMaterials()) return InteractionResult.PASS;
        // В слоте один кунай: пустая рука берёт его в себя, рука с кунаем — в свободный слот; места нет — остаётся торчать.
        ItemStack held = player.getMainHandItem();
        int slot = held.isEmpty() ? player.getInventory().selected : held.getItem() instanceof KunaiItem ? player.getInventory().getFreeSlot() : -1;
        if (slot < 0) return InteractionResult.PASS;
        if (!level().isClientSide) {
            player.getInventory().setItem(slot, getPickupItem());
            playSound(SoundEvents.ITEM_PICKUP, 0.4f, 1.4f);
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
}
