package net.chakrajutsu.client;

import java.util.ArrayDeque;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.effect.Fx;
import net.chakrajutsu.network.FxPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Живые клочья чакры: стягиваются к телу (медитация, вливание в технику) и рвутся наружу (выплеск) — приходят с сервера через Fx.gather и Fx.burst.
 * Зарядку печати видит только сам игрок: чужая без Птицы, Шарингана и Бьякугана не видна (хозяин 24.12). Рисунок — ScrapShapes.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ChakraScraps {
    private static final class Live {
        boolean burst;
        int entity, seed, age, life;
        /** Точка в мире, а если есть за кем лететь — от его ног. */
        Vec3 at;
        float radius, length;
    }

    private static final ArrayDeque<Live> SCRAPS = new ArrayDeque<>();
    private static final double RANGE = 48;
    private static final int MOST = 48;
    /** Своя зарядка пускает один клочок раз в столько тиков на все точки сразу: 12 печатей не дороже одной. */
    private static final int EVERY = 2;
    /** Где на теле точки печатей по порядку HandSeal: вбок (у парных — в обе стороны), вверх, вперёд; стоя, в блоках. */
    private static final float[][] POINTS = {{0, 1.79f, .18f}, {0, 1.11f, -.1f}, {.11f, .53f, 0}, {.23f, 1.64f, 0}, {0, 1.39f, .06f}, {.11f, .09f, 0},
            {0, 1.23f, .06f}, {0, 1.05f, .06f}, {.35f, .76f, 0}, {.12f, 1.61f, .23f}, {0, .88f, .06f}, {.35f, 1.32f, 0}};
    private static final float[] FILL = new float[12];
    private static final int[] ROSE = new int[12];
    private static int count, turn;

    private ChakraScraps() {}

    static void add(FxPayload m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ParticleStatus status = mc.options.particles().get();
        int n = Math.max(1, m.count());
        // Меньше частиц в настройках — меньше и клочьев; одиночные приходят часто, их прореживаем случаем.
        double part = status == ParticleStatus.MINIMAL ? 0.25 : status == ParticleStatus.DECREASED ? 0.5 : 1;
        Vec3 at = new Vec3(m.x(), m.y(), m.z());
        Entity e = m.kind() == Fx.GATHER ? mc.level.getEntity(m.color()) : null;
        for (int i = 0; i < n; i++) if (part >= 1 || mc.level.random.nextDouble() < part)
            put(m.kind() == Fx.BURST, e == null ? -1 : e.getId(), e == null ? at : at.subtract(e.position()), m.dx(), m.dy(), Math.max(4, Math.round(m.speed() * 20)));
    }

    private static void put(boolean burst, int entity, Vec3 at, float radius, float length, int life) {
        if (SCRAPS.size() >= MOST) SCRAPS.pollFirst();
        Live l = new Live();
        l.burst = burst;
        l.entity = entity;
        l.at = at;
        l.radius = radius;
        l.length = length;
        l.life = burst ? (int) Math.ceil((ScrapShapes.BURST + 0.06) * 20) : life;
        l.seed = ++count % 1000;
        SCRAPS.addLast(l);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        SCRAPS.clear();
        java.util.Arrays.fill(FILL, 0f);
        java.util.Arrays.fill(ROSE, 0);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        SCRAPS.removeIf(l -> ++l.age >= l.life || l.entity >= 0 && mc.level.getEntity(l.entity) == null);
        charging(mc.player);
    }

    /** Своя зарядка: мелкие клочья втягиваются в наполняющиеся точки, по очереди. */
    private static void charging(LocalPlayer p) {
        for (int i = 0; i < 12; i++) {
            float fill = ClientState.pointFill[i];
            ROSE[i] = fill > FILL[i] + 0.001f ? 8 : Math.max(0, ROSE[i] - 1); // заряд приходит не каждый тик
            FILL[i] = fill;
        }
        if (p.tickCount % EVERY != 0 || BodyPose.side(p) >= 0 || p.isInvisible()) return;
        for (int n = 1; n <= 12; n++) {
            int i = (turn + n) % 12;
            if (ROSE[i] == 0) continue;
            turn = i;
            float[] to = POINTS[i];
            float yaw = p.yBodyRot * Mth.DEG_TO_RAD, side = (count & 1) == 0 ? to[0] : -to[0];
            put(false, p.getId(), new Vec3(-Mth.sin(yaw) * to[2] - Mth.cos(yaw) * side, to[1], Mth.cos(yaw) * to[2] - Mth.sin(yaw) * side), 0.95f, 9f, 25);
            return;
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || SCRAPS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PixelPen pen = WaterFx.pen(event, new Matrix4f(event.getPoseStack().last().pose()));
        var buffers = mc.renderBuffers().bufferSource();
        pen.vc = buffers.getBuffer(ShieldAura.TYPE);
        for (Live l : SCRAPS) {
            Entity e = l.entity < 0 ? null : mc.level.getEntity(l.entity);
            if (l.entity >= 0 && e == null) continue;
            Vec3 at = e == null ? l.at : e.getPosition(partial).add(l.at);
            Vector3f to = pen.at(at.x, at.y, at.z);
            if (to.length() > RANGE || !event.getFrustum().isVisible(net.minecraft.world.phys.AABB.ofSize(at, 2 * l.radius + 2, 2 * l.radius + 2, 2 * l.radius + 2))) continue;
            double seconds = (l.age + partial) / 20.0;
            if (l.burst) ScrapShapes.burst(pen, to, seconds, l.radius, l.length, l.seed);
            else {
                float yaw = e instanceof LivingEntity b ? Mth.rotLerp(partial, b.yBodyRotO, b.yBodyRot) : e == null ? 0f : e.getYRot();
                ScrapShapes.gather(pen, to, (l.age + partial) / l.life, l.radius, l.length, yaw * Mth.DEG_TO_RAD, e == null ? -10 : 0.1 - l.at.y, l.seed, seconds);
            }
        }
        buffers.endBatch(ShieldAura.TYPE);
    }
}