package net.chakrajutsu.client;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Покров хвостатого на игроке: какая стадия — знает BijuCloak, здесь поза, скорость и свет места, а рисунок — BijuShapes. Двойники носят покров хозяина. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class BijuFx {
    private static final float FAR = 24f, GONE = 96f;

    /** Корка и кости: непрозрачны и пишут глубину, иначе руки просвечивали бы сквозь тело. */
    private static final RenderType SOLID = RenderType.create("chakrajutsu_biju", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 15,
            false, false, RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setCullState(RenderStateShard.NO_CULL).createCompositeState(false));

    private BijuFx() {}

    /** На игроке покров: синяя чакра тела под ним не рисуется. */
    static boolean on(AbstractClientPlayer p) {
        return p != null && BijuCloak.stage(p) > 0;
    }

    /** Лицо закрыто: глаз додзюцу не видно. */
    static boolean hidesFace(AbstractClientPlayer p) {
        int stage = p == null ? 0 : BijuCloak.stage(p);
        return stage >= 4 && stage < 9;
    }

    /** Бег и поза каждого, сглаженные: 0 — бежит, 1 — чакра облегает тело, 2 — когда считали. */
    private static final Map<LivingEntity, float[]> MOVES = new WeakHashMap<>();

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new Layer<>(renderer, p -> p));
        }
    }

    /** Свет места 0…1: ночью и в пещере кости темнее. */
    private static double sun(int light, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        float sky = LightTexture.sky(light) / 15f * (level == null ? 1f : level.getSkyDarken(partial));
        return Mth.clamp(0.3f + 0.7f * Math.max(sky, LightTexture.block(light) / 15f), 0f, 1f);
    }

    static final class Layer<T extends LivingEntity, M extends PlayerModel<T>> extends RenderLayer<T, M> {
        private final Function<T, AbstractClientPlayer> owner;

        Layer(RenderLayerParent<T, M> parent, Function<T, AbstractClientPlayer> owner) {
            super(parent);
            this.owner = owner;
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buffers, int light, T p, float limbSwing, float limbSwingAmount,
                           float partialTick, float age, float headYaw, float headPitch) {
            // В инвентаре (плоская проекция) покрова нет: вершины считаются в мире, от камеры.
            if (p.isInvisible() || p.isSpectator() || RenderSystem.getProjectionMatrix().m33() != 0f) return;
            AbstractClientPlayer whose = owner.apply(p);
            int stage = whose == null ? 0 : BijuCloak.stage(whose);
            if (stage <= 0 || whose != Minecraft.getInstance().player && MistClient.drowned(p)) return;
            M m = getParentModel();
            ModelPart[] model = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
            Matrix4f[] parts = new Matrix4f[6];
            boolean[] shown = new boolean[6];
            for (int i = 0; i < 6; i++) {
                ps.pushPose();
                model[i].translateAndRotate(ps);
                parts[i] = new Matrix4f(ps.last().pose());
                ps.popPose();
                shown[i] = model[i].visible;
            }
            float far = parts[1].getTranslation(new Vector3f()).length();
            if (far > GONE) return;
            boolean armor = false;
            for (EquipmentSlot slot : EquipmentSlot.values()) armor |= slot.isArmor() && !p.getItemBySlot(slot).isEmpty();
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), at = p.getPosition(partialTick);
            float yaw = Mth.rotLerp(partialTick, p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD;
            Matrix3f view = new Matrix3f(RenderSystem.getModelViewMatrix()).transpose(); // оси камеры: вправо, вверх, к камере
            BijuShapes.Body body = new BijuShapes.Body(parts, whose.getSkin().model() == PlayerSkin.Model.SLIM, armor,
                    view.transform(new Vector3f(1, 0, 0)).normalize(), view.transform(new Vector3f(0, 1, 0)).normalize(), view.transform(new Vector3f(0, 0, 1)).normalize(),
                    new Vector3f((float) (at.x - cam.x), (float) (at.y - cam.y), (float) (at.z - cam.z)), new Vector3f(-Mth.sin(yaw), 0, Mth.cos(yaw)), sun(light, partialTick), shown);
            double t = ShieldAura.clock(whose.getId());
            // Сначала общий буфер, потом свой постоянный: наоборот первый успел бы закрыться.
            var solid = buffers.getBuffer(SOLID);
            var glow = buffers.getBuffer(ShieldAura.AURA);
            if (FirstPersonBody.drawing) { // от первого лица — только на самом теле, иначе покров закроет весь экран
                BijuShapes.own(solid, glow, body, stage, 1, t);
                return;
            }
            float[] v = MOVES.computeIfAbsent(p, k -> new float[3]);
            float now = (float) (net.minecraft.Util.getMillis() % 3_600_000L) / 1000f, step = Mth.clamp(now - v[2], 0f, 0.25f);
            double speed = Math.hypot(p.getX() - p.xo, p.getZ() - p.zo);
            // Ось тела: у стоящего смотрит вниз; на четвереньках, вплавь и в полёте — нет.
            float down = parts[1].transformDirection(new Vector3f(0, 1, 0)).normalize().y;
            float run = (float) Mth.clamp((speed - 0.22) / 0.06, 0, 1), close = run > 0.5f || down > -0.75f ? 1f : 0f;
            v[0] += (run - v[0]) * Math.min(1f, step * 7f);
            v[1] = Mth.clamp(v[1] + Mth.clamp(close - v[1], -step * 5f, step * 5f), 0f, 1f);
            v[2] = now;
            BijuShapes.draw(solid, glow, body, stage, 1, v[0], v[1], EyeGlow.kindOf(whose.getId()) == 0, far > FAR, t);
        }
    }

    /** Ванильная рука в кадре. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onArm(RenderArmEvent event) {
        AbstractClientPlayer p = event.getPlayer();
        int stage = p == Minecraft.getInstance().player ? BijuCloak.stage(p) : 0;
        if (stage <= 0) return;
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        int side = event.getArm() == HumanoidArm.RIGHT ? 1 : -1, part = side > 0 ? BijuShapes.RIGHT_ARM : BijuShapes.LEFT_ARM;
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        // Как ставит руку PlayerRenderer.renderHand: плечо в шарнире модели, наклон 0,1.
        ps.translate(-side * 5f / 16f, (slim ? 2.5f : 2f) / 16f, 0f);
        ps.mulPose(com.mojang.math.Axis.ZP.rotation(side * 0.1f));
        Matrix4f[] parts = new Matrix4f[6];
        java.util.Arrays.fill(parts, new Matrix4f(ps.last().pose()));
        ps.popPose();
        boolean[] shown = new boolean[6];
        shown[part] = true;
        Vector3f none = new Vector3f(0, 0, 1);
        BijuShapes.Body body = new BijuShapes.Body(parts, slim, false, none, none, none, none, none, sun(event.getPackedLight(), 1f), shown);
        var solid = event.getMultiBufferSource().getBuffer(SOLID);
        BijuShapes.own(solid, event.getMultiBufferSource().getBuffer(ShieldAura.AURA), body, stage, 1, ShieldAura.clock(p.getId()));
    }
}
