package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.network.HandPosePayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Тело, когда набирают воздух для огненного шара и выдувают его: у игроков и двойников. Поза — BreathPose, огонь — FireFx. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class BreathAnim {
    /** Сколько мс рука ещё у рта после выдоха. */
    private static final int LINGER = 160;

    private static final class State {
        final BreathPose pose = new BreathPose();
        long last;
        float weight = 1f, still = 1f;
        boolean acts;
    }

    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();
    private static final Map<Integer, Long> BLEW = new HashMap<>();
    /** Своя клавиша отпущена, а сервер ещё не ответил огнём: столько мс руки ждут в Тигре, а не падают. */
    private static final int WAIT = 300;
    private static long infused;

    /** Свой игрок вливает чакру в огненный шар. */
    static void infuses() {
        infused = Util.getMillis();
    }

    static boolean waits() {
        return Util.getMillis() - infused < WAIT;
    }

    /** Дует огонь или только что перестал: рука у рта. */
    static boolean breathes(LivingEntity e) {
        long now = Util.getMillis();
        if (FireFx.blows(e.getId())) {
            BLEW.put(e.getId(), now);
            if (e == Minecraft.getInstance().player) infused = 0;
            return true;
        }
        Long was = BLEW.get(e.getId());
        return was != null && now - was < LINGER;
    }

    /** Поза верха тела этого кадра; null — стоит как обычно. */
    static BreathPose of(LivingEntity who) {
        State s = STATES.get(who);
        return s != null && s.pose.busy() && Util.getMillis() - s.last < 200 && !FirstPersonBody.drawing ? s.pose : null;
    }

    /** После обычной позы и до рук: корпус, голова и ноги. */
    public static void pose(PlayerModel<?> m, LivingEntity who) {
        if (FirstPersonBody.drawing) return;
        AbstractClientPlayer p = who instanceof AbstractClientPlayer q ? q : null;
        int[] hands = p != null ? HandAnimation.poseOf(p) : who instanceof net.chakrajutsu.entity.CloneEntity c ? CloneRenderer.pose(c) : null;
        if (hands == null) return;
        boolean blows = FireFx.blows(who.getId()), inhales = !blows && hands[0] == HandPosePayload.INFUSING && hands[1] == HandSeal.TIGER.ordinal();
        State s = STATES.get(who);
        if (s == null) {
            if (!blows && !inhales) return;
            STATES.put(who, s = new State());
        }
        long now = Util.getMillis();
        float dt = s.last == 0 ? .016f : Math.min(.1f, (now - s.last) / 1000f);
        s.last = now;
        s.acts = blows || inhales;
        s.pose.step(dt, inhales, blows);
        if (!s.pose.busy()) {
            STATES.remove(who);
            return;
        }
        boolean free = !who.isCrouching() && !who.isSwimming() && !who.isFallFlying() && !who.isSleeping()
                && (p == null || BodyPose.sit(p) <= 0f && BodyPose.run(p) <= .02f && MoveAnim.weight(p) <= 0f && HandAnimation.grabSide(p) < 0 && BijuPose.four(p) <= 0f);
        boolean stands = free && !who.isPassenger() && who.walkAnimation.speed() < .08f && (who.onGround() || p != null && BodyPose.onWall(p));
        s.weight = Mth.clamp(s.weight + (free ? dt : -dt) / .1f, 0f, 1f);
        s.still = Mth.clamp(s.still + (stands ? dt : -dt) / .12f, 0f, 1f);
        s.pose.solve(s.weight, s.still);
        float k = s.weight * s.pose.shown();
        if (k <= 0f) return;
        NinjaLeaps.put(m.body, k, true, s.pose.body, BijuGait.WAIST, .8f, 0f);
        m.body.xScale = m.body.zScale = s.pose.chest;
        m.head.setPos(Mth.lerp(k, m.head.x, s.pose.head.at.x), Mth.lerp(k, m.head.y, s.pose.head.at.y), Mth.lerp(k, m.head.z, s.pose.head.at.z));
        m.head.xRot += s.pose.nod;
        if (s.still > 0f && !who.isPassenger()) {
            NinjaLeaps.put(m.rightLeg, k * s.still, true, s.pose.legs[BijuGait.RIGHT], BijuGait.KNEE, 1.2f, 0f);
            NinjaLeaps.put(m.leftLeg, k * s.still, true, s.pose.legs[BijuGait.LEFT], BijuGait.KNEE, 1.2f, 0f);
        }
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    /** Дует туда, куда смотрит: тело доворачивается за головой, иначе рука не достала бы до рта. */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        long now = Util.getMillis();
        BLEW.values().removeIf(t -> now - t > 1000);
        STATES.forEach((e, s) -> {
            if (!s.acts || now - s.last > 200 || e.isPassenger() || e instanceof AbstractClientPlayer p && (BodyPose.onWall(p) || HandAnimation.grabSide(p) >= 0)) return;
            e.yBodyRot += Mth.wrapDegrees(e.yHeadRot - e.yBodyRot) * .4f;
        });
    }

    private BreathAnim() {}
}
