package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.effect.ModParticles;
import net.chakrajutsu.jutsu.Taijutsu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Раны тайдзюцу видны на теле, без цифр и полосок: из раненой части тела (голова, тело, руки, ноги) сочится кровь —
 * чем сильнее рана, тем чаще и крупнее капли; полностью сломанная часть мелко подрагивает. Видно всем, кто видит игрока.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class LimbWounds {
    /** С какой раны начинает сочиться; сломана — с этой (рана сразу начинает заживать, поэтому чуть ниже единицы). */
    private static final float FROM = 0.08f, BROKEN = 0.95f;
    /** Капель в тик на полностью раненой части (дробная часть — вероятность). */
    private static final float DRIPS = 0.55f;

    private static final Map<Integer, float[]> OTHERS = new HashMap<>();

    /** Цвет капель, которые сейчас создаются (частица берёт его при рождении). */
    static int tint = BloodColor.Preset.DARK_RED.rgb;

    static void set(int entity, float[] w) {
        float[] to = new float[6];
        System.arraycopy(w, 0, to, 0, Math.min(6, w.length));
        boolean any = false;
        for (float x : to) any |= x > 0f;
        if (any) OTHERS.put(entity, to);
        else OTHERS.remove(entity);
    }

    private static float[] of(LivingEntity p) {
        return p == Minecraft.getInstance().player ? ClientState.wounds : OTHERS.get(p.getId());
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        bleed(event.getEntity());
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof net.chakrajutsu.entity.DummyEntity d) bleed(d);
    }

    private static void bleed(LivingEntity p) {
        if (!p.level().isClientSide || p.isInvisible() || p.isSpectator()) return;
        float[] w = of(p);
        if (w == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) return; // своя кровь не лезет в глаза
        tint = BloodColor.of(p);
        if (tint == net.chakrajutsu.jutsu.BloodColors.NONE) return;
        RandomSource r = p.getRandom();
        for (int part = 0; part < 6; part++) {
            float x = w[part];
            if (x < FROM) continue;
            float rate = DRIPS * x * x * (x >= BROKEN ? 1.6f : 1f);
            int n = (int) rate + (r.nextFloat() < rate - (int) rate ? 1 : 0);
            for (int i = 0; i < n; i++) {
                Vec3 at = surface(p, part, r);
                net.chakrajutsu.effect.Fx.add(p.level(), ModParticles.BLOOD.get(), at.x, at.y, at.z, (r.nextFloat() - 0.5f) * 0.02f, 0, (r.nextFloat() - 0.5f) * 0.02f);
            }
        }
    }

    /** Случайная точка на поверхности части тела в мире (по повороту тела). */
    private static Vec3 surface(LivingEntity p, int part, RandomSource r) {
        float yaw = p.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)), fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        float crouch = p.isCrouching() ? -0.2f : 0f;
        // середина части тела: вбок, вверх; полуразмеры: вбок, вверх, вглубь
        float[] c = switch (part) {
            case Taijutsu.HEAD -> new float[]{0f, 1.75f + crouch, 0.25f, 0.22f, 0.25f};
            case Taijutsu.TORSO -> new float[]{0f, 1.1f + crouch, 0.25f, 0.33f, 0.13f};
            case Taijutsu.LEFT_ARM -> new float[]{-0.37f, 1.05f + crouch, 0.12f, 0.33f, 0.12f};
            case Taijutsu.RIGHT_ARM -> new float[]{0.37f, 1.05f + crouch, 0.12f, 0.33f, 0.12f};
            case Taijutsu.LEFT_LEG -> new float[]{-0.12f, 0.4f, 0.12f, 0.35f, 0.12f};
            default -> new float[]{0.12f, 0.4f, 0.12f, 0.35f, 0.12f};
        };
        // на одной из граней: спереди, сзади или сбоку
        float s = r.nextFloat() * 2 - 1, h = r.nextFloat() * 2 - 1, d;
        if (r.nextBoolean()) d = r.nextBoolean() ? 1 : -1;
        else {
            d = (r.nextFloat() * 2 - 1);
            s = r.nextBoolean() ? 1 : -1;
        }
        return p.position().add(right.scale(c[0] + s * (c[2] + 0.02f))).add(0, c[1] + h * c[3], 0).add(fwd.scale(d * (c[4] + 0.02f)));
    }

    /** Сломанная часть тела подрагивает: мелкая тряска модели этой части (после всех поз). */
    public static void pose(PlayerModel<?> m, LivingEntity p) {
        float[] w = of(p);
        if (w == null) return;
        long t = Util.getMillis();
        boolean any = false;
        for (int part = 0; part < 6; part++) {
            if (w[part] < BROKEN) continue;
            ModelPart mp = switch (part) {
                case Taijutsu.HEAD -> m.head;
                case Taijutsu.TORSO -> m.body;
                case Taijutsu.LEFT_ARM -> m.leftArm;
                case Taijutsu.RIGHT_ARM -> m.rightArm;
                case Taijutsu.LEFT_LEG -> m.leftLeg;
                default -> m.rightLeg;
            };
            float k = 0.016f; // едва заметно
            float seed = part * 1.7f + p.getId() * 0.13f;
            mp.xRot += k * Mth.sin(t * 0.071f + seed) * Mth.sin(t * 0.023f + seed * 3f);
            mp.zRot += k * 0.8f * Mth.sin(t * 0.093f + seed * 2f);
            mp.yRot += k * 0.5f * Mth.sin(t * 0.057f + seed * 5f);
            any = true;
        }
        if (!any) return;
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        OTHERS.clear();
    }

    private LimbWounds() {}
}
