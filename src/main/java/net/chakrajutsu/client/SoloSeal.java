package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.SoloSeals;
import net.chakrajutsu.network.SoloSealPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/** Одиночная печать по ЛКМ, сторона клиента: удержание и поза (SoloSeals — сервер). */
final class SoloSeal {
    private static int seal = -1;
    private static long since;
    private static final long[] readyAt = new long[HandSeal.values().length];

    static boolean holding() {
        return seal >= 0;
    }

    static int seal() {
        return seal;
    }

    /** Другим печать видна, кроме уровня Бога шиноби (как в колесе). */
    static boolean shownToOthers() {
        return seal >= 0 && !SealWheel.god(HandSeal.values()[seal]);
    }

    /** ЛКМ по печати в колесе. false — нельзя сейчас (колесо остаётся). */
    static boolean begin(Minecraft mc, int s) {
        if (s < 0 || s >= readyAt.length || mc.player == null) return false;
        if (Duel.active()) {
            mc.player.displayClientMessage(Component.translatable("msg.chakrajutsu.solo_taijutsu"), true);
            return false;
        }
        if (Util.getMillis() < readyAt[s]) {
            mc.player.displayClientMessage(Component.translatable("msg.chakrajutsu.solo_cooldown"), true);
            return false;
        }
        seal = s;
        since = Util.getMillis();
        SealWheel.cancel();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
        return true;
    }

    static void tick(Minecraft mc) {
        if (seal < 0) return;
        if (mc.player == null || ClientState.faint || Duel.active() || SealWheel.active()) {
            seal = -1;
            return;
        }
        if (mc.options.keyAttack.isDown()) return;
        long now = Util.getMillis();
        if (now - since >= SoloSeals.FOLD_MS) {
            PacketDistributor.sendToServer(new SoloSealPayload(seal));
            long cd = SoloSeals.cooldownMs(HandSeal.values()[seal]);
            if (cd > 0) readyAt[seal] = now + cd;
        }
        seal = -1;
    }

    static void reset() {
        seal = -1;
        java.util.Arrays.fill(readyAt, 0);
    }

    private SoloSeal() {}
}