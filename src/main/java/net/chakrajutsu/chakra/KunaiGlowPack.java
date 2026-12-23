package net.chakrajutsu.chakra;

/**
 * Заряд куная для свечения на модели (client.KunaiGlow) одним числом: стихия (3 бита), сила 0…1 (8 бит), длина клинка ветра
 * в сотых блока (10 бит). 0 — свечения нет.
 */
public final class KunaiGlowPack {
    private KunaiGlowPack() {}

    public static int pack(int nature, float strength, float blade) {
        int s = Math.max(1, Math.min(255, Math.round(strength * 255f)));
        int b = Math.max(0, Math.min(1023, Math.round(blade * 100f)));
        return (nature & 7) | s << 3 | b << 11;
    }

    /** Свечение через age тиков после броска, если гаснет за ticks: сила плавно падает до нуля, стихия и клинок те же. 0 — погасло. */
    public static int fade(int packed, long age, int ticks) {
        if (packed == 0 || ticks <= 0 || age >= ticks) return 0;
        float left = 1f - Math.max(0, age) / (float) ticks;
        float s = strength(packed) * left;
        return s * 255f < 1f ? 0 : pack(nature(packed), s, blade(packed) * left);
    }

    public static int nature(int packed) { return packed & 7; }

    public static float strength(int packed) { return (packed >> 3 & 255) / 255f; }

    public static float blade(int packed) { return (packed >> 11 & 1023) / 100f; }
}
