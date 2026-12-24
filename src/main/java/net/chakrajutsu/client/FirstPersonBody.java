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
    private static final float BACK = 0.3f, RUN_BACK = 0.25f, CROUCH_BACK = 0.3f, SPIN_BACK = 0.65f;
    /** Тело крутится (плавно 0…1): в сальто и вращении рывков плечи и ноги проходят через камеру (хозяин 23.12, 0.9.0.8) — отодвигаем дальше. */
    private static float spin;
    /** Присед (плавно 0…1): модель наклоняется вперёд, и плечи лезли в кадр (хозяин 23.12, 0.9.0.3) — отодвигаем тело дальше назад. */
    private static float crouch;
    /** Идёт отрисовка своего тела от первого лица: ShieldAura не рисует покров у головы (он был бы прямо в камере). */
    static boolean drawing;
    /** Когда тело от первого лица рисовалось в последний раз: тогда руки в печатях и на зацепе — его, а не отдельные (HandAnimation). */
    private static long drawnAt;

    /** Своё тело от первого лица сейчас рисуется. */
    static boolean active() {
        return net.minecraft.Util.getMillis() - drawnAt < 150;
    }
    /** Во второй руке что-то есть (на время отрисовки предметы сняты): эту руку тоже рисует ваниль. */
    private static boolean offHeld;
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
        // 0.9.0.1 (хозяин: «камера ведёт себя нестабильно, при беге тела видно больше»): сдвиг привязан к взгляду, а не к повороту тела —
        // тело на бегу отстаёт от взгляда и плавало под камерой. В беге модель наклоняется вперёд (BodyPose) — отодвигаем дальше на столько же.
        Vector3f want = new Vector3f(look).fma(-look.dot(up), up);
        if (want.lengthSquared() > 0.04f) facing.set(want.normalize()); // взгляд почти вдоль «верха» — оставляем прежнее направление
        Vector3f back = new Vector3f(facing).fma(-facing.dot(up), up);
        crouch += ((p.isCrouching() || p.input != null && p.input.shiftKeyDown ? 1f : 0f) - crouch) * 0.3f;
        float spinning = MoveAnim.spinning(p);
        spin = spinning > spin ? spinning : spin + (spinning - spin) * 0.15f; // уходит назад сразу, возвращается плавно
        if (back.lengthSquared() > 1.0E-4f) back.normalize(-(BACK + RUN_BACK * BodyPose.run(p) + CROUCH_BACK * crouch + SPIN_BACK * spin));
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(at.x - cam.x + back.x, at.y - cam.y + back.y, at.z - cam.z + back.z);

        // Шлем и предметы в руках убираем только на время этой отрисовки — сразу же возвращаем.
        var inv = p.getInventory();
        ItemStack helmet = inv.armor.get(3), main = inv.items.get(inv.selected), off = inv.offhand.get(0);
        var buffers = mc.renderBuffers().bufferSource();
        // Стрелы и жала в себе от первого лица закрывают обзор (хозяин 24.12, 0.9.0.10): на время своего тела их нет; в 3-м лице и у других — есть.
        int arrows = p.getArrowCount(), stingers = p.getStingerCount();
        try {
            drawing = true;
            p.setArrowCount(0);
            p.setStingerCount(0);
            inv.armor.set(3, ItemStack.EMPTY);
            inv.items.set(inv.selected, ItemStack.EMPTY);
            offHeld = !off.isEmpty();
            inv.offhand.set(0, ItemStack.EMPTY);

            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.getEyePosition(partial)));
            renderer.render(p, p.getViewYRot(partial), partial, ps, buffers, light);
            buffers.endBatch();
            drawnAt = net.minecraft.Util.getMillis();
        } finally {
            drawing = false;
            p.setArrowCount(arrows);
            p.setStingerCount(stingers);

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
        // Печати и вис лицом к стене: руки экранные, как ванильная (HandAnimation.onRenderHand); обе руки модели прячем (хозяин 23.12, 0.9.0.4).
        if (HandAnimation.screenArms()) {
            model.rightArm.visible = model.leftArm.visible = model.rightSleeve.visible = model.leftSleeve.visible = false;
            return;
        }
        // Ведущая рука от первого лица — только ванильная (хозяин, 0.9.0.1: «дублируется правая рука … ведущая без дубля: правая, если основная правая,
        // и левая, если левая»). Вторую руку модели оставляем: её ваниль без предмета не рисует.
        boolean right = event.getEntity().getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        // На бегу с руками за спиной ванильной руки нет (HandAnimation.armsBackNow) — тогда ведущая рука модели остаётся видна (хозяин 24.12).
        if (!HandAnimation.armsBackNow((net.minecraft.client.player.AbstractClientPlayer) event.getEntity())) {
            (right ? model.rightArm : model.leftArm).visible = false;
            (right ? model.rightSleeve : model.leftSleeve).visible = false;
        }
        if (!offHeld) { // во второй руке предмет — её рисует ваниль, модельную прячем тоже
        } else {
            (right ? model.leftArm : model.rightArm).visible = false;
            (right ? model.leftSleeve : model.rightSleeve).visible = false;
        }
    }
}