package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

/**
 * Своё тело от первого лица (хозяин 23.12: «по телу ориентироваться, где твои ноги … лучше, чтобы тело было видно всегда»).
 * Опустил взгляд — видишь туловище и ноги; на стене и потолке они стоят на поверхности (поворот модели — BodyPose). Модель та же, что видят
 * другие: наши анимации, броня, покровы, обе руки. Без головы, шлема и глаз; предметы в руках рисует обычный вид от первого лица,
 * чтобы они не двоились. Тело чуть отодвинуто назад от камеры, чтобы камера не оказывалась внутри туловища. Лёжа, в слайде, кувырке,
 * плавании и полёте на элитрах не рисуется. Если стоит мод, который делает то же (First-person Model, Real Camera), уступаем ему.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class FirstPersonBody {
    /** На сколько тело отодвинуто назад от камеры, в блоках. */
    private static final float BACK = 0.3f;
    /** Идёт отрисовка своего тела от первого лица: ShieldAura не рисует покров у головы (он был бы прямо в камере). */
    static boolean drawing;
    private static Boolean otherMod;
    /** Куда обращено тело (плавно): от него — сдвиг назад. */
    private static final Vector3f facing = new Vector3f(0, 0, 1);

    private FirstPersonBody() {}

    private static boolean otherMod() {
        if (otherMod == null) otherMod = ModList.get().isLoaded("firstperson") || ModList.get().isLoaded("firstpersonmod") || ModList.get().isLoaded("realcamera");
        return otherMod;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || !ClientConfig.Switch.FIRST_PERSON_BODY.on() || otherMod()) return;
        if (!mc.options.getCameraType().isFirstPerson() || event.getCamera().isDetached() || event.getCamera().getEntity() != p) return;
        if (p.isInvisible() || p.isSpectator() || p.isSleeping() || p.isFallFlying() || p.isAutoSpinAttack() || p.isPassenger()) return;
        if (p.getPose() != Pose.STANDING && p.getPose() != Pose.CROUCHING) return; // слайд, кувырок, плавание, лёжа
        // В медитации (печать концентрации, лотос) тело не рисуем: иначе двоится. ClientState.meditation — это опыт медитации, не «сижу сейчас»:
        // из-за него тело не рисовалось вовсе у всех, кто хоть раз медитировал (хозяин 23.12: «первое лицо не включается»).
        if (ClientState.concentration || Lotus.active() || Lotus.sitting(p)) return;
        EntityRenderer<? super LocalPlayer> r = mc.getEntityRenderDispatcher().getRenderer(p);
        if (!(r instanceof PlayerRenderer renderer)) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        Vec3 at = p.getPosition(partial);
        // Назад от взгляда — поперёк «верха» тела (на стене верх — от стены), чтобы при взгляде вниз было видно ступни, а не нутро.
        // Берётся из направления тела и меняется плавно; взгляд ровно вниз (вдоль «верха») его не трогает — тело не прыгает в камеру.
        Vector3f up = BodyPose.selfUp(), look = event.getCamera().getLookVector();
        Vector3f want = BodyPose.upright() ? new Vector3f(-net.minecraft.util.Mth.sin(p.yBodyRot * net.minecraft.util.Mth.DEG_TO_RAD), 0f,
                net.minecraft.util.Mth.cos(p.yBodyRot * net.minecraft.util.Mth.DEG_TO_RAD)) : new Vector3f(look).fma(-look.dot(up), up);
        if (want.lengthSquared() > 0.09f) {
            want.normalize();
            facing.lerp(want, 0.25f);
            if (facing.lengthSquared() < 1.0E-4f) facing.set(want);
        }
        Vector3f back = new Vector3f(facing).fma(-facing.dot(up), up);
        if (back.lengthSquared() > 1.0E-4f) back.normalize(-BACK);
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(at.x - cam.x + back.x, at.y - cam.y + back.y, at.z - cam.z + back.z);

        // Шлем и предметы в руках убираем только на время этой отрисовки — сразу же возвращаем.
        var inv = p.getInventory();
        ItemStack helmet = inv.armor.get(3), main = inv.items.get(inv.selected), off = inv.offhand.get(0);
        var buffers = mc.renderBuffers().bufferSource();
        try {
            drawing = true;
            inv.armor.set(3, ItemStack.EMPTY);
            inv.items.set(inv.selected, ItemStack.EMPTY);
            inv.offhand.set(0, ItemStack.EMPTY);

            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.getEyePosition(partial)));
            renderer.render(p, p.getViewYRot(partial), partial, ps, buffers, light);
            buffers.endBatch();
        } finally {
            drawing = false;

            inv.armor.set(3, helmet);
            inv.items.set(inv.selected, main);
            inv.offhand.set(0, off);
            ps.popPose();
        }
    }

    /** Видимость частей модель выставляет сама перед событием (setModelProperties): прячем голову и руки уже в нём. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onPre(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre event) {
        if (!drawing || event.getEntity() != Minecraft.getInstance().player) return;
        var model = event.getRenderer().getModel();
        model.head.visible = model.hat.visible = false;
    }
}