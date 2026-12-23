package net.chakrajutsu.chakra;

/**
 * Колесо мыши → деления ползунка (хозяин 23.12, 0.9.0.6: «ползунок иногда проскакивает два деления»). Мышь с плавной или «высокоточной»
 * прокруткой шлёт на один щелчок несколько событий с долями (0,5 + 0,5) или одно с delta 2 — каждое раньше двигало ползунок на деление.
 * Теперь доли копятся до целого, одно событие двигает не больше чем на одно деление, а второе в ту же сторону раньше STEP_MS после
 * первого — продолжение того же щелчка.
 */
public final class WheelSteps {
    public static final long STEP_MS = 60;
    private double acc;
    private long lastAt = Long.MIN_VALUE / 2;
    private int lastDir;

    /** Сколько делений сдвинуть (−1, 0, 1) за событие колеса с этим delta в момент now (мс). */
    public int step(double delta, long now) {
        if (delta == 0 || Double.isNaN(delta)) return 0;
        int dir = delta > 0 ? 1 : -1;
        if (dir != lastDir) acc = 0;
        if (dir == lastDir && now - lastAt < STEP_MS) { // тот же щелчок: доли и повторы не считаем
            acc = 0;
            return 0;
        }
        acc += delta;
        if (Math.abs(acc) < 0.999) return 0;
        acc = 0;
        lastDir = dir;
        lastAt = now;
        return dir;
    }
}