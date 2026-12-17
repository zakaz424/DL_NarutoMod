package net.chakrajutsu.effect;

import java.util.function.Supplier;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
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

    /** Рассеянная чакра улетает: язычки расходятся в стороны и вверх. */
    public static void scatter(ServerLevel level, double x, double y, double z, int count, double radius) {
        RandomSource r = level.random;
        for (int i = 0; i < count; i++) {
            double a = r.nextDouble() * Math.PI * 2, s = 0.04 + r.nextDouble() * 0.08;
            double cx = Math.cos(a), cz = Math.sin(a);
            level.sendParticles(CHAKRA.get(), x + cx * radius, y + (r.nextDouble() - 0.5) * radius * 2, z + cz * radius,
                    0, cx * s, 0.08 + r.nextDouble() * 0.12, cz * s, 1.0);
        }
    }

    private ModParticles() {}
}