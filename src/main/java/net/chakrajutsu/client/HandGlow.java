package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.chakrajutsu.ChakraJutsuMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import org.joml.Matrix4f;

/**
 * Чакра в руке — перчатка из пикселей вокруг кисти (LimbAura, утверждена хозяином 23.12): форма и акцент — от стихии точки Обезьяны. На модели
 * (Расенган и Чидори в руке сменяют её, HandJutsuFx) её зовёт ShieldAura, на поднятых в печати руках — HandAnimation, на ванильной руке от первого лица — здесь.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class HandGlow {
    private HandGlow() {}

    /**
     * Перчатка на руке. ps — в пространстве руки модели (плечо в начале, y к пальцам); wrist — сгиб кисти в градусах (null — рука прямая);
     * hit — удар 0…1; near — от первого лица.
     */
    static void draw(VertexConsumer vc, PoseStack ps, int side, boolean slim, float[] wrist, AbstractClientPlayer whose, float hit, boolean near) {
        int shroud = ClientState.legacyKeys ? 0 : ClientState.shroud(whose.getId()), v = shroud >> 6 & 7;
        // Яркость: покров Быка — его сила; иначе мастерство покрова руки (хозяин 24.12): от 0,6 у Генина до 1 у Бога.
        float s = Math.max(v > 0 ? (1 + (shroud >> 22 & 3)) / 4f : 0f, 0.6f + 0.4f * ShieldAura.shroudGlow(whose));
        float x = -side * (slim ? 0.5f : 1f), half = slim ? 1.5f : 2f;
        Matrix4f m = new Matrix4f(ps.last().pose());
        double t = ShieldAura.clock(whose.getId());
        if (wrist == null) {
            if (HandJutsuFx.draw(vc, m, x, 10, half, side, whose, near, t) || !ShieldAura.gloved(whose)) return;
            LimbAura.hand(vc, m, x, 10, half, 7, Math.max(0, v - 1), s, Mth.sin(hit * Mth.PI), near, t);
            return;
        }
        // Кисть — отдельная часть, крепится в запястье (SplitArms).
        m.translate(x / 16f, 6f / 16f, 0f).rotateZYX(side * wrist[2] * Mth.DEG_TO_RAD, side * wrist[1] * Mth.DEG_TO_RAD, wrist[0] * Mth.DEG_TO_RAD);
        if (HandJutsuFx.draw(vc, m, 0, 4, half, side, whose, near, t) || !ShieldAura.gloved(whose)) return;
        LimbAura.hand(vc, m, 0, 4, half, 4, Math.max(0, v - 1), s, 0, near, t);
    }

    /** Ванильная рука в кадре: пустая рука с чакрой. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onArm(RenderArmEvent event) {
        AbstractClientPlayer p = event.getPlayer();
        if (p != Minecraft.getInstance().player || !ShieldAura.handCharged(p)) return;
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        int side = event.getArm() == HumanoidArm.RIGHT ? 1 : -1;
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        // Как ставит руку PlayerRenderer.renderHand: плечо в шарнире модели, наклон 0,1.
        ps.translate(-side * 5f / 16f, (slim ? 2.5f : 2f) / 16f, 0f);
        ps.mulPose(com.mojang.math.Axis.ZP.rotation(side * 0.1f));
        draw(event.getMultiBufferSource().getBuffer(ShieldAura.AURA), ps, side, slim, null, p, p.getAttackAnim(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true)), true);
        ps.popPose();
    }
}
