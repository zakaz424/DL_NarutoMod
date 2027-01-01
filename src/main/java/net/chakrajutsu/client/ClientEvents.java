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
 * ЛКМ в колесе коротко — печать Конфронтации (режим стойки, SealWheel). ЛКМ, зажатая дольше HAND_HOLD_MS, закрывает колесо и складывает печать
 * концентрации чакры в руке — пока зажата ЛКМ, чакра течёт в руку (до того, как Обезьяна в стойке станет её заменой).
 * Левый Alt без клавиши чакры дольше NATURE_DELAY_MS — колесо стихий (NatureWheel); Alt с клавишей чакры — чакра в глаза, как раньше.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    /**
     * Зажатые сейчас клавиши чакры (отправлено на сервер): движение — чакра в ноги или туловище, техника — вливание.
     * shared — в настройках это одна и та же клавиша: куда течёт чакра, решает сложенная техника.
     */
    private static boolean bodyKey, techniqueKey, shared;
    /**
     * Чакра течёт в глаза: клавиша чакры нажата вместе с EYES. Начал с EYES — только в глаза, пока клавишу чакры не отпустят, движений по ней
     * нет. Добавил EYES, когда чакра уже течёт в тело, — она идёт и туда, и в глаза.
     */
    private static boolean eyesKey;
    /** Колесо уже открывалось с этого нажатия: пока клавишу не отпустят, второй раз не откроется. */
    private static boolean wheelLatch;
    private static int sentPose = -1;
    /** ЛКМ в колесе: короткая — Конфронтация, дольше этого — печать чакры в руке. */
    static final long HAND_HOLD_MS = 250;
    /** Alt без клавиши чакры столько держат — открывается колесо стихий (успел нажать клавишу чакры — чакра в глаза, колеса нет). */
    static final long NATURE_DELAY_MS = 150;
    private static boolean lmbArmed, lmbUsed;
    private static long lmbAt, altAt;
    private static boolean altUsed;

    @SubscribeEvent
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Duel.onClientTickPre(mc);
        KunaiStance.onClientTickPre(mc);
        Rhythm.onClientTickPre(mc);
        SoloSeal.tick(mc);
        SoloSkills.tick(mc);
        PointCharge.tick(mc);
        if (mc.player == null || !SealWheel.active()) {
            lmbArmed = false;
            if (!mc.options.keyAttack.isDown()) lmbUsed = false;
            return;
        }
        // Цифры 1…= в колесе — печати, а не слоты хотбара.
        for (KeyMapping k : mc.options.keyHotbarSlots) {
            while (k.consumeClick()) { }
        }
        boolean attack = mc.options.keyAttack.isDown();
        while (mc.options.keyAttack.consumeClick()) attack = true;
        long now = net.minecraft.Util.getMillis();
        if (!mc.options.keyAttack.isDown() && !attack) lmbUsed = false;
        if (attack && !lmbArmed && !lmbUsed && !ClientState.concentration && !ClientState.handFocusing) {
            // Где нажата ЛКМ (0.9.1.5): по печати — одиночная печать (SoloSeal), в пустом центре — Конфронтация и печать руки, как раньше;
            // на кольце Креста и в зазорах — ничего.
            int zone = SealWheel.zone(), seal = SealWheel.hovered();
            if (zone == 2 && seal >= 0) {
                lmbUsed = true;
                SoloSeal.begin(mc, seal);
            } else if (zone == 0) {
                lmbArmed = true;
                lmbAt = now;
            } else lmbUsed = true;
        }
        if (lmbArmed) {
            if (!mc.options.keyAttack.isDown()) {
                // Коротко — печать Конфронтации: колесо остаётся, режим стойки (или обратно).
                lmbArmed = false;
                SealWheel.toggleStance();
            } else if (now - lmbAt >= HAND_HOLD_MS) {
                // Держит дольше (и зажатая ещё до колеса): колесо закрывается, ведущая рука складывает печать концентрации чакры в руке.
                lmbArmed = false;
                lmbUsed = true;
                if (ClientState.legacyKeys) { // без старых клавиш руку наполняет Обезьяна в стойке: долгая ЛКМ ничего не делает
                    SealWheel.finish();
                    ClientState.handFocusing = true;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            bodyKey = techniqueKey = eyesKey = wheelLatch = false;
            NatureWheel.cancel();
            Lotus.stop();
            ClientState.concentration = false;
            ClientState.handFocusing = false;
            SealWheel.cancel();
            return;
        }

        Lotus.tick(mc);
        // Обморок — лежит; подкат — поза SLIDING (хитбокс 0,6: проходит под блоком).
        var forced = ClientState.faint ? net.minecraft.world.entity.Pose.SWIMMING : ClientMovement.sliding() ? net.minecraft.world.entity.Pose.SLIDING : null;
        if (mc.player.getForcedPose() != forced) mc.player.setForcedPose(forced);
        if (ClientState.faint && !Lotus.active()) {
            // Обморок: печати рассыпаются, руки не слушаются.
            SealWheel.cancel();
            ClientState.concentration = false;
            ClientState.handFocusing = false;
        }
        // Зажатая клавиша повторяет нажатия: колесо, закрытое печатью (ЛКМ, ПКМ), само заново не открывается.
        if (!ClientSetup.SEAL_MENU.isDown()) wheelLatch = false;
        while (ClientSetup.SEAL_MENU.consumeClick()) {
            if (mc.screen == null && !ClientState.faint && !SealWheel.active() && !wheelLatch) {
                SealWheel.open();
                KunaiStance.leave(mc);
                wheelLatch = true;
            }
        }
        if (SealWheel.active() && (mc.screen != null || !ClientSetup.SEAL_MENU.isDown())) SealWheel.finish();
        while (ClientSetup.COURSE_RETRY.consumeClick()) {
            if (mc.screen == null && CourseHud.active()) PacketDistributor.sendToServer(net.chakrajutsu.network.CoursePayloads.Retry.INSTANCE);
        }
        while (ClientSetup.CLAN.consumeClick()) {
            if (mc.screen == null && !SealWheel.active()) ModMenuScreen.open();
        }
        while (ClientSetup.DISPEL.consumeClick()) {
            PacketDistributor.sendToServer(new DispelPayload(false));
        }
        CloneWheel.tick(mc); // H: нажал — рассеять клонов, держишь — колесо приказов
        // Своя клавиша рывка в воздухе: рывок по нажатию. На одной клавише с чакрой — рывок по отпусканию (ниже), нажатия не в счёт.
        while (ClientSetup.AIR_DASH.consumeClick()) {
            if (!ClientSetup.dashOnRelease() && mc.screen == null && !ClientState.faint && mc.player != null) ClientMovement.onChargeRelease(mc.player);
        }

        // Печать концентрации держится, пока зажата ПКМ.
        if (ClientState.concentration && !Lotus.active() && !ClientSetup.isHeld(mc.options.keyUse)) ClientState.concentration = false;
        // Печать чакры в руке — пока зажата ЛКМ (экран — снимается).
        if (ClientState.handFocusing && (mc.screen != null || !ClientSetup.isHeld(ClientState.handByUse ? mc.options.keyUse : mc.options.keyAttack))) ClientState.handFocusing = false;
        if (!ClientState.handFocusing) ClientState.handByUse = false;

        boolean able = mc.screen == null && !ClientState.faint;
        natureKey(mc, able);
        GenomeScreen.maybeOpen(mc);
        boolean body = able && !PaperTrain.active() && ClientSetup.CHAKRA_INFUSE.isDown(), technique = able && !PaperTrain.active() && ClientSetup.CHAKRA_TECHNIQUE.isDown(); // лист бумаги: клавиша чакры — игра, стойку не заряжает
        if (!bodyKey && !techniqueKey) shared = ClientSetup.CHAKRA_INFUSE.getKey().equals(ClientSetup.CHAKRA_TECHNIQUE.getKey());
        if (shared) body = technique = body || technique;
        boolean eyes = ClientState.legacyKeys && body && (eyesKey && !bodyKey || !(shared && ClientState.prepared != null) && ClientSetup.isHeld(ClientSetup.EYES));
        if (eyes != eyesKey) {
            eyesKey = eyes;
            sendInfuse(ChakraInfusePayload.EYES, eyes);
        }
        if (eyes && !bodyKey) {
            body = false;
            if (shared) technique = false;
        }
        if (body != bodyKey) {
            bodyKey = body;
            if (!body && !ClientState.faint && ClientSetup.dashOnRelease()) ClientMovement.onChargeRelease(mc.player);
            sendInfuse(shared ? ChakraInfusePayload.ANY : ChakraInfusePayload.BODY, body);
        }
        if (technique != techniqueKey) {
            techniqueKey = technique;
            if (!shared) sendInfuse(ChakraInfusePayload.TECHNIQUE, technique);
        }

        // Поза рук для других игроков.
        boolean solo = SoloSeal.shownToOthers(), cross = SealWheel.crossHeld();
        int mode = SealWheel.handsShown() || solo || cross ? HandPosePayload.SEALING : ClientState.concentration ? HandPosePayload.CONCENTRATION
                : ClientState.handFocusing ? HandPosePayload.HAND_FOCUS : HandPosePayload.NONE;
        int seal = SealWheel.handsShown() ? SealWheel.lastSeal() : solo ? SoloSeal.seal() : cross ? HandPosePayload.CROSS : SealWheel.lastSeal();
        // Заряд точки через её печать (ПКМ по печати стойки): печать сложена и для других, если руки ничем другим не заняты; печать Бога чужим не видна.
        int point = HandAnimation.pointSeal();
        if (mode == HandPosePayload.NONE && point >= 0 && !SealWheel.god(net.chakrajutsu.jutsu.HandSeal.values()[point])) {
            mode = HandPosePayload.SEALING;
            seal = point;
        }
        int packed = (mode << 8) | (seal + 1);
        if (packed != sentPose) {
            sentPose = packed;
            PacketDistributor.sendToServer(new HandPosePayload(0, mode, seal));
        }
    }

    /**
     * Левый Alt (та же клавиша, что «чакра в глаза»): держишь без клавиши чакры — через NATURE_DELAY_MS открывается колесо стихий, отпустил — выбрано.
     * Нажал клавишу чакры — колесо закрывается без выбора, и чакра идёт в глаза, как раньше.
     */
    private static void natureKey(Minecraft mc, boolean able) {
        boolean alt = able && ClientSetup.isHeld(ClientSetup.EYES), chakra = ClientSetup.CHAKRA_INFUSE.isDown() || ClientSetup.CHAKRA_TECHNIQUE.isDown();
        long now = net.minecraft.Util.getMillis();
        if (!alt) {
            altAt = 0;
            altUsed = false;
            if (NatureWheel.active()) {
                if (able) NatureWheel.finish();
                else NatureWheel.cancel();
            }
        } else if (NatureWheel.active()) {
            if (chakra) NatureWheel.cancel();
        } else if (chakra || SealWheel.active()) {
            altUsed = true;
        } else if (!altUsed) {
            if (altAt == 0) {
                altAt = now;
                if (!ClientState.legacyKeys) {
                    NatureWheel.open();
                    altUsed = true;
                }
            }
            // Без старых клавиш Alt + R нет — колесо открывается сразу; со старыми ждёт NATURE_DELAY_MS, чтобы Alt + R успел.
            else if (!ClientState.legacyKeys || now - altAt >= NATURE_DELAY_MS) {
                NatureWheel.open();
                altUsed = true;
            }
        }
    }

    /** Удар сбил каст: руки разведены, колесо закрыто без отправки печатей. */
    static void onInterrupted() {
        SealWheel.cancel();
        NatureWheel.cancel();
        Lotus.stop();
        ClientState.concentration = false;
        ClientState.handFocusing = false;
        sentPose = -1;
    }

    private static void sendInfuse(int kind, boolean down) {
        PacketDistributor.sendToServer(new ChakraInfusePayload(kind, down, ClientMovement.inputForward(), ClientMovement.inputStrafe()));
    }

    /** Чакра копится в теле: зажата клавиша движения (а если клавиша одна на всё — техника не сложена). */
    static boolean charging() {
        return bodyKey && !claimed();
    }

    /** Чакра течёт в сложенную технику. */
    static boolean infusing() {
        return techniqueKey && ClientState.prepared != null;
    }

    /** Клавиша чакры одна на всё, и её ждёт сложенная техника: рывков и прыжков по ней нет. */
    static boolean claimed() {
        return shared && ClientState.prepared != null;
    }

    /** Пока колесо открыто, мышь водит курсор колеса, а камера стоит. */
    @SubscribeEvent
    public static void onTurn(CalculatePlayerTurnEvent event) {
        if (!SealWheel.active() && !NatureWheel.active() && !CloneWheel.active() && !BodyPose.cameraActive() && !PaperTrain.active() && !TreeTrain.active()) return;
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
        if (event.isUseItem() && Minecraft.getInstance().player != null && ClientMovement.wallGrab(Minecraft.getInstance().player)) {
            // Стоял на стене: Shift + ПКМ по её блоку — зацеп за него; блок не ставит, не ест, кунай не бросает (хозяин 25.12).
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (event.isUseItem() && !SealWheel.active() && KunaiStance.useLatched(Minecraft.getInstance().player)) {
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
        if (NatureWheel.active()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (TreeTrain.active()) {
            // «Три звезды»: ЛКМ — удар, тренировка кончается; ПКМ — рисовать черту (TreeTrain), блок не трогает.
            if (event.isAttack()) TreeTrain.exit();
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (event.isUseItem() && TreeTrain.wants()) {
            // ПКМ пустой рукой по стволу рядом (0.9.1.10): «Три звезды».
            TreeTrain.start();
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (PaperTrain.active() && !SealWheel.active()) {
            // Лист бумаги перед глазами: ЛКМ — удар, тренировка кончается; ПКМ без колеса ничего не делает.
            if (event.isAttack()) PaperTrain.exit();
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (PointCharge.holding() && event.isUseItem()) {
            // ПКМ держит заряд точки: не ставит блоки и не ест.
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (event.isAttack() && KunaiStance.shurikenLmb(Minecraft.getInstance())) {
            // Сюрикен в руке: ЛКМ бросает его (KunaiStance), не бьёт рукой и не копает.
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if ((SoloSeal.holding() || SoloSeal.swallowing()) && event.isAttack()) {
            // Держит одиночную печать: ЛКМ не бьёт и не копает.
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (SealWheel.active()) {
            // Если ПКМ уже держит печать концентрации (колесо открыто поверх неё — медитация), колесо не закрываем.
            boolean emptyHand = net.chakrajutsu.jutsu.HandStrike.weapon(Minecraft.getInstance().player).isEmpty() && Minecraft.getInstance().player.getMainHandItem().isEmpty();
            if (event.isUseItem() && !ClientState.concentration && SealWheel.hovered() == net.chakrajutsu.jutsu.HandSeal.MONKEY.ordinal() && PaperTrain.wants()) {
                // ПКМ на Обезьяне с бумагой в руке (0.9.1.10): тренировка стихии на листе; второй раз — закончить.
                SealWheel.cancel();
                PaperTrain.toggle();
            } else if (event.isUseItem() && !ClientState.concentration && SealWheel.hovered() == net.chakrajutsu.jutsu.HandSeal.MONKEY.ordinal() && DrillLeaf.wants()) {
                // ПКМ на Обезьяне с листвой в руке (как зарядка куная, 0.9.1.9): листик на лоб — упражнение на контроль; второй раз — снять.
                SealWheel.cancel();
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(net.chakrajutsu.network.DrillPayload.toggle());
            } else if (event.isUseItem() && !ClientState.concentration && SealWheel.hovered() == net.chakrajutsu.jutsu.HandSeal.MONKEY.ordinal() && emptyHand && !ClientState.legacyKeys) {
                // ПКМ на Обезьяне с пустой рукой: Расенган, Чидори или заряд ладони, пока держишь ПКМ (сервер решает, PalmJutsu, 0.9.1).
                SealWheel.cancel();
                ClientState.handFocusing = true;
                ClientState.handByUse = true;
            } else if (event.isUseItem() && !ClientState.concentration && SealWheel.hovered() == net.chakrajutsu.jutsu.HandSeal.MONKEY.ordinal()
                    && !net.chakrajutsu.jutsu.HandStrike.weapon(Minecraft.getInstance().player).isEmpty()) {
                if (!ClientState.legacyKeys && !StanceMove.has(net.chakrajutsu.jutsu.HandSeal.MONKEY)) {
                    // Оружие заряжает только Обезьяна в стойке: без неё — подсказка, а колесо остаётся открытым.
                    Minecraft.getInstance().player.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.chakrajutsu.no_monkey"), true);
                    event.setCanceled(true);
                    event.setSwingHand(false);
                    return;
                }
                // ПКМ на Обезьяне с оружием в руке: колесо закрывается без печатей, пока держишь ПКМ — чакра течёт в оружие.
                SealWheel.cancel();
                ClientState.handFocusing = true;
                ClientState.handByUse = true;
            } else if (event.isUseItem() && !ClientState.concentration && PointCharge.wants()) {
                PointCharge.begin(Minecraft.getInstance()); // ПКМ по печати стойки: чакра только в эту точку, пока держишь
            } else if (event.isUseItem() && !ClientState.concentration && SealWheel.zone() == 1) {
                SealWheel.cross(); // ПКМ по кольцу — печать Креста (теневой клон)
            } else if (event.isUseItem() && !ClientState.concentration && SealWheel.zone() == -1) {
                // зазор между центром, кольцом и печатями: промах ничего не меняет
            } else if (event.isUseItem() && !ClientState.concentration) {
                // ПКМ: колесо закрывается, руки складывают печать концентрации.
                SealWheel.finish();
                ClientState.concentration = true;
            }
            event.setCanceled(true);
            event.setSwingHand(false);
        } else if (ClientState.handFocusing && ClientState.handByUse && event.isUseItem()) {
            // ПКМ держит заряд оружия: она не ставит блоки и не ест.
            event.setCanceled(true);
            event.setSwingHand(false);
        } else if (ClientState.handFocusing && !ClientState.handByUse && event.isAttack()) {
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
        if (SealWheel.active() || NatureWheel.active() || CloneWheel.scroll(event.getScrollDeltaY()) || Portion.scroll(event.getScrollDeltaY())) event.setCanceled(true);
    }

    /** Возрождение (и возврат из Края): новое тело стоит на земле — стена, потолок, зацеп и поза тела прежнего не держатся (0.9.1.2: умер на потолке — вид оставался перевёрнутым). */
    @SubscribeEvent
    public static void onRespawn(ClientPlayerNetworkEvent.Clone event) {
        ClientMovement.reset();
        BodyPose.reset();
        net.chakrajutsu.chakra.WallState.CLIENT.clear();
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
        CourseHud.reset();
        BodyPose.reset();
        FlickerSmear.reset();
        FlickerCam.reset();
        bodyKey = techniqueKey = eyesKey = wheelLatch = false;
        ClientState.eyes = ClientState.ally = 0f;
        ClientState.nature = 0;
        GenomeScreen.reset();
        ClientState.stance = net.chakrajutsu.chakra.Stance.ids(net.chakrajutsu.chakra.Stance.DEFAULT);
        NatureWheel.cancel();
        lmbArmed = lmbUsed = altUsed = false;
        ClientState.from = Float.NaN;
        ClanScreen.reset();
        sentPose = -1;
    }

    private ClientEvents() {}

    /** ЛКМ по схеме тела в медитации (справка): клик забираем целиком, до мира и до выхода из медитации он не доходит. */
    @SubscribeEvent
    public static void onMouseForLotus(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre event) {
        if (CloneWheel.click(event.getButton(), event.getAction() == org.lwjgl.glfw.GLFW.GLFW_PRESS)
                || Lotus.click(event.getButton(), event.getAction() == org.lwjgl.glfw.GLFW.GLFW_PRESS)) event.setCanceled(true);
    }
}