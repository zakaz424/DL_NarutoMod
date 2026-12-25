package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.entity.CloneEntity;
import net.chakrajutsu.entity.ModEntities;

/**
 * Теневое клонирование (Кагэ Бушин, 0.9.1, хозяин 25.12). Печати клонирования и крест (ЛКМ в колесе после Тигра).
 * <ul>
 *   <li>Клоны плотные и бьют по-настоящему, но слабее хозяина (HIT_SHARE от его удара); исчезают от любого удара.</li>
 *   <li>Чакра тела делится поровну между хозяином и клонами; рассеялся клон (удар, H, время) — его доля возвращается.</li>
 *   <li>Сколько клонов: от чакры и владения (Rank.jutsuScale) — 1…MOST; больше нельзя ради FPS.</li>
 * </ul>
 * Теневой клон рядом нужен Расенгану ниже Джонина (HandJutsu, когда появится механика).
 */
public final class ShadowClones {
    /** Самое большее теневых клонов одновременно (FPS и сервер). */
    public static final int MOST = 8;
    /** Удар клона — такая доля обычного удара хозяина (кулак 1 + оружие). */
    public static final float HIT_SHARE = 0.6f;
    /** Сколько живут (тиков) при минимуме и максимуме чакры. */
    static final int LIFE_MIN = 600, LIFE_MAX = 1800;

    /** Сколько клонов: power 0…1, mastery 0…1 (владение техникой). */
    public static int count(float power, float mastery) {
        return Mth.clamp(1 + Math.round(2 * power + 5 * mastery * power), 1, MOST);
    }

    public static void cast(ServerPlayer p, float t) {
        ServerLevel level = p.serverLevel();
        var skill = p.getData(ModAttachments.SKILL);
        float mastery = Mth.clamp(skill.count(Jutsu.SHADOW_CLONE) / (float) Jutsu.SHADOW_CLONE.requiredUses(), 0f, 1f);
        List<CloneEntity> old = new ArrayList<>();
        for (CloneEntity c : CloneEntity.of(p)) if (c.shadow()) old.add(c);
        int n = Math.min(count(t, mastery), MOST - old.size());
        if (n <= 0) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.chakrajutsu.shadow_clone_most"), true);
            return;
        }
        var chakra = p.getData(ModAttachments.CHAKRA);
        float each = chakra.body() / (n + 1);
        float hit = (float) Math.max(1.0, p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)) * HIT_SHARE;
        int life = Math.round(Mth.lerp(t, LIFE_MIN, LIFE_MAX));
        Vec3 fwd = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        int made = 0;
        for (int i = 0; i < n; i++) {
            CloneEntity clone = ModEntities.CLONE.get().create(level);
            if (clone == null) continue;
            double a = (i + 0.5) / n - 0.5;
            Vec3 pos = p.position().add(side.scale(a * 2.0 * Math.min(n, 4))).add(fwd.scale(i % 2 == 0 ? 0.8 : -0.6));
            clone.moveTo(pos.x, p.getY(), pos.z, p.getYRot(), 0f);
            if (!level.noCollision(clone)) clone.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0f);
            clone.setup(p, life);
            clone.makeShadow(hit, each);
            level.addFreshEntity(clone);
            level.sendParticles(ParticleTypes.CLOUD, clone.getX(), clone.getY() + 1, clone.getZ(), 24, 0.35, 0.7, 0.35, 0.03);
            made++;
        }
        chakra.setBody(chakra.body() - each * made);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PUFFER_FISH_BLOW_UP, SoundSource.PLAYERS, 1f, 0.8f);
    }

    /** Для Расенгана ниже Джонина: есть ли свой теневой клон в пределах d блоков. */
    public static boolean near(ServerPlayer p, double d) {
        for (CloneEntity c : CloneEntity.of(p)) if (c.shadow() && c.distanceToSqr(p) <= d * d) return true;
        return false;
    }

    private ShadowClones() {}
}