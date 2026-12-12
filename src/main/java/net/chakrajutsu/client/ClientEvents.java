package net.chakrajutsu.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.network.ChakraInfusePayload;
import net.chakrajutsu.network.DispelPayload;
import net.chakrajutsu.network.HandPosePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Клавиши мода. Колесо печатей — слой интерфейса (не экран), поэтому всё движение работает как обычно.
 * Пока колесо открыто: камера стоит (мышь водит курсор колеса), ЛКМ/ПКМ/колёсико/цифры хотбара не срабатывают.
 * ПКМ в колесе закрывает его и складывает печать концентрации — она держится, пока зажата ПКМ.
 * ЛКМ в колесе закрывает его и складывает печать концентрации чакры в руке — пока зажата ЛКМ, чакра течёт в руку.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    /** Кнопка вливания сейчас зажата (отправлено на сервер). */
    static boolean infusing;
    private static int sentPose = -1;

    @SubscribeEvent
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Rhythm.onClientTickPre(mc);
        if (mc.player == null || !SealWheel.active()) return;
        // Цифры 1…= в колесе — печати, а не слоты хотбара.
        for (KeyMapping k : mc.options.keyHotbarSlots) {
            while (k.consumeClick()) { }
        }
        while (mc.options.keyAttack.consumeClick()) {
            // ЛКМ: колесо закрывается, ведущая рука складывает печать концентрации чакры в руке.
            if (!ClientState.concentration && !ClientState.handFocusing) {
                SealWheel.finish();
                ClientState.handFocusing = true;
                break;
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            infusing = false;
            Lotus.stop();
            ClientState.concentration = false;
            ClientState.handFocusing = false;
            SealWheel.cancel();
            return;
        }

        Lotus.tick(mc);
        if (mc.player.getForcedPose() != (ClientState.faint ? net.minecraft.world.entity.Pose.SWIMMING : null)) {
            mc.player.setForcedPose(ClientState.faint ? net.minecraft.world.entity.Pose.SWIMMING : null);
        }
        if (ClientState.faint && !Lotus.active()) {
            // Обморок: печати рассыпаются, руки не слушаются.
            SealWheel.cancel();
            ClientState.concentration = false;
            ClientState.handFocusing = false;
        }
        while (ClientSetup.SEAL_MENU.consumeClick()) {
            if (mc.screen == null && !ClientState.faint && !SealWheel.active()) SealWheel.open();
        }
        if (SealWheel.active() && (mc.screen != null || !ClientSetup.SEAL_MENU.isDown())) SealWheel.finish();
        while (ClientSetup.DISPEL.consumeClick()) {
            PacketDistributor.sendToServer(DispelPayload.INSTANCE);
        }

        // Печать концентрации держится, пока зажата ПКМ.
        if (ClientState.concentration && !Lotus.active() && !ClientSetup.isHeld(mc.options.keyUse)) ClientState.concentration = false;
        // Печать чакры в руке — пока зажата ЛКМ (экран — снимается).
        if (ClientState.handFocusing && (mc.screen != null || !ClientSetup.isHeld(mc.options.keyAttack))) ClientState.handFocusing = false;

        boolean down = mc.screen == null && !ClientState.faint && ClientSetup.CHAKRA_INFUSE.isDown();
        if (down != infusing) {
            infusing = down;
            if (!down && !ClientState.faint) ClientMovement.onChargeRelease(mc.player);
            PacketDistributor.sendToServer(new ChakraInfusePayload(down, ClientMovement.inputForward(), ClientMovement.inputStrafe()));
        }

        // Поза рук для других игроков.
        int mode = SealWheel.active() ? HandPosePayload.SEALING : ClientState.concentration ? HandPosePayload.CONCENTRATION
                : ClientState.handFocusing ? HandPosePayload.HAND_FOCUS : HandPosePayload.NONE;
        int seal = SealWheel.lastSeal();
        int packed = (mode << 8) | (seal + 1);
        if (packed != sentPose) {
            sentPose = packed;
            PacketDistributor.sendToServer(new HandPosePayload(0, mode, seal));
        }
    }

    /** Удар сбил каст: руки разведены, колесо закрыто без отправки печатей. */
    static void onInterrupted() {
        SealWheel.cancel();
        Lotus.stop();
        ClientState.concentration = false;
        ClientState.handFocusing = false;
        sentPose = -1;
    }

    /** R зажата и техника не сложена — чакра копится в конечностях. */
    static boolean charging() {
        return infusing && ClientState.prepared == null;
    }

    /** Пока колесо открыто, мышь водит курсор колеса, а камера стоит. */
    @SubscribeEvent
    public static void onTurn(CalculatePlayerTurnEvent event) {
        if (!SealWheel.active() && !BodyPose.cameraActive()) return;
        // На стене мышь ведёт BodyPose (поворот относительно стены). Чувствительность −1/3 даёт множитель (s·0.6 + 0.2)³ = 0: поворота нет.
        event.setMouseSensitivity(-1.0 / 3.0);
        event.setCinematicCameraEnabled(false);
    }

    /** ЛКМ/ПКМ в колесе и ПКМ при печати концентрации не бьют и не используют предметы. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
        if (ClientState.faint || Lotus.active() && !SealWheel.active()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (event.isAttack() && Rhythm.swallowing()) {
            // ЛКМ только что сделала отскок в ритме — пока её не отпустят, она не бьёт и не копает.
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (SealWheel.active()) {
            // Если ПКМ уже держит печать концентрации (колесо открыто поверх неё — медитация), колесо не закрываем.
            if (event.isUseItem() && !ClientState.concentration) {
                // ПКМ: колесо закрывается, руки складывают печать концентрации.
                SealWheel.finish();
                ClientState.concentration = true;
            }
            event.setCanceled(true);
            event.setSwingHand(false);
        } else if (ClientState.handFocusing && event.isAttack()) {
            // Пока ЛКМ держит печать руки, она не бьёт и не ломает блоки (удар — следующим нажатием).
            event.setCanceled(true);
            event.setSwingHand(false);
        } else if (ClientState.sustaining && event.isAttack()) {
            // Шаг 8 механики печатей: ЛКМ рассеивает действующую боевую технику (огненный шар).
            PacketDistributor.sendToServer(net.chakrajutsu.network.StopTechniquePayload.INSTANCE);
            ClientState.sustaining = false;
            event.setCanceled(true);
            event.setSwingHand(true);
        } else if (ClientState.concentration && event.isUseItem()) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (SealWheel.active()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        Lotus.stop();
        SealWheel.cancel();
        ClientState.concentration = false;
        ClientState.handFocusing = false;
        ClientState.overflowing = false;
        ClientState.weak = ClientState.faint = ClientState.hudOff = false;
        ClientState.clearPoses();
        ClientMovement.reset();
        BodyPose.reset();
        infusing = false;
        sentPose = -1;
    }

    private ClientEvents() {}
}
