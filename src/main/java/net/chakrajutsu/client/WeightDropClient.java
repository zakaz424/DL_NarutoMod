package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.chakrajutsu.network.WeightDropPayload;

/**
 * Сброс гирь, клиент: короткая поза после выброса (гири в вытянутых руках — уронил, руки опускаются, ~0,5 с); дрожь у тех, кто рядом.
 * С 0.9.1.6 гири сбрасывают, выбросив их из инвентаря, а не клавишей: наклон и подъём (начало прежней позы) больше не играются.
 */
public final class WeightDropClient {
    /** Когда начал (мс) — по игрокам. */
    private static final Map<Integer, Long> POSE = new HashMap<>();
    /** Поза длится, мс: до HOLD тиков сервера и немного после удара. */
    private static final long BEND = 380, LIFT = 700, LAST = 1500, DROP_FROM = 1000;

    private WeightDropClient() {}

    public static void on(WeightDropPayload m) {
        Minecraft mc = Minecraft.getInstance();
        if (m.phase() == WeightDropPayload.START) POSE.put(m.entity(), Util.getMillis() - DROP_FROM); // гири выброшены из инвентаря: только конец позы — держал и уронил
        else if (m.phase() == WeightDropPayload.THUD && mc.player != null) {
            double d = mc.player.position().distanceTo(new net.minecraft.world.phys.Vec3(m.x(), m.y(), m.z()));
            double radius = 6 + 6 * m.power();
            if (d < radius) LandingFx.shake((float) Mth.clamp((1.0 - d / radius) * (0.5 + 0.5 * m.power()), 0.15, 1.0));
        }
    }

    /** Для автотестов клиента: идёт ли поза. */
    public static boolean posing(int id) {
        Long t = POSE.get(id);
        return t != null && Util.getMillis() - t < LAST;
    }

    /** После ванильной анимации (PlayerModelMixin). */
    public static void pose(PlayerModel<?> m, LivingEntity e) {
        Long t0 = POSE.get(e.getId());
        if (t0 == null) return;
        long t = Util.getMillis() - t0;
        if (t > LAST) {
            POSE.remove(e.getId());
            return;
        }
        float bend, arms;
        if (t < BEND) { // наклон, руки к коленям
            float k = t / (float) BEND;
            bend = 0.55f * k;
            arms = -0.4f * k;
        } else if (t < LIFT) { // выпрямился, гири в вытянутых руках
            float k = (t - BEND) / (float) (LIFT - BEND);
            bend = 0.55f * (1 - k);
            arms = Mth.lerp(k, -0.4f, -1.45f);
        } else if (t < 1100) { // держит
            bend = 0f;
            arms = -1.45f;
        } else { // уронил — руки опускаются
            float k = Math.min(1f, (t - 1100) / 250f);
            bend = 0f;
            arms = Mth.lerp(k, -1.45f, 0f);
        }
        m.body.xRot += bend;
        m.head.y += bend * 3f;
        m.body.y += bend * 2f;
        m.rightArm.xRot = arms - bend;
        m.leftArm.xRot = arms - bend;
        m.rightArm.zRot = -0.08f;
        m.leftArm.zRot = 0.08f;
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.jacket.copyFrom(m.body);
        m.hat.copyFrom(m.head);
    }
}