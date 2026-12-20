package net.chakrajutsu.chakra;

import java.util.Locale;

import net.minecraft.network.chat.Component;

/**
 * Искусства шиноби — скрытые навыки 0…1 с рангами, как контроль. Работают пока тайдзюцу, кендзюцу, сенсорика и сюрикендзюцу (последнее хранится
 * отдельным полем ChakraData.shuriken); остальные — заглушки на будущее: видны в дневнике и команде уровней, но ничего не дают.
 */
public enum Art {
    NINJUTSU("ninjutsu", "ниндзюцу"),
    GENJUTSU("genjutsu", "гендзюцу"),
    TAIJUTSU("taijutsu", "тайдзюцу"),
    KENJUTSU("kenjutsu", "кендзюцу"),
    SHURIKENJUTSU("shuriken", "сюрикен"),
    BUKIJUTSU("bukijutsu", "букидзюцу"),
    FUINJUTSU("fuinjutsu", "фуиндзюцу"),
    IRYO("iryo", "ирё"),
    SENJUTSU("senjutsu", "сендзюцу"),
    KUCHIYOSE("kuchiyose", "кучиёсе"),
    DOJUTSU("dojutsu", "додзюцу"),
    KUGUTSU("kugutsu", "кугуцу"),
    JUINJUTSU("juinjutsu", "дзюиндзюцу"),
    /** Чутьё на чакру: сколько её помещается в глаза (Limbs.eyeCapacity) — а от неё, как далеко и ярко видно чужую. */
    SENSING("sensing", "сенсорика");

    public final String key, ru;

    Art(String key, String ru) {
        this.key = key;
        this.ru = ru;
    }

    /** Работает ли навык уже сейчас (остальные — заглушки). */
    public boolean works() {
        return this == TAIJUTSU || this == KENJUTSU || this == SHURIKENJUTSU || this == SENSING;
    }

    public String langKey() {
        return this == SHURIKENJUTSU ? "journal.chakrajutsu.shuriken" : "art.chakrajutsu." + name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable(langKey());
    }

    public static Rank rank(float v) {
        return Rank.forControl(v);
    }
}