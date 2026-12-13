package net.chakrajutsu.client;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.network.BodyStatePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Щит виден: пока туловище заряжено, от тела поднимаются языки чакры, как у Райкаге, и изредка проскакивают искры-разряды.
 * Чем больше чакры в туловище, тем языки гуще и выше. Это не частицы, а несколько десятков полосок прямо в модели: они
 * держатся тела в любой позе, а на рывке стелются назад. Двойники показывают такую же ауру, как у хозяина (CloneRenderer).
 * От первого лица — только слабый отсвет по краям экрана.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class ShieldAura {
    /** Чакры в туловище, при которой аура в полную силу: вместимость при полном контроле. */
    private static final float FULL = Limbs.capacity(1f);
    /** Языков у самого слабого щита и сколько ещё прибавляет полный; дальше FAR блоков — вдвое меньше, дальше GONE — ни одного. */
    private static final int TONGUES = 12, MORE = 32;
    private static final float FAR = 24f, GONE = 72f;
    private static final int CORE = 0xDDF6FF, GLOW = 0x46A6FF, SPARK = 0xF0FCFF;
    /** Искра живёт столько мс. */
    private static final long SPARK_MS = 110;

    /** Голова, туловище, руки, ноги: {x0, y0, z0, x1, y1, z1} в пикселях модели; в PICK туловище чаще. */
    private static final float[][] BOX = {{-4, -8, -4, 4, 0, 4}, {-4, 0, -2, 4, 12, 2}, {-3, -2, -2, 1, 10, 2}, {-1, -2, -2, 3, 10, 2},
            {-2, 0, -2, 2, 12, 2}, {-2, 0, -2, 2, 12, 2}};
    private static final int[] PICK = {0, 0, 1, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5};

    /** Просвечивает и не пишет в глубину: языки не вырезают друг друга и то, что за ними. */
    private static final RenderType TYPE = RenderType.create("chakrajutsu_aura", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536,
            false, true, RenderType.CompositeState.builder().setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new Layer<>(renderer, p -> p));
        }
    }

    // ------------------------------------------------------------------ сила

    /** Показанная сила и когда её считали: разгорается и гаснет плавно. */
    private static final Map<AbstractClientPlayer, float[]> SHOWN = new WeakHashMap<>();

    private static float strength(AbstractClientPlayer p) {
        float want = p == Minecraft.getInstance().player ? (ClientState.torso < 1f ? 0f : Math.min(1f, ClientState.torso / FULL))
                : ((ClientState.body(p.getId()) >> BodyStatePayload.SHIELD_SHIFT) & BodyStatePayload.SHIELD_MAX) / (float) BodyStatePayload.SHIELD_MAX;
        float[] now = SHOWN.get(p);
        if (now == null) {
            if (want <= 0f) return 0f;
            SHOWN.put(p, now = new float[]{0f, seconds()});
        }
        float t = seconds(), dt = Mth.clamp(t - now[1], 0f, 0.25f);
        now[1] = t;
        now[0] += (want - now[0]) * Math.min(1f, dt * 5f);
        if (want <= 0f && now[0] < 0.02f) {
            SHOWN.remove(p);
            return 0f;
        }
        return now[0];
    }

    /** Секунды; начинаются заново раз в час, чтобы хватало точности. */
    private static float seconds() {
        return Util.getMillis() % 3_600_000L / 1000f;
    }

    /** Случайное, но постоянное для этих чисел 0…1. */
    private static float rnd(int a, int b, int c) {
        int h = a * 0x1B873593 ^ b * 0x27D4EB2D ^ c * 0x165667B1;
        h = (h ^ h >>> 15) * 0x85EBCA6B;
        h = (h ^ h >>> 13) * 0xC2B2AE35;
        return ((h ^ h >>> 16) & 0xFFFFFF) / (float) 0x1000000;
    }

    // ------------------------------------------------------------------ вокруг тела

    /** На игроке — его аура, на двойнике — хозяина: owner говорит, чью показывать (null — ничью). */
    static final class Layer<T extends LivingEntity, M extends PlayerModel<T>> extends RenderLayer<T, M> {
        private final Function<T, AbstractClientPlayer> owner;
        private final Matrix4f[] parts = new Matrix4f[BOX.length];
        private final Vector3f at = new Vector3f(), normal = new Vector3f(), base = new Vector3f(), mid = new Vector3f(), tip = new Vector3f(),
                side = new Vector3f(), drag = new Vector3f();

        Layer(RenderLayerParent<T, M> parent, Function<T, AbstractClientPlayer> owner) {
            super(parent);
            this.owner = owner;
            for (int i = 0; i < parts.length; i++) parts[i] = new Matrix4f();
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buffers, int light, T p, float limbSwing, float limbSwingAmount,
                           float partialTick, float age, float headYaw, float headPitch) {
            // В инвентаре (плоская проекция) ауры нет: вершины считаются в мире, от камеры.
            if (p.isInvisible() || RenderSystem.getProjectionMatrix().m33() != 0f) return;
            AbstractClientPlayer whose = owner.apply(p);
            float s = whose == null ? 0f : strength(whose);
            if (s <= 0f) return;
            M m = getParentModel();
            ModelPart[] model = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
            for (int i = 0; i < model.length; i++) {
                ps.pushPose();
                model[i].translateAndRotate(ps);
                parts[i].set(ps.last().pose());
                ps.popPose();
            }
            float far = parts[1].getTranslation(at).length();
            if (far > GONE) return;
            int n = Math.round(TONGUES + MORE * s);
            if (far > FAR) n /= 2;
            // Рывок: языки стелются назад, но не дальше чем на блок.
            drag.set((float) (p.xo - p.getX()), (float) (p.yo - p.getY()), (float) (p.zo - p.getZ())).mul(1.2f);
            if (drag.length() > 1f) drag.normalize();
            float t = seconds();
            VertexConsumer vc = buffers.getBuffer(TYPE);
            for (int i = 0; i < n; i++) tongue(vc, p.getId(), i, t, s);
            if (far <= FAR) sparks(vc, p.getId(), s);
        }

        /** Точка на поверхности тела — в at, куда она смотрит — в normal. */
        private void surface(int a, int b, int c) {
            int part = PICK[(int) (rnd(a, b, c) * PICK.length)];
            float[] box = BOX[part];
            float y = Mth.lerp(rnd(a, b, c + 1), box[1], box[4]), across = rnd(a, b, c + 2), where = rnd(a, b, c + 3) * 4;
            // Бока чаще, чем грудь и спина: аура обводит тело, а не закрывает его.
            boolean flank = where < 2.6f, plus = flank ? where < 1.3f : where < 3.3f;
            if (flank) {
                at.set(plus ? box[3] : box[0], y, Mth.lerp(across, box[2], box[5]));
                normal.set(plus ? 1 : -1, 0, 0);
            } else {
                at.set(Mth.lerp(across, box[0], box[3]), y, plus ? box[5] : box[2]);
                normal.set(0, 0, plus ? 1 : -1);
            }
            at.div(16f);
            parts[part].transformPosition(at);
            parts[part].transformDirection(normal).normalize();
        }

        /** Язык чакры: вырастает из тела, тянется вверх, извивается и тает; потом рождается в другом месте. */
        private void tongue(VertexConsumer vc, int id, int i, float t, float s) {
            float clock = t * (1.1f + 0.9f * rnd(id, i, 1)) + rnd(id, i, 2) * 7f;
            int life = (int) clock;
            float phase = clock - life, grow = Mth.sin(Mth.PI * phase);
            surface(id * 31 + i, life, 10);
            float tall = (0.22f + 0.6f * s) * (0.55f + 0.85f * rnd(id * 31 + i, life, 20)) * (0.35f + 0.65f * grow);
            float wide = (0.05f + 0.05f * s) * (0.7f + 0.7f * rnd(id * 31 + i, life, 21));
            base.set(at).fma(0.03f, normal).add(0, 0.3f * tall * phase, 0);
            tip.set(base).add(0, tall, 0).fma(0.12f, normal).fma(tall, drag);
            base.lerp(tip, 0.4f, mid);
            if (!across(wide)) return;
            float sway = Mth.sin(t * 9f + i * 1.7f) * tall * 0.12f, bend = Mth.sin(t * 7f + i * 2.9f) * tall * 0.16f;
            mid.add(side.x / wide * sway, side.y / wide * sway, side.z / wide * sway);
            tip.add(side.x / wide * bend, side.y / wide * bend, side.z / wide * bend);
            // Прямо перед телом языки бледнее, чтобы персонажа было видно.
            float front = Math.max(0f, -normal.dot(at) / Math.max(0.01f, at.length()));
            float alpha = grow * (0.45f + 0.35f * s) * (1f - 0.7f * front);
            int low = SpeedLines.argb(alpha * 0.5f, GLOW), core = SpeedLines.argb(alpha, CORE), end = SpeedLines.argb(0f, GLOW);
            for (int k = -1; k <= 1; k += 2) {
                vertex(vc, base, 0f, low);
                vertex(vc, base, k * 0.6f, end);
                vertex(vc, mid, k, end);
                vertex(vc, mid, 0f, core);
                vertex(vc, mid, 0f, core);
                vertex(vc, mid, k, end);
                vertex(vc, tip, 0f, end);
                vertex(vc, tip, 0f, end);
            }
        }

        /** Редкие разряды: ломаная в несколько сантиметров от тела, мелькнула — и нет. */
        private void sparks(VertexConsumer vc, int id, float s) {
            int slot = (int) (Util.getMillis() % 3_600_000L / SPARK_MS);
            for (int i = 0; i < 2; i++) {
                if (rnd(id, slot, i) > 0.05f + 0.12f * s) continue;
                int seed = id * 17 + i;
                surface(seed, slot, 40);
                base.set(at).fma(0.04f, normal);
                int color = SpeedLines.argb(0.95f, SPARK);
                for (int k = 0; k < 4; k++) {
                    tip.set(base).add(jump(seed, slot, 50 + k * 3), jump(seed, slot, 51 + k * 3), jump(seed, slot, 52 + k * 3)).fma(0.05f, normal);
                    base.lerp(tip, 0.5f, mid);
                    if (across(0.011f)) {
                        vertex(vc, base, -1f, color);
                        vertex(vc, base, 1f, color);
                        vertex(vc, tip, 1f, color);
                        vertex(vc, tip, -1f, color);
                    }
                    base.set(tip);
                }
            }
        }

        private static float jump(int a, int b, int c) {
            return (rnd(a, b, c) - 0.5f) * 0.36f;
        }

        /** В side — поперёк полоски base…tip, лицом к камере, длиной wide. Камера в начале координат. */
        private boolean across(float wide) {
            tip.sub(base, side).cross(mid);
            if (side.lengthSquared() < 1.0E-8f) return false;
            side.normalize(wide);
            return true;
        }

        private void vertex(VertexConsumer vc, Vector3f v, float k, int color) {
            vc.addVertex(v.x + side.x * k, v.y + side.y * k, v.z + side.z * k).setColor(color);
        }
    }

    // ------------------------------------------------------------------ от первого лица

    private static float glow;

    /** Слабый отсвет по бокам и снизу: середина экрана чистая. */
    static void renderEdges(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        boolean on = mc.player != null && !mc.player.isSpectator() && mc.options.getCameraType().isFirstPerson() && ClientState.torso >= 1f;
        glow += ((on ? 0.4f + 0.6f * Math.min(1f, ClientState.torso / FULL) : 0f) - glow) * Math.min(1f, delta.getRealtimeDeltaTicks() * 0.15f);
        if (glow < 0.02f) return;
        float t = seconds(), flicker = 0.85f + 0.1f * Mth.sin(t * 3.1f) + 0.05f * Mth.sin(t * 8.3f);
        int w = g.guiWidth(), h = g.guiHeight(), band = (int) (Math.min(w, h) * 0.13f);
        int edge = SpeedLines.argb(0.2f * glow * flicker, GLOW), clear = SpeedLines.argb(0f, GLOW);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        InfuseMarkers.quad(vc, m, 0, h - band, w, h - band, w, h, 0, h, clear, clear, edge, edge);
        InfuseMarkers.quad(vc, m, 0, 0, band, 0, band, h, 0, h, clear, clear, clear, edge);
        InfuseMarkers.quad(vc, m, w - band, 0, w, 0, w, h, w - band, h, clear, clear, edge, clear);
        g.flush();
    }

    private ShieldAura() {}
}