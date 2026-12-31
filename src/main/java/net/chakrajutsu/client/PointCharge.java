package net.chakrajutsu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.network.PointChargePayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * ПКМ по печати в колесе заряжает её точку (0.9.1.5, идея хозяина 25.12: «пкм по печати обезьяны заряжает руки. Можна расширить эту идею
 * для всех точек»). Пока держишь ПКМ, чакра идёт только в эту точку, если печать в стойке; нет в стойке — подсказка, колесо остаётся.
 * Обезьяна — как раньше (ладонь и оружие), концентрация — в центре. ПКМ завершает и цепочку техники, а курсор в этот миг стоит на последней
 * печати, поэтому заряд точки — только если в цепочке не больше одной печати и это печать под курсором; иначе ПКМ работает как раньше.
 * В режиме стойки ПКМ, как раньше, собирает стойку. Пробная схема: выключается в меню мода («Экран»).
 */
public final class PointCharge {
    private static int held = -1;

    static boolean holding() {
        return held >= 0;
    }

    /** Печать, точку которой свой игрок сейчас заряжает (ПКМ по печати стойки), иначе −1; держится до отпускания ПКМ, даже когда точка полная. Обезьяна идёт своей веткой (ладонь, оружие): для неё −1. */
    public static int seal() {
        return held;
    }


    /** Подходит ли ПКМ сейчас для заряда точки (колесо открыто). */
    static boolean wants() {
        if (!ClientConfig.Switch.POINT_CHARGE.on() || ClientState.legacyKeys || SealWheel.stance() || SealWheel.zone() != 2) return false;
        int s = SealWheel.hovered();
        if (s < 0 || s == HandSeal.MONKEY.ordinal()) return false;
        var chain = SealWheel.chain();
        if (chain.isEmpty()) return true;
        // Печать уже сложилась (одна в цепочке): не в стойке — ПКМ, как раньше, завершает технику (один Тигр — шуншин).
        return chain.size() == 1 && chain.get(0).ordinal() == s && StanceMove.has(HandSeal.values()[s]);
    }

    /** ПКМ по печати: в стойке — колесо закрывается, заряд пошёл; нет — подсказка. */
    static void begin(Minecraft mc) {
        HandSeal s = HandSeal.values()[SealWheel.hovered()];
        if (!StanceMove.has(s)) {
            mc.player.displayClientMessage(Component.translatable("msg.chakrajutsu.point_not_in_stance"), true);
            return;
        }
        SealWheel.cancel();
        held = s.ordinal();
        PacketDistributor.sendToServer(new PointChargePayload(held));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.4f));
    }

    static void tick(Minecraft mc) {
        if (held < 0) return;
        if (mc.player == null || ClientState.faint || !mc.options.keyUse.isDown() || SealWheel.active()) {
            held = -1;
            if (mc.player != null) PacketDistributor.sendToServer(new PointChargePayload(-1));
        }
    }

    private PointCharge() {}
}