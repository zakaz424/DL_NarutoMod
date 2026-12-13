package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.Jutsu;
import net.chakrajutsu.jutsu.JutsuServer;
import net.chakrajutsu.jutsu.Targeting;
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
 * Телесное мерцание без печатей: техника стала частью тела (ранг владения от Джонина) — двойное нажатие клавиши движения
 * переносит в эту сторону на чакре, собранной в ногах. Противник под прицелом: W W — прямо перед ним, S S — за спину. Прыжок дважды — вверх.
 * До Джонина двойное нажатие только быстро заряжает ноги для рывка. Ранг и чакру проверяет сервер.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class QuickFlicker {
    /** Второе нажатие той же клавиши не позже этого (мс). */
    static final long DOUBLE_MS = 250;
    /** Дальше этого мерцание не переносит (JutsuEffects.bodyFlicker). */
    private static final double REACH = 10;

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
        boolean jump = rank().ordinal() >= JutsuServer.QUICK_FLICKER.ordinal();
        if (jump ? ClientMovement.legs() < Jutsu.BODY_FLICKER.minChakra : ClientMovement.legs() >= Limbs.quickLegs(Rank.jutsuScale(ClientState.count(Jutsu.BODY_FLICKER), Jutsu.BODY_FLICKER.requiredUses()))) return;
        if (jump) ClientMovement.flickered(key == UP);
        if (jump && key == 2 && Targeting.aimed(p, REACH) != null) TargetDash.latchBack();
        PacketDistributor.sendToServer(new FlickerPayload(key == 0 ? 1 : key == 2 ? -1 : 0, key == 1 ? 1 : key == 3 ? -1 : 0, key == UP));
    }

    private static Rank rank() {
        return Rank.forJutsu(ClientState.count(Jutsu.BODY_FLICKER), Jutsu.BODY_FLICKER.requiredUses());
    }

    /** Не мешает остальному: на стене, в окне ритма и с руками в печатях клавиши движения значат другое. */
    private static boolean able(LocalPlayer p) {
        return ClientState.isUnlocked(Jutsu.BODY_FLICKER) && !ClientState.faint && !ClientState.horror && !ClientState.infusing && !SealWheel.active()
                && !Lotus.active() && !ClientMovement.held() && !Rhythm.holding() && !Rhythm.clinging() && !TargetDash.striking()
                && !p.isSpectator() && !p.isPassenger() && !p.getAbilities().flying && !p.isFallFlying();
    }

    private QuickFlicker() {}
}