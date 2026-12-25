package net.chakrajutsu.jutsu;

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
import net.chakrajutsu.entity.CloneEntity;
import net.chakrajutsu.entity.ModEntities;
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

    /** Огонь выдыхается потоком и разрастается в шар перед игроком — см. FireBreath. */
    public static void fireball(ServerPlayer p, float t) {
        FireBreath.start(p, t);
    }

    // ---------------------------------------------------------------- Шуншин

    /** Дальность мерцания (блоки): при минимуме чакры и при максимуме. */
    private static final float FLICKER_MIN = 4f, FLICKER_MAX = 10f;
    /** Ближе не переносит, как бы ни был медлителен новичок. */
    private static final double FLICKER_LEAST = 2;

    /** Сколько чакры нужно мерцанию на столько блоков. */
    static float flickerChakra(float reach) {
        Jutsu j = Jutsu.BODY_FLICKER;
        return j.minChakra + (j.maxChakra - j.minChakra) * Math.max(0f, Math.min(1f, (reach - FLICKER_MIN) / (FLICKER_MAX - FLICKER_MIN)));
    }

    /**
     * Телесное мерцание (шуншин): мгновенный телепорт на 4–10 блоков по нажатым клавишам движения относительно
     * горизонтального взгляда (W вперёд, S назад, A/D вбок, диагонали); ничего не нажато — вперёд. Путь проверяется
     * по шагам: перед препятствием останавливается, на ступеньку в блок перескакивает, в лаву и огонь не встаёт.
     * Места нет совсем — техника срывается. В воздухе скорость сохраняется, падение сбрасывается.
     * Под прицелом противник в дальности техники: вперёд (или без клавиш) — встаёт прямо перед ним, назад — у него за
     * спиной, лицом к нему. Вбок — обычный перенос: уклоняться можно и глядя на врага.
     */
    public static void bodyFlicker(ServerPlayer p, float t) {
        if (AirCombo.holds(p)) return; // в воздушной серии тайдзюцу шуншина нет
        ServerLevel level = p.serverLevel();
        net.chakrajutsu.chakra.CastState st = p.getData(net.chakrajutsu.chakra.ModAttachments.CAST);
        Vec3 fwd = flatLook(p);
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        Vec3 dir = fwd.scale(Math.signum(st.castForward)).subtract(right.scale(Math.signum(st.castStrafe)));
        dir = dir.lengthSqr() < 1.0e-4 ? fwd : dir.normalize();
        double dist = lerp(FLICKER_MIN, FLICKER_MAX, t);
        if (st.castReach > 0f) dist = Math.min(dist, st.castReach);
        dist = Math.max(Math.min(dist, FLICKER_LEAST), dist * net.chakrajutsu.chakra.Limbs.swift(p.getData(net.chakrajutsu.chakra.ModAttachments.CHAKRA).speed()) * net.chakrajutsu.item.LegWeights.pace(p));
        if (st.castUp) {
            flickerUp(p, st, dist);
            return;
        }
        if (st.castStrafe == 0f) {
            LivingEntity enemy = Targeting.aimed(p, dist);
            if (enemy != null && WorldEffects.hidden(p, enemy)) enemy = null;
            // В чужом тумане и без чакры в глазах за спину не зайти: вместо этого обычный перенос назад.
            boolean behind = st.castForward < 0f;
            if (enemy != null && behind && (st.eyes < Mobility.EYES_ATTACK || WorldEffects.hinders(p, enemy))) enemy = null;
            Vec3 spot = enemy == null ? null : Targeting.spot(p, enemy, behind);
            if (spot != null && spot.distanceToSqr(p.position()) >= 0.25) {
                if (behind) Mobility.spendEyes(st);
                float[] face = Targeting.face(spot.add(0, p.getEyeHeight(), 0), enemy);
                if (behind) slipBehind(p, spot, face[0], face[1]);
                else vanish(p, spot, face[0], face[1]);
                return;
            }
        }
        Vec3 start = p.position();
        Vec3 best = start;
        AABB box = p.getBoundingBox();
        double lift = 0;
        for (double d = 0.25; d <= dist + 1.0e-6; d += 0.25) {
            Vec3 off = dir.scale(d).add(0, lift, 0);
            AABB at = box.move(off);
            if (!level.noCollision(p, at)) {
                // Ступенька в блок высотой — перескакиваем.
                if (!level.noCollision(p, at.move(0, 1.0, 0))) break;
                lift += 1.0;
                off = off.add(0, 1.0, 0);
                at = at.move(0, 1.0, 0);
            }
            if (hazard(level, at)) continue; // через огонь и лаву проходим, но не встаём в них
            best = start.add(off);
        }
        if (best.distanceToSqr(start) < 1.0) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.chakrajutsu.flicker_blocked"), true);
            level.sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY() + 1, p.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
            return;
        }
        Vec3 v = p.getDeltaMovement();
        vanish(p, best, p.getYRot(), p.getXRot());
        if (!net.chakrajutsu.chakra.WallState.stands(p)) {
            p.setDeltaMovement(v);
            p.hurtMarked = true;
        }
    }

    /**
     * Мерцание вверх: поднимается, пока над головой свободно, под потолком останавливается, в огне и лаве не появляется.
     * Разбег сохраняется, падение начинается заново; приземление мягче на высоту, которую дало само мерцание.
     */
    private static void flickerUp(ServerPlayer p, net.chakrajutsu.chakra.CastState st, double dist) {
        ServerLevel level = p.serverLevel();
        AABB box = p.getBoundingBox();
        double up = 0;
        for (double d = 0.25; d <= dist + 1.0e-6; d += 0.25) {
            AABB at = box.move(0, d, 0);
            if (!level.noCollision(p, at)) break;
            if (!hazard(level, at)) up = d;
        }
        if (up < 1.0) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.chakrajutsu.flicker_blocked"), true);
            level.sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY() + 1, p.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
            return;
        }
        Vec3 v = p.getDeltaMovement();
        vanish(p, p.position().add(0, up, 0), p.getYRot(), p.getXRot());
        p.setDeltaMovement(v.x, Math.max(0.0, v.y), v.z);
        p.hurtMarked = true;
        st.hopY = Double.NaN;
        st.boostSoften = (float) up + 1.5f;
        st.boostUntil = level.getGameTime() + 100;
    }

    /** Исчез здесь, появился там: дым и свист в обеих точках. */
    static void vanish(ServerPlayer p, Vec3 to, float yaw, float pitch) {
        ServerLevel level = p.serverLevel();
        level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 1, p.getZ(), 14, 0.3, 0.6, 0.3, 0.03);
        level.sendParticles(ParticleTypes.POOF, p.getX(), p.getY() + 0.8, p.getZ(), 8, 0.25, 0.5, 0.25, 0.02);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BREEZE_SHOOT, SoundSource.PLAYERS, 0.6f, 1.9f);
        p.connection.teleport(to.x, to.y, to.z, yaw, pitch);
        p.resetFallDistance();
        level.sendParticles(ParticleTypes.POOF, to.x, to.y + 1, to.z, 12, 0.3, 0.5, 0.3, 0.02);
        level.sendParticles(ParticleTypes.CLOUD, to.x, to.y + 0.5, to.z, 8, 0.3, 0.3, 0.3, 0.02);
        sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 1.6f);
    }

    /**
     * Зашёл за спину: уносится вверх и чуть погодя падает сверху за противником, дыма на новом месте нет (FlickerBehindPayload). Так его видят
     * остальные и он сам от третьего лица; от первого ему клиент показывает то же, что при любом мерцании.
     */
    private static void slipBehind(ServerPlayer p, Vec3 to, float yaw, float pitch) {
        ServerLevel level = p.serverLevel();
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(p,
                new net.chakrajutsu.network.FlickerBehindPayload(p.getId(), p.getX(), p.getY(), p.getZ(), p.getYRot(), to.x, to.y, to.z));
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BREEZE_SHOOT, SoundSource.PLAYERS, 0.6f, 1.9f);
        p.connection.teleport(to.x, to.y, to.z, yaw, pitch);
        p.resetFallDistance();
    }

    static boolean hazard(ServerLevel level, AABB box) {
        return level.getBlockStates(box.inflate(0.0, -0.01, 0.0)).anyMatch(s -> s.is(net.minecraft.tags.BlockTags.FIRE)
                || s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) || s.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK))
                || level.getBlockState(net.minecraft.core.BlockPos.containing(box.getCenter().x, box.minY - 0.5, box.getCenter().z))
                .getFluidState().is(net.minecraft.tags.FluidTags.LAVA);
    }

    // ---------------------------------------------------------------- Бушин

    private static final float CLONE_LURE = 0.65f;

    public static void clone(ServerPlayer p, float t) {
        ServerLevel level = p.serverLevel();
        int count = 1 + Math.round(2 * t);
        int lifetime = Math.round(lerp(300f, 600f, t));
        Vec3 fwd = flatLook(p);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        List<CloneEntity> clones = new ArrayList<>();
        List<Vec3> ways = new ArrayList<>(List.of(side, side.scale(-1), fwd.scale(-1)));
        // Умелый хозяин отходит сам, а на его месте уже стоит двойник: со стороны видно только, что рядом появились клоны.
        Vec3 aside = swap(p, ways, lifetime, clones);
        for (int i = 0; i < count - (aside == null ? 0 : 1); i++) {
            Vec3 off = ways.get(i).scale(1.5);
            CloneEntity clone = ModEntities.CLONE.get().create(level);
            if (clone == null) continue;
            Vec3 pos = p.position().add(off);
            clone.moveTo(pos.x, p.getY(), pos.z, p.getYRot(), 0f);
            if (!level.noCollision(clone)) clone.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0f);
            face(clone, p);
            clone.setup(p, lifetime);
            level.addFreshEntity(clone);
            clones.add(clone);
            clonePuff(level, clone.position());
        }
        if (aside != null) stepAside(p, aside);
        // Мобы, которые охотились за игроком, отвлекаются на двойников — не все: остальных сманивают сами двойники (DistractGoal).
        if (!clones.isEmpty()) {
            for (Mob mob : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(20))) {
                if (mob.getTarget() == p && level.random.nextFloat() < CLONE_LURE) mob.setTarget(clones.get(level.random.nextInt(clones.size())));
            }
        }
        sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.0f, 1.0f);
    }

    private static void face(CloneEntity clone, ServerPlayer p) {
        clone.setYHeadRot(p.getYHeadRot());
        clone.setYBodyRot(p.yBodyRot);
    }

    private static void clonePuff(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 1, at.z, 15, 0.3, 0.6, 0.3, 0.02);
    }

    /**
     * Ставит двойника точно на место хозяина, без дыма и в той же позе, и возвращает, куда хозяину отойти. null — владения мало
     * или рядом нет ровного свободного места. Занятая сторона уходит из ways: там клон не появится.
     */
    private static Vec3 swap(ServerPlayer p, List<Vec3> ways, int lifetime, List<CloneEntity> clones) {
        int uses = p.getData(net.chakrajutsu.chakra.ModAttachments.SKILL).count(Jutsu.CLONE);
        double far = net.chakrajutsu.chakra.Access.cloneSwap(net.chakrajutsu.chakra.Rank.jutsuScale(uses, Jutsu.CLONE.requiredUses()));
        if (far <= 0 || !p.onGround() || p.isPassenger()) return null;
        ServerLevel level = p.serverLevel();
        int first = level.random.nextInt(2);
        for (int way : new int[]{first, 1 - first, 2}) {
            Vec3 off = ways.get(way).scale(far);
            AABB at = p.getBoundingBox().move(off);
            if (!level.noCollision(p, p.getBoundingBox().expandTowards(off)) || level.noCollision(p, at.move(0, -0.6, 0)) || hazard(level, at)) continue;
            CloneEntity clone = ModEntities.CLONE.get().create(level);
            if (clone == null) return null;
            clone.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
            face(clone, p);
            clone.setup(p, lifetime);
            level.addFreshEntity(clone);
            clones.add(clone);
            ways.remove(way);
            return p.position().add(off);
        }
        return null;
    }

    /** Хозяин появляется сбоку так же, как появляется клон. Другим игрокам — сразу на месте, без скольжения. */
    private static void stepAside(ServerPlayer p, Vec3 to) {
        p.connection.teleport(to.x, to.y, to.z, p.getYRot(), p.getXRot());
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(p, new net.chakrajutsu.network.SnapPayload(p.getId(), to.x, to.y, to.z));
        clonePuff(p.serverLevel(), to);
    }

    // ---------------------------------------------------------------- Киригакуре

    public static void hidingMist(ServerPlayer p, float t) {
        double radius = lerp(6f, 14f, t) * Overfill.size();
        int ticks = Math.round(lerp(400f, 1200f, t));
        WorldEffects.addMist(p.serverLevel(), p.position(), radius, ticks, p.getUUID());
        sound(p, SoundEvents.FIRE_EXTINGUISH, 1.0f, 0.5f);
    }

    // ---------------------------------------------------------------- Футон: Дайтоппа

    public static void greatBreakthrough(ServerPlayer p, float t) {
        ServerLevel level = p.serverLevel();
        double range = lerp(6f, 14f, t) * Overfill.size();
        // Отброс 6–14 блоков: начальная скорость ≈ дальность / 6.5 (с учётом сопротивления воздуха).
        double strength = lerp(6f, 14f, t) * Overfill.size() / 6.5 * net.chakrajutsu.chakra.Limbs.controlPower(p.getData(net.chakrajutsu.chakra.ModAttachments.CHAKRA).controlNow());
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

        // Порыв бьёт по земляным стенам перед собой.
        WorldEffects.damageWalls(level, eye.add(look.scale(range * 0.5)), range * 0.4, (float) (range * 2.2));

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

        gust(level, eye, look, range);
        // Двойники «дуют» вместе с хозяином: ветра нет, только вид.
        for (CloneEntity clone : CloneEntity.of(p)) gust(level, clone.getEyePosition(), CloneEcho.look(clone), range);
        sound(p, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 1.2f, 0.7f);
    }

    private static void gust(ServerLevel level, Vec3 eye, Vec3 look, double range) {
        for (double d = 1; d <= range; d += 1) {
            Vec3 at = eye.add(look.scale(d));
            double spread = d * 0.3;
            level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 4, spread, spread, spread, 0.15);
            if (d % 3 == 0) level.sendParticles(ParticleTypes.GUST, at.x, at.y, at.z, 1, spread * 0.5, spread * 0.5, spread * 0.5, 0);
        }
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
        if (Overfill.size() > 1f) { // перелив: шире и выше, ширина остаётся нечётной (до 21×12)
            width = Math.min(21, 2 * Math.round(width * Overfill.size() / 2f) + 1);
            height = Math.min(12, Math.round(height * Overfill.size()));
        }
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
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.no_earth"), true);
            level.sendParticles(ParticleTypes.SMOKE, p.getX(), p.getEyeY() - 0.4, p.getZ(), 10, 0.3, 0.2, 0.3, 0.02);
            return;
        }
        long now = level.getGameTime();
        // Прочность — от влитой чакры и контроля: 30…90.
        WorldEffects.Wall made = new WorldEffects.Wall(p.getUUID(),
                lerp(30f, 90f, t) * Overfill.damage() * net.chakrajutsu.chakra.Limbs.controlPower(p.getData(net.chakrajutsu.chakra.ModAttachments.CHAKRA).controlNow()));
        for (BlockPos g : grounds) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(g)),
                    g.getX() + 0.5, g.getY() + 1.1, g.getZ() + 0.5, 12, 0.4, 0.1, 0.4, 0.1);
            for (int h = 1; h <= height; h++) {
                WorldEffects.addTempBlock(level, g.above(h), wall, now + h * 3L, now + lifetime, made);
            }
        }
        sound(p, SoundEvents.ROOTED_DIRT_PLACE, 1.5f, 0.6f);
        sound(p, SoundEvents.GRAVEL_BREAK, 1.0f, 0.5f);
    }

    // ---------------------------------------------------------------- Райтон

    public static void lightningStrike(ServerPlayer p, float t) {
        ServerLevel level = p.serverLevel();
        double range = lerp(12f, 24f, t) * Overfill.size();
        float damage = lerp(5f, 12f, t) * Overfill.damage() * net.chakrajutsu.chakra.Limbs.controlPower(p.getData(net.chakrajutsu.chakra.ModAttachments.CHAKRA).controlNow());
        int stunTicks = Math.round(lerp(20f, 40f, t)); // оглушение 1–2 с
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Vec3 end = eye.add(look.scale(range));
        // Сверху разряд не проходит сквозь воду: он расходится по ней (Elements).
        ClipContext.Fluid water = p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) ? ClipContext.Fluid.NONE : ClipContext.Fluid.WATER;
        Vec3 blockEnd = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, water, p)).getLocation();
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
            float hit = damage * net.chakrajutsu.ModGameRules.damage(level);
            ElementPierce.asJutsu(net.chakrajutsu.chakra.Nature.LIGHTNING, () -> e.hurt(p.damageSources().indirectMagic(p, p), hit));
            // Оглушение: почти полная остановка и слабость; мобы ещё и сбиваются с пути.
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stunTicks, 9, false, true), p);
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, stunTicks, 4, false, true), p);
            e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
            e.hurtMarked = true;
            if (e instanceof Mob mob) mob.getNavigation().stop();
        }
        Elements.electrify(level, p, target, t, damage);
        WorldEffects.damageWalls(level, target, 1.2, damage * 2.5f);
        arc(level, eye.add(0, -0.4, 0), target);
        // Разряд тянется и от рук двойников, к тому же месту: откуда ударило на самом деле, не видно.
        for (CloneEntity clone : CloneEntity.of(p)) {
            Vec3 hand = clone.getEyePosition().add(0, -0.4, 0);
            if (hand.distanceTo(target) <= range * 1.5) arc(level, hand, target);
        }
        sound(p, SoundEvents.TRIDENT_THUNDER.value(), 0.6f, 1.6f);
    }

    private static void arc(ServerLevel level, Vec3 hand, Vec3 target) {
        Vec3 path = target.subtract(hand);
        double len = path.length();
        for (double d = 0; d < len; d += 0.6) {
            Vec3 at = hand.add(path.scale(d / len));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 2, 0.08, 0.08, 0.08, 0.02);
        }
    }

    private JutsuEffects() {}
}
