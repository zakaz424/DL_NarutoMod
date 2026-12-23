package net.chakrajutsu.jutsu;

import net.chakrajutsu.chakra.Nature;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Чакра стихии, влитая в оружие: у каждой стихии своя форма и цвет (хозяин 23.12), в руке и в полёте.
 * Ветер — тонкое длинное лезвие, продолжающее клинок; молния — рваные искры с треском; огонь — языки, тянущиеся назад;
 * вода — лента, бегущая кольцом вокруг клинка, с каплями; земля — угловатые каменные грани; без стихии — ровное голубое свечение.
 * Сила (0…1) — сколько заряда: от неё длина лезвия и число частиц.
 */
public final class NatureAura {
    private NatureAura() {}

    /** Куда ставить частицы: в руке — через CloneEcho (поворот на стене), в полёте — прямо в мир. */
    interface Emit {
        /** count > 0: столько частиц в разбросе spread; count == 0: одна частица со скоростью move × speed. */
        void at(ParticleOptions type, Vec3 pos, int count, Vec3 spreadOrMove, double speed);
    }

    static final int WIND = 0xCFEFFF, SPARK = 0xE6F4FF, FIRE = 0xFF7A2A, WATER = 0x3E7BFF, EARTH = 0xB08A4A, PLAIN = 0x5AB4FF;

    static DustParticleOptions dust(int rgb, float size) {
        return new DustParticleOptions(Vec3.fromRGB24(rgb).toVector3f(), size);
    }

    /** В руке игрока: at — где клинок, вдоль взгляда. */
    static void hand(ServerPlayer p, Nature n, Vec3 at, float strength) {
        hand(p, n, at, strength, 0f);
    }

    /** blade — длина клинка ветра (WindBlade), 0 — без клинка. */
    static void hand(ServerPlayer p, Nature n, Vec3 at, float strength, float blade) {
        Emit e = (type, pos, count, s, speed) -> CloneEcho.particles(p, type, pos.x, pos.y, pos.z, count, s.x, s.y, s.z, speed);
        draw(p.serverLevel(), e, n, at, p.getLookAngle(), strength, p.level().getGameTime(), false);
        if (n == Nature.WIND && blade > 0.05f) bladeOf(e, at, p.getLookAngle(), blade, p.level().getGameTime());
    }

    /** Длинный клинок ветра от острия: узкий, полупрозрачный, сужается к концу, кромки мерцают. */
    static void bladeOf(Emit e, Vec3 at, Vec3 dir, float length, long now) {
        dir = dir.normalize();
        Vec3 u = dir.cross(new Vec3(0, 1, 0));
        u = u.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : u.normalize();
        java.util.Random r = new java.util.Random(now * 7 + 3);
        int steps = Math.max(4, Math.round(length * 9));
        for (int i = 0; i <= steps; i++) {
            double s = 0.3 + length * i / steps, half = 0.07 * (1 - (double) i / (steps + 1)) + 0.01;
            Vec3 mid = at.add(dir.scale(s));
            e.at(dust(WIND, 0.3f), mid, 1, Vec3.ZERO, 0);
            if (r.nextInt(3) != 0) e.at(dust(WIND, 0.4f), mid.add(u.scale(half)), 1, Vec3.ZERO, 0);
            if (r.nextInt(3) != 0) e.at(dust(WIND, 0.4f), mid.subtract(u.scale(half)), 1, Vec3.ZERO, 0);
        }
    }

    /** Кунай светится на модели (client.KunaiGlow): частицы — только мелкая добавка: искры молнии, огонёк, капли. */
    static void sparks(ServerLevel level, Nature n, Vec3 at) {
        switch (n) {
            case LIGHTNING -> net.chakrajutsu.effect.Fx.send(level, ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 1, 0.08, 0.08, 0.08, 0.02);
            case FIRE -> { if (level.getGameTime() % 2 == 0) net.chakrajutsu.effect.Fx.send(level, ParticleTypes.SMALL_FLAME, at.x, at.y + 0.05, at.z, 1, 0.04, 0.02, 0.04, 0.005); }
            case WATER -> { if (level.getGameTime() % 6 == 0) net.chakrajutsu.effect.Fx.send(level, ParticleTypes.DRIPPING_WATER, at.x, at.y - 0.05, at.z, 1, 0.04, 0.02, 0.04, 0); }
            default -> { }
        }
    }

