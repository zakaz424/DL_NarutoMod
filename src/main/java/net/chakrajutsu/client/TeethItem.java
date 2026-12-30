package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.chakrajutsu.item.KunaiItem;
import net.chakrajutsu.network.HandPosePayload;

/**
 * Предмет в зубах: пока обе руки (или ведущая) заняты печатью, предмет из руки зажат во рту, а руки свободны. Так же в
 * движении на чакре: бег, прыжки, рывки, отскоки, стена, зацеп. Бьёт, копает или пользуется предметом — он снова в руке. Оружие, в которое
 * течёт чакра (HandAnimation.charges), в зубы не берёт. Только картинка — в инвентаре предмет остаётся в руке. Если в зубах уже
 * лежит предмет из слота (item.Teeth), виден он, а предмет из руки остаётся в руке. Блоки в зубы не берут: их сервер бросает перед игроком.
 */
public final class TeethItem {
    /** Заняты ли руки печатью (зацеп за стену — не печать). */
    static boolean busy(AbstractClientPlayer p) {
        int mode = HandAnimation.poseOf(p)[0];
        return mode != HandPosePayload.NONE && mode != HandPosePayload.GRAB;
    }

    /**
     * Взял в зубы — там и держит: пока движение продолжается, предмет не перекладывается туда-обратно, а без движения висит в зубах
     * ещё 15 секунд (KEEP_MS) и только потом возвращается в руку. Ударил, копнул, использовал — сразу в руке, и HAND_MS после этого тоже.
     */
    private static final long KEEP_MS = 15_000, HAND_MS = 400;

    /** До какого времени (мс) предмет остаётся в зубах и до какого — в руке, по игрокам. */
    private static final Map<Integer, long[]> UNTIL = new HashMap<>();

    /** Движется на чакре, руки ничем не заняты: предмет в зубах. */
    static boolean carries(AbstractClientPlayer p) {
        ItemStack s = stack(p);
        if (s.isEmpty() || !slot(p).isEmpty() || s.getItem() instanceof BlockItem b && b.getBlock().defaultBlockState().blocksMotion()) return false;
        long now = Util.getMillis();
        long[] until = UNTIL.computeIfAbsent(p.getId(), k -> new long[2]);
        if (KunaiStance.active(p) || HandAnimation.charges(p)) { // достал оружие в руку — из зубов
            until[0] = 0;
            return false;
        }
        if (p.swinging || p.isUsingItem() || p == Minecraft.getInstance().player && MoveAnim.hitting()) {
            until[0] = 0;
            until[1] = now + HAND_MS;
        } else if (moves(p)) {
            until[0] = now + KEEP_MS;
        }
        return now >= until[1] && now < until[0];
    }

    private static boolean moves(AbstractClientPlayer p) {
        if (BodyPose.run(p) > 0.3f || HandAnimation.grabSide(p) >= 0 || BodyPose.onWall(p)) return true;
        return switch (MoveAnim.moveOf(p)) {
            case MoveAnim.JUMP, MoveAnim.DASH, MoveAnim.HOP, MoveAnim.FLIP, MoveAnim.KICK, MoveAnim.DIVE,
                    MoveAnim.PUSH, MoveAnim.PUSH + 1, MoveAnim.PUSH + 2, MoveAnim.PUSH + 3, MoveAnim.PUSH + 4 -> true;
            default -> false;
        };
    }

    static void reset() {
        UNTIL.clear();
        SLOTS.clear();
    }

    /** Слот «в зубах» игроков — с сервера. */
    private static final Map<Integer, ItemStack> SLOTS = new HashMap<>();

    public static void setSlot(int entity, ItemStack s) {
        if (s.isEmpty()) SLOTS.remove(entity);
        else SLOTS.put(entity, s);
    }

    static ItemStack slot(net.minecraft.world.entity.Entity e) {
        return e == null ? ItemStack.EMPTY : SLOTS.getOrDefault(e.getId(), ItemStack.EMPTY);
    }

