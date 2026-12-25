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
        return seal >= 0 && Util.getMillis() - since < SHOW_MS;
    }

    static int seal() {
        return seal;
    }

    /** Руки показывают одиночную печать столько (мс) от нажатия; навык уходит на сервер, когда печать сложилась (FOLD_MS). Держать ЛКМ не нужно (автор 25.12). */
    static final long SHOW_MS = 500;
    private static boolean sent;
    /** ЛКМ, нажатая по печати, ещё зажата: до отпускания она не бьёт и не копает. */
    private static boolean swallow;

    static boolean swallowing() {
        return swallow;
    }

    /** Другим печать видна, кроме уровня Бога шиноби (как в колесе). */
    static boolean shownToOthers() {
        return holding() && !SealWheel.god(HandSeal.values()[seal]);
    }

    /**
     * ЛКМ по печати в колесе: колесо закрывается сразу, в момент нажатия, при любом исходе (автор 25.12: «лкм сразу закрывает»);
     * само заново не откроется, пока клавишу колеса не нажмут ещё раз (ClientEvents.wheelLatch). false — не сложилась.
     */
    static boolean begin(Minecraft mc, int s) {
        if (s < 0 || s >= readyAt.length || mc.player == null) return false;
        SealWheel.cancel();
        swallow = true;
        if (s == HandSeal.MONKEY.ordinal()) { // у Обезьяны навыка по ЛКМ нет: её заряд — на ПКМ
            mc.player.displayClientMessage(Component.translatable("msg.chakrajutsu.solo_monkey"), true);
            SoloHud.refuse(s, false);
            return false;
        }
        if (Duel.active()) {
            mc.player.displayClientMessage(Component.translatable("msg.chakrajutsu.solo_taijutsu"), true);
            SoloHud.refuse(s, true);
            return false;
        }
        if (Util.getMillis() < readyAt[s]) {
            SoloHud.refuse(s, true);
            return false;
        }
        seal = s;
        since = Util.getMillis();
        sent = false;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
        return true;
    }

    static void tick(Minecraft mc) {
        if (swallow && !mc.options.keyAttack.isDown()) swallow = false;
        if (seal < 0) return;
        if (mc.player == null || ClientState.faint || Duel.active()) {
            seal = -1;
            return;
        }
        long now = Util.getMillis();
        if (!sent && now - since >= SoloSeals.FOLD_MS) {
            sent = true;
            PacketDistributor.sendToServer(new SoloSealPayload(seal));
        }
        if (sent && now - since >= SHOW_MS) seal = -1;
    }
    /** До какого времени (мс) действует навык печати у себя. */
    private static final long[] until = new long[HandSeal.values().length];
    private static final int[] extra = new int[HandSeal.values().length];

    /** Сервер: печать сработала. */
    public static void onFx(net.chakrajutsu.network.SoloSealFxPayload fx) {
        if (fx.seal() < 0 || fx.seal() >= until.length) return;
        if (fx.ticks() < 0) { // сервер отказал (нет чакры, откат): значок вздрагивает
            SoloHud.refuse(fx.seal(), true);
            return;
        }
        long now = Util.getMillis();
        readyAt[fx.seal()] = now + fx.cooldownMs();
        until[fx.seal()] = now + fx.ticks() * 50L;
        cdMs[fx.seal()] = fx.cooldownMs();
        durMs[fx.seal()] = fx.ticks() * 50L;
        extra[fx.seal()] = fx.extra();
        SoloSkills.start(Minecraft.getInstance(), HandSeal.values()[fx.seal()], fx.extra());
        SoloHud.done(fx.seal());
    }

    /** Откат печати у себя: 0 — готова, 1 — только что сложена. */
    static float cooling(int s) {
        long now = Util.getMillis(), left = readyAt[s] - now;
        return left <= 0 || cdMs[s] <= 0 ? 0f : Math.min(1f, left / (float) cdMs[s]);
    }

    /** Доля оставшегося действия навыка: 1 — только что, 0 — кончился. */
    static float lasting(int s) {
        long left = until[s] - Util.getMillis();
        return left <= 0 || durMs[s] <= 0 ? 0f : Math.min(1f, left / (float) durMs[s]);
    }

    private static final long[] cdMs = new long[HandSeal.values().length], durMs = new long[HandSeal.values().length];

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
        swallow = false;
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