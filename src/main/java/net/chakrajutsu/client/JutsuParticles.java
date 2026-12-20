package net.chakrajutsu.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.effect.ModParticles;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** Как выглядят и движутся частицы мода: чакра, огонь Катона, клубы тумана. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class JutsuParticles {
    @SubscribeEvent
    public static void register(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.CHAKRA.get(), s -> provider(s, Chakra::new));
        event.registerSpriteSet(ModParticles.KATON.get(), s -> provider(s, Katon::new));
        event.registerSpriteSet(ModParticles.STEAM.get(), s -> provider(s, Steam::new));
        event.registerSpriteSet(ModParticles.BLOOD.get(), s -> provider(s, Blood::new));
        event.registerSpriteSet(ModParticles.MIST.get(), s -> {
            mistSprites = s;
            return provider(s, Mist::new);
        });
    }

    /** Пар от огня над водой: мягкий белый клуб, быстро поднимается, растёт и тает. */
    private static final class Steam extends TextureSheetParticle {
        private final float size;

        Steam(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            xd = vx;
            yd = vy;
            zd = vz;
            lifetime = 26 + random.nextInt(22);
            size = 0.45f + random.nextFloat() * 0.45f;
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
            quadSize = size;
            hasPhysics = false;
            alpha = 0f;
            pickSprite(sprites);
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            oRoll = roll;
            if (age++ >= lifetime) {
                remove();
                return;
            }
            roll += 0.015f;
            move(xd, yd, zd);
            xd *= 0.97;
            zd *= 0.97;
        }

        @Override
        public void render(com.mojang.blaze3d.vertex.VertexConsumer buffer, Camera camera, float pt) {
            float t = (age + pt) / lifetime;
            alpha = 0.75f * Math.min(1f, Math.min(t / 0.12f, (1f - t) / 0.6f));
            if (alpha > 0.01f) super.render(buffer, camera, pt);
        }

        @Override
        public float getQuadSize(float pt) {
            return size * (0.7f + 1.3f * (age + pt) / lifetime);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    /** Кровь: капля сперва чуть висит у тела, потом падает; цвет — из настроек (BloodColor); коснулась земли — маленькая клякса и пропала. */
    private static final class Blood extends TextureSheetParticle {
        private final SpriteSet sprites;
        private int hang;

        Blood(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            this.sprites = sprites;
            xd = vx;
            yd = vy;
            zd = vz;
            hang = 2 + random.nextInt(4);
            lifetime = 60;
            gravity = 0.06f;
            quadSize = 0.035f + random.nextFloat() * 0.03f;
            float dark = 0.75f + random.nextFloat() * 0.25f;
            setColor((LimbWounds.tint >> 16 & 255) / 255f * dark, (LimbWounds.tint >> 8 & 255) / 255f * dark, (LimbWounds.tint & 255) / 255f * dark);
            alpha = 0.95f;
            setSprite(sprites.get(0, 2));
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            if (age++ >= lifetime) {
                remove();
                return;
            }
            if (hang > 0) { // набухает на теле
                hang--;
                return;
            }
            setSprite(sprites.get(1, 2));
            yd -= gravity;
            move(xd, yd, zd);
            xd *= 0.9;
            zd *= 0.9;
            if (onGround) {
                setSprite(sprites.get(2, 2));
                if (lifetime > age + 6) lifetime = age + 6;
                xd = zd = 0;
            }
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
        }
    }

    private interface Factory {
        Particle create(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites);
    }

    private static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites, Factory f) {
        return (type, level, x, y, z, vx, vy, vz) -> f.create(level, x, y, z, vx, vy, vz, sprites);
    }

    private static final int FULL_BRIGHT = 0xF000F0;

    /** Чакра: светящийся синий язычок, всплывает, слегка вьётся и истончается. */
    private static final class Chakra extends TextureSheetParticle {
        private final SpriteSet sprites;
        private final float size, phase;

        Chakra(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            this.sprites = sprites;
            xd = vx;
            yd = vy;
            zd = vz;
            lifetime = 14 + random.nextInt(12);
            size = 0.09f + random.nextFloat() * 0.07f;
            phase = random.nextFloat() * Mth.TWO_PI;
            quadSize = size;
            hasPhysics = false;
            setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            if (age++ >= lifetime) {
                remove();
                return;
            }
            yd += 0.0022;
            double sway = 0.004;
            move(xd + Math.sin(age * 0.5 + phase) * sway, yd, zd + Math.cos(age * 0.5 + phase) * sway);
            xd *= 0.9;
            yd *= 0.93;
            zd *= 0.9;
            setSpriteFromAge(sprites);
        }

        @Override
        public float getQuadSize(float pt) {
            float t = (age + pt) / lifetime;
            // Быстро разгорается, потом тает.
            return size * (t < 0.2f ? 0.5f + t * 2.5f : 1f - (t - 0.2f) * 0.7f);
        }

        @Override
        protected int getLightColor(float pt) {
            return FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    /** Огонь Катона: крупный клуб, белое ядро → оранжевый → копоть; раздувается, крутится и поднимается. */
    private static final class Katon extends TextureSheetParticle {
        private final SpriteSet sprites;
        private final float size, spin;

        Katon(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            this.sprites = sprites;
            xd = vx;
            yd = vy;
            zd = vz;
            lifetime = 10 + random.nextInt(9);
            size = 0.28f + random.nextFloat() * 0.26f;
            spin = (random.nextFloat() - 0.5f) * 0.35f;
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
            quadSize = size;
            hasPhysics = false;
            setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            oRoll = roll;
            if (age++ >= lifetime) {
                remove();
                return;
            }
            roll += spin;
            yd += 0.004;
            move(xd, yd, zd);
            xd *= 0.92;
            yd *= 0.94;
            zd *= 0.92;
            setSpriteFromAge(sprites);
        }

        @Override
        public float getQuadSize(float pt) {
            float t = (age + pt) / lifetime;
            return size * (0.55f + 0.9f * Math.min(1f, t * 1.8f));
        }

        @Override
        protected int getLightColor(float pt) {
            return FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    /** Туман: огромный мягкий клуб, стелется и медленно дрейфует; у самой камеры тает, чтобы не бить в глаза. */
    private static final class Mist extends TextureSheetParticle {
        private final float size, dense, spin;
        private boolean blown;

        Mist(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            xd = vx + (random.nextDouble() - 0.5) * 0.02;
            yd = vy;
            zd = vz + (random.nextDouble() - 0.5) * 0.02;
            lifetime = 70 + random.nextInt(50);
            size = 1.3f + random.nextFloat() * 1.3f;
            dense = 0.34f + random.nextFloat() * 0.2f;
            spin = (random.nextFloat() - 0.5f) * 0.012f;
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
            quadSize = size;
            hasPhysics = false;
            alpha = 0f;
            pickSprite(sprites);
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            oRoll = roll;
            if (age++ >= lifetime) {
                remove();
                return;
            }
            roll += spin;
            if (!blown && level.getGameTime() - blowAt <= 2 && blowFrom != null && Math.hypot(x - blowFrom.x, z - blowFrom.z) < blowRadius + 2) blow();
            if (blown) {
                xd *= SHRED_DRAG;
                yd *= SHRED_DRAG;
                zd *= SHRED_DRAG;
            }
            move(xd, yd + Math.sin(age * 0.05) * 0.002, zd);
        }

        /** Туман разорвало: клуб срывает с места прочь от середины облака, и он быстро тает. */
        private void blow() {
            blown = true;
            double dx = x - blowFrom.x, dz = z - blowFrom.z, d = Math.max(0.5, Math.hypot(dx, dz)), v = 0.2 + random.nextDouble() * 0.3;
            xd = dx / d * v;
            zd = dz / d * v;
            yd = 0.03 + random.nextDouble() * 0.12;
            lifetime = Math.min(lifetime, age + 16 + random.nextInt(16));
        }

        @Override
        public void render(com.mojang.blaze3d.vertex.VertexConsumer buffer, Camera camera, float pt) {
            float t = (age + pt) / lifetime;
            float fade = Math.min(1f, Math.min(t / 0.2f, (1f - t) / 0.3f));
            double near = camera.getPosition().distanceTo(new net.minecraft.world.phys.Vec3(x, y, z));
            fade *= (float) Mth.clamp((near - 1.2) / 2.5, 0.0, 1.0);
            if (fade <= 0.01f) return;
            alpha = dense * fade;
            super.render(buffer, camera, pt);
        }

        @Override
        public float getQuadSize(float pt) {
            return size * (0.8f + 0.4f * (age + pt) / lifetime);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    private static SpriteSet mistSprites;
    /** Где и когда разорвало туман: висящие там клубы сносит. */
    private static net.minecraft.world.phys.Vec3 blowFrom;
    private static double blowRadius;
    private static long blowAt = Long.MIN_VALUE / 2;
    private static final double SHRED_DRAG = 0.93;

    static void blowMist(net.minecraft.world.phys.Vec3 center, double radius, long now) {
        blowFrom = center;
        blowRadius = radius;
        blowAt = now;
    }

    /** Клочок разорванного тумана, летящий с такой скоростью; null — картинок ещё нет. */
    static Particle shred(ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
        return mistSprites == null ? null : new Shred(level, x, y, z, vx, vy, vz, mistSprites);
    }

    /** Клок тумана: рваный, вытянутый по ходу, сразу плотный; летит прочь, замедляется, крутится и тает. */
    private static final class Shred extends TextureSheetParticle {
        private final float size, dense, spin;

        Shred(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            xd = vx;
            yd = vy;
            zd = vz;
            lifetime = 22 + random.nextInt(22);
            size = 0.45f + random.nextFloat() * 1.0f;
            dense = 0.6f + random.nextFloat() * 0.3f;
            spin = (random.nextFloat() - 0.5f) * 0.16f;
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
            quadSize = size;
            hasPhysics = false;
            pickSprite(sprites);
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            oRoll = roll;
            if (age++ >= lifetime) {
                remove();
                return;
            }
            roll += spin;
            xd *= SHRED_DRAG;
            yd *= SHRED_DRAG;
            zd *= SHRED_DRAG;
            move(xd, yd, zd);
        }

        @Override
        public void render(com.mojang.blaze3d.vertex.VertexConsumer buffer, Camera camera, float pt) {
            float t = (age + pt) / lifetime;
            double near = camera.getPosition().distanceTo(new net.minecraft.world.phys.Vec3(x, y, z));
            alpha = dense * Math.min(1f, (1f - t) / 0.7f) * (float) Mth.clamp((near - 0.6) / 1.5, 0.0, 1.0);
            if (alpha > 0.01f) super.render(buffer, camera, pt);
        }

        /** Рвётся на ходу: клок мельчает. */
        @Override
        public float getQuadSize(float pt) {
            return size * (1.1f - 0.6f * (age + pt) / lifetime);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    static boolean reduced() {
        return Minecraft.getInstance().options.particles().get() != net.minecraft.client.ParticleStatus.ALL;
    }

    private JutsuParticles() {}
}