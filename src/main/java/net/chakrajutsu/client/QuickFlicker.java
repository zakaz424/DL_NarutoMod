package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvents;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.Jutsu;
import net.chakrajutsu.jutsu.Targeting;
import net.chakrajutsu.chakra.Access;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.network.FlickerPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Телесное мерцание без печатей: техника входит в тело постепенно (Access.flickerReach) — двойное нажатие клавиши движения
 * переносит в эту сторону на чакре, собранной в ногах. Противник под прицелом: W W — прямо перед ним, S S — за спину. Прыжок дважды — вверх.
 * Ноги должны быть полны хотя бы наполовину (Limbs.flickerReady), иначе — отказ: тусклая вспышка у ступней.
 * Пока переносить рано или нечем, двойное нажатие быстро заряжает ноги для рывка. Владение и чакру проверяет сервер.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class QuickFlicker {
    /** Второе нажатие той же клавиши не позже этого (мс). */
    static final long DOUBLE_MS = 250;
    private static int last = -1;
    private static long lastAt;

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getAction() != GLFW.GLFW_PRESS || mc.player == null || mc.screen != null) return;
        var o = mc.options;
        var keys = new net.minecraft.client.KeyMapping[]{o.keyUp, o.keyLeft, o.keyDown, o.keyRight, o.keyJump};
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].matches(event.getKey(), event.getScanCode())) {
                // В бою тайдзюцу, пока особые приёмы готовы, их клавиши — приёмы (Duel); на откате двойное нажатие снова шуншин.
                if (i != UP && Duel.specialsReady() && Duel.specialKey(event.getKey(), event.getScanCode())) {
                    // Двойное S: первое нажатие — подсечка, второе сразу следом — шуншин за спину, он её отменяет (сервер, Taijutsu.cancelSweep).
                    long now = Util.getMillis();
                    if (i == 2 && last == 2 && now - lastAt <= DOUBLE_MS) {
                        tap(mc.player, i);
                        return;
                    }
                    last = i == 2 ? 2 : -1;
                    lastAt = now;
                    return;
                }
                tap(mc.player, i);
                return;
            }
        }
    }

    private static final int UP = 4;

    /** Прыжок дважды: с Shift и Ctrl это прыжок и рывок на чакре, в творческом — полёт, в воде плывут, с элитрами их раскрывают. */
    private static boolean upFree(LocalPlayer p) {
        var o = Minecraft.getInstance().options;
        return !o.keyShift.isDown() && !o.keySprint.isDown() && !p.getAbilities().mayfly && !p.isInWater() && !p.isInLava() && !p.onClimbable()
                && !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).canElytraFly(p);
    }

    /** Нажата клавиша движения: 0 — вперёд, 1 — влево, 2 — назад, 3 — вправо, 4 — прыжок (вверх). */
    static void tap(LocalPlayer p, int key) {
        if (key == UP && !upFree(p)) {
            last = -1;
            return;
        }
        long now = Util.getMillis();
        boolean twice = key == last && now - lastAt <= DOUBLE_MS;
        last = twice ? -1 : key; // третье нажатие подряд — уже новое первое
        lastAt = now;
        if (!twice || !able(p)) return;
        float mastery = Rank.jutsuScale(ClientState.count(Jutsu.BODY_FLICKER), Jutsu.BODY_FLICKER.requiredUses()), reach = Access.flickerReach(mastery);
        boolean jump = reach > 0f && Limbs.flickerReady(ClientMovement.legs(), ClientState.control);
        if (reach > 0f && !jump) refuse(p);
        if (!jump && ClientMovement.legs() >= Access.quickLegs(mastery, ClientState.control)) return;
        if (jump) ClientMovement.flickered(key == UP);
        var enemy = jump && key == 2 ? Targeting.aimed(p, reach * ClientMovement.swift()) : null;
        if (enemy != null && TargetDash.eyes() && !MistClient.hinders(p, enemy)) TargetDash.latchBack();
        PacketDistributor.sendToServer(new FlickerPayload(key == 0 ? 1 : key == 2 ? -1 : 0, key == 1 ? 1 : key == 3 ? -1 : 0, key == UP));
    }

    /** Шуншин без печатей уже вошёл в тело: двойное нажатие переносит. */
    static boolean learned() {
        return ClientState.isUnlocked(Jutsu.BODY_FLICKER)
                && Access.flickerReach(Rank.jutsuScale(ClientState.count(Jutsu.BODY_FLICKER), Jutsu.BODY_FLICKER.requiredUses())) > 0f;
    }

    /** Отказ виден не чаще этого (мс): двойное W — ещё и обычный бег. */
    private static final long REFUSE_MS = 1000;
    private static long refusedAt;

    /** Ноги в схеме тела мигают красным после отказа столько (мс) — дважды. */
    private static final long BLINK_MS = 450;
    private static long triedAt;

    /**
     * Насколько красны сейчас ноги в схеме тела (0…1): только сразу после того, как попробовал мерцание двойным нажатием, а чакры в ногах на него
     * не хватило. Просто мало чакры — не мигают.
     */
    static float warning(long now) {
        return blink(now - triedAt);
    }

    /** tried — сколько мс назад не вышло. */
    static float blink(long tried) {
        return tried >= 0 && tried < BLINK_MS && tried / 150 % 2 == 0 ? 0.9f : 0f;
    }

    private static final org.joml.Vector3f DULL = new org.joml.Vector3f(0.28f, 0.36f, 0.44f);

    /** Ноги полны меньше чем наполовину: тусклая вспышка у ступней и тихий щелчок, персонаж движется как обычно. */
    private static void refuse(LocalPlayer p) {
        long now = Util.getMillis();
        triedAt = now;
        if (now - refusedAt < REFUSE_MS) return;
        refusedAt = now;
        p.playSound(SoundEvents.DISPENSER_FAIL, 0.3f, 0.8f);
        var dust = new DustParticleOptions(DULL, 0.8f);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            net.chakrajutsu.effect.Fx.add(p.level(), dust, p.getX() + Math.cos(a) * 0.4, p.getY() + 0.08, p.getZ() + Math.sin(a) * 0.4, 0, 0, 0);
        }
    }

    /** Не мешает остальному: на стене, в окне ритма и с руками в печатях клавиши движения значат другое. */
    private static boolean able(LocalPlayer p) {
        if (KunaiStance.guards(p)) return false;
        return ClientState.isUnlocked(Jutsu.BODY_FLICKER) && !ClientState.faint && !ClientState.horror && !ClientState.infusing && !SealWheel.active() && !Duel.stunned()
                && !Lotus.active() && !ClientMovement.held() && !Rhythm.holding() && !Rhythm.clinging() && !TargetDash.striking()
                && !p.isSpectator() && !p.isPassenger() && !p.getAbilities().flying && !p.isFallFlying();
    }

    private QuickFlicker() {}
}