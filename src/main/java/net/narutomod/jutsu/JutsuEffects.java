package net.narutomod.jutsu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.narutomod.entity.CloneEntity;
import net.narutomod.entity.FireballJutsuEntity;
import net.narutomod.entity.ModEntities;
import net.neoforged.neoforge.common.Tags;

/** Эффекты техник. power — от 0 (минимум чакры) до 1 (максимум). */
public final class JutsuEffects {
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static Vec3 flatLook(ServerPlayer p) {
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        return flat.lengthSqr() < 1.0e-4 ? Vec3.directionFromRotation(0, p.getYRot()) : flat.normalize();
    }

    private static void sound(ServerPlayer p, net.minecraft.sounds.SoundEvent s, float vol, float pitch) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.PLAYERS, vol, pitch);
    }

    // ---------------------------------------------------------------- Катон: Гокакю

    public static void fireball(ServerPlayer p, float t) {
        // Контроль: лучше — шар крупнее; слабый — бесформенный, с разбросом силы и курса.
        float control = net.narutomod.chakra.Limbs.effectiveControl(
                p.getData(net.narutomod.chakra.ModAttachments.CHAKRA).control(),
                p.getData(net.narutomod.chakra.ModAttachments.CAST).concentration);
        float chaos = Math.max(0f, Math.min(1f, (0.35f - control) / 0.35f));
        float scale = 0.75f + 0.5f * control;
        var rnd = p.getRandom();
        t = Math.max(0f, Math.min(1f, t * (1f + (rnd.nextFloat() - 0.5f) * 0.6f * chaos)));
        float spread = 0.25f * chaos;
        Vec3 look = p.getLookAngle().add((rnd.nextFloat() - 0.5f) * spread, (rnd.nextFloat() - 0.5f) * spread, (rnd.nextFloat() - 0.5f) * spread).normalize();
        FireballJutsuEntity fireball = new FireballJutsuEntity(ModEntities.FIREBALL.get(), p.level());
        fireball.setOwner(p);
        fireball.setPower(t);
        fireball.setControl(scale, chaos);
        fireball.setPos(p.getX() + look.x * 1.8, p.getEyeY() - 0.5 + look.y * 1.8, p.getZ() + look.z * 1.8);
        fireball.setDeltaMovement(look.scale(0.7 + 0.3 * t));
        p.level().addFreshEntity(fireball);
        sound(p, SoundEvents.FIRECHARGE_USE, 1.0f + t * 0.5f, 0.8f - t * 0.2f);
        sound(p, SoundEvents.BLAZE_SHOOT, 0.8f, 0.7f);
    }

    // ---------------------------------------------------------------- Шуншин

    public static void bodyFlicker(ServerPlayer p, float t) {
        ServerLevel level = p.serverLevel();
        Vec3 dir = flatLook(p);
        double dist = lerp(4f, 10f, t);
        Vec3 start = p.position();
        Vec3 best = start;
        AABB box = p.getBoundingBox();
        for (double d = 0.25; d <= dist + 1.0e-6; d += 0.25) {
            Vec3 off = dir.scale(d);
            if (level.noCollision(p, box.move(off))) {
                best = start.add(off);
            } else if (level.noCollision(p, box.move(off.add(0, 1.0, 0)))) {
                // Ступенька в блок высотой — перескакиваем.
                off = off.add(0, 1.0, 0);
                box = box.move(0, 1.0, 0);
                start = start.add(0, 1.0, 0);
                best = start.add(dir.scale(d));
            } else {
                break;
            }
        }
        level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 1, p.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
        p.teleportTo(best.x, best.y, best.z);
        p.resetFallDistance();
        level.sendParticles(ParticleTypes.POOF, best.x, best.y + 1, best.z, 10, 0.3, 0.5, 0.3, 0.02);
        sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 1.6f);
    }

    // ---------------------------------------------------------------- Бушин

    public static void clone(ServerPlayer p, float t) {
        ServerLevel level = p.serverLevel();
        int count = 1 + Math.round(2 * t);
        int lifetime = Math.round(lerp(300f, 600f, t));
        Vec3 fwd = flatLook(p);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        List<CloneEntity> clones = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Vec3 off = switch (i) {
                case 0 -> side.scale(1.5);
                case 1 -> side.scale(-1.5);
                default -> fwd.scale(-1.5);
            };
            CloneEntity clone = ModEntities.CLONE.get().create(level);
            if (clone == null) continue;
            Vec3 pos = p.position().add(off);
            clone.moveTo(pos.x, p.getY(), pos.z, p.getYRot(), 0f);
            if (!level.noCollision(clone)) clone.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0f);
            clone.setup(p, lifetime);
            level.addFreshEntity(clone);
            clones.add(clone);
            level.sendParticles(ParticleTypes.CLOUD, clone.getX(), clone.getY() + 1, clone.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
        }
        // Мобы, которые охотились за игроком, отвлекаются на двойников.
        if (!clones.isEmpty()) {
            for (Mob mob : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(20))) {
                if (mob.getTarget() == p) mob.setTarget(clones.get(level.random.nextInt(clones.size())));
            }
        }
        sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.0f, 1.0f);
    }

    // ---------------------------------------------------------------- Киригакуре

    public static void hidingMist(ServerPlayer p, float t) {
        double radius = lerp(6f, 14f, t);
        int ticks = Math.round(lerp(400f, 1200f, t));
        WorldEffects.addMist(p.serverLevel(), p.position(), radius, ticks, p.getUUID());
        sound(p, SoundEvents.FIRE_EXTINGUISH, 1.0f, 0.5f);
    }

    // ---------------------------------------------------------------- Футон: Дайтоппа

    public static void greatBreakthrough(ServerPlayer p, float t) {
        ServerLevel level = p.serverLevel();
        double range = lerp(6f, 14f, t);
        // Отброс 6–14 блоков: начальная скорость ≈ дальность / 6.5 (с учётом сопротивления воздуха).
        double strength = lerp(6f, 14f, t) / 6.5;
        double cosHalf = Math.cos(Math.toRadians(35));
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();

        for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(range))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist > range || dist < 1.0e-3 || to.normalize().dot(look) < cosHalf) continue;
            if (e instanceof Projectile proj) {
                // Снаряды сбивает: ветер разворачивает их по направлению порыва.
                double speed = Math.max(1.0, proj.getDeltaMovement().length());
                proj.setDeltaMovement(look.scale(speed));
                proj.hurtMarked = true;
                continue;
            }
            double k = strength * (1.0 - 0.3 * dist / range);
            e.push(look.x * k, 0.35 + look.y * k * 0.5, look.z * k);
            e.hurtMarked = true;
            e.clearFire();
        }

        // Ветер гасит огонь в конусе.
        int r = Mth.ceil(range);
        BlockPos center = BlockPos.containing(eye);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
            Vec3 to = Vec3.atCenterOf(pos).subtract(eye);
            double dist = to.length();
            if (dist > range || dist < 0.5 || to.normalize().dot(look) < cosHalf) continue;
            if (level.getBlockState(pos).is(BlockTags.FIRE)) {
                level.removeBlock(pos, false);
                level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.2, 0.2, 0.2, 0.01);
            }
        }

        for (double d = 1; d <= range; d += 1) {
            Vec3 at = eye.add(look.scale(d));
            double spread = d * 0.3;
            level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 4, spread, spread, spread, 0.15);
            if (d % 3 == 0) level.sendParticles(ParticleTypes.GUST, at.x, at.y, at.z, 1, spread * 0.5, spread * 0.5, spread * 0.5, 0);
        }
        sound(p, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 1.2f, 0.7f);
    }

    // ---------------------------------------------------------------- Дотон: Дорюхеки

    private static boolean isEarth(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND)
                || s.is(Tags.Blocks.STONES) || s.is(Tags.Blocks.COBBLESTONES) || s.is(Tags.Blocks.GRAVELS)
                || s.is(Blocks.CLAY) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.PACKED_MUD);
    }

    public static void earthWall(ServerPlayer p, float t) {
        ServerLevel level = p.serverLevel();
        int width = 5 + 2 * Math.round(2 * t);           // 5, 7 или 9
        int height = 3 + Math.round(2 * t);              // 3…5
        int lifetime = Math.round(lerp(600f, 1800f, t)); // 30–90 с
        Vec3 fwd = flatLook(p);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        Vec3 center = p.position().add(fwd.scale(2.5));
        BlockState wall = Blocks.PACKED_MUD.defaultBlockState();

        List<BlockPos> grounds = new ArrayList<>();
        int half = width / 2;
        for (int i = -half; i <= half; i++) {
            Vec3 c = center.add(side.scale(i));
            BlockPos column = BlockPos.containing(c.x, p.getY(), c.z);
            BlockPos ground = null;
            for (int dy = 1; dy >= -3; dy--) {
                BlockPos at = column.offset(0, dy - 1, 0);
                if (level.getBlockState(at.above()).canBeReplaced() && !level.getBlockState(at).canBeReplaced()) {
                    ground = at;
                    break;
                }
            }
            if (ground != null && isEarth(level.getBlockState(ground)) && !grounds.contains(ground)) grounds.add(ground);
        }
        if (grounds.size() < (width + 1) / 2) {
            // Без земли под ногами стене не из чего подняться.
            p.displayClientMessage(Component.translatable("msg.narutomod.no_earth"), true);
            level.sendParticles(ParticleTypes.SMOKE, p.getX(), p.getEyeY() - 0.4, p.getZ(), 10, 0.3, 0.2, 0.3, 0.02);
            return;
        }
        long now = level.getGameTime();
        for (BlockPos g : grounds) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(g)),
                    g.getX() + 0.5, g.getY() + 1.1, g.getZ() + 0.5, 12, 0.4, 0.1, 0.4, 0.1);
            for (int h = 1; h <= height; h++) {
                WorldEffects.addTempBlock(level, g.above(h), wall, now + h * 3L, now + lifetime);
            }
        }
        sound(p, SoundEvents.ROOTED_DIRT_PLACE, 1.5f, 0.6f);
        sound(p, SoundEvents.GRAVEL_BREAK, 1.0f, 0.5f);
    }

    // ---------------------------------------------------------------- Райтон

    public static void lightningStrike(ServerPlayer p, float t) {
        ServerLevel level = p.serverLevel();
        double range = lerp(12f, 24f, t);
        float damage = lerp(5f, 12f, t);
        int stunTicks = Math.round(lerp(20f, 40f, t)); // оглушение 1–2 с
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Vec3 end = eye.add(look.scale(range));
        Vec3 blockEnd = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
        EntityHitResult eh = ProjectileUtil.getEntityHitResult(p, eye, blockEnd,
                p.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0),
                e -> e instanceof LivingEntity && e.isPickable() && !e.isSpectator(), eye.distanceToSqr(blockEnd));
        Vec3 target = eh != null ? eh.getEntity().position() : blockEnd;

        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(target.x, target.y, target.z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(target, target).inflate(1.5, 2.0, 1.5))) {
            if (e == p) continue;
            e.hurt(p.damageSources().indirectMagic(p, p), damage);
            // Оглушение: почти полная остановка и слабость; мобы ещё и сбиваются с пути.
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stunTicks, 9, false, true), p);
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, stunTicks, 4, false, true), p);
            e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
            e.hurtMarked = true;
            if (e instanceof Mob mob) mob.getNavigation().stop();
        }
        Vec3 hand = eye.add(0, -0.4, 0);
        Vec3 path = target.subtract(hand);
        double len = path.length();
        for (double d = 0; d < len; d += 0.6) {
            Vec3 at = hand.add(path.scale(d / len));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 2, 0.08, 0.08, 0.08, 0.02);
        }
        sound(p, SoundEvents.TRIDENT_THUNDER.value(), 0.6f, 1.6f);
    }

    private JutsuEffects() {}
}
