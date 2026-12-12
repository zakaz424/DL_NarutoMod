package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.network.HandPosePayload;

/**
 * Предмет в зубах: пока обе руки (или ведущая) заняты печатью, предмет из руки зажат во рту, а руки свободны.
 * Только картинка — в инвентаре предмет остаётся в руке. Блоки в зубы не берут: их сервер бросает перед игроком.
 */
public final class TeethItem {
    /** Заняты ли руки печатью (зацеп за стену — не печать). */
    static boolean busy(AbstractClientPlayer p) {
        int mode = HandAnimation.poseOf(p)[0];
        return mode != HandPosePayload.NONE && mode != HandPosePayload.GRAB;
    }

    /** Предмет не рисуется в руке: он в зубах (или руки за спиной в зацепе/печати). */
    public static boolean hideInHand(net.minecraft.world.entity.LivingEntity e) {
        return e instanceof AbstractClientPlayer p && busy(p);
    }

    private static ItemStack stack(AbstractClientPlayer p) {
        return p.getMainHandItem().isEmpty() ? p.getOffhandItem() : p.getMainHandItem();
    }

    /** От третьего лица: поперёк рта, рукоятью вбок. */
    static void renderOnHead(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer p, PlayerModel<AbstractClientPlayer> m) {
        ItemStack s = stack(p);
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