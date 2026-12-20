package net.chakrajutsu.entity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.Art;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.item.ModItems;
import net.chakrajutsu.jutsu.DummyBrain;

/**
 * Тренировочный манекен: с ним вступают в тайдзюцу, как с игроком (ПКМ вплотную или рывком), а он отвечает — защищается, атакует или и то и другое
 * (DummyBrain), с умением от ученика Академии до Санина. Раны, кровь, стойка и удары у него те же, что у игрока. Не умирает: через пару секунд после
 * боя снова цел. Shift + ПКМ пустой рукой меняет, что он делает, с предметом в руке — умение; Shift + удар пустой рукой убирает его обратно в предмет.
 */
public class DummyEntity extends Mob {
    /** Что делает в бою. AIR — учит защищаться в воздухе: бьёт апперкотами, подбрасывает, догоняет и ведёт воздушную серию, сам не защищается. */
    public enum Mode { DEFENCE, ATTACK, BOTH, AIR,
        /** Груша: ни одной метки не отбивает и не бьёт сам. */
        BAG;
        public boolean defends() { return this == DEFENCE || this == BOTH; }

        public boolean attacks() { return this != DEFENCE && this != BAG; }
    }

    /** Что он делает и как умело (Mode + 16 · Rank) — клиенту, для надписи над головой. */
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> SETUP =
            net.minecraft.network.syncher.SynchedEntityData.defineId(DummyEntity.class, net.minecraft.network.syncher.EntityDataSerializers.INT);

    /** Через столько тиков после последнего удара и вне боя — снова цел. */
    public static final int RESET = 40;

    private Mode mode = Mode.BOTH;
    private Rank rank = Rank.GENIN;
    private long hurtAt = Long.MIN_VALUE / 2;
    private boolean harmed;
    /** Куда смотрел, когда поставили: после боя поворачивается обратно. */
    private float home;
    /** Откуда взлетел за подброшенным; null — стоит на своём месте. */
    private Vec3 spot;
    private final DummyBrain brain = new DummyBrain(this);

