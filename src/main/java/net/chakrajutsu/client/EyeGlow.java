package net.chakrajutsu.client;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Function;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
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
import net.chakrajutsu.network.EyesPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Додзюцу на модели игрока, стиль «Свет пикселями» (preview-dojutsu): глаз светится сам, сияние спадает пиксельными ступенями и всегда повёрнуто к
 * камере, в нём — рисунок глаза, а за резким поворотом головы тянется след. Вблизи рисунок точный, издалека — три крупные точки: их
 * видно с пятнадцати блоков. Включил — секунду вокруг глаз кружат томоэ, применил технику — короткая вспышка. Темнота его не гасит.
 * Глаза ждёт там же, где у большинства скинов: пятый ряд пикселей лица, по два пикселя.
 * Пока есть один рисунок — три томоэ. Размеры — в пикселях модели, от середины низа головы.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class EyeGlow {
    private static final float EYE_X = 2f, EYE_Y = 3.5f, TAU = Mth.TWO_PI;
    private static final int RED = 0xFF2E24, HOT = 0xFFCBC9, INK = 0x0A0003;
    /** Ступень сияния; сетка точного рисунка; ближе NEAR блоков рисунок крупнее, дальше FAR — три точки; дальше GONE глаз не светится. */
    private static final float STEP = 0.5f, NEAR = 4f, FAR = 8f, WIDEST = 15f, GONE = 96f;
    private static final int GRID = 21;
    /** Рисунок (не свет): вплотную крупный, от CLOSE до CLOSE + 1 блока уменьшается до DRAWN; три точки издалека — во столько же раз меньше прежнего. */
    private static final float CLOSE = 2.5f, SMALLER = 0.8f, DRAWN = 2.7f * SMALLER;
    /** Слои: обычное смешивание, сложение света и чернила рисунка поверх всего. */
    static final int LIGHT = 0, ADD = 1, DRAWING = 2;
    /** Сколько секунд держится след за поворотом. */
    private static final float TRAIL = 0.2f;

    private static final RenderType[] TYPES = {type("chakrajutsu_eyes", RenderStateShard.TRANSLUCENT_TRANSPARENCY),
            type("chakrajutsu_eyes_add", RenderStateShard.LIGHTNING_TRANSPARENCY), type("chakrajutsu_eyes_ink", RenderStateShard.TRANSLUCENT_TRANSPARENCY)};

    private static RenderType type(String name, RenderStateShard.TransparencyStateShard blend) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 16384, false, true,
                RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER).setTransparencyState(blend)
                        .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    }

    // ------------------------------------------------------------------ у кого какие глаза

    private static final class Eyes {
        int kind;
        /** Когда включил и когда применил технику (мс). */
        long on = -100_000, used = -100_000;
        /** Куда была повёрнута голова: {мс, градусы}, новое — в начале. */
        final ArrayDeque<double[]> turns = new ArrayDeque<>();

        void turn(long now, float yaw) {
            if (!turns.isEmpty() && now - turns.getFirst()[0] > 300) turns.clear();
            double last = turns.isEmpty() ? yaw : turns.getFirst()[1];
            turns.addFirst(new double[]{now, last + Mth.wrapDegrees(yaw - last)});
            while (turns.size() > 1 && now - turns.getLast()[0] > 400) turns.removeLast();
        }

        /** На сколько радиан голова была повёрнута иначе ago секунд назад. */
        float past(float ago) {
            if (turns.isEmpty()) return 0f;
            double now = turns.getFirst()[1], when = turns.getFirst()[0] - ago * 1000;
            double[] later = turns.getFirst();
            for (Iterator<double[]> it = turns.iterator(); it.hasNext(); ) {
                double[] t = it.next();
                if (t[0] <= when) return (float) Math.toRadians(Mth.lerp((when - t[0]) / Math.max(1, later[0] - t[0]), t[1], later[1]) - now);
                later = t;
            }
            return (float) Math.toRadians(later[1] - now);
        }
    }

    private static final Map<Integer, Eyes> EYES = new HashMap<>();

    public static void set(EyesPayload m) {
        if (m.eyes() == 0) {
            EYES.remove(m.entityId());
            return;
        }
        Eyes e = EYES.computeIfAbsent(m.entityId(), k -> new Eyes());
        e.kind = m.eyes();
        if (m.moment() == EyesPayload.ON) e.on = Util.getMillis();
        if (m.moment() == EyesPayload.USE) e.used = Util.getMillis();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        EYES.clear();
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new Layer<>(renderer, p -> p));
        }
    }

    /** На двойнике — глаза хозяина (CloneRenderer), иначе по ним сразу видно, кто настоящий. */
    static final class Layer<T extends LivingEntity, M extends PlayerModel<T>> extends RenderLayer<T, M> {
        private final Function<T, AbstractClientPlayer> owner;

        Layer(RenderLayerParent<T, M> parent, Function<T, AbstractClientPlayer> owner) {
            super(parent);
            this.owner = owner;
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buffers, int light, T p, float limbSwing, float limbSwingAmount,
                           float partialTick, float age, float headYaw, float headPitch) {
            if (EYES.isEmpty() || p.isInvisible() || p.isSpectator()) return;
            AbstractClientPlayer whose = owner.apply(p);
            Eyes e = whose == null ? null : EYES.get(whose.getId());
            if (e == null || whose != Minecraft.getInstance().player && MistClient.drowned(p)) return;
            boolean world = RenderSystem.getProjectionMatrix().m33() == 0f; // иначе — фигурка в инвентаре
            ps.pushPose();
            getParentModel().head.translateAndRotate(ps);
            Matrix4f head = new Matrix4f(ps.last().pose());
            ps.popPose();
            float dist = world ? head.getTranslation(new Vector3f()).length() : NEAR + 1f;
            if (dist > GONE) return;
            long now = Util.getMillis();
            if (p == whose && world) e.turn(now, Mth.rotLerp(partialTick, p.yHeadRotO, p.yHeadRot));
            Matrix3f view = new Matrix3f(RenderSystem.getModelViewMatrix()).transpose(); // оси камеры: вправо, вверх, к камере
            Painter painter = new Painter(head, view, dist, now % 3_600_000L / 1000f, (now - e.on) / 1000f, (now - e.used) / 1000f,
                    p == whose && world ? e::past : ago -> 0f);
            for (int pass = LIGHT; pass <= DRAWING; pass++) painter.paint(buffers.getBuffer(TYPES[pass]), pass);
        }
    }

    // ------------------------------------------------------------------ рисование

    /** Голова игрока задаёт место, оси камеры — куда повёрнуто сияние. Без игры: нужны только матрицы (так рисуются и проверочные картинки). */
    static final class Painter {
        private final Matrix4f head;
        private final Vector3f right, up, toward, front = new Vector3f(), v = new Vector3f(), o = new Vector3f();
        private final float unit, dist, t, sign, burst, zoom;
        private final boolean near, far;
        private final Function<Float, Float> past;
        private VertexConsumer vc;
        private int pass;

        Painter(Matrix4f head, Matrix3f view, float dist, float t, float sinceOn, float sinceUse, Function<Float, Float> past) {
            this.head = head;
            this.dist = dist;
            this.t = t;
            this.past = past;
            right = view.transform(new Vector3f(1, 0, 0)).normalize();
            up = view.transform(new Vector3f(0, 1, 0)).normalize();
            toward = view.transform(new Vector3f(0, 0, 1)).normalize();
            unit = head.transformDirection(new Vector3f(0, 1, 0)).length() / 16f;
            near = dist < NEAR;
            far = dist > FAR;
            zoom = near ? 0.85f : Mth.lerp(Mth.clamp((dist - NEAR) / (WIDEST - NEAR), 0f, 1f), 0.95f, 1.35f);
            burst = sinceUse < 0f || sinceUse > 2f ? 0f : (float) Math.exp(-3.2 * sinceUse);
            float on = sinceOn < 0f ? 0f : sinceOn < 1.1f ? 1f : Math.max(0f, 1f - (sinceOn - 1.1f) / 0.4f);
            sign = Math.max(on, Math.min(1f, burst * 1.9f));
        }

        void paint(VertexConsumer to, int layer) {
            vc = to;
            pass = layer;
            for (int side = -1; side <= 1; side += 2) eye(side * EYE_X, EYE_Y);
        }

        private void eye(float x, float y) {
            if (pass == LIGHT) flat(x, y, 4.58f, 2f, 1f, RED, 1f, 0f); // свой цвет глаз скина не просвечивает
            if (pass != DRAWING && dist < 48f) {
                for (int i = 9; i > 0 && pass == LIGHT; i--) {
                    float turned = past.apply(i * 0.02f);
                    if (Math.abs(turned) > 0.03f) spot(x, y, turned, true, 0.6f * (1 - i / 10f));
                }
                if (pass == LIGHT) ribbon(x, y);
            }
            if (pass != DRAWING) spot(x, y, 0f, false, 1f);
            if (far) {
                if (pass == DRAWING) dots(x, y);
            } else pattern(x, y, near ? 2.9f : 2.7f, Mth.lerp(Mth.clamp(dist - CLOSE, 0f, 1f), 2.9f, DRAWN), near ? 1f : 0.6f);
            if (pass == LIGHT && sign > 0.03f) orbit(x, y);
        }

        /** Сияние глаза; trail — его след там, где голова была раньше. */
        private void spot(float x, float y, float turned, boolean trail, float alpha) {
            place(x, y, trail ? 6f : 4.7f, turned, o);
            place(0, 0, 1, turned, front).sub(place(0, 0, 0, turned, v)).normalize();
            float seen = Mth.clamp((front.dot(toward) + 0.15f) * 1.6f, 0f, 1f), a = Math.min(1.15f, alpha * seen * (1 + 0.5f * burst));
            if (a < 0.02f) return;
            float pulse = 0.95f + 0.1f * Mth.sin(t * 5) + 0.4f * burst, size = pulse * zoom;
            if (pass == LIGHT) {
                halo(5.2f * size * (trail ? 0.5f : 1), 4.4f * size * (trail ? 0.4f : 1), RED, a * 0.8f * (near ? 0.75f : 1), 2.1f, STEP);
                if (!trail && !near) halo(1.7f * zoom, 1.25f * zoom, HOT, a * 0.95f, 1f, STEP / 2);
            } else if (!trail) {
                halo(4.6f * size, 4f * size, RED, a * (near ? 0.16f : 0.35f), 2.2f, STEP);
                halo((near ? 5f : 6.5f) * size, 0.5f * zoom, RED, a * (near ? 0.3f : 0.7f), 1.3f, STEP / 2);
            }
        }

        /** Сияние вокруг o лицом к камере: w, h — радиусы, яркость спадает шестью ступенями. */
        private void halo(float w, float h, int color, float alpha, float pow, float step) {
            int nx = Mth.ceil(w / step), ny = Mth.ceil(h / step);
            for (int j = -ny; j < ny; j++) for (int i = -nx; i < nx; i++) {
                float x = (i + 0.5f) * step, y = (j + 0.5f) * step, r = Mth.sqrt(x * x / (w * w) + y * y / (h * h));
                if (r >= 1f) continue;
                float a = Math.round(Math.pow(1 - r, pow) * 6) / 6f * alpha;
                if (a <= 0.02f) continue;
                int c = SpeedLines.argb(Math.min(1f, a), color);
                float s = step / 2;
                facing(x - s, y + s, c);
                facing(x + s, y + s, c);
                facing(x + s, y - s, c);
                facing(x - s, y - s, c);
            }
        }

        private void facing(float x, float y, int color) {
            v.set(o).fma(x * unit, right).fma(y * unit, up).fma(1.2f * unit, toward);
            vc.addVertex(v.x, v.y, v.z).setColor(color);
        }

        /** Полоса следа по дуге, по которой шёл глаз. */
        private void ribbon(float x, float y) {
            int n = 12;
            for (int i = 0; i < n; i++) {
                float a = past.apply(i * TRAIL / n), b = past.apply((i + 1) * TRAIL / n);
                if (Math.abs(a - b) < 0.004f) continue;
                float k = 1 - i / (float) n, h = Math.max(0.14f, Math.round(k * 6) / 6f);
                int c = SpeedLines.argb(0.6f * k, RED);
                point(x, y + h / 2, i > 0 ? 6.3f : 4.8f, a, c);
                point(x, y + h / 2, 6.3f, b, c);
                point(x, y - h / 2, 6.3f, b, c);
                point(x, y - h / 2, i > 0 ? 6.3f : 4.8f, a, c);
            }
        }

        /** Точный рисунок: зрачок и три томоэ; веки срезают верх и низ, к краю растворяется в сиянии. */
        private void pattern(float x, float y, float light, float drawn, float alpha) {
            if (pass == ADD) return;
            float s = (pass == DRAWING ? drawn : light) / GRID;
            for (int j = 0; j < GRID; j++) for (int i = 0; i < GRID; i++) {
                float px = i - 10, py = 10 - j;
                if (Math.abs(py) > 6) continue;
                float r = Mth.sqrt(px * px + py * py) / 9.4f;
                if (pass == DRAWING) {
                    if (ink(px, py / 0.74f, t * 1.2f)) flat(x + px * s, y + py * s, 4.72f, s * 1.02f, s * 1.02f, INK, 1f, 0f);
                } else if (r < 0.98f) {
                    float e = alpha * Math.min(1f, (1 - r) * 3.2f);
                    if (e > 0.05f) flat(x + px * s, y + py * s, 4.7f, s * 1.02f, s * 1.02f, lighter(RED, 0.5f * (1 - r)), e, 0f);
                }
            }
        }

        private static boolean ink(float x, float y, float turn) {
            if (x * x + y * y < 1.9f * 1.9f) return true;
            for (int i = 0; i < 3; i++) {
                float q = turn + i * TAU / 3;
                if (within(x, y, q, 5.7f, 2f)) return true;
                for (int j = 1; j < 4; j++) if (within(x, y, q - j * 0.254f, 5.7f + j * 0.52f, (1.35f - j * 0.22f) * 1.15f)) return true;
            }
            return false;
        }

        private static boolean within(float x, float y, float angle, float r, float size) {
            float dx = x - Mth.cos(angle) * r, dy = y - Mth.sin(angle) * r;
            return dx * dx + dy * dy < size * size;
        }

        /** Издалека: три крупные точки с хвостиком вместо точного рисунка. */
        private void dots(float x, float y) {
            for (int i = 0; i < 3; i++) {
                float a = t * 1.2f + Mth.HALF_PI + i * TAU / 3;
                dot(x, y, a, 0.74f * SMALLER, 0.343f * SMALLER);
                dot(x, y, a - 0.3f, 0.78f * SMALLER, 0.312f * SMALLER);
                dot(x, y, a - 0.6f, 0.84f * SMALLER, 0.265f * SMALLER);
            }
        }

        private void dot(float x, float y, float angle, float r, float size) {
            flat(x + Mth.cos(angle) * r, y + Mth.sin(angle) * r * 0.85f, 4.72f, size, size, INK, 1f, 0f);
        }

        /** Включил или применил технику: томоэ кружат вокруг глаза. */
        private void orbit(float x, float y) {
            float s = 1 + 0.45f * burst, size = 0.7f * s + 0.1f;
            for (int i = 0; i < 3; i++) for (int j = 3; j >= 0; j--) {
                float a = t * 5 + i * TAU / 3 - j * 0.24f, k = size * (1 - j * 0.18f);
                flat(x + Mth.cos(a) * 1.75f * s, y + Mth.sin(a) * 1.75f * s, 4.8f + 0.01f * (3 - j), k, k, RED, sign * (1 - j * 0.25f), 0f);
            }
        }

        private static int lighter(int c, float k) {
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            return (int) (r + (255 - r) * k) << 16 | (int) (g + (255 - g) * k) << 8 | (int) (b + (255 - b) * k);
        }

        /** Прямоугольник на лице: середина x, y, перед лицом на z. */
        private void flat(float x, float y, float z, float w, float h, int color, float alpha, float turned) {
            int c = SpeedLines.argb(Math.min(1f, alpha), color);
            point(x - w / 2, y + h / 2, z, turned, c);
            point(x + w / 2, y + h / 2, z, turned, c);
            point(x + w / 2, y - h / 2, z, turned, c);
            point(x - w / 2, y - h / 2, z, turned, c);
        }

        private void point(float x, float y, float z, float turned, int color) {
            place(x, y, z, turned, v);
            vc.addVertex(v.x, v.y, v.z).setColor(color);
        }

        /** Точка головы: y — вверх от её низа, z — вперёд от середины; turned — голова повёрнута иначе на столько. */
        private Vector3f place(float x, float y, float z, float turned, Vector3f to) {
            float c = Mth.cos(turned), s = Mth.sin(turned);
            return head.transformPosition(to.set(x * c - z * s, -y, -x * s - z * c).div(16f));
        }
    }

    private EyeGlow() {}
}
