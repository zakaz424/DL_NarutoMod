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
        if (!p.level().isClientSide || p.isShiftKeyDown() || p.isSpectator() || p.isInvisible() || p.isPassenger() || p.getAbilities().flying) return;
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
            if (water) p.level().addParticle(i % 4 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, x, at.y + 0.05, z, i % 4 == 0 ? vx * 0.4 : vx * 2, up, i % 4 == 0 ? vz * 0.4 : vz * 2);
            else p.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, at.y + 0.08, z, vx, up, vz);
        }
        if (own && p.tickCount % 5 == 0) p.playSound(water ? SoundEvents.GENERIC_SPLASH : ground.getSoundType(p.level(), under, p).getStepSound(), water ? 0.12f : 0.25f, water ? 1.7f : 0.8f);
    }

    private SpeedDust() {}
}