    /** Что сейчас видно во рту: предмет из слота, а если там пусто — из занятой руки. */
    static ItemStack mouth(AbstractClientPlayer p) {
        ItemStack s = slot(p);
        return !s.isEmpty() ? s : inTeeth(p) ? stack(p) : ItemStack.EMPTY;
    }

    static boolean inTeeth(AbstractClientPlayer p) {
        if (busy(p)) { // складывал печати — после них предмет так и остаётся в зубах
            long[] until = UNTIL.computeIfAbsent(p.getId(), k -> new long[2]);
            until[0] = Util.getMillis() + KEEP_MS;
            return true;
        }
        return carries(p);
    }

    /** Предмет не рисуется в руке: он в зубах (или руки за спиной в зацепе/печати). */
    public static boolean hideInHand(net.minecraft.world.entity.LivingEntity e) {
        return e instanceof AbstractClientPlayer p && inTeeth(p);
    }

    static ItemStack stack(AbstractClientPlayer p) {
        return p.getMainHandItem().isEmpty() ? p.getOffhandItem() : p.getMainHandItem();
    }

    /** Размер предмета в зубах от третьего и от первого лица. */
    private static final float SIZE = 0.55f, SIZE_FIRST = 0.34f;

    /**
     * Где у оружия и инструмента рукоять: сколько пикселей от середины рисунка вдоль него, к нижнему левому углу; NaN — предмет без
     * рукояти, его держат за середину.
     */
    private static float grip(ItemStack s) {
        var item = s.getItem();
        if (item instanceof KunaiItem) return 3.5f;
        if (item instanceof SwordItem) return 7f;
        if (item instanceof TridentItem) return 5f;
        return item instanceof TieredItem || item instanceof MaceItem ? 6f : Float.NaN;
    }

    /** Предмет лежит вдоль оси X, клинок — в сторону −X; сдвигает его так, чтобы у рта была рукоять. */
    private static void hold(PoseStack ps, ItemStack s) {
        float grip = grip(s);
        if (Float.isNaN(grip)) return;
        ps.translate(-grip / 16f, 0f, 0f);
    }

    /** Сенбон в зубах — одна тонкая игла из уголка рта, как зубочистка: вправо, вниз и вперёд. */
    private static final net.minecraft.resources.ResourceLocation NEEDLE = net.chakrajutsu.ChakraJutsuMod.id("textures/item/kunai_skin_senbon.png");
    private static final int SENBON = net.chakrajutsu.item.KunaiLook.SKINS.indexOf("senbon");

    private static boolean senbon(ItemStack s) {
        return net.chakrajutsu.item.KunaiLook.skinnable(s) && net.chakrajutsu.item.KunaiLook.skin(s) == SENBON;
    }

    /** Куски иглы: где начинается (доля длины), полутолщина в пикселях, какой пиксель рисунка (от нижнего угла по диагонали). */
    private static final float[][] PARTS = {{0f, .1f, 3f}, {.14f, .13f, 7f}, {.5f, .12f, 8f}, {.74f, .095f, 11f}, {.9f, .055f, 13f}, {1f}};

