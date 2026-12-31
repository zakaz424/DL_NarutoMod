package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.item.KunaiItem;
import net.chakrajutsu.jutsu.HandStrike;
import net.chakrajutsu.network.KunaiThrowPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Кунай в руке, пока держат ПКМ: защитная стойка. Рука согнута, кулак вытянут вперёд на уровне груди, кольцо к противнику, клинок
 * наружу и чуть вниз; вторая рука согнута у бока, кулак назад; ноги широко, колени согнуты. ЛКМ в стойке — бросок: рука уходит
 * назад и вверх, за голову, и хлёстом идёт дугой вперёд; кунай улетает в конце дуги (сервер бросает его в этот же момент, KunaiThrow).
 * Стойку у других игроков клиент узнаёт сам (ваниль рассылает, чем занята рука), о броске говорит сервер.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class KunaiStance {
    /** Бросок по времени (секунды): до PULL заносит за голову, до OUT проходит дугой вперёд, до HOLD рука вытянута, к REST возвращается. */
    private static final float PULL = 0.11f, OUT = 0.22f, HOLD = 0.34f, REST = 0.56f;
    /** В этот миг броска кунай уже не в руке. */
    private static final float GONE = KunaiItem.WINDUP_TICKS / 20f;
    /** За сколько секунд встаёт в стойку и выходит из неё. */
    private static final float ENTER = 0.13f, LEAVE = 0.2f;

    /** Рука с кунаем: плечо x, y, z и сгиб локтя x, y, z (радианы, для правой; у левой y и z наоборот). */
    private static final float[] GUARD = {-0.85f, -0.2f, 0.1f, -0.9f, -0.35f, 0f};
    /**
     * Три движения броска (KunaiThrow.style): 0 — как Наруто: кунай у другого плеча, рука поперёк груди, хлёст тыльной стороной в сторону;
     * 1 — как Асума: рука высоко над головой, мах вперёд и в сторону, вторая рука назад; 2 — Бог шиноби: с размаха из-за головы сверху вниз, весь веер в одной руке;
     * 3 — веер, как у Итачи: обе руки скрещены перед лицом, кунаи между пальцами, резко разводит руки в стороны и вниз, крутясь вокруг себя.
     */
    private static final float[] CROSSED = {-1.95f, -0.75f, 0f, -0.9f, 0f, 0f}, SPREAD = {-0.55f, 0.3f, 1.1f, 0f, 0f, 0f};
    private static final float[][] DRAWN = {{-1.45f, -0.95f, 0f, 0f, 0f, -1.9f}, {-2.95f, 0.05f, 0.25f, -0.35f, 0f, 0f}, {-2.75f, 0.1f, 0.3f, -1.35f, 0f, 0f}, CROSSED},
            THROWN = {{-1.5f, 1.25f, 0f, 0f, 0f, 0f}, {-1.35f, 0.5f, 0f, -0.05f, 0f, 0f}, {-0.3f, -0.25f, 0f, -0.05f, 0f, 0f}, SPREAD};
    /** Вторая рука: согнута у бока, кулак назад; при броске локоть уходит дальше. */
    private static final float[] BACK = {0.7f, 0f, 0.2f, -1.6f, 0f, 0f};
    private static final float[][] BACK_DRAWN = {BACK, BACK, BACK, CROSSED},
            BACK_THROW = {BACK, {0.9f, 0f, 0.35f, -0.2f, 0f, 0f}, {0.95f, 0f, 0.25f, -1.5f, 0f, 0f}, SPREAD};
    /** Куда смотрит остриё (для правой руки: вбок к середине, вверх, вперёд) в стойке, в замахе и в броске. */
    private static final float[] BLADE_GUARD = {-0.85f, -0.3f, -0.35f};
    private static final float[][] BLADE_DRAWN = {{0.85f, 0.1f, 0.25f}, {0f, 1f, 0.1f}, {0f, 0.8f, -0.6f}, {-0.6f, 0.6f, 0.2f}},
            BLADE_THROWN = {{0.05f, 0.05f, 1f}, {0.05f, 0.05f, 1f}, {0.05f, -0.3f, 1f}, {-0.3f, -0.3f, 1f}};
    /** Поворот корпуса плечом вперёд (радианы): стойка, замах, бросок. */
    private static final float TWIST_GUARD = -0.35f;
    private static final float[] TWIST_DRAWN = {-0.6f, 0.35f, 0.2f, 0f}, TWIST_THROWN = {0.35f, -0.5f, -0.45f, 0f};
    /** Колени согнуты: таз ниже на столько пикселей, стопы вперёд и назад от него. */
    private static final float DROP = 2.3f, STEP = 4.6f, WIDE = 0.15f, BONE = 6f;

    /** Середина рукояти от середины модели куная вдоль него (пиксели) и размер в руке. */
    private static final float GRIP = -3.5f, SIZE = 0.72f, SIZE_FIRST = 0.5f;

    private static final class State {
        float weight;
        long last, since, thrown;
        boolean using, behind;
        /** Бросил сразу после прошлого броска: рука заносится с того места, где была. */
        boolean chain;
        int style;
        /** Последний бросок был в воздухе. */
        boolean air;
        /** Приземлился после веера: когда (мс), и насколько сейчас в приседе на одном колене (0…1). */
        long kneelAt;
        float kneel;
        HumanoidArm side = HumanoidArm.RIGHT;
        ItemStack stack = ItemStack.EMPTY;
        /** Насколько тело (корпус и ноги) в стойке в этом кадре; углы ног {бедро, колено} правой и левой. */
        float body;
        boolean legs;
        final float[][] knees = new float[2][2];
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    private static State update(AbstractClientPlayer p) {
        State s = STATES.computeIfAbsent(p.getId(), k -> new State());
        long now = Util.getMillis();
        if (now == s.last) return s;
        float dt = s.last == 0 || now - s.last > 500 ? 1f : (now - s.last) / 1000f;
        s.last = now;
        boolean item = p.isUsingItem() && p.getUseItem().getItem() instanceof KunaiItem, charging = !item && chargesKunai(p);
        boolean using = item || charging; // зарядка куная чакрой — та же стойка для броска
        if (using) {
            if (!s.using) s.since = now;
            if (item) {
                s.side = p.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
                s.stack = p.getUseItem().copy();
            } else {
                ItemStack w = net.chakrajutsu.jutsu.HandStrike.weapon(p);
                s.side = w == p.getMainHandItem() ? p.getMainArm() : p.getMainArm().getOpposite();
                s.stack = w.copy();
            }
        }
        s.using = using;
        // Коротко нажал — отбивает: стойка держится всё окно отбивания, даже если кнопку уже отпустил.
        boolean parry = now - s.since < KunaiItem.PARRY_TICKS * 50L && s.thrown < s.since;
        if (!using && parry && !(held(p, s.side).getItem() instanceof KunaiItem)) parry = false;
        s.weight = Mth.clamp(s.weight + (using || parry || time(s) < HOLD ? dt / ENTER : -dt / LEAVE), 0f, 1f);
        // После веера в воздухе — приземление в низкий присед на одно колено, рука касается земли.
        if (s.style >= 2 && s.air && s.thrown > s.kneelAt && now - s.thrown < KNEEL_WAIT && net.chakrajutsu.chakra.WallState.stands(p) && time(s) > HOLD) s.kneelAt = now;
        float since = (now - s.kneelAt) / 1000f;
        s.kneel = s.kneelAt == 0 || since > KNEEL_HOLD + KNEEL_OUT ? 0f : since < KNEEL_IN ? since / KNEEL_IN : since < KNEEL_HOLD ? 1f : 1f - (since - KNEEL_HOLD) / KNEEL_OUT;
        if (using) s.kneel = 0f;
        return s;
    }

    /** Игрок с этим номером бросает кунай. */
    public static void thrown(int id, int style) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(id) instanceof AbstractClientPlayer p)) return;
        State s = update(p);
        if ((style & net.chakrajutsu.item.KunaiThrow.BEHIND) != 0) { // веер ушёл и за спину: вторая рука бросает из-за спины
            s.behind = true;
            return;
        }
        if (!s.using) { // бросил, пока заряжал: стойки не было
            boolean main = p.getMainHandItem().getItem() instanceof KunaiItem;
            s.side = main ? p.getMainArm() : p.getMainArm().getOpposite();
            ItemStack held = held(p, s.side);
            if (!held.isEmpty()) s.stack = held.copy();
        }
        s.chain = time(s) < REST;
        s.thrown = s.last;
        s.air = !net.chakrajutsu.chakra.WallState.stands(p); // присед на колено — только после веера в прыжке
        s.behind = false;
        s.style = Mth.clamp(style, 0, DRAWN.length - 1);
    }

    /** ПКМ после броска ещё зажата: пока в руке нет другого куная, она ничего не открывает и не ставит. */
    private static boolean useLatch;

    /** Колесо или печать концентрации открыты с зажатой ПКМ: пока её не нажмут заново, стойка сама не вернётся. */
    private static boolean sealLatch;

    /** Открыл меню печатей: стойка снимается, кунай берёт в зубы. ПКМ зажата — дальше она складывает печать концентрации, как обычно в колесе. */
    static void leave(Minecraft mc) {
        if (mc.player != null && mc.gameMode != null && mc.player.isUsingItem() && mc.player.getUseItem().getItem() instanceof KunaiItem) mc.gameMode.releaseUsingItem(mc.player);
    }

    /** Нажатый раньше времени бросок ждёт до этого мига (мс); когда был последний и сколько кунаев под рукой было до него. */
    private static long wanted, released, streamNext;

    /** ЛКМ сейчас бросает сюрикен: он в ведущей руке, стойки нет, а колесо, медитация, тайдзюцу и печать руки ЛКМ не заняли. */
    static boolean shurikenLmb(Minecraft mc) {
        var p = mc.player;
        return p != null && mc.screen == null && !p.isUsingItem() && p.getMainHandItem().getItem() instanceof net.chakrajutsu.item.ShurikenItem
                && Rhythm.handsFree() && !Rhythm.striking() && !Rhythm.committed() && !SoloSeal.holding() && !SoloSeal.swallowing()
                && !ClientState.concentration && !p.isSpectator();
    }
    private static int before;
    private static final long WANT_MS = 450, MORE_MS = 700;

    /** Есть ли чем бросать: о последнем броске сервер мог ещё не сказать, и кунай в руке — уже улетевший. */
    private static boolean armed(net.minecraft.client.player.LocalPlayer p, long now) {
        return p.hasInfiniteMaterials() || count(p) > (now - released < MORE_MS && count(p) >= before ? 1 : 0);
    }

    private static int count(net.minecraft.client.player.LocalPlayer p) {
        return net.chakrajutsu.item.KunaiVolley.inHotbar(p) + (TeethItem.slot(p).getItem() instanceof KunaiItem ? 1 : 0);
    }

    /**
     * ЛКМ в стойке — бросок; пока ЛКМ заряжает кунай — бросок по ПКМ, только он и уносит чакру. Вызывается до ванильной обработки клавиш: с занятой рукой ваниль это нажатие просто теряет. */
    static void onClientTickPre(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) useLatch = sealLatch = false;
        else if (SealWheel.active() || ClientState.concentration) sealLatch = true;
        var p = mc.player;
        if (p == null || mc.screen != null || ClientState.faint) return;
        long now = Util.getMillis();
        if (ClientState.handFocusing && HandStrike.weapon(p).getItem() instanceof KunaiItem kunai) {
            // Заряд держит ПКМ (Обезьяна в колесе) — бросок по ЛКМ; держит ЛКМ (старые клавиши) — по ПКМ.
            var key = ClientState.handByUse ? mc.options.keyAttack : mc.options.keyUse;
            if (key.consumeClick()) {
                while (key.consumeClick()) { }
                if (!ClientState.handByUse) sealLatch = true; // ПКМ потрачена на бросок: стойки от неё не будет
                wanted = now + WANT_MS;
            }
            if (now > wanted || p.getCooldowns().isOnCooldown(kunai) || !armed(p, now)) return;
            Rhythm.swallow(mc.options.keyAttack.isDown());
            ClientState.handFocusing = false;
            release(p, kunai);
            return;
        }
        // Сюрикен — прямо на ЛКМ, без стойки (0.9.1.6, автор: «их ты просто можешь быстро кидать на лкм»): клик — один, зажал — поток.
        if (shurikenLmb(mc) && p.getMainHandItem().getItem() instanceof net.chakrajutsu.item.ShurikenItem sh) {
            boolean click = false;
            while (mc.options.keyAttack.consumeClick()) click = true;
            long gap = net.chakrajutsu.chakra.ServerConfig.shurikenStreamTicks() * 50L;
            if (click || mc.options.keyAttack.isDown() && now >= streamNext) {
                wanted = now + (click ? WANT_MS : 50);
                streamNext = now + gap;
            }
            if (now > wanted || p.getCooldowns().isOnCooldown(sh) || !armed(p, now)) return;
            release(p, sh);
            KunaiSight.shurikenThrown(p);
            return;
        }
        // ПКМ всё ещё зажата после броска — следующий не ждёт, пока рука снова встанет в стойку.
        ItemStack next = p.isUsingItem() ? p.getUseItem() : mc.options.keyUse.isDown() && !sealLatch && now - released < MORE_MS
                ? p.getOffhandItem().getItem() instanceof KunaiItem ? p.getOffhandItem() : p.getMainHandItem() : ItemStack.EMPTY;
        if (!(next.getItem() instanceof KunaiItem kunai)) { cancelPack(); return; }
        if (mc.options.keyAttack.consumeClick()) {
            while (mc.options.keyAttack.consumeClick()) { }
            Rhythm.swallow(mc.options.keyAttack.isDown());
            // Shift и сведённые цели: ЛКМ бросает по ним сразу, пачка не набирается. Иначе бросок — по отпусканию (0.9.1.7).
            if (mc.options.keyShift.isDown() && AimMarks.any()) wanted = now + WANT_MS;
            else lmbAt = now;
        }
        if (lmbAt > 0) {
            if (!p.isUsingItem()) { cancelPack(); return; } // отпустил ПКМ или сменил слот — кунаи целы
            if (mc.options.keyAttack.isDown()) {
                long held = now - lmbAt, gather = net.chakrajutsu.chakra.ServerConfig.kunaiPackMs();
                int most = net.chakrajutsu.item.ShurikenItem.fan(ClientState.shuriken), have = net.chakrajutsu.item.KunaiVolley.inHotbar(p);
                int n = held < gather || p.getUseItem().getItem() instanceof net.chakrajutsu.item.ShurikenItem ? 0
                        : (int) Math.min(Math.min(most, have), 2 + (held - gather) / gather);
                if (n >= 2 && n != packAsked) {
                    packAsked = n;
                    PacketDistributor.sendToServer(net.chakrajutsu.network.KunaiPackPayload.ask(n));
                    p.playSound(net.minecraft.sounds.SoundEvents.CHAIN_HIT, 0.25f, 1.6f + 0.05f * n); // тихий щелчок: ещё один между пальцами
                }
                return;
            }
            // Отпустил: набрал пачку — летит вся, нет — один кунай, как раньше.
            lmbAt = 0;
            packThrow = packAsked >= 2;
            packAsked = 0;
            wanted = now + WANT_MS;
        }
        if (now > wanted || p.getCooldowns().isOnCooldown(kunai) || !armed(p, now)) return;
        release(p, kunai);
    }

    /** Пачка на зажатую ЛКМ (0.9.1.7): когда нажата ЛКМ (0 — не зажата), сколько кунаев уже попросил у сервера, летит ли пачкой следующий бросок. */
    private static long lmbAt;
    private static int packAsked;
    private static boolean packThrow;
    /** Ответ сервера: скорость и смещения каждого куная (рысканье, тангаж, множитель скорости). */
    private static float packSpeed;
    private static float[] packOffs = new float[0];

    /** Сервер набрал пачку (или отменил: пусто). */
    public static void pack(net.chakrajutsu.network.KunaiPackPayload m) {
        packSpeed = m.speed();
        packOffs = m.offs();
    }

    /** Набранная пачка для прицела: смещения по три числа; пусто — пачки нет. */
    static float[] packOffsets() {
        return lmbAt > 0 && packAsked >= 2 ? packOffs : new float[0];
    }

    static float packSpeed() {
        return packSpeed;
    }

    /** Для снимков: показать пачку с этими смещениями. */
    public static void forcePack(float speed, float[] offs) {
        packSpeed = speed;
        packOffs = offs;
        lmbAt = offs.length >= 6 ? 1 : 0;
        packAsked = offs.length / 3;
    }

    private static void cancelPack() {
        if (lmbAt == 0 && packAsked == 0) return;
        if (packAsked >= 2) PacketDistributor.sendToServer(net.chakrajutsu.network.KunaiPackPayload.ask(0));
        lmbAt = 0;
        packAsked = 0;
        packOffs = new float[0];
    }

    /** Бросок из стойки прямо сейчас (Duel: бросок и рывок следом). Заряжал — заряд уходит в кунай, как при броске ПКМ. */
    static void throwNow(net.minecraft.client.player.LocalPlayer p, KunaiItem kunai) {
        if (ClientState.handFocusing) {
            sealLatch = true;
            ClientState.handFocusing = false;
        }
        release(p, kunai);
    }

    private static void release(net.minecraft.client.player.LocalPlayer p, KunaiItem kunai) {
        wanted = 0;
        released = Util.getMillis();
        before = count(p);
        p.getCooldowns().addCooldown(kunai, KunaiItem.THROW_REST);
        useLatch = true;
        int style = net.chakrajutsu.item.KunaiThrow.style(ClientState.shuriken);
        thrown(p.getId(), style);
        PacketDistributor.sendToServer(new KunaiThrowPayload(p.getId(), style | (packThrow ? net.chakrajutsu.item.KunaiThrow.PACK : 0)));
        packThrow = false;
        packOffs = new float[0];
    }

    /** ПКМ зажата с прошлого дела и пока ничего не делает. */
    static boolean useLatched(AbstractClientPlayer p) {
        boolean kunai = p.getMainHandItem().getItem() instanceof KunaiItem || p.getOffhandItem().getItem() instanceof KunaiItem;
        return kunai ? sealLatch : useLatch;
    }

    private static ItemStack held(AbstractClientPlayer p, HumanoidArm side) {
        return p.getMainArm() == side ? p.getMainHandItem() : p.getOffhandItem();
    }

    /** Секунд с начала броска. */
    private static float time(State s) {
        return s.thrown == 0 ? 1.0E6f : (s.last - s.thrown) / 1000f;
    }

    /** Приседание после веера: ждёт земли столько мс после броска; встаёт за KNEEL_IN, держит до KNEEL_HOLD, поднимается за KNEEL_OUT (секунды). */
    private static final long KNEEL_WAIT = 3000;
    private static final float KNEEL_IN = 0.08f, KNEEL_HOLD = 0.8f, KNEEL_OUT = 0.3f;
    /** В приседе: таз ниже на столько пикселей; переднее бедро вперёд, заднее вниз, обе голени согнуты; корпус наклонён; обе руки к земле, как Итачи. */
    private static final float KNEEL_DROP = 6f, KNEEL_LEAN = 0.35f;
    private static final float[] KNEEL_ARM = {-0.55f, 0f, 0.1f, 0f, 0f, 0f}, KNEEL_BACK = {-0.45f, 0f, 0.25f, 0f, 0f, 0f};

    /** Рука с кунаем сейчас в стойке или бросает (или присел после веера): остальные позы рук ждут. */
    /** Держит ПКМ-стойку с кунаем: пока не бросил, рывков нет (R, Ctrl+прыжок, мерцание, удар с налёта). */
    static boolean guards(net.minecraft.client.player.LocalPlayer p) {
        return p.isUsingItem() && p.getUseItem().getItem() instanceof net.chakrajutsu.item.KunaiItem || chargesKunai(p);
    }

    /** Заряжает кунай чакрой (печать руки с кунаем): стоит в стойке для броска. */
    static boolean chargesKunai(AbstractClientPlayer p) {
        return HandAnimation.charges(p) && net.chakrajutsu.jutsu.HandStrike.weapon(p).getItem() instanceof KunaiItem;
    }

    static boolean active(AbstractClientPlayer p) {
        if (HandAnimation.poseOf(p)[0] != 0 && !chargesKunai(p) || BodyPose.sit(p) > 0f || p.isSleeping() || p.isSwimming() || p.isFallFlying()) return false;
        State s = update(p);
        return (s.weight > 0.01f || s.kneel > 0.01f) && ItachiThrow.weight(p) <= 0f; // бросок Итачи ведёт тело сам
    }

    /** Насколько присел после веера. */
    private static float kneel(State s) {
        return ease(Mth.clamp(s.kneel, 0f, 1f));
    }

    /** Приседание: ноги — {бедро, колено} для передней и задней. */
    private static float[] kneelLeg(boolean front) {
        return front ? new float[]{-1.5f, 1.5f} : new float[]{-0.05f, 1.55f};
    }

    /** Предмет в этой руке рисует стойка, а не ваниль. */
    public static boolean holds(LivingEntity e, HumanoidArm arm) {
        if (e instanceof AbstractClientPlayer p && ItachiThrow.weight(p) > 0f) return held(p, arm).getItem() instanceof KunaiItem;
        return e instanceof AbstractClientPlayer p && active(p) && STATES.get(p.getId()).side == arm;
    }

    private static boolean inHand(AbstractClientPlayer p, State s) {
        float t = time(s);
        return t >= GONE && t < REST ? false : held(p, s.side).getItem() instanceof KunaiItem;
    }

    static void reset() {
        STATES.clear();
        FLIPS.clear();
        ItachiThrow.reset();
        FLIPPED.clear();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // ------------------------------------------------------------------ поза по времени

    /** Значение в этом кадре из трёх: стойка, занёс за голову, выбросил. Вперёд рука идёт хлёстом — всё быстрее. */
    private static float at(State s, float guard, float drawn, float thrown) {
        float t = time(s);
        if (t < PULL) return Mth.lerp(ease(t / PULL), s.chain ? thrown : guard, drawn);
        if (t < OUT) return Mth.lerp(Mth.square((t - PULL) / (OUT - PULL)), drawn, thrown);
        if (t < HOLD || !s.using && t < REST) return thrown;
        return t < REST ? Mth.lerp(ease((t - HOLD) / (REST - HOLD)), thrown, guard) : guard;
    }

    private static float[] at(State s, float[] guard, float[] drawn, float[] thrown) {
        float[] out = new float[guard.length];
        for (int i = 0; i < out.length; i++) out[i] = at(s, guard[i], drawn[i], thrown[i]);
        return out;
    }

    /** Вторая рука в броске веером, когда кунай ушёл за спину: заведена за спину и хлещет назад. */
    private static final float[] BEHIND = {1.25f, 0.2f, 0.35f, -0.5f, 0f, 0f};

    private static float[] backThrow(State s) {
        return s.style >= 2 && s.behind ? BEHIND : BACK_THROW[s.style];
    }

    private static float[] mix(float[] a, float[] b, float k) {
        float[] out = new float[a.length];
        for (int i = 0; i < a.length; i++) out[i] = Mth.lerp(k, a[i], b[i]);
        return out;
    }

    private static float ease(float t) {
        return t * t * (3f - 2f * t);
    }

    // ------------------------------------------------------------------ вниз головой

    /** За сколько секунд переворачивается вниз головой и обратно. */
    private static final float FLIP_IN = 0.25f, FLIP_OUT = 0.3f;
    private static final Map<Integer, float[]> FLIPS = new HashMap<>();
    /** Перевёрнут ли игрок в этом кадре (стопка поз, которую вернуть после отрисовки). */
    private static final java.util.Set<Integer> FLIPPED = new java.util.HashSet<>();

    /** Заряжает кунай (стойка или печать руки на кунае) в воздухе — летит вниз головой, как Саске и Итачи. */
    private static boolean airCharge(AbstractClientPlayer p) {
        if (net.chakrajutsu.chakra.WallState.stands(p) || p.isInWater() || p.isFallFlying() || p.isPassenger() || p.getAbilities().flying || ItachiThrow.spent(p)) return false;
        boolean stance = p.isUsingItem() && p.getUseItem().getItem() instanceof KunaiItem;
        return (stance || HandAnimation.charges(p) && HandStrike.weapon(p).getItem() instanceof KunaiItem) && high(p);
    }

    /** Вниз головой — только когда под ногами больше стольких блоков пустоты (до твёрдого блока или воды). */
    private static final double FLIP_HEIGHT = 5.0;

    private static boolean high(AbstractClientPlayer p) {
        net.minecraft.world.phys.Vec3 from = p.position(), to = from.subtract(0, FLIP_HEIGHT, 0);
        return p.level().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.ANY, p)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** Насколько перевёрнут сейчас (0…1, плавно). */
    static float flip(AbstractClientPlayer p) {
        float[] f = FLIPS.computeIfAbsent(p.getId(), k -> new float[]{0f, 0f});
        long now = Util.getMillis();
        float dt = f[1] == 0f || now - (long) f[1] > 500 ? 0f : (now - (long) f[1]) / 1000f;
        f[1] = now;
        f[0] = Mth.clamp(f[0] + (airCharge(p) ? dt / FLIP_IN : -dt / FLIP_OUT), 0f, 1f);
        return f[0];
    }

    /** Насколько он уже перевёрнут стойкой: отсюда продолжает бросок Итачи. */
    static float upside(AbstractClientPlayer p) {
        float[] f = FLIPS.get(p.getId());
        return f == null ? 0f : ease(f[0]);
    }

    /** Переворот вокруг оси взгляда тела: лицо остаётся к цели, голова внизу. Раньше позы тела (BodyPose) — снаружи её стопки. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onFlipPre(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer p)) return;
        float k = ease(flip(p)), turn = spin(p);
        if (ItachiThrow.weight(p) > 0f) return; // переворот уже в его позе
        if (k <= 0.001f && turn == 0f) return;
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        FLIPPED.add(p.getId());
        float yaw = (float) Math.toRadians(Mth.rotLerp(event.getPartialTick(), p.yBodyRotO, p.yBodyRot));
        Vector3f forward = new Vector3f(-Mth.sin(yaw), 0f, Mth.cos(yaw));
        float mid = p.getBbHeight() * 0.5f;
        ps.translate(0f, mid, 0f);
        if (turn != 0f) ps.mulPose(new Quaternionf().rotationY(turn));
        ps.mulPose(new Quaternionf().rotationAxis(Mth.PI * k, forward));
        ps.translate(0f, -mid, 0f);
    }

    /** Веер: пока руки разводятся, тело делает оборот вокруг себя (вниз головой — вокруг той же вертикали). */
    private static float spin(AbstractClientPlayer p) {
        State s = STATES.get(p.getId());
        if (s == null || s.style != 3) return 0f;
        float t = time(s);
        return t < PULL || t > HOLD ? 0f : Mth.TWO_PI * ease((t - PULL) / (HOLD - PULL));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFlipPost(RenderPlayerEvent.Post event) {
        if (FLIPPED.remove(event.getEntity().getId())) event.getPoseStack().popPose();
    }

    // ------------------------------------------------------------------ от третьего лица

    /** Руки, а если стоит на земле — и ноги рисует слой: ванильные прячутся. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRenderPre(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer p) || !active(p)) return;
        State s = STATES.get(p.getId());
        PlayerModel<AbstractClientPlayer> m = event.getRenderer().getModel();
        m.leftArm.visible = m.rightArm.visible = m.leftSleeve.visible = m.rightSleeve.visible = false;
        boolean free = !p.isPassenger() && !p.isInWater() && BodyPose.run(p) <= 0.02f;
        s.body = free ? Math.max(ease(s.weight), kneel(s)) * (1f - MoveAnim.weight(p)) : 0f;
        // Поножи и ботинки не сгибаются: в них ноги просто расставлены.
        s.legs = s.body > 0.01f && p.getItemBySlot(EquipmentSlot.LEGS).isEmpty() && p.getItemBySlot(EquipmentSlot.FEET).isEmpty();
        if (s.legs) m.leftLeg.visible = m.rightLeg.visible = m.leftPants.visible = m.rightPants.visible = false;
    }

    /** Корпус, плечи и ноги модели после ванильной анимации (PlayerModelMixin, следом за MoveAnim). */
    public static void pose(PlayerModel<?> m, Player player) {
        if (!(player instanceof AbstractClientPlayer p) || !MoveAnim.drawing(p) || !active(p)) return;
        State s = STATES.get(p.getId());
        int right = s.side == HumanoidArm.RIGHT ? 1 : -1;
        float b = s.body, twist = at(s, TWIST_GUARD, TWIST_DRAWN[s.style], TWIST_THROWN[s.style]) * right * b;
        m.body.yRot = Mth.lerp(b, m.body.yRot, twist);
        for (int side = -1; side <= 1; side += 2) { // плечи идут за корпусом
            ModelPart arm = side < 0 ? m.rightArm : m.leftArm;
            arm.x = Mth.lerp(b, arm.x, side * 5f * Mth.cos(twist));
            arm.z = Mth.lerp(b, arm.z, -side * 5f * Mth.sin(twist));
        }
        float kn = kneel(s), walk = Math.min(1f, p.walkAnimation.speed() * 1.5f) * (1f - kn), drop = s.legs ? Mth.lerp(kn, DROP, KNEEL_DROP) * b : 0f;
        m.body.xRot = Mth.lerp(kn * b, m.body.xRot, KNEEL_LEAN);
        m.head.y += drop;
        m.body.y += drop;
        m.rightArm.y += drop;
        m.leftArm.y += drop;
        for (int i = 0; i < 2; i++) {
            ModelPart leg = i == 0 ? m.rightLeg : m.leftLeg;
            boolean front = (i == 0) == (right > 0);
            // Стопа: стоя — шаг вперёд или назад, на ходу — вслед за ванильным шагом.
            float foot = Mth.lerp(walk, front ? -STEP : STEP, Mth.sin(leg.xRot) * 9f), tall = 2f * BONE - DROP;
            float line = (float) Math.atan2(foot, tall), reach = Math.min(1f, (float) Math.hypot(foot, tall) / (2f * BONE)), knee = (float) Math.acos(reach);
            if (s.legs) {
                float[] kl = kneelLeg(front);
                s.knees[i][0] = Mth.lerp(kn, Mth.lerp(b, leg.xRot, line - knee), kl[0]);
                s.knees[i][1] = Mth.lerp(kn, 2f * knee * b, kl[1]);
                leg.y += drop;
            }
            leg.xRot = Mth.lerp(b, leg.xRot, line);
            leg.yRot = Mth.lerp(b, leg.yRot, (front ? 0.1f : 0.3f) * (i == 0 ? 1 : -1));
            leg.zRot = Mth.lerp(b, leg.zRot, (i == 0 ? 1 : -1) * WIDE);
        }
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
        // Плечи: нагрудник сидит на них, поэтому их ставим уже здесь.
        arm(m.rightArm, s, right > 0, 1, m.head.xRot);
        arm(m.leftArm, s, right < 0, -1, m.head.xRot);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
    }

    private static void arm(ModelPart part, State s, boolean blade, int side, float pitch) {
        float[] a = blade ? at(s, GUARD, DRAWN[s.style], THROWN[s.style]) : at(s, BACK, BACK_DRAWN[s.style], backThrow(s));
        float kn = kneel(s), w = Math.max(ease(s.weight), kn), follow = blade ? pitch * at(s, 0.5f, 0.3f, 1f) * (1f - kn) : 0f;
        if (kn > 0f) a = mix(a, blade ? KNEEL_ARM : KNEEL_BACK, kn);
        part.xRot = Mth.lerp(w, part.xRot, a[0] + follow);
        part.yRot = Mth.lerp(w, part.yRot, a[1] * side);
        part.zRot = Mth.lerp(w, part.zRot, a[2] * side);
    }

    /** Руки, ноги и кунай — из слоя HandAnimation. */
    static void render(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer p, PlayerModel<AbstractClientPlayer> m) {
        State s = STATES.get(p.getId());
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        ResourceLocation skin = p.getSkin().texture();
        int overlay = LivingEntityRenderer.getOverlayCoords(p, 0f);
        float w = Math.max(ease(s.weight), kneel(s));
        for (int side = 1; side >= -1; side -= 2) {
            HumanoidArm which = side > 0 ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
            boolean blade = which == s.side;
            // Во второй руке что-то есть — она прямая: предмет в ней рисует ваниль.
            float[] a = blade ? at(s, GUARD, DRAWN[s.style], THROWN[s.style]) : at(s, BACK, BACK_DRAWN[s.style], backThrow(s));
            if (kneel(s) > 0f) a = mix(a, blade ? KNEEL_ARM : KNEEL_BACK, kneel(s));
            float bend = !blade && !held(p, which).isEmpty() ? 0f : w;
            BentLimb arm = BentLimb.arm(side > 0, slim);
            arm.pose(side > 0 ? m.rightArm : m.leftArm, a[3] * bend, a[4] * bend * side, a[5] * bend * side);
            arm.render(ps, buffers, skin, light, overlay, p.isModelPartShown(side > 0 ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE));
            boolean fan = s.style >= 2 && time(s) < REST;
            if ((blade || fan && s.style == 3) && inHand(p, s)) {
                float[] d = at(s, BLADE_GUARD, BLADE_DRAWN[s.style], BLADE_THROWN[s.style]);
                Vector3f fist = arm.end();
                // Веер: все кунаи из хотбара между пальцами обеих рук (у чужого игрока видна только стопка в руке), лезвия расходятся.
                int all = p == Minecraft.getInstance().player ? net.chakrajutsu.item.KunaiVolley.inHotbar(p)
                        : Math.min(held(p, s.side).getCount(), net.chakrajutsu.item.KunaiVolley.FAN_MOST);
                int here = !fan ? 1 : s.style == 2 ? Math.max(1, all) : blade ? (all + 1) / 2 : all / 2;
                for (int i = 0; i < here; i++) {
                    float k = here == 1 ? 0f : (i / (float) (here - 1)) * 2f - 1f;
                    Vector3f to = new Vector3f(d[0] * side + 0.35f * k * side, -d[1] + 0.2f * k, -d[2]).rotateX(m.head.xRot * at(s, 0.5f, 0.3f, 1f));
                    ps.pushPose();
                    ps.translate(fist.x, fist.y, fist.z);
                    blade(ps, buffers, light, p, to, new Vector3f(0.45f * side, -1f, 0f), fan ? SIZE * 0.85f : SIZE);
                    ps.popPose();
                }
            }
        }
        if (!s.legs) return;
        for (int i = 0; i < 2; i++) {
            BentLimb leg = BentLimb.leg(i == 0);
            leg.pose(i == 0 ? m.rightLeg : m.leftLeg, s.knees[i][1], 0f, 0f);
            leg.lean(s.knees[i][0]);
            leg.render(ps, buffers, skin, light, overlay, p.isModelPartShown(i == 0 ? PlayerModelPart.RIGHT_PANTS_LEG : PlayerModelPart.LEFT_PANTS_LEG));
        }
    }

    /** Кунай в кулаке: остриё смотрит по to, плоская сторона — примерно по flat; начало координат — середина рукояти. */
    static void blade(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer p, Vector3f to, Vector3f flat, float size) {
        ps.mulPose(along(to, flat));
        ps.scale(size, size, size);
        float off = -GRIP / 16f / Mth.SQRT_OF_TWO;
        ps.translate(off, off, 0f);
        ItemStack stack = update(p).stack;
        Minecraft.getInstance().getItemRenderer().renderStatic(p, stack, ItemDisplayContext.NONE, false, ps, buffers, p.level(), light, OverlayTexture.NO_OVERLAY, p.getId());
    }

    /** Поворот, после которого диагональ рисунка предмета (рукоять слева внизу, остриё справа вверху) смотрит по to, а лицо рисунка — по flat. */
    static Quaternionf along(Vector3f to, Vector3f flat) {
        Vector3f d = new Vector3f(to).normalize(), f = new Vector3f(flat).sub(new Vector3f(d).mul(flat.dot(d))).normalize(), c = new Vector3f(d).cross(f);
        float h = 1f / Mth.SQRT_OF_TWO;
        // Столбцы — куда уходят оси x, y, z рисунка: x = (вдоль + поперёк) / √2, y = (вдоль − поперёк) / √2.
        Vector3f x = new Vector3f(d).add(c).mul(h), y = new Vector3f(d).sub(c).mul(h);
        return new Quaternionf().setFromNormalized(new Matrix3f(x, y, f));
    }

    // ------------------------------------------------------------------ от первого лица

    /** Кулак перед камерой {вбок от середины, вверх, вперёд со знаком минус, разворот руки°, наклон°}: стойка, замах, бросок; где ждёт за кадром. */
    private static final float[] EYE_GUARD = {0.17f, -0.2f, -0.52f, 15f, 0f};
    /** По стилям: слева направо; от правого виска вперёд; сверху вниз через весь экран; обе руки от середины в стороны. */
    private static final float[][] EYE_DRAWN = {{-0.12f, -0.12f, -0.45f, -40f, 0f}, {0.55f, 0.1f, -0.45f, 25f, 0f}, {0.18f, 0.19f, -0.58f, 10f, 0f}, {-0.1f, 0.04f, -0.6f, -20f, 0f}},
            EYE_THROWN = {{0.6f, -0.14f, -0.68f, 30f, 0f}, {0.06f, -0.06f, -0.8f, 0f, 0f}, {-0.05f, -0.42f, -0.6f, 0f, 0f}, {0.62f, -0.4f, -0.62f, 40f, 0f}};
    /** Вторая рука у Санина: ждёт за нижним краем экрана. */
    private static final float[] EYE_AWAY = {0.2f, -1f, -0.55f, 15f, 0f};
    /** Куда смотрит остриё перед камерой: {к середине, вверх, вперёд}. */
    private static final float[] EDGE_GUARD = {-0.85f, -0.1f, -0.35f};
    private static final float[][] EDGE_DRAWN = {{0.9f, 0.1f, 0.3f}, {0.2f, 0.8f, 0.4f}, {0.1f, 1f, -0.2f}, {-0.5f, 0.8f, -0.1f}},
            EDGE_THROWN = {{0.05f, 0.06f, 1f}, {0.05f, 0.06f, 1f}, {0.05f, -0.7f, 1f}, {0.05f, 0.06f, 1f}};

    /** true — эту руку нарисовала стойка. */
    static boolean renderFirstPerson(RenderHandEvent event, AbstractClientPlayer p) {
        if (!active(p)) return false;
        State s = STATES.get(p.getId());
        HumanoidArm which = event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
        // Санин бросает обеими руками: на время броска видна и вторая, если в ней нет чего-то другого.
        boolean blade = which == s.side;
        if (!blade && (s.style != 3 || time(s) >= REST || !held(p, which).isEmpty() && !(held(p, which).getItem() instanceof KunaiItem))) return false;
        event.setCanceled(true);
        int side = which == HumanoidArm.RIGHT ? 1 : -1;
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        float[] at = at(s, blade ? EYE_GUARD : EYE_AWAY, EYE_DRAWN[s.style], EYE_THROWN[s.style]), d = at(s, EDGE_GUARD, EDGE_DRAWN[s.style], EDGE_THROWN[s.style]);
        float lift = (1f - ease(s.weight)) * 0.6f;
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        HandAnimation.placeArm(ps, side, at, lift, slim);
        SplitArms.Arm arm = SplitArms.get(side > 0, slim);
        arm.reset(side > 0 ? -5f : 5f, slim ? 2.5f : 2f);
        arm.wrist(0f, 0f, 0f);
        arm.render(ps, event.getMultiBufferSource(), p.getSkin().texture(), event.getPackedLight(), OverlayTexture.NO_OVERLAY,
                p.isModelPartShown(side > 0 ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE));
        ps.popPose();
        if (inHand(p, s)) { // веер между пальцами — у Санина в обеих руках, у Бога шиноби в одной
            int all = s.style >= 2 && time(s) < REST ? Math.min(5, net.chakrajutsu.item.KunaiVolley.inHotbar(p)) : 1;
            int here = s.style != 3 || all < 2 ? blade ? Math.max(1, all) : 0 : blade ? (all + 1) / 2 : all / 2;
            for (int i = 0; i < here; i++) {
                float k = here == 1 ? 0f : i / (here - 1f) * 2f - 1f;
                ps.pushPose();
                ps.translate(at[0] * side, at[1] - lift, at[2]);
                blade(ps, event.getMultiBufferSource(), event.getPackedLight(), p, new Vector3f(-d[0] * side + 0.35f * k, d[1], -d[2]), new Vector3f(0.2f * side, 0.6f, 1f), SIZE_FIRST);
                ps.popPose();
            }
        }
        return true;
    }

    private KunaiStance() {}
}