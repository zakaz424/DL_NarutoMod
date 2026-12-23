package net.chakrajutsu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.network.BodyStatePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Кто несётся по земле на чакре и не тормозит Shift, оставляет за собой пыль из блока под ногами, по воде — брызги. Видно у всех игроков. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class SpeedDust {
    /** С какой скорости (блоков в тик) поднимается пыль и на сколько частиц больше с каждым блоком в тик; больше MOST за тик не бывает. */
    private static final double FROM = 0.42, PER_SPEED = 12;
    private static final int LEAST = 2, MOST = 14;
    /** Дальше этого за тик — перенос, а не бег. */
    private static final double TELEPORT = 6;

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (!p.level().isClientSide || p.isSpectator() || p.isInvisible() || p.isPassenger() || p.getAbilities().flying) return;
        if (fling(p)) return;
        if (p.isShiftKeyDown()) return;
        boolean own = p == Minecraft.getInstance().player;
        if (own ? ClientState.legs <= 1f && !Momentum.active()
                : (ClientState.body(p.getId()) & (BodyStatePayload.RUN | BodyStatePayload.LEGS)) == 0) return;
        Vec3 way = new Vec3(p.getX() - p.xo, 0, p.getZ() - p.zo);
        double speed = way.length();
        if (speed < FROM || speed > TELEPORT || Math.abs(p.getY() - p.yo) > 0.3) return;
        BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.1, p.getZ());
        BlockState ground = p.level().getBlockState(under);
        boolean water = ground.getFluidState().is(FluidTags.WATER) && p.level().getFluidState(under.above()).isEmpty();
        if (!water && (!p.onGround() || ground.getRenderShape() == RenderShape.INVISIBLE || !ground.getFluidState().isEmpty())) return;
        Vec3 dir = way.scale(1 / speed);
        var rnd = p.getRandom();
        int n = Math.min(MOST, LEAST + (int) ((speed - FROM) * PER_SPEED));
        for (int i = 0; i < n; i++) {
            // Вдоль всего пройденного за тик пути, в обе стороны от следа.
            Vec3 at = p.position().subtract(way.scale(rnd.nextDouble()));
            double side = rnd.nextDouble() * 2 - 1, up = 0.08 + rnd.nextDouble() * 0.12 * Math.min(2, speed);
            double vx = -dir.x * 0.12 - dir.z * side * 0.16, vz = -dir.z * 0.12 + dir.x * side * 0.16;
            double x = at.x - dir.z * side * 0.3, z = at.z + dir.x * side * 0.3;
            if (water) net.chakrajutsu.effect.Fx.add(p.level(), i % 4 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, x, at.y + 0.05, z, i % 4 == 0 ? vx * 0.4 : vx * 2, up, i % 4 == 0 ? vz * 0.4 : vz * 2);
            else net.chakrajutsu.effect.Fx.add(p.level(), new BlockParticleOption(ParticleTypes.BLOCK, ground), x, at.y + 0.08, z, vx, up, vz);
        }
        if (own && p.tickCount % 5 == 0) p.playSound(water ? SoundEvents.GENERIC_SPLASH : ground.getSoundType(p.level(), under, p).getStepSound(), water ? 0.12f : 0.25f, water ? 1.7f : 0.8f);
    }

    /** Несёт быстрее этого (блоков в тик, вбок) — неуправляемый полёт: брызги и крошка у любого, с чакрой и без. */
    private static final double FLING = 0.75;
    /** Над поверхностью не выше этого — ещё задевает её. */
    private static final double SKIM = 1.3;

    /**
     * Отбросило ударом или рывком и несёт — летит низко, катится, скользит: по воде за ним полосой встают брызги, пузыри и белая пена,
     * по блокам — крошка блока под ним и пыль. Чем быстрее, тем гуще. true — уже отрисовано, обычная пыль бега не нужна.
     */
    private static boolean fling(Player p) {
        Vec3 way = new Vec3(p.getX() - p.xo, 0, p.getZ() - p.zo);
        double speed = way.length();
        if (speed < FLING || speed > TELEPORT || p.isInWater() && p.isUnderWater()) return false;
        // Свой бег ниндзя по земле — это управляемое движение: там обычная пыль бега.
        boolean own = p == Minecraft.getInstance().player;
        boolean running = own ? p.isSprinting() && ClientState.legs > 1f && !Momentum.active()
                : (ClientState.body(p.getId()) & BodyStatePayload.RUN) != 0;
        var level = p.level();
        // Что под ним: первая твёрдая поверхность или вода не ниже SKIM.
        BlockPos under = null;
        BlockState ground = null;
        boolean water = false;
        double top = 0;
        for (int i = 0; i <= 2; i++) {
            BlockPos at = BlockPos.containing(p.getX(), p.getY() - 0.05 - i, p.getZ());
            BlockState s = level.getBlockState(at);
            if (s.getFluidState().is(FluidTags.WATER)) {
                water = true;
                under = at;
                top = at.getY() + s.getFluidState().getHeight(level, at);
                break;
            }
            if (!s.isAir() && s.getRenderShape() != RenderShape.INVISIBLE && !s.getCollisionShape(level, at).isEmpty()) {
                under = at;
                ground = s;
                top = at.getY() + s.getCollisionShape(level, at).max(net.minecraft.core.Direction.Axis.Y);
                break;
            }
        }
        if (under == null || p.getY() - top > SKIM) return false;
        if (running && (p.onGround() || p.getY() - top < 0.15)) return false; // бежит по земле или воде — не несёт
        Vec3 dir = way.scale(1 / speed);
        var rnd = p.getRandom();
        float k = (float) Math.min(2.5, (speed - FLING) / 0.5 + 1); // 1 на пороге, до 2.5 на большой скорости
        int n = (int) (6 * k);
        for (int i = 0; i < n; i++) {
            Vec3 at = p.position().subtract(way.scale(rnd.nextDouble()));
            double side = rnd.nextDouble() * 2 - 1;
            double x = at.x - dir.z * side * 0.45, z = at.z + dir.x * side * 0.45, y = top + 0.05;
            // в стороны от следа и вверх, чуть вперёд по ходу
            double vx = dir.x * speed * 0.25 - dir.z * side * 0.25, vz = dir.z * speed * 0.25 + dir.x * side * 0.25;
            double up = 0.15 + rnd.nextDouble() * 0.25 * k;
            if (water) {
                switch (i % 4) {
                    case 0 -> net.chakrajutsu.effect.Fx.add(level, ParticleTypes.CLOUD, x, y + 0.1, z, vx * 0.3, up * 0.35, vz * 0.3); // белая пена
                    case 1 -> net.chakrajutsu.effect.Fx.add(level, ParticleTypes.BUBBLE_POP, x, y, z, vx * 0.2, up * 0.2, vz * 0.2);
                    default -> net.chakrajutsu.effect.Fx.add(level, ParticleTypes.SPLASH, x, y, z, vx * 1.6, up * 1.4, vz * 1.6); // брызги вверх и в стороны
                }
                if (i % 3 == 0) net.chakrajutsu.effect.Fx.add(level, ParticleTypes.FISHING, x, y, z, vx * 0.2, 0.02, vz * 0.2); // полоса по воде
            } else {
                net.chakrajutsu.effect.Fx.add(level, new BlockParticleOption(ParticleTypes.BLOCK, ground), x, y + 0.05, z, vx, up, vz); // крошка блока
                if (i % 3 == 0) net.chakrajutsu.effect.Fx.add(level, ParticleTypes.POOF, x, y + 0.1, z, vx * 0.15, 0.03 + up * 0.15, vz * 0.15); // пыль
            }
        }
        // Большой всплеск — не каждый тик.
        if (water && rnd.nextFloat() < 0.35f * k) {
            for (int i = 0; i < 6; i++) net.chakrajutsu.effect.Fx.add(level, ParticleTypes.SPLASH, p.getX(), top + 0.1, p.getZ(),
                    (rnd.nextDouble() - 0.5) * 0.6, 0.5 + rnd.nextDouble() * 0.4, (rnd.nextDouble() - 0.5) * 0.6);
        }
        if (p == Minecraft.getInstance().player && p.tickCount % 4 == 0) {
            p.playSound(water ? SoundEvents.GENERIC_SPLASH : ground.getSoundType(level, under, p).getStepSound(), water ? 0.25f : 0.45f, water ? 1.3f : 0.7f);
        }
        return true;
    }

    private SpeedDust() {}
}