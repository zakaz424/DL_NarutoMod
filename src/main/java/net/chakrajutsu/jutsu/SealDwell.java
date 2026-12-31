package net.chakrajutsu.jutsu;

/**
 * Сколько курсор простоял на печати в колесе, если колесо видит его только раз в кадр.
 * Вход и уход курсора случаются между кадрами; берём середину между кадрами, а не момент кадра:
 * иначе при 15–30 кадрах в секунду печать надо держать на 1–2 кадра дольше, а ушедшую сразу после holdMs — теряем.
 */
public final class SealDwell {
    /** Кадр позже этого после прошлого — колесо было закрыто или игра стояла: середину не берём. */
    public static final long GAP_MS = 250;

    private SealDwell() {}

    /** Оценка момента, когда курсор пересёк границу печати между прошлым кадром и этим. */
    public static long mid(long lastFrame, long time) {
        return lastFrame > 0 && time - lastFrame >= 0 && time - lastFrame < GAP_MS ? (lastFrame + time) / 2 : time;
    }

    /** Печать, с которой курсор только что ушёл, простояла не меньше hold — её надо засчитать, хотя кадр с ней уже прошёл. */
    public static boolean heldBeforeLeaving(long enter, long left, long hold) {
        return left - enter >= hold;
    }
}