    /** Брошенный кунай: dir — куда летит. */
    static void flight(ServerLevel level, Nature n, Vec3 at, Vec3 dir, float strength) {
        Emit e = (type, pos, count, s, speed) -> net.chakrajutsu.effect.Fx.send(level, type, pos.x, pos.y, pos.z, count, s.x, s.y, s.z, speed);
        draw(level, e, n, at, dir, strength, level.getGameTime(), true);
    }

    static void draw(ServerLevel level, Emit e, Nature n, Vec3 at, Vec3 dir, float strength, long now, boolean flying) {
        strength = Math.max(0.15f, Math.min(1f, strength));
        dir = dir.lengthSqr() < 1.0e-6 ? new Vec3(0, 0, 1) : dir.normalize();
        Vec3 u = dir.cross(new Vec3(0, 1, 0));
        u = u.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : u.normalize();
        Vec3 v = u.cross(dir).normalize();
        int k = 1 + Math.round(3f * strength);
        Vec3 none = Vec3.ZERO;
        switch (n) {
            case WIND -> { // облегает клинок и чуть выходит за кромку и остриё; острое, полупрозрачное, мерцает по кромке
                java.util.Random r = new java.util.Random(now * 13 + (long) (at.z * 89));
                int steps = 3 + k;
                for (int i = 0; i <= steps; i++) {
                    double s = 0.32 * i / steps, half = 0.055 * (1 - (double) i / (steps + 1)) + 0.012; // сужается к острию
                    Vec3 mid = at.add(dir.scale(s));
                    if (r.nextInt(4) != 0) e.at(dust(WIND, 0.35f), mid.add(u.scale(half)), 1, none, 0);
                    if (r.nextInt(4) != 0) e.at(dust(WIND, 0.35f), mid.subtract(u.scale(half)), 1, none, 0);
                }
                e.at(dust(WIND, 0.3f), at.add(dir.scale(0.36)), 1, none, 0); // чуть дальше острия
            }
            case LIGHTNING -> { // рваные разряды вокруг клинка
                java.util.Random r = new java.util.Random(now * 31 + (long) (at.x * 97));
                for (int i = 0; i < k; i++) {
                    Vec3 off = u.scale((r.nextDouble() - 0.5) * 0.3).add(v.scale((r.nextDouble() - 0.5) * 0.3));
                    e.at(dust(SPARK, 0.55f), at.add(dir.scale(0.08 + r.nextDouble() * 0.3)).add(off), 1, none, 0);
                }
                e.at(ParticleTypes.ELECTRIC_SPARK, at.add(dir.scale(0.15)), k, new Vec3(0.1, 0.1, 0.1), 0.02);
                if (r.nextInt(flying ? 6 : 12) == 0)
                    level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_TWINKLE_FAR, SoundSource.PLAYERS, 0.12f, 1.9f);
            }
            case FIRE -> { // языки тянутся назад
                for (int i = 0; i < k; i++) {
                    Vec3 back = dir.scale(-1).add(0, 0.35, 0);
                    e.at(ParticleTypes.SMALL_FLAME, at.add(dir.scale(0.05 + 0.08 * i)), 0, back, flying ? 0.02 : 0.03);
                }
                e.at(dust(FIRE, 0.8f), at.add(dir.scale(0.1)), k, new Vec3(0.05, 0.05, 0.05), 0.003);
            }
            case WATER -> { // лента кольцом вокруг клинка и капли
                for (int i = 0; i < k + 1; i++) {
                    double a = now * 0.6 + i * (Math.PI * 2 / (k + 1));
                    Vec3 ring = u.scale(Math.cos(a) * 0.11).add(v.scale(Math.sin(a) * 0.11));
                    e.at(dust(WATER, 0.6f), at.add(dir.scale(0.08 + 0.06 * i)).add(ring), 1, none, 0);
                }
                if (now % 3 == 0) e.at(ParticleTypes.DRIPPING_WATER, at.add(dir.scale(0.15)).add(0, -0.05, 0), 1, new Vec3(0.04, 0.02, 0.04), 0);
            }
            case EARTH -> { // угловатые грани вдоль клинка
                for (int i = 0; i < k; i++) {
                    Vec3 side = (i % 2 == 0 ? u.add(v) : u.subtract(v)).scale(0.06);
                    Vec3 base = at.add(dir.scale(0.06 + 0.1 * i));
                    e.at(dust(EARTH, 1.3f), base.add(side), 1, none, 0);
                    e.at(dust(EARTH, 1.3f), base.subtract(side), 1, none, 0);
                }
            }
            default -> e.at(net.chakrajutsu.effect.ModParticles.CHAKRA.get(), at.add(dir.scale(0.1)), k, new Vec3(0.12, 0.12, 0.12), 0.004);
        }
    }
}
