package net.chakrajutsu.entity;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.item.KunaiItem;
import net.chakrajutsu.jutsu.KunaiSense;
import net.chakrajutsu.item.ModItems;
import net.neoforged.neoforge.event.EventHooks;
import org.joml.Vector3f;

/**
 * Брошенный кунай: летит быстро и почти прямо, врагов ранит и пролетает насквозь, не теряя скорости, втыкается в первый
 * блок. Брошенный заряженным хранит там остаток чакры (residue). Воткнутый подбирают только рукой: ПКМ по нему с пустой рукой. Забрать может кто угодно, не только хозяин.
 */
public class ThrownKunai extends AbstractArrow {
    private static final float DAMAGE = 6f;
    /** Падение за тик (KunaiVolley целится с поправкой на него). */
    public static final double GRAVITY = 0.02;
    /** Рикошет (KunaiVolley): где второй кунай встретит этот, к кому отсюда уйти и сам второй. Только на сервере. */
    private Vec3 bounceAt;
    private Entity bounceTo;
    private ThrownKunai partner;
    /** Сколько сюрикендзюцу даёт попадание. */
    private static final float LEARN = 0.003f;
    /** Воткнутый лежит столько тиков (5 минут, как обычный предмет). */
    private static final int LIE_TICKS = 6000;

    /** Какой именно кунай летит — для отрисовки (обычный, Кирико). */
    private static final EntityDataAccessor<ItemStack> SHOWN = SynchedEntityData.defineId(ThrownKunai.class, EntityDataSerializers.ITEM_STACK);

    /** Скорость, с которой вылетел заряженный чакрой (ноль — обычный бросок): ванильный пакет быстрее 3,9 по оси не передаёт. */
    private static final EntityDataAccessor<Vector3f> LAUNCH = SynchedEntityData.defineId(ThrownKunai.class, EntityDataSerializers.VECTOR3);

    /** Воткнулся. Клиент, который удара не видел, сам этого не поймёт — и не даст подобрать. */
    private static final EntityDataAccessor<Boolean> STUCK = SynchedEntityData.defineId(ThrownKunai.class, EntityDataSerializers.BOOLEAN);
    /** Летит с чакрой (0.9.1.6): сенсорика видит точку только у заряженного. Раньше брали «есть LAUNCH», а его ставит и быстрый простой бросок. */
    private static final EntityDataAccessor<Boolean> LIT = SynchedEntityData.defineId(ThrownKunai.class, EntityDataSerializers.BOOLEAN);

