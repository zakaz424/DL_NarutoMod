package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.network.FlickerBehindPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Мерцание за спину со стороны — глазами остальных и своими от третьего лица (камера едет следом, FlickerCam): это не телепорт. Фигура рвётся на вертикальные штрихи и уносится вверх, мгновение её нет
 * нигде, потом она падает сверху уже за противником. Штрихи — столбцы в пиксель шириной из скина (и брони) самого игрока,
 * вытянутые по вертикали. Пока это идёт, настоящая модель не рисуется (FlickerHideMixin). Ударил или получил удар — виден сразу.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class FlickerSmear {
    /** Тиков: уносится вверх, нет нигде, падает. */
    static final float RISE = 3f, GONE = 4f, DROP = 3f;
    /** С какой высоты падает (блоков). */
    private static final float FALL = 1.75f;
    private static final float PX = 0.9375f / 16f;
    private static final int WIND = 0xEAF4FF, WINDS = 7;

    private static final class Smear {
        final Vec3 from;
        final float yaw;
        final long seed;
        /** Прошло тиков. Свой счёт: время мира клиенту поправляет сервер, и оно может шагнуть назад. Первый тик — ещё до показа. */
        int age = -1;

        Smear(Vec3 from, float yaw, long seed) {
            this.from = from;
            this.yaw = yaw;
            this.seed = seed;
        }
    }

    private static final Map<Integer, Smear> ACTIVE = new HashMap<>();

    /**
     * Части фигуры, как их видит смотрящий: {левый край, низ, ширина, высота в пикселях; u, v спереди; u, v сзади; то же для верхнего слоя скина}.
     * Порядок: голова, туловище, руки (смотрящему слева и справа), ноги. Сзади левое и правое меняются местами.
     */
    private static final int[][] FRONT = {{-4, 24, 8, 8, 8, 8, 40, 8}, {-4, 12, 8, 12, 20, 20, 20, 36}, {-8, 12, 4, 12, 44, 20, 44, 36}, {4, 12, 4, 12, 36, 52, 52, 52},
            {-4, 0, 4, 12, 4, 20, 4, 36}, {0, 0, 4, 12, 20, 52, 4, 52}},
            BACK = {{-4, 24, 8, 8, 24, 8, 56, 8}, {-4, 12, 8, 12, 32, 20, 32, 36}, {-8, 12, 4, 12, 44, 52, 60, 52}, {4, 12, 4, 12, 52, 20, 52, 36},
            {-4, 0, 4, 12, 28, 52, 12, 52}, {0, 0, 4, 12, 12, 20, 12, 36}};
    /** Те же части на текстуре брони 64×32: u, v спереди и u сзади. */
    private static final int[][] ARMOR = {{8, 8, 24}, {20, 20, 32}, {44, 20, 52}, {44, 20, 52}, {4, 20, 12}, {4, 20, 12}};

    public static void start(FlickerBehindPayload m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(m.entityId()) instanceof AbstractClientPlayer p)) return;
        Vec3 from = new Vec3(m.x(), m.y(), m.z()), to = new Vec3(m.toX(), m.toY(), m.toZ());
        if (p == mc.player) {
            if (mc.options.getCameraType().isFirstPerson() || p.isInvisible()) { // из своих глаз — дым, как при любом мерцании
                puff(p, ParticleTypes.CLOUD, from.add(0, 1, 0), 14, 0.3, 0.6, 0.03);
                puff(p, ParticleTypes.POOF, from.add(0, 0.8, 0), 8, 0.25, 0.5, 0.02);
                puff(p, ParticleTypes.POOF, to.add(0, 1, 0), 12, 0.3, 0.5, 0.02);
                puff(p, ParticleTypes.CLOUD, to.add(0, 0.5, 0), 8, 0.3, 0.3, 0.02);
                mc.level.playLocalSound(to.x, to.y + 1, to.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.6f, false);
                return;
            }
            FlickerCam.start(mc.player, to);
        }
        if (p.isInvisible() || p.isSpectator()) return;
        ACTIVE.put(p.getId(), new Smear(from, m.yaw(), p.getRandom().nextLong()));
        for (int i = 0; i < 6; i++) { // пыль тянется вверх вслед за ним
            mc.level.addParticle(i % 2 == 0 ? ParticleTypes.CLOUD : ParticleTypes.POOF, from.x + spread(p, 0.35), from.y + 0.1 + i * 0.12, from.z + spread(p, 0.35), 0, 0.12 + 0.05 * i, 0);
        }
    }

    private static void puff(Entity e, net.minecraft.core.particles.ParticleOptions type, Vec3 at, int n, double wide, double tall, double speed) {
        var r = e.getRandom();
        for (int i = 0; i < n; i++) {
            e.level().addParticle(type, at.x + r.nextGaussian() * wide, at.y + r.nextGaussian() * tall, at.z + r.nextGaussian() * wide,
                    r.nextGaussian() * speed, r.nextGaussian() * speed, r.nextGaussian() * speed);
        }
    }

    /** Ударил или получил удар уже после того, как исчез. Прежние замах и боль (в драке они есть почти всегда) показ не обрывают. */
    static boolean struck(int age, boolean swinging, int swingTime, int hurtTime, int hurtDuration) {
        return age > RISE && (swinging && Math.max(0, swingTime) < age || hurtTime > 0 && hurtDuration - hurtTime < age);
    }

    private static double spread(Entity e, double most) {
        return (e.getRandom().nextDouble() * 2 - 1) * most;
    }

    /** Сейчас рисуются только штрихи (или ничего): саму модель, тень и имя — не рисовать. */
    public static boolean hides(Entity e) {
        return !ACTIVE.isEmpty() && ACTIVE.containsKey(e.getId());
    }

    static void reset() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (ACTIVE.isEmpty()) return;
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }
        if (mc.isPaused()) return;
        ACTIVE.entrySet().removeIf(e -> {
            int t = ++e.getValue().age;
            if (!(mc.level.getEntity(e.getKey()) instanceof AbstractClientPlayer p)) return true;
            if (t == (int) (RISE + GONE)) mc.level.playLocalSound(p.getX(), p.getY() + 1, p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.5f, 1.6f, false);
            if (t < RISE + GONE + DROP && !struck(t, p.swinging, p.swingTime, p.hurtTime, p.hurtDuration)) return false;
            for (int i = 0; i < 8; i++) { // мягко встал: немного пыли у ступней
                double a = i * Math.PI / 4;
                mc.level.addParticle(ParticleTypes.POOF, p.getX() + Math.cos(a) * 0.3, p.getY() + 0.05, p.getZ() + Math.sin(a) * 0.3, Math.cos(a) * 0.05, 0.01, Math.sin(a) * 0.05);
            }
            return true;
        });
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty() || mc.level == null) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        ACTIVE.forEach((id, s) -> {
            if (!(mc.level.getEntity(id) instanceof AbstractClientPlayer p) || p == mc.player && !event.getCamera().isDetached()) return;
            float t = Math.max(0f, s.age + pt);
            boolean up = t < RISE;
            if (!up && t < RISE + GONE) return;
            float k = Mth.clamp(up ? t / RISE : 1f - (t - RISE - GONE) / DROP, 0f, 1f);
            Vec3 at = up ? s.from : p.getPosition(pt);
            Vec3 to = cam.subtract(at);
            float face = (float) Mth.atan2(to.x, to.z);
            // Смотрящий видит лицо или спину — смотря куда повёрнут.
            double yaw = Math.toRadians(up ? s.yaw : p.getYRot());
            boolean front = -Math.sin(yaw) * to.x + Math.cos(yaw) * to.z >= 0;
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            ps.mulPose(com.mojang.math.Axis.YP.rotation(face));
            draw(p, ps, buffers, k, up, front, s.seed, LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.add(0, 1, 0))));
            ps.popPose();
        });
        buffers.endBatch();
    }

    private static void draw(AbstractClientPlayer p, PoseStack ps, MultiBufferSource buffers, float k, boolean up, boolean front, long seed, int light) {
        PlayerSkin skin = p.getSkin();
        boolean slim = skin.model() == PlayerSkin.Model.SLIM;
        figure(ps, buffers.getBuffer(RenderType.entityTranslucent(skin.texture())), k, up, front, slim, seed, light);
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.CHEST, EquipmentSlot.HEAD}) {
            if (!(p.getItemBySlot(slot).getItem() instanceof ArmorItem armor) || armor.getEquipmentSlot() != slot) continue;
            for (var layer : armor.getMaterial().value().layers()) {
                ResourceLocation texture = layer.texture(slot == EquipmentSlot.LEGS);
                armor(ps, buffers.getBuffer(RenderType.entityTranslucent(texture)), k, up, front, slot, seed, light);
            }
        }
        wind(ps, buffers.getBuffer(ShieldAura.TYPE), k, up, seed);
    }

    /** Фигура из столбцов. k: 0 — целая, 1 — вся ушла вверх; up — уносится (иначе падает с высоты). */
    static void figure(PoseStack ps, VertexConsumer vc, float k, boolean up, boolean front, boolean slim, long seed, int light) {
        int[][] parts = front ? FRONT : BACK;
        for (int layer = 0; layer < 2; layer++) {
            for (int i = 0; i < parts.length; i++) {
                int[] q = parts[i];
                int cut = slim && (i == 2 || i == 3) ? 1 : 0, u = q[4 + layer * 2], v = q[5 + layer * 2];
                // У тонких рук 3 пикселя: столбцы прижаты к туловищу, а изнанка на развёртке на пиксель левее там, где рука правая.
                if (cut == 1 && !front) u -= 1;
                for (int c = 0; c < q[2] - cut; c++) {
                    strip(ps, vc, q[0] + c + (i == 2 ? cut : 0), q[1], q[3], (u + c) / 64f, v / 64f, 1 / 64f, q[3] / 64f, 0.01f * layer, k, up, seed, light);
                }
            }
        }
    }

    private static void armor(PoseStack ps, VertexConsumer vc, float k, boolean up, boolean front, EquipmentSlot slot, long seed, int light) {
        int from = slot == EquipmentSlot.HEAD ? 0 : slot == EquipmentSlot.CHEST ? 1 : slot == EquipmentSlot.LEGS ? 1 : 4, to = slot == EquipmentSlot.HEAD ? 0 : slot == EquipmentSlot.CHEST ? 3 : 5;
        for (int i = from; i <= to; i++) {
            if (slot == EquipmentSlot.LEGS && (i == 2 || i == 3)) continue;
            int[] q = FRONT[i], a = ARMOR[i];
            for (int c = 0; c < q[2]; c++) strip(ps, vc, q[0] + c, q[1], q[3], ((front ? a[0] : a[2]) + c) / 64f, a[1] / 32f, 1 / 64f, q[3] / 32f, slot == EquipmentSlot.LEGS ? 0.02f : 0.03f, k, up, seed, light);
        }
    }

    /** Насколько столбец x вырывается вперёд остальных 0…1: соседние пиксели — вместе и порознь, чтобы штрихи были разной толщины. */
    private static float lead(int x, long seed) {
        return (new Random(seed * 31 + Math.floorDiv(x, 2) * 7919L).nextInt(1000) * 0.7f + new Random(seed * 17 + x * 104729L).nextInt(1000) * 0.3f) / 1000f;
    }

    /** Высота точки столбца: h — где она у целой фигуры (блоков). */
    private static float lift(float h, float k, float lead, boolean up) {
        float s = k * k;
        return up ? h * (1f + s * (0.5f + 1.3f * lead)) + s * (0.4f + 2.4f * lead) : h * (1f + k * (0.2f + 0.7f * lead)) + FALL * k + 0.5f * k * lead;
    }

    private static void strip(PoseStack ps, VertexConsumer vc, int x, int low, int tall, float u, float v, float du, float dv, float near, float k, boolean up, long seed, int light) {
        float lead = lead(x, seed), alpha = Mth.clamp((1f - k) * 1.5f - 0.35f * k * lead, 0f, 1f);
        if (alpha <= 0.02f) return;
        float half = PX * 0.5f * (1f - 0.6f * k), mid = (x + 0.5f) * PX;
        float y0 = lift(low * PX, k, lead, up), y1 = lift((low + tall) * PX, k, lead, up);
        // Хвост штриха прозрачнее: снизу, когда уносится, сверху — когда падает.
        float bottom = alpha * (up ? 1f - 0.7f * k * (1f - low / 32f) : 1f), top = alpha * (up ? 1f : 1f - 0.7f * k * (low + tall) / 32f);
        var pose = ps.last();
        vertex(vc, pose, mid - half, y0, near, u, v + dv, bottom, light);
        vertex(vc, pose, mid + half, y0, near, u + du, v + dv, bottom, light);
        vertex(vc, pose, mid + half, y1, near, u + du, v, top, light);
        vertex(vc, pose, mid - half, y1, near, u, v, top, light);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, float alpha, int light) {
        org.joml.Vector3f at = pose.pose().transformPosition(new org.joml.Vector3f(x, y, z)), n = pose.transformNormal(0, 1, 0, new org.joml.Vector3f());
        vc.addVertex(at.x, at.y, at.z, SpeedLines.argb(alpha, 0xFFFFFF), u, v, OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
    }

    /** Несколько тонких светлых росчерков вдоль пути. */
    static void wind(PoseStack ps, VertexConsumer vc, float k, boolean up, long seed) {
        Random r = new Random(seed);
        var pose = ps.last().pose();
        for (int i = 0; i < WINDS; i++) {
            float x = (r.nextFloat() - 0.5f) * 1.1f, from = r.nextFloat() * 1.2f, len = 0.8f + r.nextFloat() * 1.4f, half = 0.008f + r.nextFloat() * 0.012f;
            float y0 = from + (up ? 3.2f : FALL) * k, y1 = y0 + len * (0.3f + k), alpha = 0.55f * Mth.sin(Mth.PI * Mth.clamp(k, 0.02f, 0.98f));
            int tail = SpeedLines.argb(up ? 0f : alpha, WIND), head = SpeedLines.argb(up ? alpha : 0f, WIND);
            vc.addVertex(pose, x - half, y0, 0.05f).setColor(tail);
            vc.addVertex(pose, x + half, y0, 0.05f).setColor(tail);
            vc.addVertex(pose, x + half, y1, 0.05f).setColor(head);
            vc.addVertex(pose, x - half, y1, 0.05f).setColor(head);
        }
    }

    private FlickerSmear() {}
}