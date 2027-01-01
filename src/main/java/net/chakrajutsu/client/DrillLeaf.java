package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.ControlDrill;
import net.chakrajutsu.network.DrillPayload;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Листик на лбу (упражнение на контроль, jutsu.ControlDrill): виден себе и другим, из текстуры той листвы, что была в руке.
 * Поток ровный — лежит спокойно; слабый — дрожит и сползает; сильный — края рвутся (обрывки — частицы с сервера) и он мелко бьётся.
 * Дерево и воду видно по миру и без листика (сервер: соскальзывание, трещины, брызги). От первого лица листик виден у верхнего края взгляда.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class DrillLeaf {
    private DrillLeaf() {
    }

    static final class Leaf {
        BlockState block;
        int state;
        long since;
        /** Сколько сполз (0…1), плавно. */
        float slid;
    }

    private static final Map<Integer, Leaf> LEAVES = new HashMap<>();

    public static void received(DrillPayload m) {
        if (m.state() == 0) {
            LEAVES.remove(m.entity());
            return;
        }
        Leaf l = LEAVES.computeIfAbsent(m.entity(), k -> new Leaf());
        ResourceLocation id = ResourceLocation.tryParse(m.leaf());
        Block b = id == null ? Blocks.OAK_LEAVES : BuiltInRegistries.BLOCK.get(id);
        l.block = (b == Blocks.AIR ? Blocks.OAK_LEAVES : b).defaultBlockState();
        if (l.state != m.state()) l.since = Util.getMillis();
        l.state = m.state();
    }

    /** У меня на лбу листик (ПКМ на Обезьяне снимает его, что бы ни было в руке). */
    public static boolean mine() {
        var p = Minecraft.getInstance().player;
        return p != null && LEAVES.containsKey(p.getId());
    }

    /** ПКМ на Обезьяне в колесе: листва в руке или листик уже на лбу — начать или снять упражнение. */
    public static boolean wants() {
        var p = Minecraft.getInstance().player;
        return p != null && (mine() || ControlDrill.leafOf(p.getMainHandItem()) != null);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        LEAVES.clear();
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new Layer<>(renderer));
        }
    }

    /** Сдвиг и дрожь листика сейчас: {x, y, поворот, размер}. */
    static float[] pose(Leaf l, float dt) {
        float t = (Util.getMillis() % 100_000L) / 1000f, x = 0f, y = 0f, turn = 0f, size = 1f;
        float want = l.state == ControlDrill.WEAK ? 1f : 0f;
        l.slid += (want - l.slid) * Math.min(1f, dt * (want > l.slid ? 0.6f : 3f));
        if (l.state == ControlDrill.WEAK) {
            x = Mth.sin(t * 31f) * 0.25f;
            turn = Mth.sin(t * 23f) * 9f;
        } else if (l.state == ControlDrill.STRONG) {
            x = Mth.sin(t * 57f) * 0.15f;
            y = Mth.cos(t * 49f) * 0.15f;
            size = 0.88f + 0.06f * Mth.sin(t * 41f);
        }
        y += l.slid * 1.6f; // сползает к бровям
        return new float[] {x, y, turn, size};
    }

    /** Свой рисунок листика (художник, 0.9.1.10): ровный и слабый поток — целый лист, сильный — рваный. Один лист для любой листвы. */
    static final ResourceLocation LEAF_TEX = ChakraJutsuMod.id("textures/misc/drill_leaf.png"),
            LEAF_TORN_TEX = ChakraJutsuMod.id("textures/misc/drill_leaf_torn.png");

    static RenderType type(boolean strong) {
        return RenderType.entityCutoutNoCull(strong ? LEAF_TORN_TEX : LEAF_TEX);
    }

    /** Квадрат листика 4×4 точки модели на лбу (h = 2), без оттенка биома. */
    static void quad(PoseStack ps, VertexConsumer vc, Leaf l, int light, float[] o, boolean strong) {
        quad(ps, vc, l, light, o, strong, -1f);
    }

    /** nz — куда смотрит лицевая сторона (для света): −1 от лица наружу, +1 к камере (от первого лица). */
    static void quad(PoseStack ps, VertexConsumer vc, Leaf l, int light, float[] o, boolean strong, float nz) {
        float h = 2f * o[3];
        ps.pushPose();
        ps.translate(o[0], o[1], 0f);
        ps.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(o[2]));
        PoseStack.Pose pose = ps.last();
        vc.addVertex(pose, -h, -h, 0).setColor(255, 255, 255, 255).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, nz);
        vc.addVertex(pose, -h, h, 0).setColor(255, 255, 255, 255).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, nz);
        vc.addVertex(pose, h, h, 0).setColor(255, 255, 255, 255).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, nz);
        vc.addVertex(pose, h, -h, 0).setColor(255, 255, 255, 255).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, nz);
        ps.popPose();
    }

    // ------------------------------------------------------------------ подсказка новичку (0.9.1.10)

    /** Удачная серия: поток ровный столько, после того как игрок хоть раз тронул R. */
    static final long SERIES_MS = 4000, STEADY_MS = 3000;
    /** После стольких удачных серий подсказка больше не показывается. */
    static final int SERIES_TO_LEARN = 3;
    private static boolean pushed, counted;
    private static long evenSince = -1, lastHint;
    private static String lastKey = "";

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Leaf l = mc.player == null ? null : LEAVES.get(mc.player.getId());
        if (l == null) {
            pushed = counted = false;
            evenSince = -1;
            lastKey = "";
            return;
        }
        if (ClientConfig.drillSeries() >= SERIES_TO_LEARN) return;
        long now = Util.getMillis();
        pushed |= ClientSetup.CHAKRA_INFUSE.isDown();
        if (l.state == ControlDrill.EVEN && pushed) {
            if (evenSince < 0) evenSince = now;
            if (!counted && now - evenSince >= SERIES_MS) {
                counted = true;
                ClientConfig.drillSeries(ClientConfig.drillSeries() + 1);
            }
        } else {
            evenSince = -1;
            counted = false;
        }
        String key = hintKey(l.state, pushed, evenSince < 0 ? 0 : now - evenSince);
        if (key == null) {
            lastKey = "";
            return;
        }
        // Строка над полосой предметов держится ~3 с: обновляем раз в секунду и сразу, когда меняется.
        if (!key.equals(lastKey) || now - lastHint > 1000) {
            lastKey = key;
            lastHint = now;
            mc.player.displayClientMessage(key.equals("hud.chakrajutsu.drill_hint")
                    ? net.minecraft.network.chat.Component.translatable(key, ClientSetup.CHAKRA_INFUSE.getTranslatedKeyMessage())
                    : net.minecraft.network.chat.Component.translatable(key), true);
        }
    }

    /** Какую строку показать: слабо, сильно, общая подсказка, или null — поток уже ровный несколько секунд. */
    static String hintKey(int state, boolean pushed, long evenFor) {
        if (state == ControlDrill.WEAK) return "hud.chakrajutsu.drill_weak";
        if (state == ControlDrill.STRONG) return "hud.chakrajutsu.drill_strong";
        if (pushed && evenFor >= STEADY_MS) return null;
        return "hud.chakrajutsu.drill_hint";
    }

    private static long last = Util.getMillis();

    private static float dt() {
        long now = Util.getMillis();
        float d = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        return d;
    }

    static final class Layer<T extends AbstractClientPlayer, M extends PlayerModel<T>> extends RenderLayer<T, M> {
        Layer(RenderLayerParent<T, M> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buffers, int light, T p, float limbSwing, float limbSwingAmount,
                           float partialTick, float age, float headYaw, float headPitch) {
            Leaf l = LEAVES.get(p.getId());
            if (l == null || p.isInvisible() || FirstPersonBody.drawing) return;
            float[] o = pose(l, p == Minecraft.getInstance().player ? 0f : dt());
            ps.pushPose();
            getParentModel().head.translateAndRotate(ps);
            ps.scale(1f / 16f, 1f / 16f, 1f / 16f);
            ps.translate(0f, -6f, -4.05f); // лоб: над глазами, чуть перед лицом
            // Центр на 6 точек выше шеи, лист ±2: верх вровень с макушкой, низ над глазами (глаза скина — 4–5 точки от макушки).
            quad(ps, buffers.getBuffer(type(l.state == ControlDrill.STRONG)), l, light, o, l.state == ControlDrill.STRONG);
            ps.popPose();
        }
    }

    /** Нижний предел света листа от первого лица (по свету блоков, 0–15). */
    static final int LEAF_MIN_LIGHT = 5;

    /** От первого лица: листик в верхней трети экрана над прицелом, лицом к камере, при любом поле зрения одного размера на экране. */
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
        Leaf l = LEAVES.get(mc.player.getId());
        if (l == null) return;
        float[] o = pose(l, dt());
        Camera cam = event.getCamera();
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        ps.pushPose();
        ps.mulPose(cam.rotation());
        // Камера смотрит вдоль −Z. Половина высоты экрана на расстоянии D — D·tg(fov/2): центр листа на 0,67 от прицела к верхнему краю
        // (середина верхней трети), размер — в долях той же половины, поэтому при любом FOV лист на экране один и тот же.
        float d = 0.3f, tan = (float) Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0), half = d * tan;
        float k = half / 0.21f; // 0.21 — половина высоты при FOV 70
        ps.translate(0f, half * 0.67f - o[1] * 0.012f * k, -d);
        ps.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-12f)); // чуть наклонён, как лист на лбу, но рисунок виден
        ps.scale(0.018f * k, 0.018f * k, 0.018f * k);
        boolean strong = l.state == ControlDrill.STRONG;
        // Свет с места глаз игрока, как у руки, а не FULL_BRIGHT — ночью тёмный лист не светится. Нижний предел 5 по свету блоков:
        // в полной темноте лист ещё различим настолько, чтобы держать поток.
        int at = net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level, net.minecraft.core.BlockPos.containing(mc.player.getEyePosition()));
        int light = LightTexture.pack(Math.max(LEAF_MIN_LIGHT, LightTexture.block(at)), LightTexture.sky(at));
        quad(ps, buffers.getBuffer(type(strong)), l, light, new float[] {o[0], 0f, o[2], o[3]}, strong, 1f);
        ps.popPose();
        buffers.endBatch(type(strong));
    }
}