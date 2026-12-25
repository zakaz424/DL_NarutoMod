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
public final class SoloSeal {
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
        if (s == HandSeal.MONKEY.ordinal()) return false; // у Обезьяны навыка по ЛКМ нет: ничего, без звука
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
        }
        seal = -1;
    }

    /** До какого времени (мс) действует навык печати у себя. */
    private static final long[] until = new long[HandSeal.values().length];
    private static final int[] extra = new int[HandSeal.values().length];

    /** Сервер: печать сработала. */
    public static void onFx(net.chakrajutsu.network.SoloSealFxPayload fx) {
        if (fx.seal() < 0 || fx.seal() >= until.length) return;
        long now = Util.getMillis();
        readyAt[fx.seal()] = now + fx.cooldownMs();
        until[fx.seal()] = now + fx.ticks() * 50L;
        extra[fx.seal()] = fx.extra();
        SoloSkills.start(Minecraft.getInstance(), HandSeal.values()[fx.seal()], fx.extra());
    }

    /** Действует ли навык печати у себя (по сообщению сервера). */
    static boolean on(HandSeal s) {
        return Util.getMillis() < until[s.ordinal()];
    }

    static int extra(HandSeal s) {
        return extra[s.ordinal()];
    }

    static void reset() {
        java.util.Arrays.fill(until, 0);
        seal = -1;
        java.util.Arrays.fill(readyAt, 0);
    }

    private SoloSeal() {}
    /** Цвет силуэта при импульсе Птицы — чакра (HudStyle.CHAKRA). */
    public static final int PULSE_COLOR = 0x3FA9FF;

    /**
     * Импульс одиночной Птицы: живые в радиусе обведены силуэтом сквозь стены (контур, как у тумана и противника под ударом).
     * Пятна у сердца при этом рисует MobSense; одного пятна за стеной было почти не видно (кадр 25.12).
     */
    public static boolean pulseSilhouette(net.minecraft.world.entity.Entity e) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || e == mc.player || !(e instanceof net.minecraft.world.entity.LivingEntity l) || !l.isAlive() || e.isInvisible()) return false;
        if (!on(HandSeal.BIRD) || SoloSkills.hiddenFromPulse(l)) return false;
        return e.distanceTo(mc.player) <= extra(HandSeal.BIRD);
    }
}