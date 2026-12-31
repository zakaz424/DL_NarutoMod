package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.network.HandPosePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Анимация рук при складывании печатей — без библиотек.
 * <ul>
 *   <li>От первого лица (RenderHandEvent): обе руки поднимаются к центру экрана; на каждой сложенной печати —
 *       своя поза (расстояние между кистями, высота, наклон ладоней), переход ~0,1 с. При вливании чакры
 *       руки сведены, дрожат, у кистей синие искры. Печать концентрации — сведённые ладони.</li>
 *   <li>От третьего лица и у других игроков (слой модели игрока): руки подняты к груди и сложены,
 *       поза меняется с печатью. Ванильные руки на это время скрываются и рисуются слоем заново.</li>
 * </ul>
 * Ноги и туловище не трогаются: анимация не мешает движению.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class HandAnimation {
    /**
     * Поза на печать: {разведение кистей, высота, глубина, поворот ладоней°, наклон предплечий°}.
     * Индекс 12 — руки подняты, печати ещё нет; 13 — печать концентрации.
     */
    static final float[][] POSES = {
            {0.060f, -0.20f, -0.52f, 20f, 0f},    // Крыса
            {0.050f, -0.25f, -0.50f, -30f, 10f},  // Бык
            {0.025f, -0.18f, -0.50f, 0f, -10f},   // Тигр: ладони вместе, указательные вверх
            {0.070f, -0.27f, -0.54f, 45f, 15f},   // Заяц
            {0.040f, -0.17f, -0.48f, -15f, -15f}, // Дракон
            {0.020f, -0.23f, -0.50f, 70f, 5f},    // Змея: пальцы сцеплены
            {0.050f, -0.15f, -0.52f, -45f, -20f}, // Лошадь
            {0.030f, -0.21f, -0.50f, 10f, 0f},    // Баран
            {0.060f, -0.24f, -0.48f, 60f, 10f},   // Обезьяна
            {0.080f, -0.19f, -0.54f, -60f, -5f},  // Птица
            {0.040f, -0.29f, -0.50f, 90f, 20f},   // Собака: ладонь на кулаке
            {0.050f, -0.26f, -0.52f, -80f, 15f},  // Кабан
            {0.150f, -0.32f, -0.56f, 0f, 0f},     // руки подняты
            {0.030f, -0.20f, -0.50f, 10f, -5f},   // концентрация
            {0.060f, -0.19f, -0.46f, 85f, -10f},  // чакра в руке: одна ладонь ребром перед грудью, пальцы вверх
            {0.200f, 0.16f, -0.50f, 0f, 0f},      // зацеп: рука вверху справа держится за стену
            {0.045f, -0.17f, -0.48f, 0f, -14f},   // Конфронтация: обе кисти перед грудью, чуть врозь, пальцы вверх
            {0.012f, -0.16f, -0.47f, 38f, -8f},   // Крест (теневой клон): кисти скрещены перед грудью, указательные и средние вверх крест-накрест
    };
    private static final int RAISED = 12, CONCENTRATION = 13, HAND_FOCUS = 14, GRAB = 15;
    /** Печать Конфронтации (режим стойки, SealWheel.lastSeal): её номер как у печати, после 12 обычных и особых поз. */
    public static final int CONFRONT = 16;
    /** Режим рук только у клиента: выдувает огонь, рука у рта (BreathAnim). Серверу не шлётся. */
    static final int BREATH = 6;

    /**
     * Поворот кисти в запястье на печать (правая кисть, градусы: {сгиб вверх/вниз, разворот, наклон}; левая — зеркально).
     * Кисть — отдельная кость (Дизайн): предплечье держит позу, кисть складывает печать.
     */
    static final float[][] WRIST = {
            {-20f, 0f, 10f},   // Крыса
            {30f, 20f, 0f},    // Бык
            {-45f, 0f, 0f},    // Тигр: кисти вверх, ладони вместе
            {10f, -30f, 25f},  // Заяц
            {-60f, 15f, -10f}, // Дракон
            {20f, 0f, 45f},    // Змея: сцеплены, кисти поперёк
            {-75f, -20f, 0f},  // Лошадь
            {-50f, 0f, 15f},   // Баран
            {40f, 30f, -15f},  // Обезьяна
            {-30f, 45f, 30f},  // Птица
            {60f, 0f, 0f},     // Собака: ладонь на кулаке
            {80f, -10f, 10f},  // Кабан
            {0f, 0f, 0f},      // руки подняты
            {-40f, 0f, 0f},    // концентрация
            {-65f, 0f, 0f},    // чакра в руке: кисть вверх
            {0f, 0f, 0f},      // зацеп
            {-55f, 0f, 0f},    // Конфронтация: кисти вверх
            {-58f, 12f, -32f}, // Крест: кисти вверх и навстречу друг другу, пальцы перекрещены
    };
    private static final float[] shownWrist = new float[3];

    /** Сгиб запястья в печати чакры в руке (градусы). */
    /**
     * Руки в печати (медитация, концентрация и прочие сложенные печати, кроме печати чакры и зацепа) — ставит их на модели m так же,
     * как их рисует SealArmsLayer, и отдаёт сгиб кисти; null — рук в печати нет. Нужно перчатке Обезьяны: слой ShieldAura может
     * рисоваться раньше слоя печатей, и тогда руки модели ещё висят вдоль тела — чакра оказывалась у бёдер (хозяин 24.12, 0.9.0.10).
     */
    static float[] sealHands(PlayerModel<?> m, AbstractClientPlayer p, float ageInTicks) {
        int[] pose = poseOf(p);
        if (pose[0] == 0 || pose[0] == HandPosePayload.GRAB || pose[0] == HandPosePayload.HAND_FOCUS) return null;
        SealArmsLayer.sealArms(m, p, pose, ageInTicks, oneHand(p));
        return WRIST[RAISED]; // кисть перчатка находит сама: SealHands.toGlove
    }

    static float[] focusWrist() {
        return WRIST[HAND_FOCUS];
    }

    /** Сторона стены, за которую игрок зацепился в воздухе, −1 — нет. */
    static int grabSide(AbstractClientPlayer p) {
        if (p == Minecraft.getInstance().player) return ClientMovement.grabSide();
        return ((ClientState.body(p.getId()) >> net.chakrajutsu.network.BodyStatePayload.GRAB_SHIFT) & 7) - 1;
    }

    /** Текущая (плавно догоняющая) поза от первого лица и момент последнего кадра. */
    private static final float[] shown = POSES[RAISED].clone();
    /** В кадре руки печати (SealHands), а не чакра в руке и не зацеп. */
    private static boolean folded;
    private static float raise; // 0 — руки опущены, 1 — подняты
    private static float sealLow; // 1 — складываются печати: широкий предмет в зубах опущен
    private static float teeth; // 0 — предмет в руке, 1 — в зубах (движение на чакре)
    private static long lastFrame;
    /** В зацепе отвернулся от стены. */
    private static boolean away;

    /**
     * От первого лица руки сейчас экранные (печати, вливание, зацеп лицом к стене), как ванильная рука: закреплены перед камерой.
     * Руки модели тела в это время прячет FirstPersonBody — без двойника (хозяин 23.12, 0.9.0.4).
     */
    static boolean screenArms() {
        int mode = localPose()[0];
        return mode != HandPosePayload.NONE && !(away && mode == HandPosePayload.GRAB);
    }

    /** Свой игрок держит чакру в ладони (руки подняты к кадру). */
    static boolean focusing() {
        return localPose()[0] == HandPosePayload.HAND_FOCUS;
    }

    /** Поза своего игрока: {режим, печать}. */
    static int[] localPose() {
        if (SealWheel.handsShownSelf()) return new int[]{HandPosePayload.SEALING, SealWheel.lastSealSelf()};
        if (SoloSeal.holding()) return new int[]{HandPosePayload.SEALING, SoloSeal.seal()}; // одиночная печать по ЛКМ: держит, пока зажата
        if (ClientMovement.climb() > 0f) return new int[]{HandPosePayload.GRAB, -1}; // выжимается на уступ обеими руками
        if (ClientEvents.infusing() && ClientState.prepared == net.chakrajutsu.jutsu.Jutsu.FIRE_FIREBALL) BreathAnim.infuses();
        if (ClientEvents.infusing()) return new int[]{HandPosePayload.INFUSING, ClientState.prepared == net.chakrajutsu.jutsu.Jutsu.SHADOW_CLONE ? HandPosePayload.CROSS
                : ClientState.prepared == net.chakrajutsu.jutsu.Jutsu.FIRE_FIREBALL ? net.chakrajutsu.jutsu.HandSeal.TIGER.ordinal() : -1}; // Тигр: набирает воздух (BreathAnim)
        if (SealWheel.crossHeld()) return new int[]{HandPosePayload.SEALING, HandPosePayload.CROSS}; // Крест сложен, ждёт впуска
        if (ClientState.concentration) return new int[]{HandPosePayload.CONCENTRATION, -1};
        if (ClientState.handFocusing && !charges(Minecraft.getInstance().player)) return new int[]{HandPosePayload.HAND_FOCUS, -1};
        if (BreathAnim.breathes(Minecraft.getInstance().player)) return new int[]{BREATH, -1};
        if (BreathAnim.waits()) return new int[]{HandPosePayload.INFUSING, net.chakrajutsu.jutsu.HandSeal.TIGER.ordinal()};
        int point = pointSeal();
        if (point >= 0) return new int[]{HandPosePayload.SEALING, point};
        return new int[]{ClientMovement.grabSide() >= 0 ? HandPosePayload.GRAB : HandPosePayload.NONE, -1};
    }

    /**
     * Печать, через которую сейчас заряжается точка (ПКМ по печати в колесе), или -1: пока идёт заряд, она сложена в руках
     * (хозяин 31.12: «когда заряжаешь точку через печать, она должна быть собрана у тебя в руках»). Ударил или попал под удар —
     * руки на это время заняты боем, потом печать складывается снова.
     */
    static int pointSeal() {
        AbstractClientPlayer p = Minecraft.getInstance().player;
        if (p == null || !PointCharge.holding() || p.swinging || DuelAnim.fighting(p.getId())) return -1;
        return PointCharge.seal();
    }

    /**
     * Какой рукой складывает печать в зацепе: 1 — правой, −1 — левой, 0 — обеими (на земле, на стене и на потолке). Ведущей, а если в зацепе
     * отвернулся от стены — той, что свободна: другая держится.
     */
    static int oneHand(AbstractClientPlayer p) {
        int grab = grabSide(p);
        if (grab < 0) return 0; // по стене и потолку идёт — обе руки свободны (хозяин 25.12); одной рукой только в висе
        float turn = grab >= 0 && grab != net.chakrajutsu.chakra.WallState.CEILING ? turned(p) : 0f;
        if (Math.abs(turn) > 0.5f) return turn > 0f ? 1 : -1;
        return p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
    }

    /** Печать руки наполняет оружие: оно остаётся в руке, как обычно, а не в зубах, и ладонь печати не показывает. */
    static boolean charges(AbstractClientPlayer p) {
        boolean focus = p == Minecraft.getInstance().player ? ClientState.handFocusing : ClientState.pose(p.getId())[0] == HandPosePayload.HAND_FOCUS;
        return focus && !net.chakrajutsu.jutsu.HandStrike.weapon(p).isEmpty();
    }

    private static int poseIndex(int mode, int seal) {
        if (mode == HandPosePayload.CONCENTRATION) return CONCENTRATION;
        if (mode == HandPosePayload.HAND_FOCUS) return HAND_FOCUS;
        if (mode == HandPosePayload.GRAB) return GRAB;
        if (mode == BREATH) return SealPose.MOUTH;
        if (mode == HandPosePayload.INFUSING) return seal >= 0 ? seal : 2; // вливание — в последней печати (или Тигр)
        return seal >= 0 ? seal : RAISED;
    }

    // ------------------------------------------------------------------ от первого лица

    private static int frame, decidedFrame = -1;
    private static boolean decided;

    @SubscribeEvent
    public static void onFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        frame++;
    }

    /** Руки на бегу за спиной: ванильной руки нет. Решается раз за кадр, чтобы тело (FirstPersonBody) и ваниль не разошлись: ни двух рук, ни ни одной. */
    static boolean armsBackNow(AbstractClientPlayer player) {
        if (decidedFrame != frame) {
            decidedFrame = frame;
            decided = raise < 0.02f && !KunaiStance.active(player) && !(TeethItem.slot(player).isEmpty() && teeth > 0.05f && !TeethItem.stack(player).isEmpty())
                    && BodyPose.run(player) > 0.5f && !charges(player) && !MoveAnim.hitting() && !player.swinging && !player.isUsingItem();
        }
        return decided;
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null) return;
        int[] pose = localPose();
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        if (event.getHand() == InteractionHand.MAIN_HAND) {
            lastFrame = now;
            // На зацепе отвернулся от стены — держащей руки в кадре нет.
            int grab = grabSide(player);
            away = grab >= 0 && grab != net.chakrajutsu.chakra.WallState.CEILING
                    && Math.abs(grabTurn(player, net.minecraft.core.Direction.from2DDataValue(grab).toYRot())) > GRAB_TURN / 2;
            boolean folds = SealHands.eyes(SealHands.draws(pose[0]) ? poseIndex(pose[0], pose[1]) : SealPose.DOWN, pose[0] == HandPosePayload.INFUSING);
            if (pose[0] != HandPosePayload.NONE) folded = SealHands.draws(pose[0]);
            else if (folded && !folds) raise = 0f; // руки печати уже ушли из кадра: сразу обычная рука
            raise += ((pose[0] != 0 && !(away && pose[0] == HandPosePayload.GRAB) ? 1f : 0f) - raise) * Math.min(1f, dt * 14f);
            sealLow += ((folded ? 1f : 0f) - sealLow) * Math.min(1f, dt * 14f);
            int shape = pose[0] == BREATH ? RAISED : poseIndex(pose[0], pose[1]);
            float[] target = POSES[shape];
            float k = Math.min(1f, dt * 25f); // ~0,1 с на смену позы
            for (int i = 0; i < shown.length; i++) shown[i] += (target[i] - shown[i]) * k;
            float[] wt = WRIST[shape];
            for (int i = 0; i < 3; i++) shownWrist[i] += (wt[i] - shownWrist[i]) * k;
            boolean carried = TeethItem.carries(player);
            teeth += ((carried ? 1f : 0f) - teeth) * Math.min(1f, dt * 14f);
            // Бьёт или пользуется предметом — он в руке сразу.
            if (!carried && (player.swinging || player.isUsingItem() || MoveAnim.hitting())) teeth = 0f;
        }
        if (false && event.getHand() == InteractionHand.MAIN_HAND && charges(player)) { // 0.9.0: заряд виден на самом оружии (KunaiGlow), голубые искры не нужны
            // Чакра течёт в оружие: синие искры вдоль него.
            Vec3 look = player.getViewVector(event.getPartialTick()), right = look.cross(overhead(player)).normalize();
            boolean main = !player.getMainHandItem().isEmpty() == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
            double up = player.getRandom().nextDouble();
            Vec3 at = player.getEyePosition(event.getPartialTick()).add(look.scale(0.8)).add(right.scale((main ? 1 : -1) * (0.5 - 0.1 * up)))
                    .add(right.cross(look).scale(-0.35 + 0.4 * up));
            net.chakrajutsu.effect.Fx.add(player.level(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), at.x, at.y, at.z, 0, 0.01, 0);
        }
        // Свой предмет в зубах виден у нижнего края кадра всегда, чем бы ни были заняты руки.
        boolean bites = !TeethItem.slot(player).isEmpty();
        if (bites && event.getHand() == InteractionHand.MAIN_HAND) {
            TeethItem.renderFirstPerson(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), player, TeethItem.slot(player), 1f, sealLow);
        }
        if (raise < 0.02f) {
            if (KunaiStance.renderFirstPerson(event, player)) return;
            if (!bites && teeth > 0.05f && !TeethItem.stack(player).isEmpty()) {
                event.setCanceled(true);
                if (event.getHand() == InteractionHand.MAIN_HAND) {
                    TeethItem.renderFirstPerson(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), player, TeethItem.stack(player), teeth, sealLow);
                }
                return;
            }
            // Бег ниндзя: руки отведены за спину — ванильной руки (и предмета) в кадре нет; ведущую руку тогда рисует тело от первого лица
            // (FirstPersonBody), чтобы в кадре всегда была ровно одна (хозяин 24.12). Удар и использование предмета видно и на бегу.
            if (armsBackNow(player)) event.setCanceled(true);
            return;
        }
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        float[] p = shown.clone();
        boolean infusing = pose[0] == HandPosePayload.INFUSING;
        if (infusing) {
            // Вливание: кисти сведены и дрожат.
            p[0] = Math.min(p[0], 0.03f);
            float t = now / 1000f;
            p[1] += 0.004f * (float) Math.sin(t * 61) + 0.003f * (float) Math.sin(t * 37);
            p[0] += 0.003f * (float) Math.sin(t * 53);
            if (player.getRandom().nextFloat() < 0.5f) {
                Vec3 eye = player.getEyePosition(event.getPartialTick());
                Vec3 look = player.getViewVector(event.getPartialTick());
                Vec3 at = eye.add(look.scale(0.6)).add(overhead(player).scale(-0.3));
                net.chakrajutsu.effect.Fx.add(player.level(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), at.x + (player.getRandom().nextDouble() - 0.5) * 0.2,
                        at.y, at.z + (player.getRandom().nextDouble() - 0.5) * 0.2, 0, 0.01, 0);
            }
        }
        // Зацеп: обе руки, левая — точное зеркало правой (хозяин 23.12, 0.9.0.4).
        int only = pose[0] == HandPosePayload.GRAB ? 0 : oneHand(player);
        boolean seals = folded && (pose[0] == HandPosePayload.NONE || SealHands.draws(pose[0]));
        if (only == 0 && pose[0] == HandPosePayload.HAND_FOCUS) only = 1;
        if (pose[0] == HandPosePayload.HAND_FOCUS) {
            // Чакра течёт в ладонь: лёгкая дрожь и синие искры у кисти.
            float t = now / 1000f;
            p[1] += 0.002f * (float) Math.sin(t * 47);
            if (false) { // 0.9.0: без частиц — кисть светится сама (HandGlow)
                Vec3 eye = player.getEyePosition(event.getPartialTick());
                Vec3 look = player.getViewVector(event.getPartialTick());
                Vec3 right = look.cross(overhead(player)).normalize();
                Vec3 at = eye.add(look.scale(0.55)).add(right.scale(0.08 * only)).add(overhead(player).scale(-0.18));
                net.chakrajutsu.effect.Fx.add(player.level(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), at.x + (player.getRandom().nextDouble() - 0.5) * 0.1,
                        at.y + (player.getRandom().nextDouble() - 0.5) * 0.1, at.z + (player.getRandom().nextDouble() - 0.5) * 0.1, 0, 0.015, 0);
            }
        }
        float bite = Math.max(teeth, pose[0] != HandPosePayload.GRAB && pose[0] != HandPosePayload.NONE ? raise : 0f);
        if (bite > 0.05f && !bites) {
            TeethItem.renderFirstPerson(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), player, TeethItem.stack(player), bite, sealLow);
        }
        // Пока руки поднимаются, они «выезжают» снизу.
        float lift = (1f - raise) * 0.6f;
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        ResourceLocation skin = player.getSkin().texture();
        boolean sleeves = player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE);
        // В зацепе печать складывает одна рука, а вторая держится за стену.
        boolean holds = pose[0] != HandPosePayload.GRAB && pose[0] != HandPosePayload.NONE && grabSide(player) >= 0 && !away;
        if (seals) {
            PoseStack ps = event.getPoseStack();
            SealHands.renderEyes(ps, event.getMultiBufferSource(), event.getPackedLight(), net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, player.getSkin(), sleeves, only);
            if (ShieldAura.handCharged(player)) for (int side = 1; side >= -1; side -= 2) {
                if (only != 0 && side != only) continue;
                ps.pushPose();
                SealHands.toGloveEyes(ps, side, slim);
                HandGlow.draw(event.getMultiBufferSource().getBuffer(ShieldAura.AURA), ps, side, slim, WRIST[RAISED], player, 0f, true);
                ps.popPose();
            }
        }
        for (int side = 1; side >= -1; side -= 2) {
            boolean grips = holds && side != only;
            if (seals && !grips) continue;
            if (only != 0 && side != only && !grips) continue;
            PoseStack ps = event.getPoseStack();
            ps.pushPose();
            placeArm(ps, side, grips ? POSES[GRAB] : p, lift, slim);
            // Предплечье в кадре, кисть отдельно складывает печать.
            SplitArms.Arm arm = SplitArms.get(side > 0, slim);
            arm.reset(side > 0 ? -5f : 5f, slim ? 2.5f : 2f);
            float rad = (float) (Math.PI / 180);
            float[] wrist = grips ? WRIST[GRAB] : shownWrist;
            arm.wrist(wrist[0] * rad, side * wrist[1] * rad, side * wrist[2] * rad);
            arm.render(ps, event.getMultiBufferSource(), skin, event.getPackedLight(), net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, sleeves);
            // Заряд ладони — на обеих руках в кадре, как перчатка Обезьяны на модели (хозяин 24.12, 0.9.0.10); держащая стену — без.
            if (!grips && ShieldAura.handCharged(player)) {
                arm.forearm().translateAndRotate(ps);
                HandGlow.draw(event.getMultiBufferSource().getBuffer(ShieldAura.AURA), ps, side, slim, wrist, player, 0f, true);
            }
            ps.popPose();
        }
    }

    /**
     * Ставит руку так, чтобы кисть оказалась в точке H перед камерой, а плечо — внизу сбоку экрана.
     * Модель руки: от плеча к кисти по +Y модели (12 пикселей), центр кисти — в pivot + (±1, 10, 0) px.
     */
    static void placeArm(PoseStack ps, int side, float[] p, float lift, boolean slim) {
        Vector3f hand = new Vector3f(side * p[0], p[1] - lift, p[2]);
        Vector3f shoulder = new Vector3f(side * 0.42f, -0.85f - lift, -0.22f + p[4] * 0.004f);
        Vector3f dir = new Vector3f(hand).sub(shoulder).normalize();
        // Внутренняя сторона руки (модельная ±X) смотрит к центру экрана.
        Vector3f inward = new Vector3f(-1, 0, 0);
        inward.sub(new Vector3f(dir).mul(inward.dot(dir))).normalize();
        Vector3f third = new Vector3f(inward).cross(dir);
        Quaternionf q = new Quaternionf().setFromNormalized(new Matrix3f(inward, dir, third));
        q.rotateAxis((float) Math.toRadians(side * p[3]), 0, 1, 0);

        float pivotX = side > 0 ? -5f : 5f, pivotY = slim ? 2.5f : 2f;
        float handX = pivotX + (side > 0 ? -1f : 1f) * (slim ? 0.5f : 1f);
        ps.translate(hand.x, hand.y, hand.z);
        ps.mulPose(q);
        ps.translate(-handX / 16f, -(pivotY + 10f) / 16f, 0f);
    }

    // ------------------------------------------------------------------ от третьего лица

    static int[] poseOf(AbstractClientPlayer player) {
        if (KunaiStance.chargesKunai(player)) return new int[]{HandPosePayload.NONE, -1}; // заряжает кунай — стоит в стойке для броска
        if (player == Minecraft.getInstance().player) return localPose();
        int[] pose = charges(player) ? new int[]{HandPosePayload.NONE, -1} : ClientState.pose(player.getId());
        if (pose[0] == HandPosePayload.NONE && !charges(player) && BreathAnim.breathes(player)) return new int[]{BREATH, -1};
        return pose[0] == HandPosePayload.NONE && grabSide(player) >= 0 ? new int[]{HandPosePayload.GRAB, -1} : pose;
    }

    /**
     * Зацеп: тело вплотную к стене. Хитбокс шире модели, поэтому модель придвигается к стене на столько (блоки);
     * наклон назад (градусы) — лишь чтобы голова не уходила в блок.
     */
    private static final float GRAB_PRESS = 0.17f, GRAB_LEAN = 2.5f;
    /**
     * Взгляд на зацепе ушёл от стены дальше GRAB_AWAY градусов — персонаж отпускает руку с той стороны, куда повернулся, и
     * разворачивает туда корпус на GRAB_TURN; вернул взгляд ближе GRAB_BACK — снова держится обеими. GRAB_SIDE — отступ модели
     * от стены, когда она висит к ней боком: между ними рука.
     */
    private static final float GRAB_AWAY = 90f, GRAB_BACK = 70f, GRAB_TURN = 90f, GRAB_SIDE = 0.3f - net.chakrajutsu.chakra.HangPose.GAP;
    /**
     * Вис на одной руке, «пират на мачте» (хозяин 23.12, 0.9.0.4): на GRAB_AWAY (взгляд вдоль стены) одна рука отпускает и корпус смотрит туда же;
     * дальше, до GRAB_SWAP, всё тело поворачивается вместе с головой; за GRAB_SWAP держащая рука меняется.
     */
    private static final float GRAB_SWAP = 180f, GRAB_SWAP_PAST = 6f;

    private static final class Turn {
        /** Куда повёрнут: 1 — вправо, −1 — влево, 0 — лицом к стене; сколько градусов показано сейчас. */
        float side, shown;
        long at;
        /** Вис на одной руке (HangPose): какая рука держит (как side), где хват по стене, где показан центр тела, время кадра. */
        float hand, g, along;
        long hangAt;
    }

    private static final java.util.Map<Integer, Turn> TURNS = new java.util.HashMap<>();

    /** Поворот корпуса на зацепе в градусах от стены (плюс — вправо), плавный. */
    private static float grabTurn(AbstractClientPlayer p, float wall) {
        Turn t = TURNS.computeIfAbsent(p.getId(), id -> new Turn());
        long now = Util.getMillis();
        if (now - t.at > 400) t.side = t.shown = t.hand = t.along = 0f; // зацепился заново
        float dt = Math.min(0.1f, (now - t.at) / 1000f);
        t.at = now;
        float off = net.minecraft.util.Mth.wrapDegrees(p.getYHeadRot() - wall);
        t.side = net.chakrajutsu.chakra.GrabTurn.side(t.side, off);
        if (t.side != t.hand) {
            // Одна рука взялась — хват над её плечом; на 180° хват берёт другая рука над своим плечом (центр тела не прыгает).
            if (t.hand == 0f) t.g = net.chakrajutsu.chakra.HangPose.start(t.side);
            else if (t.side == -t.hand) t.g = net.chakrajutsu.chakra.HangPose.swap(t.g, t.hand);
            t.hand = t.side;
        }
        boolean climbs = p == Minecraft.getInstance().player && ClientMovement.climb() > 0f;
        float want = climbs ? 0f : net.chakrajutsu.chakra.GrabTurn.body(t.side, off); // корпус вслед за головой от 90° до 180°
        // По кратчайшей дуге: при смене руки на 180° тело не проворачивается через стену.
        t.shown = net.minecraft.util.Mth.wrapDegrees(t.shown + net.minecraft.util.Mth.wrapDegrees(want - t.shown) * Math.min(1f, dt * 12f));
        // Около 180° знак угла не должен перескакивать раньше смены руки: иначе на один кадр держала бы другая рука.
        if (t.side != 0f && t.shown * t.side < -90f) t.shown += 360f * t.side;
        return t.shown;
    }

    /** Поворот корпуса на зацепе, градусы от стены (плюс — вправо). */
    static float shownTurn(AbstractClientPlayer p) {
        Turn t = TURNS.get(p.getId());
        return t == null ? 0f : t.shown;
    }

    /** От центра модели до грани стены на зацепе (блоки): лицом к стене вплотную, на одной руке — HangPose.GAP. */
    private static float gap(float shown) {
        float away = Math.min(1f, Math.abs(shown) / GRAB_TURN);
        return 0.3f - (GRAB_PRESS + (GRAB_SIDE - GRAB_PRESS) * away);
    }

    /** Насколько висит на одной руке (0…1) при показанном повороте. */
    static float oneHanded(float shown) {
        return Math.max(0f, Math.min(1f, (Math.abs(shown) / GRAB_TURN - 0.5f) * 2f));
    }

    /**
     * Вис на одной руке: где тело по схеме HangPose — вдоль стены (блоки, плюс — вправо от взгляда в стену) и вверх. Хитбокс на месте.
     * Хват не уходит за край грани (ствол 1×1): держится за ближайшую точку на ней.
     */
    private static double[] hang(AbstractClientPlayer p, float yaw, float shown) {
        Turn t = TURNS.get(p.getId());
        if (t == null) return new double[2];
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - t.hangAt) / 1000f);
        t.hangAt = now;
        double r = Math.toRadians(yaw);
        net.minecraft.world.phys.Vec3 n = new net.minecraft.world.phys.Vec3(Math.round(-Math.sin(r)), 0, Math.round(Math.cos(r)));
        net.minecraft.world.phys.Vec3 a = new net.minecraft.world.phys.Vec3(Math.round(-Math.cos(r)), 0, Math.round(-Math.sin(r)));
        float g = t.hand == 0f ? 0f : onFace(p, n, a, t.g, gripHeight(p, n, a, t.g));
        float target = t.hand == 0f ? 0f : net.chakrajutsu.chakra.HangPose.centre(g, t.hand, shown);
        t.along += (target - t.along) * Math.min(1f, dt * 12f);
        float side = Math.signum(shown), one = oneHanded(shown);
        float lift = side == 0f ? 0f : one * net.chakrajutsu.chakra.HangPose.lift(gap(shown), side, shown, gripHeight(p, n, a, g));
        return new double[]{t.along, lift};
    }

    /** Высота хвата над ступнями в пикселях модели, когда держится обеими руками за стену side. */
    static float grip(AbstractClientPlayer p, int side) {
        double r = Math.toRadians(net.minecraft.core.Direction.from2DDataValue(side).toYRot());
        net.minecraft.world.phys.Vec3 n = new net.minecraft.world.phys.Vec3(Math.round(-Math.sin(r)), 0, Math.round(Math.cos(r)));
        net.minecraft.world.phys.Vec3 a = new net.minecraft.world.phys.Vec3(Math.round(-Math.cos(r)), 0, Math.round(-Math.sin(r)));
        return gripHeight(p, n, a, 0f) / net.chakrajutsu.chakra.HangPose.PX;
    }

    /** Высота хвата над ступнями: на стене — по схеме; если стена там кончается (уступ), — за её верх. */
    private static float gripHeight(AbstractClientPlayer p, net.minecraft.world.phys.Vec3 n, net.minecraft.world.phys.Vec3 a, float g) {
        float gy = net.chakrajutsu.chakra.HangPose.gripHeight();
        net.minecraft.world.phys.Vec3 at = p.position().add(a.scale(g)).add(n.scale(0.35));
        net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(at.x, p.getY() + gy, at.z);
        for (int i = 0; i < 3; i++, bp = bp.below()) {
            var shape = p.level().getBlockState(bp).getCollisionShape(p.level(), bp);
            if (shape.isEmpty()) continue;
            double top = bp.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) - p.getY();
            return (float) Math.max(1.0, Math.min(gy, top + 0.03));
        }
        return gy;
    }

    /** Хват g, сдвинутый на грань стены (не ближе 0,08 к краю): на стволе 1×1 рука не держится за воздух. */
    private static float onFace(AbstractClientPlayer p, net.minecraft.world.phys.Vec3 n, net.minecraft.world.phys.Vec3 a, float g, float gy) {
        double y = p.getY() + gy - 0.1;
        net.minecraft.world.phys.Vec3 base = p.position().add(n.scale(0.35));
        if (!solidAt(p, base, y)) return g;
        double lo = 0, hi = 0;
        for (int dir = -1; dir <= 1; dir += 2) {
            int last = 0;
            for (int k = 1; k <= 3 && solidAt(p, base.add(a.scale(dir * k)), y); k++) last = k;
            net.minecraft.world.phys.Vec3 c = base.add(a.scale(dir * last));
            net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(c.x, y, c.z);
            boolean xAxis = a.x != 0;
            double s = xAxis ? a.x : a.z, low = xAxis ? bp.getX() : bp.getZ(), own = xAxis ? p.getX() : p.getZ();
            double e1 = (low - own) * s, e2 = (low + 1 - own) * s;
            if (dir < 0) lo = Math.min(e1, e2);
            else hi = Math.max(e1, e2);
        }
        return lo + 0.16 > hi ? (float) ((lo + hi) / 2) : (float) Math.max(lo + 0.08, Math.min(hi - 0.08, g));
    }

    private static boolean solidAt(AbstractClientPlayer p, net.minecraft.world.phys.Vec3 at, double y) {
        net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(at.x, y, at.z);
        return !p.level().getBlockState(bp).getCollisionShape(p.level(), bp).isEmpty();
    }

    /** Доля поворота, показанная в этом кадре (−1…1). */
    private static float turned(AbstractClientPlayer p) {
        Turn t = TURNS.get(p.getId());
        return t == null ? 0f : Math.max(-1f, Math.min(1f, t.shown / GRAB_TURN));
    }

    /** Печать только что кончилась, а стоит он как обычно: руки ещё опускаются. Начал бежать, бить или прыгнул — опускать нечего. */
    private static boolean sinks(AbstractClientPlayer p) {
        return SealHands.leaving(p) && poseOf(p)[0] == HandPosePayload.NONE && BodyPose.run(p) <= 0.02f && !KunaiStance.active(p) && DuelAnim.weight(p) <= 0f
                && MoveAnim.weight(p) <= 0f && ItachiThrow.weight(p) <= 0f && BijuPose.four(p) <= 0f && BodyPose.sit(p) <= 0f && !p.swinging && !p.isUsingItem();
    }

    /** Зацеп: корпус лицом к стене; что вернуть после кадра. */
    private static float savedBody, savedBodyO;
    private static boolean leaned;

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) return;
        PlayerModel<AbstractClientPlayer> m = event.getRenderer().getModel();
        // Лотос: прямые ноги прячем, скрещённые рисует слой.
        if (BodyPose.sit(player) > 0.5f) m.leftLeg.visible = m.rightLeg.visible = m.leftPants.visible = m.rightPants.visible = false;
        int mode = poseOf(player)[0];
        if (mode == HandPosePayload.NONE) {
            // Печать кончилась: руки ещё опускаются, их дорисует слой.
            if (sinks(player)) m.rightArm.visible = m.rightSleeve.visible = m.leftArm.visible = m.leftSleeve.visible = false;
            return;
        }
        int grab = grabSide(player);
        if (grab >= 0 && grab != net.chakrajutsu.chakra.WallState.CEILING && BodyPose.run(player) <= 0.02f) {
            float yaw = net.minecraft.core.Direction.from2DDataValue(grab).toYRot();
            savedBody = player.yBodyRot;
            savedBodyO = player.yBodyRotO;
            float turn = grabTurn(player, yaw), away = Math.min(1f, Math.abs(turn) / GRAB_TURN);
            player.yBodyRot = player.yBodyRotO = yaw + turn;
            double r = Math.toRadians(yaw), press = GRAB_PRESS + (GRAB_SIDE - GRAB_PRESS) * away;
            event.getPoseStack().pushPose();
            event.getPoseStack().translate(-Math.sin(r) * press, 0, Math.cos(r) * press);
            // Вис на одной руке (хозяин 23.12, 0.9.0.7): кисть держит точку G, плечо под ней, тело ходит вокруг (HangPose). Только вид — хитбокс не двигается.
            double[] hang = hang(player, yaw, turn);
            event.getPoseStack().translate(Math.round(-Math.cos(r)) * hang[0], hang[1], Math.round(-Math.sin(r)) * hang[0]);
            event.getPoseStack().mulPose(new Quaternionf().rotateAxis((float) Math.toRadians(GRAB_LEAN * (1f - away)), (float) -Math.cos(r), 0f, (float) -Math.sin(r)));
            leaned = true;
        }
        if (mode == HandPosePayload.GRAB) return;
        // Руки в печати рисует слой: у них свои кисти. Одной рукой — вторая остаётся на модели.
        int only = oneHand(player);
        if (only >= 0) m.rightArm.visible = m.rightSleeve.visible = false;
        if (only <= 0) m.leftArm.visible = m.leftSleeve.visible = false;
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        PlayerModel<AbstractClientPlayer> m = event.getRenderer().getModel();
        m.leftArm.visible = m.rightArm.visible = true;
        m.leftLeg.visible = m.rightLeg.visible = true;
        if (leaned) {
            leaned = false;
            event.getPoseStack().popPose();
            event.getEntity().yBodyRot = savedBody;
            event.getEntity().yBodyRotO = savedBodyO;
        }
    }

    /** Рука у рта при еде на бегу, по игрокам: правая, левая (0…1), время прошлого кадра. */
    private static final java.util.Map<Integer, float[]> EATING = new java.util.HashMap<>();

    /**
     * Руки в беге ниндзя, руки и ноги в зацепе (и пока одна рука складывает печать — её рисует слой). Ставятся на самой модели (PlayerModelMixin), а не в слое: предмет в руке и броня рисуются раньше нашего слоя
     * и берут руку с модели — иначе они остаются там, где рука была бы у ванильного бегуна.
     */
    public static void arms(PlayerModel<?> m, net.minecraft.world.entity.player.Player player) {
        busy[0] = busy[1] = 1f;
        // На стене MoveAnim.begin не зовётся — и руки бега там не вставали никогда (хозяин 25.12: «нету анимации бега»).
        if (!(player instanceof AbstractClientPlayer p) || !MoveAnim.drawing(p) && !BodyPose.wallDrawn(p)) return;
        int[] pose = poseOf(p);
        int mode = pose[0], grab = mode == HandPosePayload.NONE ? -1 : grabSide(p);
        boolean seals = mode != HandPosePayload.NONE && mode != HandPosePayload.GRAB;
        if (grab < 0 && (SealHands.draws(mode) || mode == HandPosePayload.NONE && SealHands.leaving(p))) SealHands.live(m, p);
        if (grab >= 0) {
            float climb = p == Minecraft.getInstance().player ? Math.max(0f, ClientMovement.climb()) : 0f;
            boolean ceiling = grab == net.chakrajutsu.chakra.WallState.CEILING;
            grabArms(m, ceiling, climb, turned(p));
            if (!ceiling) holdBehind(m, shownTurn(p));
            if (!ceiling) grabLegs(m, turned(p)); // под блоком ноги свободно свисают
            m.rightPants.copyFrom(m.rightLeg);
            m.leftPants.copyFrom(m.leftLeg);
        } else if (mode == HandPosePayload.NONE && BodyPose.run(p) > 0.02f && !KunaiStance.active(p)) {
            boolean using = p.isUsingItem(), right = using && (p.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND) == (p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
            net.minecraft.world.item.UseAnim use = using ? p.getUseItem().getUseAnimation() : net.minecraft.world.item.UseAnim.NONE;
            boolean eats = use == net.minecraft.world.item.UseAnim.EAT || use == net.minecraft.world.item.UseAnim.DRINK;
            long now = net.minecraft.Util.getMillis();
            float[] lift = EATING.computeIfAbsent(p.getId(), k -> new float[]{0f, 0f, now % 1_000_000});
            float step = Math.min(1f, Math.max(0f, now % 1_000_000 - lift[2]) / 120f);
            lift[2] = now % 1_000_000;
            lift[0] += ((eats && right ? 1f : 0f) - lift[0]) * step;
            lift[1] += ((eats && !right ? 1f : 0f) - lift[1]) * step;
            // Лук, арбалет, щит, труба: рука (или обе) остаётся в своей позе, назад не уходит.
            boolean both = m.rightArmPose.isTwoHanded() || m.leftArmPose.isTwoHanded(), aims = using && !eats, rightAims = both || aims && right, leftAims = both || aims && !right;
            busy[0] = rightAims ? 1f : lift[0];
            busy[1] = leftAims ? 1f : lift[1];
            runArms(m, BodyPose.run(p), rightAims, leftAims, lift[0], lift[1], (float) Math.sin(now / 45.0));
        } else if (!seals) return;
        if (seals) SealArmsLayer.sealArms(m, p, pose, p.tickCount, oneHand(p));
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
    }

    /** Насколько правая и левая рука модели заняты своим делом (0…1), с последнего вызова arms: такую руку бег (NinjaRun) не отводит назад. */
    static final float[] busy = {1f, 1f};

    /** Бег ниндзя: руки вытянуты назад (~75°) и чуть разведены; переход от ванильной позы. Занятая рука остаётся как есть, жующая — у рта. */
    static void runArms(PlayerModel<?> m, float run, boolean rightBusy, boolean leftBusy, float rightEats, float leftEats, float chew) {
        for (int side = 1; side >= -1; side -= 2) {
            if (side > 0 ? rightBusy : leftBusy) continue;
            ModelPart arm = side > 0 ? m.rightArm : m.leftArm;
            float eat = side > 0 ? rightEats : leftEats;
            toward(arm, run, 1.3f, 0f, 0.18f * side);
            toward(arm, eat, -1.75f + m.head.xRot * 0.8f + 0.05f * chew, -0.62f * side + m.head.yRot * 0.8f, 0f);
        }
    }

    /** Зацеп: руки вцепились в стену над головой; взбирается на уступ — опираются о край и выжимают тело наверх; под блоком — прямо вверх. */
    static void grabArms(PlayerModel<?> m, boolean ceiling, float climb, float turn) {
        if (ceiling) {
            toward(m.rightArm, 1f, -3.1f, 0f, 0.08f);
            toward(m.leftArm, 1f, -3.1f, 0f, -0.08f);
            return;
        }
        float x = -2.95f + 2.45f * climb;
        // Отвернулся от стены: ближняя к ней рука держится и тянется вбок, дальняя отпущена и висит.
        float right = Math.max(0f, turn), left = Math.max(0f, -turn);
        toward(m.rightArm, 1f, x, -0.12f, 0.12f);
        toward(m.rightArm, right, 0.1f, 0f, 0.15f);
        toward(m.rightArm, left, m.rightArm.xRot, m.rightArm.yRot, -0.35f);
        toward(m.leftArm, 1f, x, 0.12f, -0.12f);
        toward(m.leftArm, left, 0.1f, 0f, -0.15f);
        toward(m.leftArm, right, m.leftArm.xRot, m.leftArm.yRot, 0.35f);
    }

    /**
     * Вис на одной руке: держащая рука прямая от плеча до хвата и кончается в нём, тыльная сторона кисти к стене — кисть не крутится,
     * сколько бы ни поворачивалось тело (HangPose). Пока рука только отпускает, поза переходит плавно (по кватерниону, без рывков углов).
     */
    static void holdBehind(PlayerModel<?> m, float shown) {
        float one = oneHanded(shown);
        if (one <= 0f) return;
        float side = Math.signum(shown);
        ModelPart arm = side > 0 ? m.leftArm : m.rightArm;
        float[] to = net.chakrajutsu.chakra.HangPose.arm(gap(shown), side, shown);
        Quaternionf q = new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).slerp(new Quaternionf().rotationZYX(to[2], to[1], to[0]), one);
        org.joml.Matrix3f r = new org.joml.Matrix3f().set(q);
        float[] e = net.chakrajutsu.chakra.HangPose.euler(new double[]{r.m00, r.m01, r.m02}, new double[]{r.m10, r.m11, r.m12}, new double[]{r.m20, r.m21, r.m22});
        arm.xRot = e[0];
        arm.yRot = e[1];
        arm.zRot = e[2];
    }

    /** Зацеп за стену: ноги прижаты к ней. */
    static void grabLegs(PlayerModel<?> m, float turn) {
        toward(m.rightLeg, 1f, 0.02f, 0.1f, 0.2f - 0.08f * Math.max(0f, -turn));
        toward(m.leftLeg, 1f, 0.1f, -0.1f, -0.07f - 0.05f * Math.max(0f, turn));
    }

    private static void toward(ModelPart part, float w, float x, float y, float z) {
        part.xRot += (x - part.xRot) * w;
        part.yRot += (y - part.yRot) * w;
        part.zRot += (z - part.zRot) * w;
    }

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new SealArmsLayer(renderer));
        }
    }

    static final class SealArmsLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        SealArmsLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                           float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            int[] pose = poseOf(player);
            if (player.isInvisible()) return;
            PlayerModel<AbstractClientPlayer> m = getParentModel();
            if (BodyPose.sit(player) > 0.5f) {
                SplitLegs.render(ps, buffers, player.getSkin().texture(), light, LivingEntityRenderer.getOverlayCoords(player, 0f),
                        player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.LEFT_PANTS_LEG));
            }
            TeethItem.renderOnHead(ps, buffers, light, player, TeethItem.mouth(player), m);
            if (ItachiThrow.weight(player) > 0f) {
                ItachiThrow.render(ps, buffers, light, player, m);
                return;
            }
            if (pose[0] == 0 && KunaiStance.active(player)) {
                KunaiStance.render(ps, buffers, light, player, m);
                return;
            }
            if (sinks(player) && !FirstPersonBody.drawing) {
                float[][] was = new float[2][];
                for (int i = 0; i < 2; i++) was[i] = keep(i == 0 ? m.rightArm : m.leftArm);
                SealHands.place(m, player, SealPose.DOWN, 0, false);
                SealHands.render(ps, buffers, light, LivingEntityRenderer.getOverlayCoords(player, 0f), player.getSkin(),
                        player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE), player, 0);
                for (int i = 0; i < 2; i++) restore(i == 0 ? m.rightArm : m.leftArm, was[i]); // предмет и броня — уже на обычной руке
                return;
            }
            if (pose[0] == 0 || pose[0] == HandPosePayload.GRAB) return; // бег и зацеп ставит arms: их рисует сама модель
            if (FirstPersonBody.drawing) return; // от первого лица руки печатей экранные (onRenderHand)
            renderSeal(ps, buffers, light, player.getSkin(), player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE),
                    LivingEntityRenderer.getOverlayCoords(player, 0f), m, player, pose, ageInTicks, oneHand(player));
        }

        /** Руки складывают печать pose {режим, печать} — у игрока и у его двойников; only — одна рука (1 — правая, −1 — левая), 0 — обе. */
        static void renderSeal(PoseStack ps, MultiBufferSource buffers, int light, PlayerSkin look, boolean sleeves, int overlay,
                               PlayerModel<?> m, net.minecraft.world.entity.LivingEntity who, int[] pose, float ageInTicks, int only) {
            sealArms(m, who, pose, ageInTicks, only);
            if (pose[0] == HandPosePayload.HAND_FOCUS) {
                int side = only < 0 ? -1 : 1;
                renderSplit(ps, buffers, light, look, sleeves, overlay, m, side > 0 ? WRIST[HAND_FOCUS] : WRIST[RAISED], side > 0 ? WRIST[RAISED] : WRIST[HAND_FOCUS], only);
                return;
            }
            SealHands.render(ps, buffers, light, overlay, look, sleeves, who, only);
        }

        /** Плечи в печати: рисует их слой, но ставятся они и на самой модели — по ней идут рукава брони. */
        static void sealArms(PlayerModel<?> m, net.minecraft.world.entity.LivingEntity who, int[] pose, float ageInTicks, int only) {
            if (pose[0] == HandPosePayload.HAND_FOCUS) {
                // Печать чакры в руке: рука поднята перед грудью ладонью ребром, вторая — как обычно.
                int side = only < 0 ? -1 : 1;
                set(side > 0 ? m.rightArm : m.leftArm, -1.45f + m.head.xRot * 0.3f + 0.02f * (float) Math.sin(ageInTicks * 2.1f), -0.42f * side, 0.05f * side);
                return;
            }
            SealHands.place(m, who, poseIndex(pose[0], pose[1]), only, pose[0] == HandPosePayload.INFUSING);
        }

        /** Руки с отдельными кистями: предплечья в позе модели, кисти повёрнуты в запястье на печать. */
        private static void renderSplit(PoseStack ps, MultiBufferSource buffers, int light, PlayerSkin look, boolean sleeves, int overlay,
                                        PlayerModel<?> m, float[] right, float[] left, int only) {
            boolean slim = look.model() == PlayerSkin.Model.SLIM;
            ResourceLocation skin = look.texture();
            float rad = (float) (Math.PI / 180);
            for (int side : new int[]{1, -1}) {
                if (only != 0 && side != only) continue;
                SplitArms.Arm arm = SplitArms.get(side > 0, slim);
                arm.pose(side > 0 ? m.rightArm : m.leftArm);
                float[] wrist = side > 0 ? right : left;
                arm.wrist(wrist[0] * rad, side * wrist[1] * rad, side * wrist[2] * rad);
                arm.render(ps, buffers, skin, light, overlay, sleeves);
            }
        }


        private static float[] keep(ModelPart p) {
            BendPart b = (BendPart) (Object) p;
            return new float[]{p.x, p.y, p.z, p.xRot, p.yRot, p.zRot, b.chakrajutsu$bendAngle(), b.chakrajutsu$bendAt(), b.chakrajutsu$over(), b.chakrajutsu$wrist(), b.chakrajutsu$wristAt()};
        }

        private static void restore(ModelPart p, float[] v) {
            p.setPos(v[0], v[1], v[2]);
            p.setRotation(v[3], v[4], v[5]);
            ((BendPart) (Object) p).chakrajutsu$cubes(v[6], v[7], v[8], v[9], v[10]);
        }

        private static void set(ModelPart part, float x, float y, float z) {
            part.xRot = x;
            part.yRot = y;
            part.zRot = z;
        }
    }

    private HandAnimation() {}

    /** Где у него «над головой»: на стене и потолке — от них. */
    private static Vec3 overhead(net.minecraft.world.entity.player.Player p) {
        return net.chakrajutsu.chakra.WallState.turn(new Vec3(0, 1, 0), net.chakrajutsu.chakra.WallState.side(p));
    }
}