    public DummyEntity(EntityType<? extends DummyEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        if (!level.isClientSide) train();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1024).add(Attributes.ATTACK_DAMAGE, 1).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.MOVEMENT_SPEED, 0);
    }

    public DummyBrain brain() {
        return brain;
    }

    public Mode mode() {
        return mode;
    }

    public Rank rank() {
        return rank;
    }

    public void set(Mode mode, Rank rank) {
        this.mode = mode;
        this.rank = rank;
        entityData.set(SETUP, mode.ordinal() + 16 * rank.ordinal());
        train();
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SETUP, Mode.BOTH.ordinal() + 16 * Rank.GENIN.ordinal());
    }

    /** Надпись над головой: «не защищается · Чунин». */
    public Component label() {
        int v = entityData.get(SETUP);
        Rank r = Rank.values()[Mth.clamp(v / 16, 0, Rank.values().length - 1)];
        return describe(Mode.values()[Mth.clamp(v % 16, 0, Mode.values().length - 1)]).append(" · ").append(Component.translatable(r.key()).withStyle(r.color));
    }

    private static net.minecraft.network.chat.MutableComponent describe(Mode m) {
        return Component.translatable("msg.chakrajutsu.dummy." + m.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** Умение по рангу: от него зависят очки, окно защиты, длина линий — по тем же формулам, что у игрока. */
    private void train() {
        ChakraData c = getData(ModAttachments.CHAKRA);
        float v = Rank.controlAt(rank.ordinal());
        c.setArt(Art.TAIJUTSU, v);
        c.setArt(Art.KENJUTSU, v);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1 + 0.75 * rank.ordinal());
    }

    /** Поставлен лицом к yaw. */
    public void face(float yaw) {
        home = yaw;
        turn(yaw, 0f);
    }

    private void turn(float yaw, float pitch) {
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        setXRot(pitch);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            yBodyRot = getYRot(); // тело сразу за взглядом: метки боя стоят на теле
            return;
        }
        Entity foe = DummyBrain.foe(this);
        if (foe != null) {
            turn((float) (Mth.atan2(foe.getZ() - getZ(), foe.getX() - getX()) * Mth.RAD_TO_DEG) - 90f, 0f);
            hurtAt = level().getGameTime();
        }
        brain.tick();
        if (foe == null && level().getGameTime() - hurtAt > RESET) {
            if (harmed || brain.wounded()) mend();
            if (getYRot() != home) turn(Mth.approachDegrees(getYRot(), home, 12f), 0f);
        }
    }

    /** Взлетает за подброшенным: оказывается рядом с ним, на той же высоте. */
    public void chase(LivingEntity to) {
        if (spot == null) spot = position();
        Vec3 back = spot.subtract(to.position()).multiply(1, 0, 1);
        back = back.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, to.getYRot()) : back.normalize();
        for (int i = 0; i < 8; i++) { // со своей стороны, а занято — с другой
            Vec3 at = to.position().add(back.yRot((i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * Mth.HALF_PI / 2).scale(BESIDE));
            if (!level().noCollision(this, getDimensions(getPose()).makeBoundingBox(at).deflate(0.01))) continue;
            puff();
            moveTo(at.x, at.y, at.z, getYRot(), 0f);
            setOnGround(false);
            setDeltaMovement(Vec3.ZERO);
            puff();
            return;
        }
    }

    /** Серия кончилась — обратно на своё место. */
    public void comeBack() {
        if (spot == null) return;
        puff();
        moveTo(spot.x, spot.y, spot.z, getYRot(), 0f);
        setDeltaMovement(Vec3.ZERO);
        fallDistance = 0;
        spot = null;
        puff();
    }

    public boolean away() {
        return spot != null;
    }

    private static final double BESIDE = 1.8;

    private void puff() {
        ((ServerLevel) level()).sendParticles(ParticleTypes.CLOUD, getX(), getY(0.5), getZ(), 8, 0.2, 0.4, 0.2, 0.02);
    }

    /** Снова цел: раны, оглушение и всё, что на нём повисло. */
    public void mend() {
        harmed = false;
        setHealth(getMaxHealth());
        clearFire();
        removeAllEffects();
        brain.mend();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { // /kill и пустота
            discard();
            return true;
        }
        if (source.getDirectEntity() instanceof Player p && p.isShiftKeyDown() && p.getMainHandItem().isEmpty() && DummyBrain.foe(this) == null) {
            pack(p);
            return true;
        }
        hurtAt = level().getGameTime();
        harmed = true;
        boolean hit = super.hurt(source, Math.min(amount, 100f));
        setHealth(getMaxHealth());
        return hit;
    }

    private void pack(Player p) {
        ((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.HAY_BLOCK.defaultBlockState()), getX(), getY(0.6), getZ(), 20, 0.25, 0.5, 0.25, 0.05);
        playSound(SoundEvents.ARMOR_STAND_BREAK, 1f, 1f);
        if (!p.hasInfiniteMaterials()) spawnAtLocation(ModItems.DUMMY.get());
        discard();
    }

    @Override
    protected InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (!p.isShiftKeyDown() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!level().isClientSide) {
            if (p.getMainHandItem().isEmpty()) set(Mode.values()[(mode.ordinal() + 1) % Mode.values().length], rank);
            else set(mode, Rank.values()[(rank.ordinal() + 1) % (Rank.SANNIN.ordinal() + 1)]);
            p.displayClientMessage(describe(), true);
            playSound(SoundEvents.ARMOR_STAND_HIT, 0.6f, 1.3f);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** «Манекен: атакует и защищается · Чунин». */
    public Component describe() {
        return Component.translatable("msg.chakrajutsu.dummy", describe(mode),
                Component.translatable(rank.key()).withStyle(rank.color)).withStyle(ChatFormatting.WHITE);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Mode", mode.ordinal());
        tag.putInt("Mastery", rank.ordinal());
        tag.putFloat("Home", home);
        if (spot != null) tag.put("Spot", newDoubleList(spot.x, spot.y, spot.z));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Mode")) {
            set(Mode.values()[Mth.clamp(tag.getInt("Mode"), 0, Mode.values().length - 1)], Rank.values()[Mth.clamp(tag.getInt("Mastery"), 0, Rank.SANNIN.ordinal())]);
        }
        home = tag.contains("Home") ? tag.getFloat("Home") : getYRot();
        var at = tag.getList("Spot", net.minecraft.nbt.Tag.TAG_DOUBLE);
        spot = at.size() == 3 ? new Vec3(at.getDouble(0), at.getDouble(1), at.getDouble(2)) : null;
        setPersistenceRequired();
    }

    // ------------------------------------------------------------------ стоит на месте

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {}

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(ModItems.DUMMY.get());
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ARMOR_STAND_HIT;
    }
}
