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
import net.chakrajutsu.network.HandPosePayload;

/**
 * Предмет в зубах: пока обе руки (или ведущая) заняты печатью, предмет из руки зажат во рту, а руки свободны. Так же в
 * движении на чакре: бег, прыжки, рывки, отскоки, стена, зацеп. Бьёт, копает или пользуется предметом — он снова в руке.
 * Только картинка — в инвентаре предмет остаётся в руке. Блоки в зубы не берут: их сервер бросает перед игроком.
 */
public final class TeethItem {
    /** Заняты ли руки печатью (зацеп за стену — не печать). */
    static boolean busy(AbstractClientPlayer p) {
        int mode = HandAnimation.poseOf(p)[0];
        return mode != HandPosePayload.NONE && mode != HandPosePayload.GRAB;
    }

    /** Движение кончилось — предмет ещё столько в зубах; после удара столько же в руке (мс). */
    private static final long KEEP_MS = 250, HAND_MS = 400;

    /** До какого времени (мс) предмет остаётся в зубах и до какого — в руке, по игрокам. */
    private static final Map<Integer, long[]> UNTIL = new HashMap<>();

    /** Движется на чакре, руки ничем не заняты: предмет в зубах. */
    static boolean carries(AbstractClientPlayer p) {
        ItemStack s = stack(p);
        if (s.isEmpty() || s.getItem() instanceof BlockItem b && b.getBlock().defaultBlockState().blocksMotion()) return false;
        long now = Util.getMillis();
        long[] until = UNTIL.computeIfAbsent(p.getId(), k -> new long[2]);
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
    }

    static boolean inTeeth(AbstractClientPlayer p) {
        return busy(p) || carries(p);
    }

    /** Предмет не рисуется в руке: он в зубах (или руки за спиной в зацепе/печати). */
    public static boolean hideInHand(net.minecraft.world.entity.LivingEntity e) {
        return e instanceof AbstractClientPlayer p && inTeeth(p);
    }

    static ItemStack stack(AbstractClientPlayer p) {
        return p.getMainHandItem().isEmpty() ? p.getOffhandItem() : p.getMainHandItem();
    }

    /** От третьего лица: поперёк рта, рукоятью вбок. */
    static void renderOnHead(PoseStack ps, MultiBufferSource buffers, int light, net.minecraft.world.entity.LivingEntity p, ItemStack s, PlayerModel<?> m) {
        if (s.isEmpty()) return;
        ps.pushPose();
        m.head.translateAndRotate(ps);
        ps.translate(0f, -1.7f / 16f, -4.7f / 16f);
        ps.scale(0.55f, -0.55f, -0.55f);
        ps.mulPose(Axis.ZP.rotationDegrees(45f)); // рисунок предмета идёт по диагонали — кладём горизонтально
        Minecraft.getInstance().gameRenderer.itemInHandRenderer.renderItem(p, s, ItemDisplayContext.FIXED, false, ps, buffers, light);
        ps.popPose();
    }

    /** От первого лица: у нижнего края кадра, переносится из руки ко рту вместе с подъёмом рук (raise 0…1). */
    static void renderFirstPerson(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer p, float raise) {
        ItemStack s = stack(p);
        if (s.isEmpty()) return;
        float t = Math.min(1f, raise);
        ps.pushPose();
        ps.translate(0.42f * (1f - t), -0.5f + 0.3f * t, -0.45f + 0.03f * t);
        ps.mulPose(Axis.XP.rotationDegrees(-25f));
        ps.mulPose(Axis.ZP.rotationDegrees(45f * t));
        ps.scale(0.34f, 0.34f, 0.34f);
        Minecraft.getInstance().gameRenderer.itemInHandRenderer.renderItem(p, s, ItemDisplayContext.FIXED, false, ps, buffers, light);
        ps.popPose();
    }

    private TeethItem() {}
}