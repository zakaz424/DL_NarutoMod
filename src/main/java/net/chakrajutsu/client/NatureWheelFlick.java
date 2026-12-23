package net.chakrajutsu.client;

import net.chakrajutsu.chakra.Nature;

/** Направление флика в колесе стихий (NatureWheel) без клиентских классов: считается и в автотестах на сервере. */
public final class NatureWheelFlick {
    /** Сверху по часовой: огонь, ветер, молния, земля, вода (круг, где каждая сильнее следующей). */
    static final Nature[] AROUND = {Nature.FIRE, Nature.WIND, Nature.LIGHTNING, Nature.EARTH, Nature.WATER};
    /** Порог флика в пикселях экрана: меньший сдвиг ничего не выбирает. */
    public static final double FLICK = 24;

    /** Куда указывает сдвиг мыши (dx, dy) в пикселях экрана; null — меньше FLICK. */
    public static Nature at(double dx, double dy) {
        if (dx * dx + dy * dy < FLICK * FLICK) return null;
        double step = Math.PI * 2 / AROUND.length, angle = Math.atan2(dy, dx) + Math.PI / 2 + step / 2;
        angle = (angle % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2);
        return AROUND[(int) (angle / step) % AROUND.length];
    }

    private NatureWheelFlick() {}
}
