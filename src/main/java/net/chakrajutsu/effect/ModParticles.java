package net.chakrajutsu.effect;

import java.util.function.Supplier;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Свои частицы мода: чакра (синий язычок света), огонь Катона, туман, пар. */
public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, ChakraJutsuMod.MODID);

    public static final Supplier<SimpleParticleType> CHAKRA = PARTICLES.register("chakra", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> KATON = PARTICLES.register("katon", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> MIST = PARTICLES.register("mist", () -> new SimpleParticleType(true));
    public static final Supplier<SimpleParticleType> STEAM = PARTICLES.register("steam", () -> new SimpleParticleType(false));
    /** Капля крови из раненой части тела (тайдзюцу): тёмно-красная, падает вниз. */
    public static final Supplier<SimpleParticleType> BLOOD = PARTICLES.register("blood", () -> new SimpleParticleType(false));

    /** Рассеянная чакра улетает: клочья рвутся наружу; из ладони (малый radius) — мельче и ближе. */
    public static void scatter(ServerLevel level, double x, double y, double z, int count, double radius) {
        boolean small = radius < 0.15;
        Fx.burst(level, x, y, z, Math.max(3, Math.min(small ? 5 : 8, count / 3)), small ? 0.9 : 1.6, small ? 8 : 12);
    }

    private ModParticles() {}
}