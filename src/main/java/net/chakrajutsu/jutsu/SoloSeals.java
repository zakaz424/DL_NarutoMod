package net.chakrajutsu.jutsu;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.chakra.ModAttachments;

/**
 * Одиночная печать по ЛКМ (0.9.1.5, хозяин 25.12: «сейчас вообще нет соло печати через лкм… это просто показывает прошлую стойку»).
 * ЛКМ по печати в колесе, зажал: колесо закрывается, рука складывает эту печать и держит, пока держишь ЛКМ (бегать можно, чакру удержание
 * не тратит, другие видят печать, кроме уровня Бога шиноби). Отпустил — эффект печати, потом её откат. В тайдзюцу не работает.
 * Сами навыки 12 печатей ещё не приняты (таблица у координатора): пока у всех эффекта нет и отката нет.
 */
public final class SoloSeals {
    /** Меньше столько держал — печать не успела сложиться, ничего не будет. */
    public static final long FOLD_MS = 200;

    /** Откат печати после эффекта (мс); 0 — у печати ещё нет навыка. Общий для клиента (подсказка) и сервера (решает). */
    public static long cooldownMs(HandSeal seal) {
        return 0;
    }

    private static final Map<UUID, long[]> READY = new ConcurrentHashMap<>();

    /** Клиент отпустил ЛКМ с одиночной печатью. */
    public static void onRelease(ServerPlayer p, int id) {
        if (id < 0 || id >= HandSeal.values().length || p.isSpectator()) return;
        var st = p.getData(ModAttachments.CAST);
        if (st.faint) return;
        HandSeal seal = HandSeal.values()[id];
        long now = System.currentTimeMillis();
        long[] ready = READY.computeIfAbsent(p.getUUID(), k -> new long[HandSeal.values().length]);
        if (now < ready[id]) return;
        if (apply(p, seal)) ready[id] = now + cooldownMs(seal);
    }

    /** Эффект печати; false — у печати пока нет навыка. */
    private static boolean apply(ServerPlayer p, HandSeal seal) {
        return false;
    }

    public static void forget(ServerPlayer p) {
        READY.remove(p.getUUID());
    }

    private SoloSeals() {}
}