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
import net.chakrajutsu.jutsu.Dojutsu;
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
 * камере, в нём — рисунок глаза, а за резким поворотом головы тянется след. Вблизи рисунок точный, издалека — простая крупная фигура своя у
 * каждого вида: её видно с пятнадцати блоков. Включил или применил технику — добавляется «почерк» вида (у бьякугана он виден всегда).
 * Темнота глаз не гасит. Глаза ждёт там же, где у большинства скинов: пятый ряд пикселей лица, по два пикселя.
 * Виды — jutsu.Dojutsu. Сила света у шарингана растёт со стадией: по ней издалека угадывается число томоэ.
 * Размеры — в пикселях модели, от середины низа головы.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class EyeGlow {
    private static final float EYE_X = 2f, EYE_Y = 3.5f, TAU = Mth.TWO_PI;
    private static final int INK = 0x0A0003, LID = 6;
    /** Ступень сияния; сетка точного рисунка; ближе NEAR блоков рисунок крупнее, дальше FAR — простая фигура; дальше GONE глаз не светится. */
    private static final float STEP = 0.5f, NEAR = 4f, FAR = 8f, WIDEST = 15f, GONE = 96f;
    private static final int GRID = 21;
    /** Рисунок (не свет): вплотную крупный, от CLOSE до CLOSE + 1 блока уменьшается до DRAWN; фигура издалека — во столько же раз меньше прежнего. */
    private static final float CLOSE = 2.5f, SMALLER = 0.8f, DRAWN = 2.7f * SMALLER;
    /** Слои: обычное смешивание, сложение света и чернила рисунка поверх всего. */
    static final int LIGHT = 0, ADD = 1, DRAWING = 2;
    /** Сколько секунд держится след за поворотом. */
    private static final float TRAIL = 0.2f;

    // ------------------------------------------------------------------ виды (номер — jutsu.Dojutsu)

    /** Свой цвет вида. */
    private static final int[] COLOR = {0, 0xFF2E24, 0xFF2E24, 0xFF2E24, 0xFF1E1E, 0xE2E6FF, 0xB278FF, 0xFF343C, 0x46E1FF, 0xFFBE28, 0xFF781E, 0x9A78FF};
    /** Сила света: у шарингана растёт со стадией, у мангекьё и риннешарингана сильнее всех. */
    private static final float[] POWER = {1, 1, 0.26f, 0.56f, 1.5f, 0.55f, 1, 1.5f, 1, 0.8f, 0.9f, 1.2f};
    /** Размер сияния: у режимов мудреца и хвостатого глаз уже, сияние меньше. */
    private static final float[] SIZE = {1, 1, 1, 1, 1, 1, 1, 1, 1, 0.74f, 0.8f, 1};

    static int kind(int k) {
        if (k == Dojutsu.RINNEGAN_TOMOE) return Dojutsu.RINNEGAN; // риннеган с томоэ: до рисунка художника — как обычный риннеган
        return k > 0 && k < COLOR.length ? k : Dojutsu.SHARINGAN;
    }

    static int tomoe(int k) {
        return k == Dojutsu.SHARINGAN ? 3 : k == Dojutsu.SHARINGAN_1 ? 1 : k == Dojutsu.SHARINGAN_2 ? 2 : 0;
    }

    /** Риннеган Саске (Dojutsu, номер 11): шесть томоэ на кольцах; пока в обоих глазах (хозяин 31.12). */
    static final int RINNEGAN_TOMOE = 11;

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
        /** Горят ли глаза от Птицы (0…1), когда считали в прошлый раз и были ли включены. */
        float lit;
        long litAt;
        boolean wasOn;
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

    /** Глаза додзюцу у этого игрока (номер jutsu.Dojutsu), 0 — нет. */
    public static int kindOf(int entityId) {
        Eyes e = EYES.get(entityId);
        return e == null ? 0 : e.kind;
    }

    public static int selfKind() {
        var me = Minecraft.getInstance().player;
        return me == null ? 0 : kindOf(me.getId());
    }

    /** Шаринган (1–3 томоэ) и Бьякуган с 0.9.0.17 горят, только пока в точке Птицы есть чакра; остальные — как раньше, всегда. */
    public static boolean fromBird(int kind) {
        return kind == Dojutsu.SHARINGAN || kind == Dojutsu.SHARINGAN_1 || kind == Dojutsu.SHARINGAN_2 || kind == Dojutsu.BYAKUGAN;
    }

    /** Чакра в глазах (точка Птицы) у этого игрока: свой заряд или флаг HEAD от сервера. */
    public static boolean eyesLit(AbstractClientPlayer p) {
        if (p == Minecraft.getInstance().player) return ClientState.eyes >= net.chakrajutsu.jutsu.Mobility.EYES_MIN;
        return (ClientState.body(p.getId()) & net.chakrajutsu.network.BodyStatePayload.HEAD) != 0;
    }

    /** Насколько горят глаза сейчас (0…1): за ~0,25 с разгораются, за ~0,5 с гаснут. Включились — заново играет почерк. */
    static float lit(AbstractClientPlayer p, Eyes e, long now) {
        if (!fromBird(e.kind)) return 1f;
        boolean on = eyesLit(p);
        float dt = Math.min(0.25f, (now - e.litAt) / 1000f);
        e.litAt = now;
        if (on && e.lit < 0.05f && !e.wasOn) e.on = now;
        e.wasOn = on;
        e.lit = on ? Math.min(1f, e.lit + dt * 4f) : Math.max(0f, e.lit - dt * 2f);
        return e.lit;
    }

    /** Тот же рисунок, только прозрачнее: глаза плавно гаснут без своего пути для каждого слоя. */
    private record Faded(VertexConsumer to, float k) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { to.addVertex(x, y, z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { to.setColor(r, g, b, Math.round(a * k)); return this; }
        @Override public VertexConsumer setUv(float u, float v) { to.setUv(u, v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { to.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { to.setUv2(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { to.setNormal(x, y, z); return this; }
    }
    /** Повороты головы тех, у кого глаза светятся от Птицы (BirdEyes). */
    private static final Map<Integer, Eyes> BIRDS = new HashMap<>();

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
        BIRDS.clear();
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
            if (p.isInvisible() || p.isSpectator() || FirstPersonBody.drawing) return; // свои глаза от первого лица не видны
            AbstractClientPlayer whose = owner.apply(p);
            if (BijuCloak.hidesFace(whose)) return; // под коркой второй стадии и черепом глаз не видно
            Eyes e = whose == null ? null : EYES.get(whose.getId());
            if (whose == null || whose != Minecraft.getInstance().player && MistClient.drowned(p)) return;
            double[] bird = e == null ? BirdEyes.of(whose, Util.getMillis() / 1000.0) : null;
            if (e == null && bird == null) return;
            boolean world = RenderSystem.getProjectionMatrix().m33() == 0f; // иначе — фигурка в инвентаре
            ps.pushPose();
            getParentModel().head.translateAndRotate(ps);
            Matrix4f head = new Matrix4f(ps.last().pose());
            ps.popPose();
            float dist = world ? head.getTranslation(new Vector3f()).length() : NEAR + 1f;
            if (dist > GONE) return;
            long now = Util.getMillis();
            if (e == null) {
                Eyes turned = BIRDS.computeIfAbsent(whose.getId(), k -> new Eyes());
                if (p == whose && world) turned.turn(now, Mth.rotLerp(partialTick, p.yHeadRotO, p.yHeadRot));
                Matrix3f axes = new Matrix3f(RenderSystem.getModelViewMatrix()).transpose();
                if (dist < BirdEyes.GONE) BirdEyes.draw(buffers.getBuffer(TYPES[LIGHT]), head, axes.transform(new Vector3f(1, 0, 0)).normalize(), axes.transform(new Vector3f(0, 1, 0)).normalize(),
                        bird, now % 3_600_000L / 1000.0, p == whose && world ? turned::past : ago -> 0f);
                return;
            }
            float shown = world ? lit(whose, e, now) : 1f;
            if (shown < 0.02f) return;
            if (p == whose && world) e.turn(now, Mth.rotLerp(partialTick, p.yHeadRotO, p.yHeadRot));
            Matrix3f view = new Matrix3f(RenderSystem.getModelViewMatrix()).transpose(); // оси камеры: вправо, вверх, к камере
            Painter painter = new Painter(e.kind, head, view, dist, now % 3_600_000L / 1000f, (now - e.on) / 1000f, (now - e.used) / 1000f,
                    p == whose && world ? e::past : ago -> 0f);
            for (int pass = LIGHT; pass <= DRAWING; pass++) {
                VertexConsumer vc = buffers.getBuffer(TYPES[pass]);
                painter.paint(shown < 0.999f ? new Faded(vc, shown) : vc, pass);
            }
        }
    }

    // ------------------------------------------------------------------ рисунок глаза

    /** Клетка точного рисунка, сетка 21×21 от середины глаза: 0 — нет, 1 — фон, 2 — рисунок, 3 — кайма (не рисуется), 4 — тёмный край, 5 — цветное кольцо. */
    static int cell(int k, float x, float y, float t) {
        if (k == Dojutsu.SAGE) { // жабий глаз: поперечный зрачок
            float o = Mth.sqrt(x * x + y * y * 1.21f);
            if (Math.abs(y) > LID || o > 9.6f) return 0;
            if (Math.abs(y) < 1.6f && Math.abs(x) < 5.6f) return 2;
            return o > 7.4f ? 4 : 1;
        }
        if (k == Dojutsu.BIJUU) { // глаз зверя: узкий вертикальный зрачок, разрез сужается к краям
            float h = LID * (1 - (float) Math.pow(Math.abs(x) / 10.4f, 2.4f));
            if (Math.abs(y) > h) return 0;
            if (Math.abs(x) < 1.7f * (1 - Math.abs(y) / 11f)) return 2;
            return Math.abs(x) > 6.4f || Math.abs(y) > h - 1.1f ? 4 : 1;
        }
        if (Math.abs(y) > LID) return 0;
        if (k == Dojutsu.TENSEIGAN) { // четырёхлучевая звезда вокруг зрачка
            float r = Mth.sqrt(x * x + y * y), e = 3 + 5.2f * Math.abs(Mth.cos((float) Math.atan2(y, x) * 4 + t * 0.25f));
            return r > 9.2f ? 0 : r < 1.6f || r > 2.6f && Math.abs(r - e) < 0.75f ? 2 : 1;
        }
        int p = inner(k, x, tomoe(k) > 0 ? y / 0.74f : y, t);
        return p != 0 ? p : x * x + y * y < 9.2f * 9.2f ? 1 : 0;
    }

    private static int inner(int k, float x, float y, float t) {
        float r = Mth.sqrt(x * x + y * y), a = (float) Math.atan2(y, x);
        if (r > 10.3f) return 0;
        if (r > 9.2f) return 3;
        int n = tomoe(k);
        if (n > 0) return r < 1.9f || tomoe(x, y, n, 5.7f, 1.15f, t * 1.2f) ? 2 : 1;
        if (k == Dojutsu.MANGEKYO) { // три изогнутые лопасти
            if (r < 2f) return 2;
            float q = ((a + t * 0.8f - r * 0.2f) % (TAU / 3) + TAU / 3) % (TAU / 3);
            return r < 8.6f && q < 1.15f - r * 0.1f ? 2 : 1;
        }
        if (k == Dojutsu.BYAKUGAN) return r < 3.6f && r > 2.6f ? 2 : 1; // бледный глаз, тонкое кольцо вместо зрачка
        if (k == Dojutsu.RINNEGAN) return r < 1.3f || Math.abs(r - 3.6f) < 0.55f || Math.abs(r - 6.6f) < 0.55f ? 2 : 1; // кольца
        if (k == RINNEGAN_TOMOE || k == Dojutsu.RINNE_SHARINGAN) return drawn(k == RINNEGAN_TOMOE ? SIX : NINE, x, y);
        return 1;
    }

    /** n томоэ на круге r0: головка и хвостик из трёх убывающих точек, turn — поворот. */
    private static boolean tomoe(float x, float y, int n, float r0, float s, float turn) {
        for (int i = 0; i < n; i++) {
            float q = turn + i * TAU / n;
            if (within(x, y, q, r0, 1.75f * s)) return true;
            for (int j = 1; j < 4; j++) if (within(x, y, q - j * 0.21f * 6 / r0 * s, r0 + j * 0.45f * s, (1.35f - j * 0.22f) * s)) return true;
        }
        return false;
    }

    /** Томоэ на кольцах, нарисованы по клеткам той же сетки, что у остальных глаз. Не вертятся: на повороте хвостики рассыпались на отдельные точки (хозяин 31.12). */
    private static final String[] SIX = {".....##............",
            "....##ooooooo......",
            "...##o.......oo#...",
            "..###...###...###..",
            "..##....##o....###.",
            "..o....o...o....##.",
            "..o...#o.#.o....o#.",
            "..o...##...##...o..",
            "..o...##ooo##...o..",
            "...o.......#...o...",
            "....oo..###..oo....",
            "......o####oo......",
            "......####........."};
    private static final String[] NINE = {".....##..####......",
            "....##oo####o......",
            "...##o..###..oo#...",
            "..###...###...###..",
            "..##....##o....###.",
            "..o....o...o....##.",
            ".#o...#o.#.o....o#.",
            ".##...##...##...o..",
            ".###..##ooo##..##..",
            "..###......#..###..",
            "...#oo..###..o##...",
            "......o####oo##....",
            "......####..##....."};

    /** Точка — фон, решётка — чернила, o — кольцо: оно цветное, чтобы томоэ на нём не сливались в спираль. */
    private static int drawn(String[] art, float x, float y) {
        int i = Math.round(x) + 9, j = 6 - Math.round(y);
        char c = i >= 0 && j >= 0 && j < art.length && i < art[j].length() ? art[j].charAt(i) : '.';
        return c == '#' ? 2 : c == 'o' ? 5 : 1;
    }

    private static boolean within(float x, float y, float angle, float r, float size) {
        float dx = x - Mth.cos(angle) * r, dy = y - Mth.sin(angle) * r;
        return dx * dx + dy * dy < size * size;
    }

    private static float hash(float x, float y) {
        double s = Math.sin(x * 127.1 + y * 311.7) * 43758.5453;
        return (float) (s - Math.floor(s));
    }

    // ------------------------------------------------------------------ рисование

    /** Голова игрока задаёт место, оси камеры — куда повёрнуто сияние. Без игры: нужны только матрицы (так рисуются и проверочные картинки). */
    static final class Painter {
        private final Matrix4f head;
        private final Vector3f right, up, toward, front = new Vector3f(), v = new Vector3f(), o = new Vector3f();
        private final float unit, dist, t, sign, burst, zoom, power, force, size, sinceOn;
        private final int kind, color, tomoe;
        private final boolean near, far;
        private final Function<Float, Float> past;
        private VertexConsumer vc;
        private int pass;

        Painter(int kind, Matrix4f head, Matrix3f view, float dist, float t, float sinceOn, float sinceUse, Function<Float, Float> past) {
            this.kind = kind(kind);
            this.head = head;
            this.dist = dist;
            this.t = t;
            this.past = past;
            this.sinceOn = sinceOn;
            color = COLOR[this.kind];
            tomoe = tomoe(this.kind);
            power = POWER[this.kind];
            size = SIZE[this.kind];
            boolean flicker = this.kind == Dojutsu.MANGEKYO || this.kind == Dojutsu.RINNE_SHARINGAN;
            force = power * (flicker ? 0.9f + 0.1f * Mth.sin(t * 9) * Mth.sin(t * 5.3f) : 1f);
            right = view.transform(new Vector3f(1, 0, 0)).normalize();
            up = view.transform(new Vector3f(0, 1, 0)).normalize();
            toward = view.transform(new Vector3f(0, 0, 1)).normalize();
            unit = head.transformDirection(new Vector3f(0, 1, 0)).length() / 16f;
            near = dist < NEAR;
            far = dist > FAR;
            zoom = near ? 0.85f : Mth.lerp(Mth.clamp((dist - NEAR) / (WIDEST - NEAR), 0f, 1f), 0.95f, 1.35f);
            burst = sinceUse < 0f || sinceUse > 2f ? 0f : (float) Math.exp(-3.2 * sinceUse);
            float on = sinceOn < 0f ? 0f : sinceOn < 1.1f ? 1f : Math.max(0f, 1f - (sinceOn - 1.1f) / 0.4f);
            float s = Math.max(on, Math.min(1f, burst * 1.9f));
            sign = this.kind == Dojutsu.BYAKUGAN ? Math.max(0.8f, s) : s; // у бьякугана вздутые вены видны всегда
        }

        void paint(VertexConsumer to, int layer) {
            vc = to;
            pass = layer;
            for (int side = -1; side <= 1; side += 2) eye(side * EYE_X, EYE_Y);
        }

        private void eye(float x, float y) {
            if (pass == LIGHT) flat(x, y, 4.58f, 2f, 1f, scale(color, 0.6f + 0.4f * Math.min(1f, power)), 1f, 0f); // свой цвет глаз скина не просвечивает
            if (pass != DRAWING && dist < 48f) {
                for (int i = 9; i > 0 && pass == LIGHT; i--) {
                    float turned = past.apply(i * 0.02f);
                    if (Math.abs(turned) > 0.03f) spot(x, y, turned, true, 0.6f * (1 - i / 10f));
                }
                if (pass == LIGHT) ribbon(x, y);
            }
            if (pass != DRAWING) spot(x, y, 0f, false, 1f);
            if (far) {
                if (pass == DRAWING) figure(x, y);
            } else pattern(x, y, (near ? 2.9f : 2.7f) * size, Mth.lerp(Mth.clamp(dist - CLOSE, 0f, 1f), 2.9f, DRAWN) * size, near ? 1f : 0.6f);
            if (pass == LIGHT && sign > 0.03f) signature(x, y);
        }

        /** Сияние глаза; trail — его след там, где голова была раньше. */
        private void spot(float x, float y, float turned, boolean trail, float alpha) {
            place(x, y, trail ? 6f : 4.7f, turned, o);
            place(0, 0, 1, turned, front).sub(place(0, 0, 0, turned, v)).normalize();
            float seen = Mth.clamp((front.dot(toward) + 0.15f) * 1.6f, 0f, 1f), a = Math.min(1.15f, alpha * seen * force * (1 + 0.5f * burst));
            if (a < 0.02f) return;
            float pulse = (0.95f + 0.1f * Mth.sin(t * 5) + 0.4f * burst) * (0.62f + 0.38f * force), z = zoom * size, s = pulse * z;
            int hot = kind == Dojutsu.BYAKUGAN ? scale(color, 0.92f) : lighter(color, 0.75f);
            if (pass == LIGHT) {
                halo(5.2f * s * (trail ? 0.5f : 1), 4.4f * s * (trail ? 0.4f : 1), color, a * 0.8f * (near ? 0.75f : 1), 2.1f, STEP);
                if (!trail && !near) halo(1.7f * z, 1.25f * z, hot, a * 0.95f, 1f, STEP / 2);
            } else if (!trail) {
                halo(4.6f * s, 4f * s, color, a * (near ? 0.16f : 0.35f), 2.2f, STEP);
                halo((near ? 5f : 6.5f) * s, 0.5f * z, color, a * (near ? 0.3f : 0.7f), 1.3f, STEP / 2);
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
                int c = SpeedLines.argb(0.6f * k, color);
                point(x, y + h / 2, i > 0 ? 6.3f : 4.8f, a, c);
                point(x, y + h / 2, 6.3f, b, c);
                point(x, y - h / 2, 6.3f, b, c);
                point(x, y - h / 2, i > 0 ? 6.3f : 4.8f, a, c);
            }
        }

        /** Точный рисунок: веки срезают верх и низ, к краю растворяется в сиянии; рисунок вида — чернилами поверх. */
        private void pattern(float x, float y, float light, float drawn, float alpha) {
            if (pass == ADD) return;
            float s = (pass == DRAWING ? drawn : light) / GRID, dim = tomoe > 0 ? 0.45f + 0.55f * power : 1f;
            int lit = kind == Dojutsu.BYAKUGAN ? 0xBCC2F0 : color, ink = ink();
            for (int j = 0; j < GRID; j++) for (int i = 0; i < GRID; i++) {
                float px = i - 10, py = 10 - j;
                int p = cell(kind, px, py, t);
                if (p == 0 || p == 3) continue;
                if (pass == DRAWING) {
                    if (p == 2 || p == 5) flat(x + px * s, y + py * s, 4.72f, s * 1.02f, s * 1.02f, p == 2 ? ink : scale(color, 0.5f), 1f, 0f);
                    continue;
                }
                float r = Mth.sqrt(px * px + py * py) / 9.4f;
                if (r >= 0.98f) continue;
                if (p == 4) {
                    flat(x + px * s, y + py * s, 4.7f, s * 1.02f, s * 1.02f, scale(lit, 0.62f), alpha, 0f);
                    continue;
                }
                float e = alpha * Math.min(1f, (1 - r) * 3.2f);
                if (e > 0.05f) flat(x + px * s, y + py * s, 4.7f, s * 1.02f, s * 1.02f, scale(lighter(lit, 0.5f * (1 - r) * dim), dim), e, 0f);
            }
        }

        private int ink() {
            return kind == Dojutsu.BYAKUGAN ? 0x8A90C4 : INK;
        }

        /** Издалека точный рисунок не разобрать: у каждого вида своя простая крупная фигура. */
        private void figure(float x, float y) {
            float q = (kind == Dojutsu.BYAKUGAN ? 0.2f : kind == Dojutsu.RINNEGAN || kind == RINNEGAN_TOMOE || kind == Dojutsu.RINNE_SHARINGAN ? 0.18f : 0.4f) * 0.78f * SMALLER, w = q * 0.9f;
            if (tomoe > 0) for (int i = 0; i < tomoe; i++) { // точки с хвостиком
                float a = t * 1.2f + Mth.HALF_PI + i * TAU / tomoe;
                dot(x, y, a, 0.74f, q * 1.1f);
                dot(x, y, a - 0.3f, 0.78f, q);
                dot(x, y, a - 0.6f, 0.84f, q * 0.85f);
            }
            else if (kind == Dojutsu.MANGEKYO) {
                dot(x, y, 0, 0, w * 1.2f);
                for (int i = 0; i < 3; i++) for (int j = 0; j < 8; j++) dot(x, y, t * 0.8f + i * TAU / 3 + j * 0.13f, 0.2f + j * 0.14f, w);
            } else if (kind == Dojutsu.BYAKUGAN) ring(x, y, 0.5f, w * 0.8f);
            else if (kind == Dojutsu.RINNEGAN || kind == RINNEGAN_TOMOE || kind == Dojutsu.RINNE_SHARINGAN) {
                dot(x, y, 0, 0, q * 1.2f);
                ring(x, y, 0.56f, w * 0.8f);
                ring(x, y, 1.12f, w * 0.8f);
                if (kind == Dojutsu.RINNE_SHARINGAN) for (int i = 0; i < 3; i++) dot(x, y, t + i * TAU / 3, 1.12f, q * 2.1f);
                if (kind == RINNEGAN_TOMOE) for (int i = 0; i < 6; i++) dot(x, y, Mth.HALF_PI + i * TAU / 6, i % 2 == 0 ? 0.56f : 1.12f, q * 1.9f);
            } else if (kind == Dojutsu.TENSEIGAN) {
                for (int i = 0; i < 4; i++) for (int j = 0; j < 5; j++) dot(x, y, i * TAU / 4 + TAU / 8 + t * 0.25f, 0.3f + j * 0.2f, w);
            } else if (kind == Dojutsu.SAGE) flat(x, y, 4.72f, 1.5f * SMALLER, q, ink(), 1f, 0f);
            else flat(x, y, 4.72f, q, 1.35f * SMALLER, ink(), 1f, 0f);
        }

        private void ring(float x, float y, float r, float size) {
            for (int i = 0; i < 28; i++) dot(x, y, i * TAU / 28, r, size);
        }

        private void dot(float x, float y, float angle, float r, float size) {
            r *= SMALLER;
            flat(x + Mth.cos(angle) * r, y + Mth.sin(angle) * r * 0.85f, 4.72f, size, size, ink(), 1f, 0f);
        }

        /** Почерк вида: включил или применил технику (у бьякугана — всегда). */
        private void signature(float x, float y) {
            float s = 1 + 0.45f * burst, al = sign;
            if (tomoe > 0) { // томоэ кружат вокруг глаза
                float size = 0.7f * s + 0.1f;
                for (int i = 0; i < tomoe; i++) for (int j = 3; j >= 0; j--) {
                    float a = t * 5 + i * TAU / tomoe - j * 0.24f, k = size * (1 - j * 0.18f);
                    flat(x + Mth.cos(a) * 1.75f * s, y + Mth.sin(a) * 1.75f * s, 4.8f + 0.01f * (3 - j), k, k, color, al * (1 - j * 0.25f), 0f);
                }
            } else if (kind == Dojutsu.MANGEKYO) { // три лопасти раскручиваются от глаза, концы тёмные
                for (int i = 0; i < 3; i++) for (int j = 0; j < 5; j++) {
                    float a = t * 3 + i * TAU / 3 - j * 0.22f, r = (0.7f + j * 0.42f) * s * 1.15f, k = (0.8f - j * 0.1f) * s;
                    flat(x + Mth.cos(a) * r, y + Mth.sin(a) * r, 4.8f, k, k, j > 2 ? 0x280006 : color, al, 0f);
                }
            } else if (kind == Dojutsu.RINNEGAN || kind == RINNEGAN_TOMOE || kind == Dojutsu.RINNE_SHARINGAN) { // квадраты расходятся волнами
                for (int i = 0; i < 3; i++) {
                    float q = (t * 0.7f + i / 3f) % 1f, r = 0.6f + q * 1.75f * s;
                    square(x, y, r, 0.3f, color, al * (1 - q) * 1.1f);
                    if (kind == RINNEGAN_TOMOE) for (int m = 0; m < 6; m++) for (int j = 0; j < 3; j++) { // шесть томоэ расходятся вместе с волной
                        float a = t * 1.6f + m * TAU / 6 - j * 0.2f, k = (0.5f - j * 0.12f) * s;
                        flat(x + Mth.cos(a) * r, y + Mth.sin(a) * r, 4.84f, k, k, 0xE6DCFF, al * (1 - q) * 1.1f, 0f);
                    }
                    if (kind == Dojutsu.RINNE_SHARINGAN) for (int m = 0; m < 3; m++) {
                        float a = t * 4 + m * TAU / 3 + i, cx = Mth.cos(a), cy = Mth.sin(a), u = r / Math.max(Math.abs(cx), Math.abs(cy));
                        flat(x + cx * u, y + cy * u, 4.84f, 0.55f, 0.55f, 0x32000A, al * (1 - q * 0.7f), 0f);
                    }
                }
            } else if (kind == Dojutsu.BYAKUGAN) veins(x, y, s, al);
            else if (kind == Dojutsu.TENSEIGAN) { // восемь лучей дышат
                float o = 0.35f + 0.65f * Math.abs(Mth.sin(t * 1.5f));
                for (int i = 0; i < 8; i++) for (int j = 1; j < 4; j++) {
                    float a = i * TAU / 8, r = j * 0.72f * o * s * (i % 2 == 1 ? 0.8f : 1.1f), k = 0.62f - j * 0.1f;
                    flat(x + Mth.cos(a) * r, y + Mth.sin(a) * r, 4.8f, k, k, j == 3 ? 0xEBFFFF : color, al * (1.1f - j * 0.15f), 0f);
                }
            } else if (kind == Dojutsu.SAGE) { // природная чакра стекается к глазу
                for (int i = 0; i < 12; i++) {
                    float q = 1 - (t * 0.6f + hash(i, 2)) % 1f, a = hash(i, 5) * TAU, r = q * 5.5f * s + 0.5f;
                    flat(x + Mth.cos(a) * r, y + Mth.sin(a) * r, 4.8f + q * 2, 0.4f, 0.4f, 0xBEEB96, al * (1 - q * 0.6f), 0f);
                }
            } else { // хвостатый: пламя над глазом
                for (float cx = -1; cx <= 1; cx += 0.5f) {
                    float h = (1.1f + hash(cx * 2 + 4, Mth.floor(t * 10)) * 2.1f) * (1 - Math.abs(cx) * 0.45f) * s;
                    for (float cy = 0; cy < h; cy += 0.45f) flat(x + cx, y + 0.5f + cy, 4.8f, 0.46f, 0.46f, cy < h * 0.35f ? 0xFFE16E : color, al * (1 - cy / (h + 1)), 0f);
                }
            }
        }

        /** Бьякуган: три вздутые вены от глаза к виску, заворачивают на бок головы; при включении прорастают за четверть секунды. */
        private void veins(float x, float y, float s, float al) {
            float sg = x < 0 ? -1 : 1, len = 6.5f + 2 * burst, grow = sinceOn < 0f ? 1f : Math.min(1f, sinceOn * 4);
            float[][] at = {{0, 0}, {0.5f, 0.42f}, {-0.5f, -0.38f}};
            for (int b = 0; b < 3; b++) for (float d = 1.1f; d < len * grow; d += 0.45f) {
                float jag = (hash(Math.round(d * 2.2f), b + 3) - 0.5f) * 0.7f, cy = y + at[b][0] + at[b][1] * d;
                float a = Math.min(1f, al * 1.35f) * (1 - d / (len + 2)) * (0.75f + 0.25f * Mth.sin(t * 18 + d));
                float across = Math.abs(x) + d;
                if (across < 4.6f) flat(sg * across, cy + jag, 4.64f, 0.5f, 0.36f, 0x969ED6, a, 0f);
                else side(sg, 4.6f - (across - 4.6f), cy + jag, 0.5f, 0.36f, 0x969ED6, a);
            }
        }

        private void square(float x, float y, float r, float th, int color, float alpha) {
            flat(x, y + r, 4.78f, 2 * r + th, th, color, alpha, 0f);
            flat(x, y - r, 4.78f, 2 * r + th, th, color, alpha, 0f);
            flat(x - r, y, 4.78f, th, 2 * r - th, color, alpha, 0f);
            flat(x + r, y, 4.78f, th, 2 * r - th, color, alpha, 0f);
        }

        private static int lighter(int c, float k) {
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            return (int) (r + (255 - r) * k) << 16 | (int) (g + (255 - g) * k) << 8 | (int) (b + (255 - b) * k);
        }

        private static int scale(int c, float k) {
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            return Math.min(255, (int) (r * k)) << 16 | Math.min(255, (int) (g * k)) << 8 | Math.min(255, (int) (b * k));
        }

        /** Прямоугольник на лице: середина x, y, перед лицом на z. */
        private void flat(float x, float y, float z, float w, float h, int color, float alpha, float turned) {
            int c = SpeedLines.argb(Math.min(1f, alpha), color);
            point(x - w / 2, y + h / 2, z, turned, c);
            point(x + w / 2, y + h / 2, z, turned, c);
            point(x + w / 2, y - h / 2, z, turned, c);
            point(x - w / 2, y - h / 2, z, turned, c);
        }

        /** Прямоугольник на боку головы (sg — какой бок): середина на z вперёд и y вверх. */
        private void side(float sg, float z, float y, float w, float h, int color, float alpha) {
            int c = SpeedLines.argb(Math.min(1f, alpha), color);
            float x = sg * 4.62f;
            point(x, y + h / 2, z + w / 2, 0f, c);
            point(x, y + h / 2, z - w / 2, 0f, c);
            point(x, y - h / 2, z - w / 2, 0f, c);
            point(x, y - h / 2, z + w / 2, 0f, c);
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