    /**
     * Остаток чакры держится в воткнутом столько же, сколько он сам лежит (5 минут), и всё это время его видно и к нему можно рвануть: за это время он
     * тускнеет только до RESIDUE_LAST, а потом гаснет разом — вместе со свечением. Сколько прибавки к урону даёт самый яркий след.
     */
    private static final int RESIDUE_TICKS = LIE_TICKS;
    private static final float RESIDUE_FULL = 12f, RESIDUE_LAST = 0.6f;
    /** Яркость этого следа (0…1) в миг удара и игровое время, когда он угаснет совсем. */
    private static final EntityDataAccessor<Float> RESIDUE = SynchedEntityData.defineId(ThrownKunai.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Long> RESIDUE_END = SynchedEntityData.defineId(ThrownKunai.class, EntityDataSerializers.LONG);
    /** Стихия и сила заряда для свечения на модели в полёте (KunaiGlowPack), 0 — нет. */
    private static final EntityDataAccessor<Integer> GLOW = SynchedEntityData.defineId(ThrownKunai.class, EntityDataSerializers.INT);
    /** Когда бросили заряженным: от этого тика покров куная плавно гаснет (KunaiGlowPack.fade). */
    private static final EntityDataAccessor<Long> GLOW_AT = SynchedEntityData.defineId(ThrownKunai.class, EntityDataSerializers.LONG);
    /** Чакра, с которой он летит: воткнётся — останется следом. */
    private float charge;
    /**
     * Быстрее этого (блоков за тик) кунай не летит (хозяин 23.12: игра зависла от куная с полным зарядом у Бога). Раньше скорость росла как корень
     * из вложенного урона без предела: на максимуме — сотни и тысячи блоков за тик, и за один тик кунай пролетал (и грузил) огромный отрезок мира.
     * Урон сверх того, что даёт предельная скорость, хранится отдельно (extra) и бьёт при попадании.
     */
    public static final double MAX_SPEED = 8.0;
    private float extra;

    /** Кого этим броском уже задел: второй раз не ранит. */
    private final IntOpenHashSet struck = new IntOpenHashSet();
    /** Кто этот бросок уже почуял (KunaiSense) и чей он: отбили — хозяин другой, чуют заново. */
    private final IntOpenHashSet noticed = new IntOpenHashSet();
    private Entity thrower;
    private int lying;
    /** Грань блока, в которую воткнулся (знает только клиент, который видел удар) — чтобы наклон не вытащил остриё. */
    private net.minecraft.core.Direction face;

    public ThrownKunai(EntityType<? extends ThrownKunai> type, Level level) {
        super(type, level);
    }

    public ThrownKunai(Level level, LivingEntity owner, ItemStack stack) {
        super(ModEntities.KUNAI.get(), owner, level, stack, null);
        pickup = Pickup.ALLOWED;
        entityData.set(SHOWN, getPickupItemStackOrigin().copy());
    }

    /** Без хозяина: из раздатчика (KunaiItem.asProjectile). Урон, столкновения и чутьё работают с пустым хозяином; подобрать можно. */
    public ThrownKunai(Level level, double x, double y, double z, ItemStack stack) {
        super(ModEntities.KUNAI.get(), x, y, z, level, stack, null);
        pickup = Pickup.ALLOWED;
        entityData.set(SHOWN, getPickupItemStackOrigin().copy());
    }
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SHOWN, new ItemStack(ModItems.KUNAI.get()));
        builder.define(LAUNCH, new Vector3f());
        builder.define(STUCK, false);
        builder.define(LIT, false);
        builder.define(RESIDUE, 0f);
        builder.define(RESIDUE_END, 0L);
        builder.define(GLOW, 0);
        builder.define(GLOW_AT, 0L);
    }

    /**
     * Чакра руки разгоняет кунай настолько, чтобы от одной скорости он бил на more сильнее: урон растёт как квадрат скорости.
     */
    /**
     * Ванильные пакеты появления и скорости режут каждую ось до ±3,9 блока за тик (0.9.0.6). Кунай быстрее (Обезьяна с порцией выше ×1,
     * заряд оружия) на клиенте летел по урезанной скорости — не туда, куда целился, — и только потом сервер переставлял его в цель.
     * Полную скорость передаём своим полем LAUNCH: клиент берёт её вместо урезанной.
     */
    public static final double PACKET_AXIS = 3.9;

    public void syncLaunch() {
        if (level().isClientSide) return;
        Vec3 v = getDeltaMovement();
        if (Math.max(Math.abs(v.x), Math.max(Math.abs(v.y), Math.abs(v.z))) > PACKET_AXIS - 0.01) entityData.set(LAUNCH, v.toVector3f());
    }

    /** Полная скорость полёта, переданная клиенту (ноль — хватает ванильной). */
    public Vec3 launch() {
        return new Vec3(entityData.get(LAUNCH));
    }

    /** На клиенте полная скорость уже взята. */
    private boolean launched;

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        syncLaunch();
    }

    public void hasten(float more) {
        if (more <= 0f) return;
        charge = 0.5f + 0.5f * Math.min(1f, more / RESIDUE_FULL);
        entityData.set(LIT, true);
        setDeltaMovement(getDeltaMovement().scale(Math.sqrt(1 + more / DAMAGE)));
        limitSpeed();
        entityData.set(LAUNCH, getDeltaMovement().toVector3f());
    }

    /** Остаток чакры в воткнутом (0…1), его видит сенсорика: понемногу угасает. */
    public float residue() {
        if (!stuck()) return 0f;
        float left = (entityData.get(RESIDUE_END) - level().getGameTime()) / (float) RESIDUE_TICKS;
        return left <= 0f ? 0f : entityData.get(RESIDUE) * Mth.lerp(Math.min(1f, left), RESIDUE_LAST, 1f);
    }

    /** Воткнутый — опора: верх её на столько выше острия, в стороны — на BEAR. Стоять можно на том, что торчит из стены: на полу это был бы лишний порожек. */
    public static final double TOP = 0.12, BEAR = 0.22;

    @Override
    protected AABB makeBoundingBox() {
        if (!stuck()) return super.makeBoundingBox();
        Vec3 at = position();
        return new AABB(at.x - BEAR, at.y - 0.1, at.z - BEAR, at.x + BEAR, at.y + TOP, at.z + BEAR);
    }

    /** Торчит из стены, и под ним пусто. */
    public boolean inWall() {
        return stuck() && !level().getBlockCollisions(null, new AABB(position(), position()).inflate(0.01).expandTowards(0, -0.4, 0)).iterator().hasNext();
    }

    /** Держит этого игрока: тот стоит на нём или опускается сверху. Снизу и сбоку кунай никому не мешает. */
    public boolean bears(Entity who) {
        return who instanceof Player p && !p.isSpectator() && p.getY() >= getY() + TOP - 0.02 && stuck() && inWall();
    }

    /** Летит с чакрой. Только на сервере. */
    public boolean charged() {
        return charge > 0f;
    }

    /** Чакра, которую видно чакрой в глазах (0…1): в полёте вся, в воткнутом — остаток. */
    public float trace() {
        return stuck() ? residue() : entityData.get(LIT) ? 1f : 0f;
    }

    /** true — этот игрок почуял бросок впервые. */
    public boolean noticedBy(Player p) {
        if (thrower != getOwner()) {
            thrower = getOwner();
            noticed.clear();
        }
        return noticed.add(p.getId());
    }

    private boolean hastened() {
        return entityData.get(LAUNCH).lengthSquared() > 0f;
    }

    /** Сбит встречным снарядом в воздухе (ProjectileClash): падает, почти не ранит и больше ни с чем не сталкивается. */
    private boolean clashed;

    public boolean clashed() {
        return clashed;
    }

    /** Летит и может встретить чужой снаряд: не воткнулся, не сбит, не висит меткой тайдзюцу. */
    public boolean flying() {
        return !inGround && !clashed && !isNoPhysics() && !isRemoved();
    }

    /** Встретил чужой снаряд: заряд и разгон пропадают, дальше просто падает с новой скоростью. */
    public void clash(Vec3 motion) {
        clashed = true;
        charge = 0f;
        extra = 0f;
        bounceAt = null;
        bounceTo = null;
        partner = null;
        setNoGravity(false);
        entityData.set(LIT, false);
        entityData.set(LAUNCH, new Vector3f());
        steer(motion);
    }

    /** Заряженный сбил простой снаряд: часть заряда уходит, курс чуть сбит. */
    public void sap(float part, Vec3 motion) {
        charge *= 1f - part;
        extra *= 1f - part;
        if (charge < 0.05f) { charge = 0f; entityData.set(LIT, false); }
        steer(motion);
        if (hastened()) entityData.set(LAUNCH, motion.toVector3f());
    }

    private void steer(Vec3 motion) {
        setDeltaMovement(motion);
        float h = (float) motion.horizontalDistance();
        setYRot((float) Math.toDegrees(Math.atan2(motion.x, motion.z)));
        setXRot((float) Math.toDegrees(Math.atan2(motion.y, h)));
        hasImpulse = true;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STUCK.equals(key)) setBoundingBox(makeBoundingBox());
        // Не только в первый тик: данные могут прийти и на тик позже появления, тогда кунай летел по урезанной скорости.
        if (LAUNCH.equals(key) && level().isClientSide && !launched && !inGround && hastened()) {
            launched = true;
            Vec3 v = new Vec3(entityData.get(LAUNCH));
            setDeltaMovement(v.length() > MAX_SPEED ? v.normalize().scale(MAX_SPEED) : v);
        }
    }

    /** Скорость с сервера урезана: пока летит туда же, своя точнее. Отбили — летит обычной. */
    @Override
    public void lerpMotion(double x, double y, double z) {
        if (hastened() && !inGround && getDeltaMovement().dot(new Vec3(x, y, z)) > 0) return;
        super.lerpMotion(x, y, z);
    }

    /** Быстрее броска от руки — бьёт сильнее, как квадрат скорости; медленнее — как обычно. */
    /** Заряженный кунай пробивает: броня цели действует вполовину (этап 4). */
    public static final float PIERCE = 0.5f;

    /** Урон, который после полной брони даст столько же, сколько этот после брони, ослабленной на PIERCE. */
    public static float pierce(LivingEntity l, DamageSource source, float damage) {
        float armor = l.getArmorValue(), tough = (float) l.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS);
        if (armor <= 0f || damage <= 0f) return damage;
        float want = net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb(l, damage, source, armor * (1f - PIERCE), tough * (1f - PIERCE));
        // Броня гасит удар нелинейно: подбираем урон, который после полной брони даст want (несколько уточнений).
        float x = damage;
        for (int i = 0; i < 8; i++) {
            float got = net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb(l, x, source, armor, tough);
            if (got <= 0f) break;
            x *= want / got;
        }
        return Math.max(damage, x);
    }

    private float damage() {
        if (clashed) return net.chakrajutsu.item.ProjectileClash.SPENT_DAMAGE;
        double pace = getDeltaMovement().length() / (shown().getItem() instanceof KunaiItem k ? k.throwSpeed() : KunaiItem.THROW_SPEED);
        return base() * (float) Math.max(1, pace * pace) + extra;
    }

    /** Урон броска без разгона: у сюрикена меньше. */
    private float base() {
        return shown().getItem() instanceof net.chakrajutsu.item.ShurikenItem ? net.chakrajutsu.item.ShurikenItem.DAMAGE : DAMAGE;
    }

    public boolean shuriken() {
        return shown().getItem() instanceof net.chakrajutsu.item.ShurikenItem;
    }

    /** Срезает скорость до MAX_SPEED; что срезано от урона (квадрат скорости), уходит в extra. Только на сервере. */
    public void limitSpeed() {
        Vec3 v = getDeltaMovement();
        double s = v.length();
        if (!(s > MAX_SPEED)) {
            if (Double.isNaN(s)) setDeltaMovement(Vec3.ZERO);
            return;
        }
        double was = s / KunaiItem.THROW_SPEED, now = MAX_SPEED / KunaiItem.THROW_SPEED;
        extra += (float) Math.min(1e6, DAMAGE * (was * was - now * now));
        setDeltaMovement(Double.isInfinite(s) ? new Vec3(0, 0, MAX_SPEED) : v.scale(MAX_SPEED / s));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Charge", charge);
        tag.putFloat("Residue", entityData.get(RESIDUE));
        tag.putFloat("Extra", extra);
        tag.putLong("ResidueEnd", entityData.get(RESIDUE_END));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        charge = tag.getFloat("Charge");
        entityData.set(LIT, charge > 0f);
        entityData.set(RESIDUE, tag.getFloat("Residue"));
        extra = tag.getFloat("Extra");
        entityData.set(RESIDUE_END, tag.getLong("ResidueEnd"));
        entityData.set(SHOWN, getPickupItemStackOrigin().copy());
    }

    public void setGlow(int packed) {
        entityData.set(GLOW, packed);
        entityData.set(GLOW_AT, level().getGameTime());
    }

    /** Светится в полёте; воткнулся — гаснет. */
    /** Покров заряженного куная: в полёте и воткнутым он плавно гаснет за kunaiGlowSeconds после броска (хозяин 23.12, 0.9.0.8). Только вид. */
    public int glow() {
        return net.chakrajutsu.chakra.KunaiGlowPack.fade(entityData.get(GLOW), level().getGameTime() - entityData.get(GLOW_AT),
                net.chakrajutsu.chakra.ServerConfig.kunaiGlowSeconds() * 20);
    }

    /** Старый кунай Кирико, воткнутый или в полёте, становится кунаем со скином Кирико (KirikoMigration). */
    public void migrateKiriko() {
        ItemStack s = getPickupItemStackOrigin();
        if (!net.chakrajutsu.item.KirikoMigration.old(s)) return;
        setPickupItemStack(net.chakrajutsu.item.KirikoMigration.convert(s));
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
        if (level() instanceof ServerLevel level && !inGround) KunaiSense.tick(level, this);
        if (!level().isClientSide && !inGround && bounceAt != null) bounceNow();
        if (!level().isClientSide && !inGround) limitSpeed(); // ветер и рикошеты тоже не разгонят сверх предела
        if (!level().isClientSide && !inGround && !isNoPhysics()) strikeThrough();
        if (!isRemoved()) super.tick();
        if (level() instanceof ServerLevel level && flying()) net.chakrajutsu.item.ProjectileClash.note(level, this);
        if (!level().isClientSide) entityData.set(STUCK, inGround);
    }

    /** Скорость, с которой летел, пока висит меткой тайдзюцу. */
    private double held;
    private Vec3 heldWay = Vec3.ZERO;

    /** Тайдзюцу: долетел до противника по бою — повисает перед ним, пока тот не отобьёт или не пропустит. */
    public void duelHold(Entity target) {
        struck.add(target.getId());
        if (held > 0) return; // уже висит: второе касание не должно затереть скорость, с которой он прилетел
        held = Math.max(KunaiItem.THROW_SPEED, getDeltaMovement().length());
        heldWay = getDeltaMovement();
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
    }

    /** Отбили: уходит туда, куда смотрит отбивший, и ранит уже за него. */
    public void duelRelease(Entity by, Vec3 dir) {
        setOwner(by);
        struck.clear();
        struck.add(by.getId());
        setNoGravity(false);
        Vec3 v = dir.normalize().scale(held * net.chakrajutsu.item.KunaiParry.KEEP);
        held = 0;
        setDeltaMovement(v);
        setYRot((float) Math.toDegrees(Math.atan2(v.x, v.z)));
        setXRot((float) Math.toDegrees(Math.atan2(v.y, v.horizontalDistance())));
        hasImpulse = true;
    }

    /** Не отбили: ранит, как при попадании, и падает. */
    public void duelHit(Entity target) {
        struck.remove(target.getId());
        setDeltaMovement(heldWay);
        onHitEntity(new EntityHitResult(target));
        duelDrop();
    }

    /** Бой кончился, пока висел: просто падает. */
    public void duelDrop() {
        setNoGravity(false);
        setDeltaMovement(new Vec3(0, -0.1, 0));
        hasImpulse = true;
    }

    /** Санин: этот кунай в точке at встретит partner и рикошетом уйдёт к to. */
    public void bounce(Vec3 at, Entity to, ThrownKunai partner) {
        bounceAt = at;
        bounceTo = to;
        this.partner = partner;
    }

    /** Долетел до точки встречи: звон и искры, сам — к цели (с упреждением), второй отлетает в сторону и падает. */
    private void bounceNow() {
        Vec3 way = getDeltaMovement();
        if (position().distanceTo(bounceAt) > way.length() + 0.05 && tickCount < 200) return;
        Vec3 at = bounceAt;
        bounceAt = null;
        setPos(at);
        setNoGravity(false);
        if (level() instanceof ServerLevel level) {
            net.chakrajutsu.effect.Fx.send(level, net.minecraft.core.particles.ParticleTypes.CRIT, at.x, at.y, at.z, 10, 0.1, 0.1, 0.1, 0.4);
            net.chakrajutsu.effect.Fx.send(level, net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 6, 0.05, 0.05, 0.05, 0.3);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, net.minecraft.sounds.SoundSource.PLAYERS, 0.35f, 2f);
        }
        double speed = way.length();
        if (bounceTo != null && bounceTo.isAlive()) {
            Vec3 aim = bounceTo.getBoundingBox().getCenter();
            double time = aim.distanceTo(at) / speed;
            aim = aim.add(bounceTo.getDeltaMovement().multiply(1, 0, 1).scale(time)).add(0, 0.5 * GRAVITY * time * time, 0);
            Vec3 dir = aim.subtract(at).normalize();
            setDeltaMovement(dir.scale(speed));
            float h = (float) dir.horizontalDistance();
            setYRot((float) Math.toDegrees(Math.atan2(dir.x, dir.z)));
            setXRot((float) Math.toDegrees(Math.atan2(dir.y, h)));
            hasImpulse = true;
        }
        if (partner != null && partner.isAlive() && !partner.inGround) {
            Vec3 off = partner.getDeltaMovement().subtract(way.scale(0.5)).add(0, 0.3, 0);
            partner.setNoGravity(false);
            partner.setDeltaMovement(off.normalize().scale(speed * 0.35));
            partner.hasImpulse = true;
        }
        partner = null;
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
        float damage = damage();
        if (charged() && target instanceof LivingEntity l) damage = pierce(l, source, damage);
        if (target.hurt(source, damage) && target instanceof LivingEntity && !(target instanceof ArmorStand) && owner instanceof ServerPlayer p && p != target) {
            p.getData(ModAttachments.CHAKRA).trainShuriken(LEARN);
        }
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
        if (level().isClientSide) return;
        entityData.set(LAUNCH, new Vector3f());
        entityData.set(LIT, false);
        if (charge <= 0f) return;
        entityData.set(RESIDUE, charge);
        entityData.set(RESIDUE_END, level().getGameTime() + RESIDUE_TICKS);
        charge = 0f;
    }

    @Override
    protected void tickDespawn() {
        if (++lying >= LIE_TICKS) discard();
    }

    @Override
    protected double getDefaultGravity() {
        return shuriken() ? GRAVITY * net.chakrajutsu.item.ShurikenItem.GRAVITY_SCALE : GRAVITY;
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
        return inGround || level().isClientSide && entityData.get(STUCK);
    }

    /** Грань, в которую он воткнут, или null. */
    public net.minecraft.core.Direction face() {
        return face;
    }

    /** Воткнутый виден прицелу. */
    @Override
    public boolean isPickable() {
        return stuck();
    }

    @Override
    public float getPickRadius() {
        return stuck() ? 0.25f : 0f;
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
        if (!stuck() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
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
