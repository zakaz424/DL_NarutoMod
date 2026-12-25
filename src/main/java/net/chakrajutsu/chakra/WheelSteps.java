package net.chakrajutsu.chakra;

/**
 * Колесо мыши → деления ползунка (хозяин 23.12, 0.9.0.6: «ползунок иногда проскакивает два деления»). Мышь с плавной или «высокоточной»
 * прокруткой шлёт на один щелчок несколько событий с долями (0,5 + 0,5), одно с delta 2 или повтор того же щелчка через считаные мс.
 * <p>0.9.0.17 (хозяин 25.12: «ползунок крутится медленнее, если кручу быстро»): прежде всё в ту же сторону раньше 60 мс после деления глоталось,
 * и при быстром вращении деления терялись. Теперь гасится только дубль одного щелчка: доли копятся до целого, а повтор раньше DUP_MS после
 * деления, сделанного после паузы, — тот же щелчок. Пока колесо крутят без пауз, считается каждый щелчок (и delta 2 — за два).
 */
public final class WheelSteps {
    /** Повтор раньше этого после деления, начатого с паузы, — дубль того же щелчка. */
    public static final long DUP_MS = 12;
    /** Дольше этого без событий — пауза: следующий щелчок «первый» (delta 2 у него — одно деление). */
    public static final long PAUSE_MS = 150;
    private double acc;
    private long lastEventAt = Long.MIN_VALUE / 2, lastStepAt = Long.MIN_VALUE / 2;
    private int lastDir;
    private boolean stepAfterPause;

    /** Сколько делений сдвинуть (со знаком) за событие колеса с этим delta в момент now (мс). */
    public int step(double delta, long now) {
        if (delta == 0 || Double.isNaN(delta)) return 0;
        int dir = delta > 0 ? 1 : -1;
        boolean turned = dir != lastDir;
        boolean pause = turned || now - lastEventAt >= PAUSE_MS;
        if (turned) acc = 0;
        lastDir = dir;
        lastEventAt = now;
        if (!turned && stepAfterPause && now - lastStepAt < DUP_MS && Math.abs(delta) >= 0.999) { // дубль первого щелчка
            stepAfterPause = false;
            acc = 0;
            return 0;
        }
        acc += delta;
        if (Math.abs(acc) < 0.999) return 0;
        int n = pause ? 1 : Math.max(1, (int) Math.floor(Math.abs(acc) + 1.0E-3));
        acc = 0;
        stepAfterPause = pause;
        lastStepAt = now;
        return dir * n;
    }
}