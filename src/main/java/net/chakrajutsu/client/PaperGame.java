package net.chakrajutsu.client;

/**
 * Одна игра тренировки стихии на листе бумаги (0.9.1.10): своя на каждую стихию, все мышью (курсор — чакра в листе) и клавишей чакры.
 * Время — в миллисекундах (Util.getMillis), поэтому попадание не зависит от числа кадров. Координаты листа: u, v от −1 до 1, v вниз.
 */
interface PaperGame {
    int RUNNING = 0, WON = 1, LOST = -1;

    /** Каждый кадр: где сейчас курсор. */
    void frame(long now, float cu, float cv);

    /** Нажата клавиша чакры (момент нажатия и курсор в этот миг). */
    void press(long at, float cu, float cv);

    /** Клавиша чакры зажата или отпущена (для стихий, что учат ровным потоком). */
    default void hold(long now, boolean down) {}

    /** Клавиша чакры отпущена (момент и курсор): молния засчитывает искру по отпусканию. true — отпускание идёт в счёт нажатий (сервер берёт за него чакру). */
    default boolean release(long at, float cu, float cv) { return false; }

    /** Толчок курсора от самой игры (земля: лист дрожит и сталкивает мышь), в единицах листа за кадр. */
    default float[] push(long now) { return null; }

    int state();

    /** Сколько попаданий засчитано (сервер сверяет). */
    int hits();

    /** Нарисовать лист в буфер ARGB размером PaperTrain.SIZE × PaperTrain.SIZE. */
    void paint(int[] px, long now, float cu, float cv);

    /** Подсказка словами для первых листов (ключ перевода, %s — клавиша чакры). */
    String hintKey();
}
