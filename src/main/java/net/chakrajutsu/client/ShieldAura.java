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
import net.chakrajutsu.jutsu.Mobility;
import net.chakrajutsu.network.BodyStatePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Щит виден: пока туловище заряжено, от тела поднимаются языки чакры, как у Райкаге.
 * Чем больше чакры в туловище, тем языки гуще и выше. Это не частицы, а несколько десятков полосок прямо в модели: они
 * держатся тела в любой позе, а на рывке стелются назад. Двойники показывают такую же ауру, как у хозяина (CloneRenderer).
 * В тумане покров виден сквозь пелену, а заодно и чакра, собранная в руке и ногах: такими же языками на них.
 * Чакра в глазах (сенсорика) показывает у других сами заряженные части тела, и чем больше их, тем дальше видно. За стеной они тусклее, а
 * вблизи сквозь стену чуть брезжит и тот, у кого чакра в теле не собрана.
 * От первого лица — только слабый отсвет по краям экрана.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ShieldAura {
    /** Чакры в туловище, при которой аура в полную силу: вместимость при полном контроле. */
    private static float full() { return Limbs.hold(ClientState.control); }
    /** Языков у самого слабого щита и сколько ещё прибавляет полный; дальше FAR блоков — вдвое меньше, дальше GONE — ни одного. */
    private static final int TONGUES = 12, MORE = 32;
    private static final float FAR = 24f, GONE = 72f;
    private static final int CORE = 0xDDF6FF, GLOW = 0x46A6FF, SENSED_CORE = 0x52B4FF, SENSED_DARK = 0x081838;
    /** В белой пелене светлые языки не видны: там они густо-синие и во столько раз плотнее и шире. */
    private static final int MIST_CORE = 0x1E7BFF, MIST_GLOW = 0x1560E0;
    private static final float MIST_DENSE = 2.6f, MIST_WIDE = 1.6f;

    /** Голова, туловище, руки, ноги: {x0, y0, z0, x1, y1, z1} в пикселях модели; в PICK туловище чаще. */
    private static final float[][] BOX = {{-4, -8, -4, 4, 0, 4}, {-4, 0, -2, 4, 12, 2}, {-3, -2, -2, 1, 10, 2}, {-1, -2, -2, 3, 10, 2},
            {-2, 0, -2, 2, 12, 2}, {-2, 0, -2, 2, 12, 2}};
    private static final int[] PICK_BODY = {1, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5};
    private static final int[] PICK = {0, 0, 1, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5}, FIST = {2}, LEGS = {4, 5};
    /** Чакра руки и ног в тумане: языков и их сила; языки растут с нижней части — с кулака и голеней. */
    private static final int LIMB_TONGUES = 9;
    private static final float LIMB_POWER = 0.35f, LIMB_FROM = 0.6f;

    /** Просвечивает и не пишет в глубину: языки не вырезают друг друга и то, что за ними. Пелена их не гасит: шейдер без тумана. */
    static final RenderType TYPE = RenderType.create("chakrajutsu_aura", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536,
            false, true, RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));

    /** Что видит сенсорика: на виду и отдельно то, что за стеной (рисуется только там, где заслонено). */
    private static final RenderType SENSED = sensedType("chakrajutsu_sensed", RenderStateShard.LEQUAL_DEPTH_TEST),
            SENSED_WALL = sensedType("chakrajutsu_sensed_wall", RenderStateShard.GREATER_DEPTH_TEST);

    private static RenderType sensedType(String name, RenderStateShard.DepthTestStateShard depth) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536,
                false, true, RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.CULL)
                        .setDepthTestState(depth).setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    }

    /** Свечение выступает над телом на столько пикселей, с расстоянием — больше, чтобы издалека не терялось; его плотность; к краю радиуса слабеет до этой доли. */
    private static final float SENSED_OUT = 0.5f, SENSED_FAR = 0.045f, SENSED_ALPHA = 0.58f, SENSED_FADE = 0.45f;
    /** За стеной: какая доля этой плотности остаётся у заряженных частей и у спокойного тела; спокойное видно в такой доле радиуса. */
    private static final float WALL_CHARGED = 0.5f, WALL_CALM = 0.16f, CALM_RANGE = 0.5f;
    /** Тёмная кайма вокруг свечения, чтобы его было видно и на снегу: во сколько раз она шире и какая доля плотности ей достаётся. */
    private static final float RIM_WIDE = 2f, RIM_ALPHA = 0.5f;
    /** Углы ящика (по биту на ось) для каждой из шести граней, снаружи — против часовой стрелки. */
    private static final int[][] FACES = {{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};

    /** Насколько ярко сенсорика видит заряженные части тела игрока whose (тело стоит в стороне dist): 0 — никак. */
    private static float sensed(AbstractClientPlayer whose, double dist) {
        if (whose == Minecraft.getInstance().player || ClientState.eyes < Mobility.EYES_MIN) return 0f;
        // Две ауры: своё чутьё + его аура чакры. Птица читает только то, куда смотришь (LOOK_FULL полностью, к LOOK_EDGE гаснет).
        double radius = ClientState.sense + aura(whose);
        return dist > radius ? 0f : bright() * look(whose) * (1f - (1f - SENSED_FADE) * (float) (dist / radius));
    }

    /** Птица видит в этом конусе взгляда полностью, к краю — тусклее, дальше — нет (градусы). */
    private static final float LOOK_FULL = 30f, LOOK_EDGE = 50f;

    private static float look(AbstractClientPlayer whose) {
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        var to = whose.getBoundingBox().getCenter().subtract(cam.getPosition());
        if (to.lengthSqr() < 1e-4) return 1f;
        double cos = to.normalize().dot(new net.minecraft.world.phys.Vec3(cam.getLookVector()));
        float deg = (float) Math.toDegrees(Math.acos(Mth.clamp(cos, -1.0, 1.0)));
        return 1f - Mth.clamp((deg - LOOK_FULL) / (LOOK_EDGE - LOOK_FULL), 0f, 1f);
    }

    /** Его аура чакры в блоках (BodyStatePayload, сервер — Mobility.auraOf); не пришла — наименьшая. */
    private static double aura(AbstractClientPlayer whose) {
        int a = ClientState.body(whose.getId()) >>> BodyStatePayload.AURA_SHIFT & BodyStatePayload.AURA_MASK;
        return a > 0 ? a : Mobility.AURA_LEAST;
    }

    /** Слабая сенсорика (ниже Генина) видит только «заряжен»: всё тело ровно, без частей. */
    private static boolean coarse() {
        return net.chakrajutsu.chakra.Rank.controlScale(ClientState.art(net.chakrajutsu.chakra.Art.SENSING)) < net.chakrajutsu.chakra.Rank.GENIN.ordinal();
    }

    /** Чем больше чакры в глазах, тем ярче видна чужая (Mobility.eyesBright). */
    private static float bright() {
        return Mobility.eyesBright(ClientState.eyes, ClientState.control);
    }

    /** Заряженный кунай: во столько раз тусклее конечностей, виден во весь радиус чутья; его свечение — вдоль оси X, в блоках. */
    private static final float KUNAI_DIM = 0.85f, KUNAI_LONG = 0.5f, KUNAI_THICK = 0.1f, KUNAI_AIMED = 2.2f;

    /** Насколько ярко чуется чакра в этом кунае: 0 — никак. Видно её не ближе, чем достаёт рывок к нему: светится — значит, можно прыгнуть. */
    static float sensedKunai(net.chakrajutsu.entity.ThrownKunai kunai) {
        float left = kunai.trace();
        if (left <= 0f || ClientState.eyes < Mobility.EYES_MIN) return 0f;
        double dist = distance(kunai), radius = ClientState.sense;
        var me = Minecraft.getInstance().player;
        if (me != null) radius = Math.max(radius, KunaiMark.reach(me, kunai) + 2);
        return dist > radius ? 0f : bright() * left * (1f - (1f - SENSED_FADE) * (float) (dist / radius));
    }

    /** То же о человеке с чакрой, собранной в теле. */
    static float sensedBody(AbstractClientPlayer p) {
        return p.isInvisible() || p.isSpectator() || !charged(p) ? 0f : sensed(p, distance(p));
    }

    private static double distance(net.minecraft.world.entity.Entity e) {
        return Math.sqrt(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(e.position()));
    }

    /** Чакра в кунае, летящем или воткнутом: с чакрой в глазах он слабо светится и сквозь блоки. */
    static void kunai(net.chakrajutsu.entity.ThrownKunai kunai, PoseStack ps, MultiBufferSource buffers) {
        float left = sensedKunai(kunai);
        if (left <= 0f) return;
        double dist = distance(kunai);
        float alpha = SENSED_ALPHA * KUNAI_DIM * left * (0.85f + 0.15f * Mth.sin(seconds() * 4f));
        if (AimJump.aimsAt(kunai)) alpha = Math.min(1f, alpha * KUNAI_AIMED); // к нему сейчас привёл бы рывок — видно и сквозь стену
        float out = KUNAI_THICK + SENSED_FAR * (float) dist / 16f;
        Matrix4f pose = ps.last().pose();
        for (int wall = 0; wall < 2; wall++) {
            VertexConsumer glow = buffers.getBuffer(wall == 0 ? SENSED : SENSED_WALL);
            float seen = wall == 0 ? alpha : alpha * WALL_CHARGED;
            box(glow, pose, KUNAI_LONG + out * (RIM_WIDE - 1f), out * RIM_WIDE, SpeedLines.argb(seen * RIM_ALPHA, SENSED_DARK));
            box(glow, pose, KUNAI_LONG, out, SpeedLines.argb(seen, SENSED_CORE));
        }
    }

    private static void box(VertexConsumer glow, Matrix4f pose, float along, float out, int color) {
        for (int[] face : FACES) {
            for (int corner : face) {
                glow.addVertex(pose, (corner & 1) != 0 ? along : -along, (corner & 2) != 0 ? out : -out, (corner & 4) != 0 ? out : -out).setColor(color);
            }
        }
    }

    /** Сенсорика видит дальше, чем игра обычно рисует игроков: этого рисовать и на таком расстоянии (SensedRangeMixin). */
    public static boolean seenFar(net.minecraft.world.entity.Entity e, double distSqr) {
        return ClientState.eyes >= Mobility.EYES_MIN && e instanceof AbstractClientPlayer p && charged(p) && sensed(p, Math.sqrt(distSqr)) > 0f;
    }

    private static boolean charged(AbstractClientPlayer p) {
        return has(p, BodyStatePayload.LEGS) || has(p, BodyStatePayload.HAND) || has(p, BodyStatePayload.HEAD) || shielded(p);
    }

    private static boolean shielded(AbstractClientPlayer p) {
        return (ClientState.body(p.getId()) >> BodyStatePayload.SHIELD_SHIFT & BodyStatePayload.SHIELD_MAX) > 0;
    }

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
        // По точкам покров всего тела даёт Бык (хозяин 23.12), по старым ключам — чакра в туловище, как было.
        float want = !ClientState.legacyKeys ? (ClientState.shroud(p.getId()) >> 15 & 7) / 7f
                : p == Minecraft.getInstance().player ? (ClientState.torso < 1f ? 0f : Math.min(1f, ClientState.torso / full()))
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

    /** Есть ли чакра в руке или ногах (BodyStatePayload.HAND, LEGS): о себе клиент знает сам, о других говорит сервер. */
    private static boolean has(AbstractClientPlayer p, int flag) {
        if (p != Minecraft.getInstance().player) return (ClientState.body(p.getId()) & flag) != 0;
        return flag == BodyStatePayload.HAND ? ClientState.hand >= 1f : ClientState.legs >= Limbs.WALL_MIN; // заряд куная светится на самом кунае (KunaiGlow)
    }

    private static final Matrix4f IDENTITY = new Matrix4f();

    /** Чакра в ладони (Обезьяна, HandGlow). */
    static boolean handCharged(AbstractClientPlayer p) {
        return has(p, BodyStatePayload.HAND);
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
        private boolean mist;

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
            // В тумане тело тонет в пелене, а чакра в нём светится. Дальше, чем видно тело, — только глазам с чакрой.
            boolean drowned = whose != null && whose != Minecraft.getInstance().player && MistClient.drowned(p);
            if (drowned) s = 0f;
            mist = whose != null && !drowned && MistClient.inMist(p);
            boolean palm = whose != null && !drowned && has(whose, BodyStatePayload.HAND) && !FirstPersonBody.drawing;
            boolean fist = mist && has(whose, BodyStatePayload.HAND), legs = mist && has(whose, BodyStatePayload.LEGS);
            float seen = whose == null ? 0f : sensed(whose, Math.sqrt(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(p.position())));
            int shroudAll = whose == null || drowned || ClientState.legacyKeys ? 0 : ClientState.shroud(whose.getId());
            int shroud = shroudAll & 0x7FFF;
            if (s <= 0f && !fist && !legs && !palm && seen <= 0f && shroud == 0) return;
            M m = getParentModel();
            ModelPart[] model = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
            for (int i = 0; i < model.length; i++) {
                ps.pushPose();
                model[i].translateAndRotate(ps);
                parts[i].set(ps.last().pose());
                ps.popPose();
            }
            float far = parts[1].getTranslation(at).length();
            if (seen > 0f) {
                float out = SENSED_OUT + SENSED_FAR * far, alpha = SENSED_ALPHA * seen * (0.85f + 0.15f * Mth.sin(seconds() * 4f));
                boolean feet = has(whose, BodyStatePayload.LEGS), hand = has(whose, BodyStatePayload.HAND), torso = shielded(whose), head = has(whose, BodyStatePayload.HEAD);
                if (coarse() && (feet || hand || torso || head)) feet = hand = torso = head = true; // слабая сенсорика: только «заряжен»
                boolean near = far <= CALM_RANGE * ClientState.sense;
                VertexConsumer glow = buffers.getBuffer(SENSED_WALL);
                for (int i = 0; i < BOX.length; i++) {
                    boolean full = i == 0 ? head : i == 1 ? torso : i == 2 ? hand : i >= 4 && feet;
                    if (full || near) limb(glow, i, out, alpha * (full ? WALL_CHARGED : WALL_CALM));
                }
                glow = buffers.getBuffer(SENSED);
                for (int i = 0; i < BOX.length; i++) if (i == 0 ? head : i == 1 ? torso : i == 2 ? hand : i >= 4 && feet) {
                    limb(glow, i, out * RIM_WIDE, alpha * RIM_ALPHA, SENSED_DARK, SENSED_DARK);
                    limb(glow, i, out, alpha);
                }
            }
            if (far > GONE) return;
            int n = s <= 0f ? 0 : Math.round(TONGUES + MORE * s);
            if (far > FAR) n /= 2;
            // Рывок: языки стелются назад, но не дальше чем на блок.
            drag.set((float) (p.xo - p.getX()), (float) (p.yo - p.getY()), (float) (p.zo - p.getZ())).mul(1.2f);
            if (drag.length() > 1f) drag.normalize();
            float t = seconds();
            VertexConsumer vc = buffers.getBuffer(TYPE);
            // Покров Быка — по всему телу; его стихия — своей формой (огонь и без стихии — языки, как у щита раньше).
            int oxNature = (shroud >> 12 & 7) - 1;
            // Покров Быка (0.9.0, хозяин 23.12 — как у Эя): по всему телу течёт плотная оболочка, языки тянутся вверх и назад.
            // Молния (хозяин 23.12, v6 — как у Эя): вместо оболочки — аура из зубьев молнии лицом к камере и дуги разрядов (boltAura).
            // Покровы v6 (хозяин 23.12): все стихии, кроме огня (ждёт утверждения), — плоской аурой лицом к камере со своим силуэтом и вторым слоем.
            float[] aura = new float[6];
            int oxAura = Math.max(0, oxNature);
            boolean oxFlat = s > 0f && !ClientState.legacyKeys;
            if (oxFlat) aura[oxAura] = s;
            for (int r = 0; r < 4; r++) {
                int v = shroud >> r * 3 & 7;
                if (v > 0) aura[v - 1] = Math.max(aura[v - 1], (1 + (shroudAll >> 18 + r * 2 & 3)) / 4f);
            }
            if (s > 0f && !ClientState.legacyKeys && !oxFlat) for (int part = 0; part < BOX.length; part++) shell(vc, part, s, t, p.getId());
            if (oxFlat) { /* аурой ниже */ } else if (oxNature <= 0) for (int i = 0; i < n; i++) tongue(vc, p.getId(), i, t, s, FirstPersonBody.drawing ? PICK_BODY : PICK, 0f);
            else if (s > 0f) for (int part = 0; part < BOX.length; part++) shape(vc, p.getId(), part, oxNature, t, 0.5f + 0.5f * s);
            // Покровы точек — на своём месте, контуром, как аура в сенсорике; стихия — формой, цвет один (чакра).
            int[][] where = {{0}, {1}, {2, 3}, {4, 5}};
            for (int r = 0; r < 4; r++) {
                int v = shroud >> r * 3 & 7;
                if (v >= 0) continue; // все стихии — общей аурой (natureAura); старые оболочки точек не рисуются
                float amount = (1 + (shroudAll >> 18 + r * 2 & 3)) / 4f; // толщина — от того, сколько чакры в точке
                for (int part : where[r]) {
                    if (FirstPersonBody.drawing && part == 0) continue;
                    shell(vc, part, amount, t, p.getId() * 13 + r);
                    if (v == 1 || v == 4) for (int i = 0; i < 2 + Math.round(4 * amount); i++) tongue(vc, p.getId() * 13 + r * 5 + part, i, t, 0.35f * amount, new int[]{part}, 0f);
                    shape(vc, p.getId() * 13 + r, part, v - 1, t, 0.4f + 0.6f * amount);
                }
            }
            if (!FirstPersonBody.drawing) for (int k = 0; k < aura.length; k++) if (aura[k] > 0f) natureAura(vc, p.getId(), t, aura[k], k);
            if (palm) { // чакра в ладони — пиксельным светом у кисти (HandGlow), вместо частиц
                boolean slim = whose.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
                Vector3f hand = parts[2].transformPosition((slim ? -0.5f : -1f) / 16f, 10f / 16f, 0f, new Vector3f());
                HandGlow.draw(vc, IDENTITY, hand, 1f / 16f, slim ? 1.5f : 2f, 2f, t, p.getId());
            }
            if (fist) for (int i = 0; i < LIMB_TONGUES; i++) tongue(vc, p.getId() * 7 + 3, i, t, LIMB_POWER, FIST, LIMB_FROM);
            if (legs) for (int i = 0; i < LIMB_TONGUES; i++) tongue(vc, p.getId() * 7 + 5, i, t, LIMB_POWER, LEGS, LIMB_FROM);
        }

        /**
         * Форма покрова стихии на части тела part (порядок Nature: 0 нет, 1 огонь, 2 ветер, 3 молния, 4 земля, 5 вода).
         * Огонь — языки вверх; молния — рваные разряды по контуру; ветер — тонкие острые потоки; вода — плавные волны;
         * земля — угловатые пластины. Без стихии — только контур.
         */
        private void shape(VertexConsumer vc, int id, int part, int nature, float t, float power) {
            int[] one = {part};
            switch (nature) {
                case 1 -> { for (int i = 0; i < 5; i++) tongue(vc, id * 5 + part, i, t, 0.3f * power, one, 0f); }
                case 2 -> wind(vc, id, part, t, power);
                case 3 -> sparks(vc, id, part, t, power);
                case 4 -> plates(vc, id, part, t, power);
                case 5 -> waves(vc, part, t, power);
                default -> {}
            }
        }

        private final Vector3f a2 = new Vector3f(), b2 = new Vector3f();

        /**
         * Силуэт ауры молнии, правая половина (утверждён хозяином 23.12, preview-0.9/shrouds-v6-lightning.png): отступ от оси и высота от
         * ступней, рост тела — 192. Каждый зуб — длинный скос вверх-наружу до кончика (нечётные точки) и короткий срез обратно; верх тоже зубья.
         */
        private static final float[][] BOLT = {{40, -8}, {70, 28}, {50, 30}, {82, 68}, {60, 70}, {94, 110}, {72, 112}, {106, 154}, {80, 155},
                {104, 198}, {74, 186}, {70, 232}, {44, 210}, {34, 256}, {10, 228}, {0, 266}};
        private final float[] boltX = new float[40], boltY = new float[40];
        /** Ветер: длинные острые серпы вбок и чуть вверх. Земля: крупные угловатые грани. (Единицы — как у BOLT.) */
        private static final float[][] WIND = {{34, -8}, {118, 52}, {54, 48}, {128, 124}, {60, 116}, {118, 196}, {56, 188}, {76, 250}, {30, 238}, {0, 258}},
                EARTH = {{46, -8}, {74, 18}, {70, 66}, {96, 88}, {88, 146}, {104, 168}, {78, 218}, {56, 238}, {24, 252}, {0, 258}};

        /** Силуэт стихии nature в boltX/boltY (единицы: рост 192), возвращает число точек. */
        private int outline(int nature, int id, float t, float amount) {
            int count = 0;
            switch (nature) {
                case 3 -> {
                    int beat = (int) (t * 8f);
                    float lift = (beat * 9 % 30) - 8f, wide = 0.85f + 0.15f * amount, high = 0.9f + 0.1f * amount;
                    for (int i = 0; i < BOLT.length; i++) {
                        boolean tip = i % 2 == 1 || i == BOLT.length - 1;
                        float x = BOLT[i][0] * wide, y = BOLT[i][1] * high + lift;
                        if (tip) { x *= 0.85f + 0.3f * rnd(id, beat, i); y += (rnd(id, beat, i + 40) - 0.5f) * 12f; }
                        if (i == BOLT.length - 1) x = 0f;
                        boltX[count] = x; boltY[count++] = y;
                    }
                }
                case 1 -> { // огонь (хозяин 23.12: «огонёк» из shrouds-v5): у ног узко, к плечам шире, сверху рваные языки разной высоты
                    float[][] fire = {{30, 0}, {60, 66}, {90, 132}, {90, 190}, {93, 238}, {78, 204}, {72, 270}, {54, 204}, {36, 294}, {20, 204}, {0, 312}};
                    for (int i = 0; i < fire.length; i++) {
                        float x = fire[i][0], y = fire[i][1];
                        if (i >= 4 && i % 2 == 0 || i == fire.length - 1) { x += 6f * Mth.sin(t * 5f + i); y += 10f * Mth.sin(t * 3.7f + i * 1.3f); }
                        if (i == fire.length - 1) x = 0f;
                        boltX[count] = x; boltY[count++] = y;
                    }
                }
                case 5 -> { // вода: округлый, по краю бегут волны вверх
                    for (int k = 0; k <= 28; k++) {
                        float y = -8 + k * 10, uu = (y + 8) / 290f;
                        float wid = 96 * (float) Math.pow(Mth.sin(Mth.PI * uu), 0.7) * (0.5f + 0.5f * uu) + 30 * (1 - uu);
                        boltX[count] = Math.max(0f, wid + 8 * Mth.sin(y / 20f - t * 3f) * Mth.sin(Mth.PI * uu)); boltY[count++] = y;
                    }
                    boltX[count] = 0f; boltY[count++] = 282;
                }
                case 2, 4 -> {
                    float[][] base = nature == 2 ? WIND : EARTH;
                    int beat = (int) (t * 6f), slow = (int) (t * 0.7f);
                    for (int i = 0; i < base.length; i++) {
                        float x = base[i][0], y = base[i][1];
                        if (nature == 2 && i % 2 == 1 && i < 8) { x *= 0.85f + 0.3f * rnd(id, beat, i); y += beat * 6 % 18; }
                        if (nature == 4) x += (slow & 1) * ((i % 3) - 1) * 4f;
                        boltX[count] = x; boltY[count++] = y;
                    }
                }
                default -> { // обычная чакра: ровный спокойный контур, чуть дышит
                    float breath = 1f + 0.04f * Mth.sin(t * 2f);
                    for (int k = 0; k <= 28; k++) {
                        float y = -6 + k * 10, uu = (y + 6) / 286f;
                        boltX[count] = (84 * (float) Math.pow(Mth.sin(Mth.PI * uu), 0.6) * (0.55f + 0.45f * uu) + 26 * (1 - uu)) * breath; boltY[count++] = y;
                    }
                    boltX[count] = 0f; boltY[count++] = 280;
                }
            }
            float grow = 0.85f + 0.15f * amount;
            for (int i = 0; i < count; i++) boltX[i] *= grow;
            return count;
        }
        private final Vector3f feet = new Vector3f(), upV = new Vector3f(), rightV = new Vector3f(), fwdV = new Vector3f(), e1 = new Vector3f(), back = new Vector3f();

        /**
         * Покров молнии: 1) широкая плоская аура из зубьев молнии позади тела, всегда лицом к камере, полупрозрачная, кромка ярче, по сетке
         * пикселей; зубья скачком меняют длину и ползут вверх; 2) 1–3 длинные дуги с белым ядром и синей кромкой обвивают тело, к концам
         * тоньше, скачком меняют форму. Заряд (0…1) — яркость, число и длина дуг; размер ауры — чуть-чуть.
         */
        private void natureAura(VertexConsumer vc, int id, float t, float amount, int nature) {
            // Ступни, макушка — из частей модели (камера в начале координат).
            a2.set(0, 12 / 16f, 0); parts[4].transformPosition(a2);
            b2.set(0, 12 / 16f, 0); parts[5].transformPosition(b2);
            feet.set(a2).add(b2).mul(0.5f);
            upV.set(0, -8 / 16f, 0); parts[0].transformPosition(upV);
            upV.sub(feet);
            float tall = upV.length();
            if (tall < 0.1f) return;
            upV.div(tall);
            upV.cross(feet, rightV); // поперёк взгляда: аура лицом к камере
            if (rightV.lengthSquared() < 1.0E-6f) return;
            rightV.normalize();
            float unit = tall / 192f, px = tall / 32f; // пиксель скина
            int count = outline(nature, id, t, amount);
            // По сетке пикселей: углы ступенями, как у света глаз.
            for (int i = 0; i < count; i++) { boltX[i] = Math.round(boltX[i] * unit / px) * px; boltY[i] = Math.max(0f, Math.round(boltY[i] * unit / px) * px); }
            int fill = SpeedLines.argb(0.16f + 0.14f * amount, GLOW), rim = SpeedLines.argb(0.45f + 0.3f * amount, GLOW);
            // Заливка: полоса от оси до края между соседними точками, справа и слева. Чуть позади тела.
            back.set(feet).normalize(0.35f); // позади тела: тело заслоняет ауру, вокруг она видна
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < count - 1; i++) {
                    boltPoint(0f, boltY[i], fill, vc);
                    boltPoint(side * boltX[i], boltY[i], fill, vc);
                    boltPoint(side * boltX[i + 1], boltY[i + 1], fill, vc);
                    boltPoint(0f, boltY[i + 1], fill, vc);
                }
                // Кромка: полоса в пиксель внутрь от края.
                for (int i = 0; i < count - 1; i++) {
                    float k0 = Math.max(0f, boltX[i] - px), k1 = Math.max(0f, boltX[i + 1] - px);
                    boltPoint(side * k0, boltY[i], rim, vc);
                    boltPoint(side * boltX[i], boltY[i], rim, vc);
                    boltPoint(side * boltX[i + 1], boltY[i + 1], rim, vc);
                    boltPoint(side * k1, boltY[i + 1], rim, vc);
                }
            }
            if (nature != 3) { second(vc, id, t, amount, nature, tall, px); return; }

            e1.set(1, 0, 0).fma(-upV.x, upV);
            if (e1.lengthSquared() < 1.0E-4f) e1.set(0, 0, 1);
            e1.normalize();
            upV.cross(e1, fwdV).normalize();
            int arcs = 1 + Math.round(2 * amount), flick = (int) (t * 10f);
            for (int k = 0; k < arcs; k++) {
                float t0 = rnd(id, flick, k * 7) * Mth.TWO_PI, turn = (0.45f + 0.4f * rnd(id, flick, k * 7 + 1)) * (rnd(id, flick, k * 7 + 2) < 0.5f ? -1 : 1);
                float y0 = (0.15f + 0.45f * rnd(id, flick, k * 7 + 3)) * tall, rise = (0.35f + 0.35f * rnd(id, flick, k * 7 + 4)) * tall * (0.6f + 0.4f * amount);
                float r0 = 0.42f + 0.15f * rnd(id, flick, k * 7 + 5);
                int steps = 18;
                float kx = 0f, ky = 0f;
                arcPoint(t0, y0, r0 + 0.5f * amount, 0f, 0f, a2);
                for (int i = 1; i <= steps; i++) {
                    float s = i / (float) steps;
                    if (rnd(id * 3 + k, flick, i) < 0.08f) { kx = (rnd(id, flick, i + 50) - 0.5f) * 0.25f; ky = (rnd(id, flick, i + 70) - 0.5f) * 0.2f; }
                    float rr = r0 + (1f - Mth.sin(s * Mth.PI)) * (0.25f + 0.5f * amount);
                    arcPoint(t0 + turn * Mth.PI * s, y0 + rise * s + ky, rr, kx, s, b2);
                    kx *= 0.5f; ky *= 0.5f;
                    float thick = Mth.sin(s * Mth.PI) * (0.6f + 0.4f * amount);
                    base.set(a2); tip.set(b2); base.lerp(tip, 0.5f, mid);
                    if (across(0.05f * thick + 0.008f)) {
                        int edge = SpeedLines.argb(0.7f * (0.5f + 0.5f * amount), 0x2A6EFF);
                        vertex(vc, base, -1f, edge); vertex(vc, base, 1f, edge); vertex(vc, tip, 1f, edge); vertex(vc, tip, -1f, edge);
                    }
                    if (thick > 0.2f && across(0.018f * thick + 0.004f)) {
                        int core = SpeedLines.argb(0.95f, 0xF2FBFF);
                        vertex(vc, base, -1f, core); vertex(vc, base, 1f, core); vertex(vc, tip, 1f, core); vertex(vc, tip, -1f, core);
                    }
                    a2.set(b2);
                }
            }
        }

        /** Второй слой ауры (кроме молнии): вода — струи-завитки, ветер — серпы, земля — рёбра и осколки, обычная — искорки. В пикселях скина. */
        private void second(VertexConsumer vc, int id, float t, float amount, int nature, float tall, float px) {
            int white = SpeedLines.argb(0.9f, 0xF2FBFF), light = SpeedLines.argb(0.7f, CORE), deep = SpeedLines.argb(0.7f, 0x2A6EFF);
            switch (nature) {
                case 5 -> { // две струи-завитка обвивают тело и поднимаются
                    e1.set(1, 0, 0).fma(-upV.x, upV);
                    if (e1.lengthSquared() < 1.0E-4f) e1.set(0, 0, 1);
                    e1.normalize();
                    upV.cross(e1, fwdV).normalize();
                    for (int k = 0; k < 1 + Math.round(amount); k++) {
                        float t0 = t * 1.6f + k * Mth.PI;
                        arcPoint(t0, 6 * px, 13 * px, 0f, 0f, a2);
                        for (int s = 2; s <= 60; s += 2) {
                            arcPoint(t0 + s * 0.11f, (6 + s * 0.55f) * px, (13 - s * 0.12f) * px, 0f, 0f, b2);
                            base.set(a2); tip.set(b2); base.lerp(tip, 0.5f, mid);
                            if (across(px * 0.9f)) { vertex(vc, base, -1f, deep); vertex(vc, base, 1f, deep); vertex(vc, tip, 1f, deep); vertex(vc, tip, -1f, deep); }
                            if (across(px * 0.4f)) { vertex(vc, base, -1f, white); vertex(vc, base, 1f, white); vertex(vc, tip, 1f, white); vertex(vc, tip, -1f, white); }
                            a2.set(b2);
                        }
                    }
                    for (int k = 0; k < 6; k++) square(vc, (rnd(id, (int) (t * 3), k) * 40 - 20) * px, (20 + rnd(id, (int) (t * 3), k + 9) * 36) * px, px, light);
                }
                case 2 -> { // серпы-полумесяцы поперёк тела, перед ним
                    for (int k = 0; k < 2 + Math.round(amount); k++) {
                        float cy = (12 + k * 11 + (t * 9f) % 9f) * px, span = 20 + 6 * rnd(id, k, (int) (t * 2));
                        float dir = k % 2 == 0 ? 1 : -1;
                        for (float s = -span; s < span; s += 2) {
                            planeAt(s * px, cy - (s * s / (3f * span) * dir * 0.6f + 0.15f * s * dir) * px, -1f, a2);
                            float s2 = s + 2;
                            planeAt(s2 * px, cy - (s2 * s2 / (3f * span) * dir * 0.6f + 0.15f * s2 * dir) * px, -1f, b2);
                            boolean edge = Math.abs(s) > span - 4;
                            base.set(a2); tip.set(b2); base.lerp(tip, 0.5f, mid);
                            if (across(px * (edge ? 0.3f : 0.5f))) { int c = edge ? light : white; vertex(vc, base, -1f, c); vertex(vc, base, 1f, c); vertex(vc, tip, 1f, c); vertex(vc, tip, -1f, c); }
                        }
                    }
                }
                case 4 -> { // рёбра граней и осколки по бокам, медленно поднимаются
                    int rib = SpeedLines.argb(0.4f + 0.2f * amount, GLOW);
                    for (int i = 1; i <= 7; i += 2) for (int side = -1; side <= 1; side += 2) {
                        planeAt(side * boltX[i], boltY[i], 1f, a2);
                        planeAt(side * 10 * px, Mth.lerp(0.5f, boltY[i], 16 * px), 1f, b2);
                        base.set(a2); tip.set(b2); base.lerp(tip, 0.5f, mid);
                        if (across(px * 0.5f)) { vertex(vc, base, -1f, rib); vertex(vc, base, 1f, rib); vertex(vc, tip, 1f, rib); vertex(vc, tip, -1f, rib); }
                    }
                    int slow = (int) (t * 0.7f);
                    for (int k = 0; k < 5; k++) {
                        float side = k % 2 == 0 ? -1 : 1, size = (2 + rnd(id, slow, k) * 2) * px;
                        square(vc, side * (12 + rnd(id, slow, k + 5) * 8) * px, (8 + rnd(id, slow, k + 9) * 32 + (t * 2f) % 6f) * px, size, light);
                    }
                }
                case 1 -> { // огонь: угольки летят вверх
                    for (int k = 0; k < 4 + Math.round(4 * amount); k++) square(vc, (rnd(id, k, 7) * 36 - 18) * px, (30 + (k * 7 + t * 14f) % 30f) * px, px, light);
                }
                default -> { // обычная: редкие спокойные искорки плывут вверх
                    for (int k = 0; k < 5; k++) square(vc, (rnd(id, k, 3) * 32 - 16) * px, (8 + (k * 11 + t * 6f) % 44f) * px, px, light);
                }
            }
        }

        /** Точка в плоскости ауры: x вбок, y вверх от ступней; depth 1 — позади тела, −1 — перед ним. */
        private void planeAt(float x, float y, float depth, Vector3f into) {
            into.set(feet).fma(x, rightV).fma(y, upV).fma(depth, back);
        }

        /** Квадратик-пиксель в плоскости ауры, перед телом. */
        private void square(VertexConsumer vc, float x, float y, float size, int color) {
            planeAt(x, y, -1f, at); vc.addVertex(at.x, at.y, at.z).setColor(color);
            planeAt(x + size, y, -1f, at); vc.addVertex(at.x, at.y, at.z).setColor(color);
            planeAt(x + size, y + size, -1f, at); vc.addVertex(at.x, at.y, at.z).setColor(color);
            planeAt(x, y + size, -1f, at); vc.addVertex(at.x, at.y, at.z).setColor(color);
        }
        /** Точка ауры: x — вбок (лицом к камере), y — вверх от ступней; чуть позади тела. */
        private void boltPoint(float x, float y, int color, VertexConsumer vc) {
            at.set(feet).fma(x, rightV).fma(y, upV).add(back);
            vc.addVertex(at.x, at.y, at.z).setColor(color);
        }

        /** Точка дуги вокруг оси тела: угол ang, высота y над ступнями, радиус r, излом kx вбок. */
        private void arcPoint(float ang, float y, float r, float kx, float s, Vector3f into) {
            into.set(feet).fma(y, upV).fma(Mth.cos(ang) * r + kx, e1).fma(Mth.sin(ang) * r, fwdV);
        }
        /** Полоска a…b лицом к камере шириной wide; цвет от ca к cb. */
        private void ribbon(VertexConsumer vc, Vector3f a, Vector3f b, float wide, int ca, int cb) {
            base.set(a);
            tip.set(b);
            base.lerp(tip, 0.5f, mid);
            if (!across(wide)) return;
            vertex(vc, base, -1f, ca);
            vertex(vc, base, 1f, ca);
            vertex(vc, tip, 1f, cb);
            vertex(vc, tip, -1f, cb);
        }

        /** Молния: ломаные разряды бегут по контуру и каждые несколько сотых секунды рождаются заново. */
        private void sparks(VertexConsumer vc, int id, int part, float t, float power) {
            int beat = (int) (t * 14f);
            int[] one = {part};
            for (int k = 0; k < 3; k++) {
                surface(id * 17 + k, beat, 40 + part, one, 0f);
                a2.set(at).fma(0.02f, normal);
                for (int step = 0; step < 4; step++) {
                    float rx = rnd(id + k, beat, step * 3) - 0.5f, ry = rnd(id + k, beat, step * 3 + 1) - 0.3f, rz = rnd(id + k, beat, step * 3 + 2) - 0.5f;
                    b2.set(a2).add(rx * 0.16f, ry * 0.16f, rz * 0.16f).fma(0.015f, normal);
                    int c = SpeedLines.argb(0.85f * power, CORE);
                    ribbon(vc, a2, b2, 0.012f, c, c);
                    ribbon(vc, a2, b2, 0.035f, SpeedLines.argb(0.3f * power, GLOW), SpeedLines.argb(0.3f * power, GLOW));
                    a2.set(b2);
                }
            }
        }

        /** Ветер: тонкие острые потоки скользят вдоль тела и истончаются к концу. */
        private void wind(VertexConsumer vc, int id, int part, float t, float power) {
            int[] one = {part};
            for (int k = 0; k < 5; k++) {
                float clock = t * (1.6f + rnd(id, k, 3)) + rnd(id, k, 4) * 5f;
                int life = (int) clock;
                float phase = clock - life;
                surface(id * 19 + k, life, 60 + part, one, 0f);
                a2.set(at).fma(0.04f, normal).add(0, 0.25f * phase, 0).fma(0.3f, drag);
                b2.set(a2).add(0, 0.28f, 0).fma(0.05f, normal).fma(0.4f, drag);
                float alpha = Mth.sin(Mth.PI * phase) * 0.7f * power;
                ribbon(vc, a2, b2, 0.008f, SpeedLines.argb(alpha, CORE), SpeedLines.argb(0f, GLOW));
            }
        }

        /** Вода: плавные волны обегают часть тела кольцами, медленно поднимаясь. */
        private void waves(VertexConsumer vc, int part, float t, float power) {
            float[] box = BOX[part];
            for (int ring = 0; ring < 2; ring++) {
                float h = (t * 0.35f + ring * 0.5f) % 1f, y = Mth.lerp(h, box[4], box[1]);
                float alpha = Mth.sin(Mth.PI * h) * 0.6f * power;
                int c = SpeedLines.argb(alpha, CORE);
                int corners = 16;
                for (int i = 0; i < corners; i++) {
                    ringPoint(box, y, i / (float) corners, t, a2);
                    ringPoint(box, y, (i + 1) / (float) corners, t, b2);
                    parts[part].transformPosition(a2);
                    parts[part].transformPosition(b2);
                    ribbon(vc, a2, b2, 0.014f, c, c);
                }
            }
        }

        /** Точка кольца вокруг ящика на высоте y (пиксели), u — доля обхода; чуть волнится наружу. */
        private void ringPoint(float[] box, float y, float u, float t, Vector3f into) {
            float cx = (box[0] + box[3]) / 2, cz = (box[2] + box[5]) / 2, rx = (box[3] - box[0]) / 2 + 0.6f, rz = (box[5] - box[2]) / 2 + 0.6f;
            float ang = u * Mth.TWO_PI, wave = 1f + 0.12f * Mth.sin(ang * 3f + t * 3f);
            into.set(cx + Mth.cos(ang) * rx * wave, y + 0.5f * Mth.sin(ang * 2f + t * 2f), cz + Mth.sin(ang) * rz * wave).div(16f);
        }

        /** Земля: грубые угловатые пластины на поверхности, меняются редко. */
        private void plates(VertexConsumer vc, int id, int part, float t, float power) {
            int slow = (int) (t * 0.7f);
            int[] one = {part};
            for (int k = 0; k < 5; k++) {
                surface(id * 23 + k, slow, 80 + part, one, 0f);
                float size = 0.05f + 0.06f * rnd(id, k, slow);
                normal.cross(0, 1, 0, a2);
                if (a2.lengthSquared() < 1.0E-4f) a2.set(1, 0, 0);
                a2.normalize(size);
                normal.cross(a2, b2).normalize(size * (0.7f + 0.6f * rnd(id, k, slow + 1)));
                at.fma(0.035f, normal);
                int c = SpeedLines.argb(0.5f * power, GLOW), edge = SpeedLines.argb(0.75f * power, CORE);
                // Неровный четырёхугольник: углы сдвинуты, как у отколотого камня.
                float j1 = 0.6f + 0.5f * rnd(id, k, 7), j2 = 0.6f + 0.5f * rnd(id, k, 8);
                vc.addVertex(at.x - a2.x - b2.x * j1, at.y - a2.y - b2.y * j1, at.z - a2.z - b2.z * j1).setColor(c);
                vc.addVertex(at.x + a2.x * j2 - b2.x, at.y + a2.y * j2 - b2.y, at.z + a2.z * j2 - b2.z).setColor(c);
                vc.addVertex(at.x + a2.x + b2.x * j2, at.y + a2.y + b2.y * j2, at.z + a2.z + b2.z * j2).setColor(edge);
                vc.addVertex(at.x - a2.x * j1 + b2.x, at.y - a2.y * j1 + b2.y, at.z - a2.z * j1 + b2.z).setColor(edge);
            }
        }

        /**
         * Покров (0.9.0): оболочка снаружи скина и брони, её поверхность всё время течёт и колышется, верх тянется вверх и назад по ходу
         * движения. Толщина и яркость — от того, сколько чакры (amount 0…1). Цвет — цвет чакры, у всех стихий один.
         */
        private void shell(VertexConsumer vc, int part, float amount, float t, int seed) {
            if (FirstPersonBody.drawing && part == 0) return; // от первого лица покров головы был бы прямо в камере
            float[] box = BOX[part];
            float out = 0.5f + 0.7f * amount, amp = 0.2f + 0.4f * amount, base = (0.07f + 0.13f * amount);
            int cells = 3;
            for (int face = 0; face < 6; face++) {
                int ax = face / 2, u = (ax + 1) % 3, v = (ax + 2) % 3;
                boolean plus = face % 2 == 1;
                for (int i = 0; i < cells; i++) {
                    for (int k = 0; k < cells; k++) {
                        shellPoint(box, ax, u, v, plus, i / (float) cells, k / (float) cells, out, amp, t, seed, part, base, vc);
                        shellPoint(box, ax, u, v, plus, (i + 1) / (float) cells, k / (float) cells, out, amp, t, seed, part, base, vc);
                        shellPoint(box, ax, u, v, plus, (i + 1) / (float) cells, (k + 1) / (float) cells, out, amp, t, seed, part, base, vc);
                        shellPoint(box, ax, u, v, plus, i / (float) cells, (k + 1) / (float) cells, out, amp, t, seed, part, base, vc);
                    }
                }
            }
        }

        private final float[] sp = new float[3];

        private void shellPoint(float[] box, int ax, int u, int v, boolean plus, float fu, float fv, float out, float amp, float t, int seed, int part,
                                float base, VertexConsumer vc) {
            sp[ax] = plus ? box[ax + 3] + out : box[ax] - out;
            sp[u] = Mth.lerp(fu, box[u] - out, box[u + 3] + out);
            sp[v] = Mth.lerp(fv, box[v] - out, box[v + 3] + out);
            // Течёт: два бегущих синуса и медленный третий; вверх (в модели y вниз) верх тянется сильнее.
            float n = 0.5f + 0.25f * Mth.sin(sp[0] * 0.9f + sp[1] * 0.35f + t * 3.3f + seed) + 0.25f * Mth.sin(sp[2] * 1.1f - sp[1] * 0.6f + t * 4.7f);
            float up = Mth.clamp((box[4] - sp[1]) / Math.max(1f, box[4] - box[1]), 0f, 1f);
            float push = amp * n;
            float dx = sp[0] - (box[0] + box[3]) / 2, dy = sp[1] - (box[1] + box[4]) / 2, dz = sp[2] - (box[2] + box[5]) / 2;
            float len = Math.max(0.01f, Mth.sqrt(dx * dx + dy * dy + dz * dz));
            at.set(sp[0] + dx / len * push, sp[1] + dy / len * push - amp * 0.9f * up * (0.6f + 0.4f * Mth.sin(t * 6f + sp[0] + sp[2])), sp[2] + dz / len * push).div(16f);
            parts[part].transformPosition(at);
            at.fma(0.25f * up, drag); // в рывке верх оболочки стелется назад
            float alpha = base * (0.55f + 0.45f * n);
            vc.addVertex(at.x, at.y, at.z).setColor(SpeedLines.argb(alpha, n > 0.75f ? CORE : GLOW));
        }

        /** Часть тела, светящаяся чакрой: к концу (кулак, стопы) ярче. */
        private void limb(VertexConsumer vc, int part, float out, float alpha) {
            limb(vc, part, out, alpha, GLOW, SENSED_CORE);
        }

        private void limb(VertexConsumer vc, int part, float out, float alpha, int top, int end) {
            float[] box = BOX[part];
            int dim = SpeedLines.argb(alpha * 0.55f, top), full = SpeedLines.argb(alpha, end);
            for (int[] face : FACES) {
                for (int corner : face) {
                    boolean low = (corner & 2) != 0;
                    at.set((corner & 1) != 0 ? box[3] + out : box[0] - out, low ? box[4] + out : box[1] - out, (corner & 4) != 0 ? box[5] + out : box[2] - out).div(16f);
                    parts[part].transformPosition(at);
                    vc.addVertex(at.x, at.y, at.z).setColor(low ? full : dim);
                }
            }
        }

        /** Точка на поверхности тела — в at, куда она смотрит — в normal. */
        private void surface(int a, int b, int c, int[] pick, float from) {
            int part = pick[(int) (rnd(a, b, c) * pick.length)];
            float[] box = BOX[part];
            float y = Mth.lerp(from + (1f - from) * rnd(a, b, c + 1), box[1], box[4]), across = rnd(a, b, c + 2), where = rnd(a, b, c + 3) * 4;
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
        private void tongue(VertexConsumer vc, int id, int i, float t, float s, int[] pick, float from) {
            float clock = t * (1.1f + 0.9f * rnd(id, i, 1)) + rnd(id, i, 2) * 7f;
            int life = (int) clock;
            float phase = clock - life, grow = Mth.sin(Mth.PI * phase);
            surface(id * 31 + i, life, 10, pick, from);
            float tall = (0.22f + 0.6f * s) * (0.55f + 0.85f * rnd(id * 31 + i, life, 20)) * (0.35f + 0.65f * grow);
            float wide = (0.05f + 0.05f * s) * (0.7f + 0.7f * rnd(id * 31 + i, life, 21));
            if (mist) wide *= MIST_WIDE;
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
            if (mist) alpha = Math.min(1f, alpha * MIST_DENSE);
            int glow = mist ? MIST_GLOW : GLOW;
            int low = SpeedLines.argb(alpha * 0.5f, glow), core = SpeedLines.argb(alpha, mist ? MIST_CORE : CORE), end = SpeedLines.argb(0f, glow);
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
        float level = mc.player == null ? 0f : !ClientState.legacyKeys ? (ClientState.shroud(mc.player.getId()) >> 15 & 7) / 7f
                : ClientState.torso < 1f ? 0f : Math.min(1f, ClientState.torso / full());
        boolean on = mc.player != null && !mc.player.isSpectator() && mc.options.getCameraType().isFirstPerson() && level > 0f;
        glow += ((on ? 0.4f + 0.6f * level : 0f) - glow) * Math.min(1f, delta.getRealtimeDeltaTicks() * 0.15f);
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