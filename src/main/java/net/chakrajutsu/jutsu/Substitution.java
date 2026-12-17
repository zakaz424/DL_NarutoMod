package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Подмена (Каварими): пять печатей взводят технику на 15 секунд; первый же удар — оружием, снарядом, техникой, мобом или игроком,
 * в бою и вне его — не доходит: шиноби мгновенно уходит назад, прочь от удара, на несколько блоков, а на его месте остаётся бревно
 * из инвентаря (нет бревна — только дым), которое через пару секунд исчезает. В тайдзюцу подмена ещё и прерывает бой.
 * Дальность растёт с влитой чакрой и владением плавно.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class Substitution {
    /** Сколько держится взвод (тики): 15 секунд. */
    private static final int ARMED = 300;
    /** Дальность ухода (блоки): при минимуме и максимуме чакры; владение прибавляет до MASTERY_REACH. */
    private static final float REACH_MIN = 3f, REACH_MAX = 6f, MASTERY_REACH = 3f;
    /** Бревно стоит столько тиков. */
    private static final int LOG_TICKS = 40;

    private record Log(ServerLevel level, Entity entity, long until) {}

    private static final List<Log> LOGS = new ArrayList<>();

    /** Техника сложена и влита: взвод. */
    public static void arm(ServerPlayer p, float power) {
        CastState st = p.getData(ModAttachments.CAST);
        st.substituteUntil = p.level().getGameTime() + ARMED;
        st.substitutePower = power;
        p.serverLevel().sendParticles(ParticleTypes.POOF, p.getX(), p.getY() + 0.9, p.getZ(), 4, 0.2, 0.3, 0.2, 0.01);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.5f, 1.5f);
        p.displayClientMessage(Component.translatable("msg.chakrajutsu.substitution_armed"), true);
    }

    /** Владение подменой 0…1 (до Санина). */
    private static float mastery(ServerPlayer p) {
        Jutsu j = Jutsu.SUBSTITUTION;
        return Math.min(1f, Rank.jutsuScale(p.getData(ModAttachments.SKILL).count(j), j.requiredUses()) / Rank.SANNIN.ordinal());
    }

    public static boolean armed(ServerPlayer p) {
        return p.getData(ModAttachments.CAST).substituteUntil > p.level().getGameTime();
    }

    /** Удар по взведённому: уходит, оставляя бревно. true — удар не дошёл. attacker — кто бьёт (может быть null). */
    public static boolean escape(ServerPlayer p, Entity attacker) {
        if (!armed(p) || !p.isAlive() || p.isSpectator()) return false;
        CastState st = p.getData(ModAttachments.CAST);
        float m = mastery(p);
        double reach = Mth.lerp(st.substitutePower, REACH_MIN, REACH_MAX) + MASTERY_REACH * m;
        Vec3 to = spot(p, attacker, reach, m);
        if (to == null) return false; // некуда уйти — техника не спасает
        st.substituteUntil = 0;
        Vec3 was = p.position();
        float yaw = p.getYRot(), pitch = p.getXRot();
        if (attacker != null) { // лицом к нападающему
            Vec3 d = attacker.position().subtract(to);
            yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        }
        net.minecraft.world.level.block.state.BlockState wood = takeLog(p);
        if (wood != null) log(p.serverLevel(), was, p.getYRot(), wood); // бревно — только если было в инвентаре; нет — один дым
        JutsuEffects.vanish(p, to, yaw, pitch);
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        if (p.getData(ModAttachments.CAST).duelWith >= 0) Taijutsu.stop(p); // в тайдзюцу — бой прерван
        return true;
    }

    /**
     * Куда уйти: назад, прочь от того, откуда пришёл удар; занято — назад наискосок, потом вбок.
     * Место — свободное, не в огне и не в лаве, с опорой под ногами.
     */
    private static Vec3 spot(ServerPlayer p, Entity attacker, double reach, float m) {
        ServerLevel level = p.serverLevel();
        Vec3 away = attacker == null || attacker == p ? Vec3.directionFromRotation(0, p.getYRot()).scale(-1)
                : new Vec3(p.getX() - attacker.getX(), 0, p.getZ() - attacker.getZ());
        away = away.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, p.getYRot()).scale(-1) : away.normalize();
        Vec3 side = new Vec3(-away.z, 0, away.x);
        if (p.getRandom().nextBoolean()) side = side.scale(-1);
        // назад, назад наискосок в обе стороны, вбок
        Vec3[] dirs = {away, away.add(side).normalize(), away.subtract(side).normalize(), side, side.scale(-1)};
        for (Vec3 dir : dirs) {
            for (double d = reach; d >= 2; d -= 1) {
                Vec3 at = stand(level, p, p.position().add(dir.scale(d)));
                if (at != null) return at;
            }
        }
        return null;
    }

    /** Свободное место для тела у точки at (сдвиг по высоте ±2), с опорой под ногами. */
    private static Vec3 stand(ServerLevel level, ServerPlayer p, Vec3 at) {
        AABB box = p.getBoundingBox();
        for (int dy : new int[]{0, 1, -1, 2, -2}) {
            Vec3 feet = new Vec3(at.x, Math.floor(p.getY()) + dy, at.z);
            AABB moved = box.move(feet.subtract(p.position()));
            if (!level.noCollision(p, moved) || JutsuEffects.hazard(level, moved)) continue;
            BlockPos below = BlockPos.containing(feet.x, feet.y - 0.5, feet.z);
            if (level.getBlockState(below).isFaceSturdy(level, below, net.minecraft.core.Direction.UP) || !level.getFluidState(below).isEmpty())
                return feet;
        }
        return null;
    }

    /** Бревно любого дерева из инвентаря: одно тратится (в творческом — нет). null — бревна нет. */
    private static net.minecraft.world.level.block.state.BlockState takeLog(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var stack = inv.getItem(i);
            if (stack.is(net.minecraft.tags.ItemTags.LOGS) && stack.getItem() instanceof net.minecraft.world.item.BlockItem block) {
                var state = block.getBlock().defaultBlockState();
                if (!p.getAbilities().instabuild) stack.shrink(1);
                return state;
            }
        }
        return null;
    }

    /** Бревно на месте подменившегося: стоит LOG_TICKS, потом исчезает с дымом. */
    private static void log(ServerLevel level, Vec3 at, float yaw, net.minecraft.world.level.block.state.BlockState wood) {
        Display.BlockDisplay d = EntityType.BLOCK_DISPLAY.create(level);
        if (d == null) return;
        CompoundTag tag = new CompoundTag();
        tag.put("block_state", NbtUtils.writeBlockState(wood));
        CompoundTag tr = new CompoundTag();
        tr.put("translation", floats(-0.35f, 0f, -0.35f));
        tr.put("left_rotation", floats(0f, 0f, 0f, 1f));
        tr.put("scale", floats(0.7f, 1.7f, 0.7f));
        tr.put("right_rotation", floats(0f, 0f, 0f, 1f));
        tag.put("transformation", tr);
        d.load(tag);
        d.moveTo(at.x, at.y, at.z, yaw, 0f);
        level.addFreshEntity(d);
        LOGS.add(new Log(level, d, level.getGameTime() + LOG_TICKS));
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }

    /** Удар оружием, снарядом, техникой, мобом или игроком, взрыв — от него подмена; голод, падение, огонь, яд — нет. */
    private static boolean blow(DamageSource s) {
        return s.getEntity() != null || s.getDirectEntity() != null || s.is(DamageTypeTags.IS_EXPLOSION) || s.is(DamageTypeTags.IS_LIGHTNING);
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGH)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !blow(event.getSource()) || !armed(p)) return;
        if (escape(p, event.getSource().getEntity() != null ? event.getSource().getEntity() : event.getSource().getDirectEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (Iterator<Log> it = LOGS.iterator(); it.hasNext(); ) {
            Log l = it.next();
            if (l.entity().isRemoved()) {
                it.remove();
                continue;
            }
            if (l.level().getGameTime() < l.until()) continue;
            it.remove();
            Vec3 at = l.entity().position();
            l.level().sendParticles(ParticleTypes.POOF, at.x, at.y + 0.9, at.z, 14, 0.3, 0.6, 0.3, 0.02);
            l.level().sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.6, at.z, 6, 0.3, 0.4, 0.3, 0.01);
            l.level().playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.3f, 1.6f);
            l.entity().discard();
        }
    }

    private Substitution() {}
}
