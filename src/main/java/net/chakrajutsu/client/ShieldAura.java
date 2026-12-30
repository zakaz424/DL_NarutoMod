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
import net.minecraft.util.FastColor;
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

    /**
     * Чакра из пикселей (BodyAura, LimbAura). Свой постоянный буфер (RegisterRenderBuffersEvent): рисуется после непрозрачного — тела, предмета и руки
     * в кадре, — поэтому лежит и перед ними, и за ними правильно, в каком бы порядке их ни рисовали.
     */
    static final RenderType AURA = RenderType.create("chakrajutsu_chakra", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16,
            false, false, RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));

    @EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Buffers {
        @SubscribeEvent
        public static void register(net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent event) {
            event.registerRenderBuffer(AURA);
        }
    }

    /** Часы чакры: у разных игроков она движется вразнобой. */
    static double clock(int id) {
        return Util.getMillis() % 3_600_000L / 1000.0 + Math.floorMod(id, 13) * 1.7;
    }

    /** Ход каждого, кого рисуют с покровом (блоков за тик): догоняет настоящий плавно, поэтому чакра чуть запаздывает. */
    private static final Map<LivingEntity, float[]> MOVES = new WeakHashMap<>();

    private static Vector3f moving(LivingEntity p) {
        float t = seconds(), x = (float) (p.getX() - p.xo), y = (float) (p.getY() - p.yo), z = (float) (p.getZ() - p.zo);
        if (x * x + y * y + z * z > 64f) x = y = z = 0f; // быстрее 8 блоков за тик — перенёсся, а не разогнался (разгон доходит до 4,2)
        float[] v = MOVES.computeIfAbsent(p, k -> new float[8]);
        float k = Math.min(1f, Mth.clamp(t - v[3], 0f, 0.25f) * 9f);
        v[0] += (x - v[0]) * k;
        v[1] += (y - v[1]) * k;
        v[2] += (z - v[2]) * k;
        v[3] = t;
        // Предельная скорость: v[4] — когда вышел на неё (0 — не вышел). Новый хлопок — только после сброса до темпа, иначе он бил бы подряд.
        float speed = Mth.sqrt(v[0] * v[0] + v[2] * v[2] + v[1] * v[1] * 0.5f);
        if (speed >= LIMIT && v[4] == 0f) v[4] = t;
        else if (speed < LIMIT_RESET) v[4] = 0f;
        return new Vector3f(v[0], v[1], v[2]);
    }

    /** Столько секунд после того, как чакра в ногах кончилась, разгон ещё идёт на ней: прыжок тратит заряд сразу, а летит игрок дальше. */
    private static final float COMET_HOLD = 3f;

    /** Сила кометы у того, кто разогнан на чакре ног: 0 — нет. Помнит последний заряд и его стихию (MOVES: 5 — когда, 6 — стихия, 7 — сила). */
    private static float comet(LivingEntity p, int shroud, Vector3f move) {
        float[] v = MOVES.get(p);
        float now = seconds(), speed = Mth.sqrt(move.x * move.x + move.z * move.z + move.y * move.y * 0.5f);
        int legs = shroud >> 9 & 7;
        if (legs > 0) {
            v[6] = legs - 1;
            v[7] = (1 + (shroud >> 24 & 3)) / 4f;
        }
        if (legs > 0 || speed > COMET_FROM && v[7] > 0f && now - v[5] < COMET_HOLD) {
            if (legs > 0 || speed > COMET_KEEP) v[5] = now;
        } else v[7] = 0f;
        return speed > COMET_FROM ? v[7] : 0f;
    }

    /** С какой скорости (блоков за тик) видна комета (BodyAura.draw) и на какой она держится, сколько бы ни длился разгон. */
    private static final float COMET_FROM = 0.35f, COMET_KEEP = 0.8f;

    private static int cometNature(LivingEntity p) {
        return (int) MOVES.get(p)[6];
    }

    /** Блоков за тик: отсюда предельная скорость (хлопок и редкие дуги), ниже второй — хлопок снова наготове. */
    static final float LIMIT = 3.6f;
    private static final float LIMIT_RESET = 2.6f;

    /** Сколько секунд он держит предельную скорость (для BodyAura.draw); меньше нуля — не держит. */
    private static double limitSince(LivingEntity p) {
        float[] v = MOVES.get(p);
        return v == null || v[4] == 0f ? -1 : seconds() - v[4];
    }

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
    /** Грани FACES на концах части: у шарнира и у кулака или стопы. */
    private static final int TOP = 2, BOTTOM = 3;

    /** Пятна чакры для Птицы (ChakraSpots): на виду и за стеной. */
    private static final RenderType SPOTS = spotsType("chakrajutsu_spots", RenderStateShard.LEQUAL_DEPTH_TEST), SPOTS_WALL = spotsType("chakrajutsu_spots_wall", RenderStateShard.GREATER_DEPTH_TEST);

    private static RenderType spotsType(String name, RenderStateShard.DepthTestStateShard depth) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 14,
                false, true, RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(depth).setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    }

    /** Смотрит ли этот игрок глазами Птицы: она в стойке; по старым клавишам — чакра в глазах. */
    private static boolean bird() {
        return ClientState.legacyKeys ? ClientState.eyes >= Mobility.EYES_MIN : StanceMove.has(net.chakrajutsu.jutsu.HandSeal.BIRD);
    }

    /** Показанный заряд печатей: догоняет настоящий плавно; последнее число — когда считали. */
    private static final Map<AbstractClientPlayer, float[]> POINTS = new WeakHashMap<>();

    /** Заряд каждой печати игрока 0…1; null — чакра в теле не собрана. */
    private static float[] points(AbstractClientPlayer p) {
        int packed = ClientState.points(p.getId());
        float[] q = POINTS.get(p);
        if (q == null) {
            if (packed == 0) return null;
            POINTS.put(p, q = new float[ChakraSpots.SEALS + 1]);
        }
        float t = seconds(), k = Math.min(1f, Mth.clamp(t - q[ChakraSpots.SEALS], 0f, 0.25f) * 5f), most = 0f;
        q[ChakraSpots.SEALS] = t;
        for (int i = 0; i < ChakraSpots.SEALS; i++) most = Math.max(most, q[i] += ((packed >> i * 2 & 3) / 3f - q[i]) * k);
        if (packed != 0 || most > 0.02f) return java.util.Arrays.copyOf(q, ChakraSpots.SEALS);
        POINTS.remove(p);
        return null;
    }

    /** Насколько ярко сенсорика видит заряженные части тела игрока whose (тело стоит в стороне dist): 0 — никак. */
    private static float sensed(AbstractClientPlayer whose, double dist) {
        if (!bird()) return 0f;
        // Себя Птица показывает со стороны (F5); от первого лица свои точки видны на схеме тела.
        if (whose == Minecraft.getInstance().player) return ClientState.legacyKeys || FirstPersonBody.drawing ? 0f : bright();
        // Две ауры: своё чутьё + его аура чакры. Птица читает только то, куда смотришь (LOOK_FULL полностью, к LOOK_EDGE гаснет).
        double radius = playerRange(whose);
        return bright() * look(whose) * Mobility.sightFade(dist, radius, SENSED_FADE);
    }

    /** С какого расстояния Птица видит заряженную чакру игрока: своё чутьё + его аура (то же считает sensed; /dev sense показывает это). */
    public static double playerRange(AbstractClientPlayer whose) {
        return MobSense.range() + aura(whose);
    }

    /** Сквозь стену: заряженное — во всё playerRange, если в глазах есть чакра, иначе не видно. */
    public static double playerWallRange(AbstractClientPlayer whose) {
        return ClientState.eyes >= Mobility.EYES_MIN ? Math.max(ClientState.sense + aura(whose), Mobility.SIGHT_WALL * playerRange(whose)) : 0;
    }

    /** Спокойное тело брезжит за стеной ближе этого. */
    public static double calmWallRange() {
        return CALM_RANGE * ClientState.sense;
    }

    /** Видна ли сейчас чакра игрока на этом расстоянии (тот же sensed, что рисует пятна). */
    public static boolean seesPlayer(AbstractClientPlayer whose, double dist) {
        return sensed(whose, dist) > 0f;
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
        double dist = distance(kunai), radius = MobSense.range();
        var me = Minecraft.getInstance().player;
        if (me != null) radius = Math.max(radius, KunaiMark.reach(me, kunai) + 2);
        return bright() * left * Mobility.sightFade(dist, radius, SENSED_FADE);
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
        if (!ClientState.legacyKeys) return ClientState.points(p.getId()) != 0;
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

    /** Покров на руке (перчатка, HandGlow): горит, только когда точка руки почти полна и ранг позволяет (Access.handShroud, хозяин 24.12). */
    static boolean handCharged(AbstractClientPlayer p) {
        return HandJutsuFx.active(p) || gloved(p);
    }

    /** Перчатка чакры, без техник в руке. */
    static boolean gloved(AbstractClientPlayer p) {
        // Кунай заряжен — светится он сам: перчатку поверх него не рисуем, слои не наслаиваются (хозяин 23.12, 0.9.0.7).
        return shroudLit(p) && ClientState.weaponGlow(p.getId()) == 0;
    }

    private static boolean selfShroud;

    /** Горит ли покров на руке: о себе клиент считает сам по точке руки (как сервер), о других говорит сервер. */
    static boolean shroudLit(AbstractClientPlayer p) {
        if (p != Minecraft.getInstance().player) return (ClientState.body(p.getId()) & BodyStatePayload.SHROUD) != 0;
        if (ClientState.legacyKeys) return ClientState.hand >= 1f;
        java.util.List<net.chakrajutsu.jutsu.HandSeal> stance = new java.util.ArrayList<>();
        for (int id : ClientState.stance) if (id >= 0 && id < net.chakrajutsu.jutsu.HandSeal.values().length) stance.add(net.chakrajutsu.jutsu.HandSeal.values()[id]);
        selfShroud = net.chakrajutsu.chakra.Access.handShroud(ClientState.pointFill[net.chakrajutsu.jutsu.HandSeal.MONKEY.ordinal()], selfShroud,
                net.chakrajutsu.chakra.Access.handShroudOpen(ClientState.control, stance));
        return selfShroud;
    }

    /** Яркость покрова на руке от мастерства, 0…1. */
    static float shroudGlow(AbstractClientPlayer p) {
        if (p != Minecraft.getInstance().player) return (ClientState.body(p.getId()) >> BodyStatePayload.SHROUD_LEVEL_SHIFT & 3) / 3f;
        return net.chakrajutsu.chakra.Access.shroudMastery(ClientState.control);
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
        /** Те же части модели: где у них сгиб (BendPart). */
        private ModelPart[] limbs = {};
        /** Сгибы для чакры, видимой с Птицей; null — часть прямая. */
        private final BendPart[] bends = new BendPart[BOX.length];
        /** На сколько (радианы) скрещённые в лотосе ноги повёрнуты внутрь. */
        private static final float CROSS = 0.4f;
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
            boolean biju = BijuCloak.on(whose); // покров хвостатого вместо синего
            if (drowned || biju) s = 0f;
            mist = whose != null && !drowned && MistClient.inMist(p);
            // От первого лица перчатка — на тех руках модели, что видны (ведущую рисует ваниль, HandGlow.onArm), чтобы светились обе (хозяин 24.12).
        boolean palm = whose != null && !drowned && handCharged(whose);
            boolean fist = mist && has(whose, BodyStatePayload.HAND), legs = mist && (ClientState.legacyKeys || bird()) && has(whose, BodyStatePayload.LEGS);
            float seen = whose == null ? 0f : sensed(whose, Math.sqrt(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(p.position())));
            int shroudAll = whose == null || drowned || ClientState.legacyKeys ? 0 : ClientState.shroud(whose.getId());
            int shroud = shroudAll & 0x7FFF;
            Vector3f move = moving(p);
            float comet = whose == null || drowned || biju || ClientState.legacyKeys ? 0f : comet(p, shroudAll, move);
            if (s <= 0f && !fist && !legs && !palm && seen <= 0f && comet <= 0f) return;
            M m = getParentModel();
            ModelPart[] model = limbs = new ModelPart[]{m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
            for (int i = 0; i < model.length; i++) {
                ps.pushPose();
                model[i].translateAndRotate(ps);
                parts[i].set(ps.last().pose());
                bends[i] = (BendPart) (Object) model[i];
                ps.popPose();
            }
            // Сидит в лотосе: прямые ноги модели спрятаны и смотрят вниз, сквозь опору (на воде — под воду). Чакра ног — по скрещённым ногам:
            // вперёд от бёдер и чуть внутрь (хозяин 24.12, 0.9.0.10: «при медитации новая чакра уходит под воду»).
            if (p instanceof AbstractClientPlayer sat && BodyPose.sit(sat) > 0.5f) {
                parts[4].rotateY(-CROSS).rotateX(-Mth.HALF_PI);
                parts[5].rotateY(CROSS).rotateX(-Mth.HALF_PI);
                bends[4] = bends[5] = null; // сгиб спрятанных ног к скрещённым не относится
            }
            float far = parts[1].getTranslation(at).length();
            if (seen > 0f && !ClientState.legacyKeys) spots(buffers, whose, seen, far);
            else if (seen > 0f) {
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
            boolean oxFlat = s > 0f && !ClientState.legacyKeys;
            if (oxFlat) { /* аурой ниже */ } else if (oxNature <= 0) for (int i = 0; i < n; i++) tongue(vc, p.getId(), i, t, s, FirstPersonBody.drawing ? PICK_BODY : PICK, 0f);
            else if (s > 0f) for (int part = 0; part < BOX.length; part++) shape(vc, p.getId(), part, oxNature, t, 0.5f + 0.5f * s);
            // Покров тела даёт только Бык (хозяин 24.12). Остальную чакру показывает Птица (ChakraSpots), а разгон на чакре ног — комета, и без покрова.
            if (!FirstPersonBody.drawing && (oxFlat || comet > 0f)) bodyAura(LateAura.buffer(buffers, p), p, oxFlat ? Math.max(0, oxNature) : cometNature(p), oxFlat ? s : comet, !oxFlat, far, move, clock(p.getId()));
            if (palm) palm(LateAura.buffer(buffers, p), ps, m, p, whose, partialTick); // чакра в ладонях — перчатками вокруг кистей (LimbAura)
            vc = buffers.getBuffer(TYPE);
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
        private final Vector3f feet = new Vector3f(), crown = new Vector3f();

        /** Перчатка чакры на руке модели; в печати чакры рука согнута в запястье, и перчатка идёт за кистью. */
        private void palm(VertexConsumer vc, PoseStack ps, M m, T p, AbstractClientPlayer whose, float partial) {
            boolean slim = whose.getSkin().model() == PlayerSkin.Model.SLIM, seal = HandAnimation.poseOf(whose)[0] == net.chakrajutsu.network.HandPosePayload.HAND_FOCUS;
            float[] folded = p == whose ? HandAnimation.sealHands(m, whose, whose.tickCount + partial) : null; // руки в печати — перчатка на них, а не у бёдер
            int only = seal ? HandAnimation.oneHand(whose) < 0 ? -1 : 1 : 0; // в печати чакры — одна кисть, иначе Обезьяна светится в обеих (хозяин 24.12)
            int hits = p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
            for (int side = -1; side <= 1; side += 2) {
                if (only != 0 && side != only) continue;
                if (FirstPersonBody.drawing && !(side > 0 ? m.rightArm : m.leftArm).visible) continue; // от первого лица — только видимые руки модели
                ps.pushPose();
                ModelPart arm = side > 0 ? m.rightArm : m.leftArm;
                if (folded != null) SealHands.toGlove(ps, whose, side, slim);
                else arm.translateAndRotate(ps);
                BendPart b = (BendPart) (Object) arm;
                if (!seal && folded == null) { // перчатка держится за кисть: идёт за сгибом локтя и запястья
                    hinge(ps, b.chakrajutsu$bendAt(), b.chakrajutsu$bendAngle());
                    hinge(ps, b.chakrajutsu$wristAt(), b.chakrajutsu$wrist());
                }
                HandGlow.draw(vc, ps, side, slim, seal ? HandAnimation.focusWrist() : folded, whose, side == hits ? p.getAttackAnim(partial) : 0f, false);
                ps.popPose();
            }
        }

        /** Поворот вокруг сустава на высоте at (пиксели от плеча). */
        private static void hinge(PoseStack ps, float at, float angle) {
            if (angle == 0f) return;
            ps.translate(0f, at / 16f, 0f);
            ps.mulPose(com.mojang.math.Axis.XP.rotation(angle));
            ps.translate(0f, -at / 16f, 0f);
        }

        /** Покров всего тела (BodyAura): отсвет на самом теле и чакра вокруг него; её сносит настоящим движением move. */
        private void bodyAura(VertexConsumer vc, T p, int nature, float power, boolean bare, float far, Vector3f move, double t) {
            // Ступни, макушка — из частей модели (камера в начале координат).
            parts[4].transformPosition(a2.set(0, 12 / 16f, 0));
            parts[5].transformPosition(b2.set(0, 12 / 16f, 0));
            feet.set(a2).add(b2).mul(0.5f);
            // На шаге ноги расходятся, и середина между ступнями поднимается: покров подпрыгивал дважды за шаг. Низ — на длину ног от бёдер (хозяин 26.12).
            float leg = parts[4].getTranslation(mid).distance(a2);
            mid.add(parts[5].getTranslation(at)).mul(0.5f);
            if (feet.distance(mid) > leg * 0.2f) feet.sub(mid).normalize(leg).add(mid);
            parts[0].transformPosition(crown.set(0, -8 / 16f, 0));
            float shudder = bare ? 0f : ChakraFlash.shudder(p.getId());
            if (shudder != 0f) { // удар по покрову Быка: вздрагивает весь
                Vector3f left = Minecraft.getInstance().gameRenderer.getMainCamera().getLeftVector();
                feet.fma(shudder * 0.4f, left);
                crown.fma(shudder, left);
            }
            boolean bent = p instanceof AbstractClientPlayer q && (KunaiStance.active(q) || BodyPose.sit(q) > 0f || HandAnimation.poseOf(q)[0] != 0);
            if (far < FAR && !bare) for (int i = 0; i < (bent ? 2 : BOX.length); i++) bodyLight(vc, i, 0.34f * (0.5f + 0.5f * power)); // согнутые руки и ноги рисует не модель
            Vector3f up = Minecraft.getInstance().gameRenderer.getMainCamera().getUpVector();
            BodyAura.draw(vc, feet, crown, up, move, nature, power, far > FAR, t, limitSince(p), bare);
        }

        /** Глазами Птицы: пятна чакры в теле whose (ChakraSpots). Сквозь стены — только пока в самой Птице есть чакра. */
        private void spots(MultiBufferSource buffers, AbstractClientPlayer whose, float seen, float far) {
            float[] q = points(whose);
            boolean walls = ClientState.eyes >= Mobility.EYES_MIN;
            if (walls && whose != Minecraft.getInstance().player && far <= CALM_RANGE * ClientState.sense) { // вблизи за стеной брезжит и спокойное тело
                VertexConsumer calm = buffers.getBuffer(SENSED_WALL);
                for (int i = 0; i < BOX.length; i++) limb(calm, i, SENSED_OUT + SENSED_FAR * far, SENSED_ALPHA * seen * WALL_CALM);
            }
            int look = whose == Minecraft.getInstance().player ? DojutsuSight.BIRD : DojutsuSight.mode();
            if (look != DojutsuSight.BIRD) { // глаза додзюцу: свой рисунок вместо пятен Птицы (DojutsuSight, 0.9.0.17); Бьякуган видит и пустые точки
                float[] all = q != null ? q : new float[ChakraSpots.SEALS];
                int[] nat = DojutsuSight.natures(ClientState.shroud(whose.getId()));
                Vector3f camUp = Minecraft.getInstance().gameRenderer.getMainCamera().getUpVector();
                boolean filling = (ClientState.body(whose.getId()) & BodyStatePayload.FILLING) != 0;
                DojutsuSight.splitFill();
                DojutsuSight.draw(buffers.getBuffer(SPOTS), parts, bends, all, nat, camUp, seen, look, far > FAR, clock(whose.getId()), false, filling);
                DojutsuSight.fillAfter(buffers, false);
                if (walls) {
                    DojutsuSight.splitFill();
                    DojutsuSight.draw(buffers.getBuffer(SPOTS_WALL), parts, bends, all, nat, camUp, seen, look, far > FAR, clock(whose.getId()), true, filling);
                    DojutsuSight.fillAfter(buffers, true);
                }
                return;
            }
            if (q == null) return;
            boolean feeding = (ClientState.body(whose.getId()) & BodyStatePayload.FILLING) != 0;
            Vector3f up = Minecraft.getInstance().gameRenderer.getMainCamera().getUpVector();
            // Буферы по очереди: второй закрыл бы первый, пока в него ещё пишут.
            ChakraSpots.draw(buffers.getBuffer(SPOTS), parts, bends, q, up, seen, coarse(), feeding, ChakraSpots.grow(far), clock(whose.getId()), false);
            if (walls) ChakraSpots.draw(buffers.getBuffer(SPOTS_WALL), parts, bends, q, up, seen, coarse(), feeding, ChakraSpots.grow(far), clock(whose.getId()), true);
        }

        private final Vector3f[] corner = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};

        /** Точка части (пиксели) после её сгиба. */
        private Vector3f bent(Vector3f p, int part) {
            BendPart b = (BendPart) (Object) limbs[part];
            return b.chakrajutsu$bendAngle() == 0f && b.chakrajutsu$wrist() == 0f ? p : BendDraw.move(p, b);
        }

        /** Синий отсвет покрова на части тела: у краёв граней ярче, к середине гаснет. */
        private void bodyLight(VertexConsumer vc, int part, float alpha) {
            float[] box = BOX[part];
            float out = part == 0 ? 0.55f : 0.3f;
            for (int ax = 0; ax < 3; ax++) for (int sgn = -1; sgn <= 1; sgn += 2) {
                int u = ax == 0 ? 2 : 0, v = ax == 1 ? 2 : 1; // u — поперёк, v — вдоль
                float[] c = new float[3];
                c[ax] = sgn > 0 ? box[ax + 3] + out : box[ax] - out;
                float u0 = box[u] - out, u1 = box[u + 3] + out;
                // Согнутая часть светится двумя кусками: до сустава и за ним.
                BendPart b = (BendPart) (Object) limbs[part];
                boolean split = v == 1 && b.chakrajutsu$bendAngle() != 0f;
                float v0 = box[v] - out, v1 = box[v + 3] + out, joint = b.chakrajutsu$bendAt();
                for (int k = 0; k < (split ? 16 : 8); k++) {
                    int near = Math.min(k % 8, 7 - k % 8);
                    float from = k < 8 ? v0 : joint + 0.001f, to = split && k < 8 ? joint : v1;
                    for (int i = 0; i < 4; i++) {
                        c[u] = Mth.lerp((k % 8 + (i == 1 || i == 2 ? 1 : 0)) / 8f, u0, u1);
                        c[v] = i < 2 ? from : to;
                        parts[part].transformPosition(bent(corner[i].set(c[0], c[1], c[2]), part).div(16f));
                    }
                    LimbAura.front(vc, corner, parts[part], ax == 0 ? sgn : 0, ax == 1 ? sgn : 0, ax == 2 ? sgn : 0,
                            SpeedLines.argb(alpha * (float) Math.pow(1f - near / 4f, 1.5), ChakraPixels.MID));
                }
            }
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
            float y0 = box[1] - out, y1 = box[4] + out;
            float[] cuts = LimbBend.cuts(bends[part], y0, y1);
            int last = cuts.length - 2;
            for (int k = 0; k <= last; k++) for (int face = 0; face < FACES.length; face++) {
                if (face == TOP && k > 0 || face == BOTTOM && k < last) continue; // внутри сустава граней нет
                for (int corner : FACES[face]) {
                    float y = cuts[(corner & 2) != 0 ? k + 1 : k];
                    at.set((corner & 1) != 0 ? box[3] + out : box[0] - out, y, (corner & 4) != 0 ? box[5] + out : box[2] - out);
                    parts[part].transformPosition(LimbBend.move(at, bends[part]).div(16f));
                    vc.addVertex(at.x, at.y, at.z).setColor(y == y1 ? full : y == y0 ? dim : FastColor.ARGB32.lerp((y - y0) / (y1 - y0), dim, full));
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
            bent(at, part).div(16f);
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