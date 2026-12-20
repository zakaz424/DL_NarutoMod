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

    /** Отказ виден не чаще этого (мс): двойное W — ещё и обычный бег. */
    private static final long REFUSE_MS = 1000;
    private static long refusedAt;

    /** Ноги в схеме тела мигают после отказа столько (мс); пустеющие ноги напоминают о себе ещё столько после того, как чакра в них кончилась. */
    private static final long BLINK_MS = 900, DRY_MS = 4000;
    private static long triedAt, hadAt;

    /**
     * Насколько красны сейчас ноги в схеме тела (0…1): мерцание двойным нажатием уже умеет, а чакры в ногах на него не хватает. Пока в них что-то
     * есть или только что было — медленно и неярко; попробовал и не вышло — часто и ярко. Стоит без чакры — не мигает.
     */
    static float warning(long now) {
        if (!ClientState.isUnlocked(Jutsu.BODY_FLICKER)
                || Access.flickerReach(Rank.jutsuScale(ClientState.count(Jutsu.BODY_FLICKER), Jutsu.BODY_FLICKER.requiredUses())) <= 0f) return 0f;
        float legs = ClientMovement.legs();
        if (Limbs.flickerReady(legs, ClientState.control)) {
            hadAt = now;
            return 0f;
        }
        if (legs > 0.5f) hadAt = now;
        return blink(now - triedAt, now - hadAt);
    }

    /** tried — сколько мс назад не вышло, had — сколько мс назад в ногах ещё была чакра. */
    static float blink(long tried, long had) {
        if (tried >= 0 && tried < BLINK_MS) return tried / 150 % 2 == 0 ? 0.9f : 0f;
        if (had < 0 || had >= DRY_MS) return 0f;
        return 0.55f * (0.5f - 0.5f * (float) Math.cos(had == 0 ? Util.getMillis() / 900.0 * Math.PI * 2 : had / 900.0 * Math.PI * 2));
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
            p.level().addParticle(dust, p.getX() + Math.cos(a) * 0.4, p.getY() + 0.08, p.getZ() + Math.sin(a) * 0.4, 0, 0, 0);
        }
    }

    /** Не мешает остальному: на стене, в окне ритма и с руками в печатях клавиши движения значат другое. */
    private static boolean able(LocalPlayer p) {
        if (KunaiStance.guards(p)) return false;
        return ClientState.isUnlocked(Jutsu.BODY_FLICKER) && !ClientState.faint && !ClientState.horror && !ClientState.infusing && !SealWheel.active()
                && !Lotus.active() && !ClientMovement.held() && !Rhythm.holding() && !Rhythm.clinging() && !TargetDash.striking()
                && !p.isSpectator() && !p.isPassenger() && !p.getAbilities().flying && !p.isFallFlying();
    }

    private QuickFlicker() {}
}