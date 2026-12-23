package net.chakrajutsu.jutsu;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.network.QuakePayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Приземление со Змеёй и Быком (хозяин 23.12): ударная волна. Всех вокруг раскидывает — ближних сильнее; сила и радиус растут с высотой
 * падения и зарядом Быка. Кто оказался прямо под ногами — получает, как от падающей наковальни (шлем снижает), и на миг оглушён.
 * Блоки не ломает, игроков трогает только при включённом PvP. Кольцо по воздуху и дрожь рисует client.QuakeClient.
 */
final class OxQuake {
    private OxQuake() {}

    /** Радиус волны: от высоты падения (блоков сверх безопасной) и заряда Быка (0 … 1). 0 — ниже порога, волны нет. */
    static float radius(float over, float ox) {
        if (over < ServerConfig.quakeMinFall()) return 0f;
        return Math.min(ServerConfig.quakeRadius(), 2f + over * 0.3f) * (0.5f + 0.5f * Mth.clamp(ox, 0f, 1f));
    }

    /** Сила отброса у самого центра. */
    static float power(float over, float ox) {
        return ServerConfig.quakePower() * Math.min(1f, over / 20f + 0.25f) * (0.5f + 0.5f * Mth.clamp(ox, 0f, 1f));
    }

    /** Урон волной у самого центра: растёт с высотой и зарядом Быка. */
    static float damage(float over, float ox) {
        return ServerConfig.quakeDamage() * Math.min(1f, over / 20f + 0.3f) * (0.5f + 0.5f * Mth.clamp(ox, 0f, 1f));
    }

    /** Урон «наковальней» тому, на кого упал: как у ванильной наковальни — за каждый блок высоты, не больше предела. */
    static float anvil(float fall) {
        return Math.min(ServerConfig.anvilMax(), ServerConfig.anvilPerBlock() * Math.max(0f, fall - 1f));
    }

    /** Приземлился с падения fall (over — сверх безопасной высоты), заряд Быка ox. Возвращает, скольких задело. */
    static int land(ServerPlayer p, float fall, float over, float ox) {
        float r = radius(over, ox);
        if (r <= 0f) return 0;
        ServerLevel level = p.serverLevel();
        boolean pvp = level.getServer() == null || level.getServer().isPvpAllowed();
        float push = power(over, ox);
        int hit = 0;
        AABB under = p.getBoundingBox().inflate(0.3, 0.2, 0.3).expandTowards(0, -1.2, 0);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), e -> e != p && e.isAlive())) {
            if (e instanceof Player && !pvp || e instanceof TamableAnimal t && t.isOwnedBy(p)) continue;
            double dx = e.getX() - p.getX(), dz = e.getZ() - p.getZ(), d = Math.sqrt(dx * dx + dz * dz);
            if (d > r) continue;
            hit++;
            if (e.getBoundingBox().intersects(under)) { // прямо под ногами — наковальня
                e.hurt(p.damageSources().anvil(p), anvil(fall));
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 9, false, false));
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20, 4, false, false));
                level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1f, 0.9f);
                continue;
            }
            float k = (float) (1.0 - d / r);
            e.hurt(p.damageSources().playerAttack(p), damage(over, ox) * (0.4f + 0.6f * k)); // волна бьёт: у центра сильнее
            Vec3 dir = d < 1e-3 ? new Vec3(1, 0, 0) : new Vec3(dx / d, 0, dz / d);
            double kb = push * (0.35 + 0.65 * k) * (1.0 - e.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE) * 0.6);
            e.setDeltaMovement(e.getDeltaMovement().add(dir.x * kb, 0.25 + 0.35 * k * push, dir.z * kb));
            e.hurtMarked = true;
        }
        // Пыль кольцами до края волны.
        BlockState ground = level.getBlockState(p.getOnPos());
        for (int ring = 1; ring <= 3; ring++) {
            double rr = r * ring / 3.0;
            int n = 10 + (int) (rr * 5);
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n, x = p.getX() + Math.cos(a) * rr, z = p.getZ() + Math.sin(a) * rr;
                if (ring >= 2) net.chakrajutsu.effect.Fx.send(level, ParticleTypes.POOF, x, p.getY() + 0.2, z, 1, 0.1, 0.05, 0.1, 0.02);
            }
        }
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.5f + Math.min(0.6f, over / 30f), 0.6f);
        PacketDistributor.sendToPlayersNear(level, null, p.getX(), p.getY(), p.getZ(), 96, new QuakePayload(p.getX(), p.getY(), p.getZ(), r));
        return hit;
    }
}