    /** Игла от точки (x, y, z) в сторону (dx, dy, dz), всё в пикселях; толщина умножается на thick. */
    private static void needle(PoseStack ps, MultiBufferSource buffers, int light, float x, float y, float z, float dx, float dy, float dz, float len, float thick) {
        ps.pushPose();
        ps.translate(x / 16f, y / 16f, z / 16f);
        ps.mulPose(new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0f, 1f, 0f), new org.joml.Vector3f(dx, dy, dz).normalize()));
        ps.scale(1f / 16f, 1f / 16f, 1f / 16f);
        var c = buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(NEEDLE));
        for (int i = 0; i < PARTS.length - 1; i++) {
            float a = PARTS[i][0] * len, b = PARTS[i + 1][0] * len, w = PARTS[i][1] * thick, u = (PARTS[i][2] + .5f) / 16f, v = 1f - u;
            for (int q = 0; q < 4; q++) {
                float nx = q == 0 ? 1f : q == 2 ? -1f : 0f, nz = q == 1 ? 1f : q == 3 ? -1f : 0f;
                side(ps.last(), c, light, u, v, nx, 0f, nz, new float[] {nx * w - nz * w, a, nz * w + nx * w, nx * w - nz * w, b, nz * w + nx * w, nx * w + nz * w, b, nz * w - nx * w, nx * w + nz * w, a, nz * w - nx * w});
            }
            side(ps.last(), c, light, u, v, 0f, -1f, 0f, new float[] {-w, a, -w, w, a, -w, w, a, w, -w, a, w});
            side(ps.last(), c, light, u, v, 0f, 1f, 0f, new float[] {-w, b, w, w, b, w, w, b, -w, -w, b, -w});
        }
        ps.popPose();
    }

    private static void side(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer c, int light, float u, float v, float nx, float ny, float nz, float[] p) {
        for (int i = 0; i < 12; i += 3) {
            c.addVertex(pose, p[i], p[i + 1], p[i + 2]).setColor(-1).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        }
    }

    /** От третьего лица: поперёк рта, рукоятью в зубах, клинком наружу. */
    static void renderOnHead(PoseStack ps, MultiBufferSource buffers, int light, net.minecraft.world.entity.LivingEntity p, ItemStack s, PlayerModel<?> m) {
        if (s.isEmpty()) return;
        ps.pushPose();
        m.head.translateAndRotate(ps);
        if (senbon(s)) {
            needle(ps, buffers, light, -.95f, -1.6f, -3.75f, -.74f, .5f, -.62f, 5.2f, 1f);
            ps.popPose();
            return;
        }
        ps.translate(0f, -1.7f / 16f, -4.7f / 16f);
        ps.scale(SIZE, -SIZE, -SIZE);
        hold(ps, s);
        ps.mulPose(Axis.ZP.rotationDegrees(45f)); // рисунок предмета идёт по диагонали — кладём горизонтально
        Minecraft.getInstance().gameRenderer.itemInHandRenderer.renderItem(p, s, ItemDisplayContext.FIXED, false, ps, buffers, light);
        ps.popPose();
    }

    /** От первого лица: у нижнего края кадра, переносится из руки ко рту вместе с подъёмом рук (raise 0…1). low 0…1 — складываются печати: широкий предмет (книга, блок) опущен, чтобы не закрывать кисти. */
    static void renderFirstPerson(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer p, ItemStack s, float raise, float low) {
        if (s.isEmpty()) return;
        float t = Math.min(1f, raise);
        ps.pushPose();
        if (senbon(s)) { // из-под нижнего края кадра торчит вправо; из руки поднимается ко рту
            needle(ps, buffers, light, .3f + 6f * (1f - t), -4f - 4f * (1f - t), -5.7f, .9f, .12f, -.42f, 3f, .8f);
            ps.popPose();
            return;
        }
        ps.translate(0.42f * (1f - t), -0.5f + 0.31f * t - (Float.isNaN(grip(s)) ? 0.1f * low : 0f), -0.45f + 0.09f * t);
        // Во рту на него смотрят сверху: лежит почти плашмя под самым лицом, а не стоит картинкой к экрану.
        ps.mulPose(Axis.XP.rotationDegrees(-25f - 50f * t));
        ps.scale(SIZE_FIRST, SIZE_FIRST, SIZE_FIRST);
        hold(ps, s);
        ps.mulPose(Axis.ZP.rotationDegrees(45f * t));
        Minecraft.getInstance().gameRenderer.itemInHandRenderer.renderItem(p, s, ItemDisplayContext.FIXED, false, ps, buffers, light);
        ps.popPose();
    }

    private TeethItem() {}
}
