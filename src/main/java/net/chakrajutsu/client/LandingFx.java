package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Access;
import net.chakrajutsu.network.LandingPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Тяжёлое приземление на чакре (Access.landing): пыль блока под ногами разлетается кольцом, глухой удар — это видят и слышат все рядом;
 * камера коротко вздрагивает только у самого игрока, и это выключается в меню мода.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class LandingFx {
    /** Дрожь длится от SHAKE_MS до SHAKE_MS + SHAKE_MORE миллисекунд; наклон в градусах у самого слабого и у самого тяжёлого удара. */
    private static final float SHAKE_MS = 110f, SHAKE_MORE = 90f, LEAST = 0.4f, MOST = 1.4f;

    private static long shakeAt;
    private static float shake;

    /** Свой игрок коснулся земли, падая со скоростью fall. */
    static void land(LocalPlayer p, float fall) {
        float k = Access.landing(fall);
        if (k < 0f) return;
        burst(p, k);
        if (ClientConfig.Switch.LAND_SHAKE.on()) {
            shakeAt = Util.getMillis();
            shake = k;
        }
        PacketDistributor.sendToServer(new LandingPayload(p.getId(), fall));
    }

    /** Рядом ударила волна Быка (QuakeClient): та же дрожь, если она включена. */
    static void shake(float k) {
        if (!ClientConfig.Switch.LAND_SHAKE.on()) return;
        shakeAt = Util.getMillis();
        shake = Math.max(0f, Math.min(1f, k));
    }

    /** Приземлился кто-то другой. */
    public static void seen(int id, float fall) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(id);
        float k = Access.landing(fall);
        if (e != null && e != mc.player && k >= 0f) burst(e, k);
    }

    private static void burst(Entity e, float k) {
        BlockState ground = e.level().getBlockState(e.getOnPos());
        if (ground.isAir()) return;
        RandomSource r = e.getRandom();
        if (ground.getRenderShape() != RenderShape.INVISIBLE) ring(e, new BlockParticleOption(ParticleTypes.BLOCK, ground), 18 + (int) (42 * k), 0.14 + 0.24 * k, 0.08 + 0.12 * k, r);
        ring(e, ParticleTypes.POOF, 4 + (int) (14 * k), 0.1 + 0.2 * k, 0.01, r);
        e.level().playLocalSound(e.getX(), e.getY(), e.getZ(), ground.getSoundType(e.level(), e.getOnPos(), e).getFallSound(), SoundSource.PLAYERS, 0.6f + 0.5f * k, 0.75f - 0.15f * k, false);
        e.level().playLocalSound(e.getX(), e.getY(), e.getZ(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 0.15f + 0.45f * k, 0.95f - 0.15f * k, false);
    }

    /** Кольцо частиц от ступней наружу; скорость ставится самой частице: из addParticle куски блока летят почти на месте. */
    private static void ring(Entity e, ParticleOptions what, int n, double out, double up, RandomSource r) {
        for (int i = 0; i < n; i++) {
            double a = (i + r.nextDouble()) / n * Math.PI * 2, x = Math.cos(a), z = Math.sin(a), v = out * (0.7 + 0.6 * r.nextDouble());
            var particle = Minecraft.getInstance().particleEngine.createParticle(what, e.getX() + x * 0.35, e.getY() + 0.08, e.getZ() + z * 0.35, 0, 0, 0);
            if (particle != null) particle.setParticleSpeed(x * v, up * (0.5 + r.nextDouble()), z * v);
        }
    }

    /** После всех, кто ставит камеру сам (стена, бой в воздухе): дрожь только добавляется и взгляд игрока не трогает. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        float t = (Util.getMillis() - shakeAt) / (SHAKE_MS + SHAKE_MORE * shake);
        if (shakeAt == 0 || t >= 1f) return;
        float a = Mth.lerp(shake, LEAST, MOST) * (1f - t) * (1f - t);
        event.setPitch(event.getPitch() + a * Mth.cos(t * Mth.TWO_PI * 1.5f));
        event.setRoll(event.getRoll() + 0.5f * a * Mth.sin(t * Mth.TWO_PI * 2f));
    }

    private LandingFx() {}
}
