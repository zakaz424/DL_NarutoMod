package net.narutomod.jutsu;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * Техника: последовательность печатей, диапазон чакры (минимум — техника срабатывает,
 * максимум — полная сила), сложность и сколько успешных применений нужно для освоения.
 * Каждый шаг последовательности — набор допустимых печатей (например, «Тигр или Змея»).
 * Порядок констант = id в сети и в сохранениях — новые техники добавлять только в конец.
 */
public enum Jutsu {
    /** Катон: Гокакю но Дзюцу. Тигр|Змея → Баран → Обезьяна → Кабан → Лошадь → Тигр. */
    FIRE_FIREBALL("fire_fireball", seq(EnumSet.of(HandSeal.TIGER, HandSeal.SNAKE), HandSeal.RAM, HandSeal.MONKEY,
            HandSeal.BOAR, HandSeal.HORSE, HandSeal.TIGER), 30f, 80f, 2, 25, JutsuEffects::fireball),
    /** Шуншин: рывок на 4–10 блоков. Тигр. */
    BODY_FLICKER("body_flicker", seq(HandSeal.TIGER), 10f, 25f, 1, 12, JutsuEffects::bodyFlicker),
    /** Бушин: 1–3 двойника-приманки. Баран → Змея → Тигр. */
    CLONE("clone", seq(HandSeal.RAM, HandSeal.SNAKE, HandSeal.TIGER), 15f, 45f, 1, 15, JutsuEffects::clone),
    /** Киригакуре: облако тумана, мобы теряют цель. Баран → Собака. */
    HIDING_MIST("hiding_mist", seq(HandSeal.RAM, HandSeal.DOG), 20f, 50f, 2, 20, JutsuEffects::hidingMist),
    /** Футон: Дайтоппа — конус ветра, отбрасывает и тушит огонь. Тигр → Бык → Собака → Заяц → Змея. */
    GREAT_BREAKTHROUGH("great_breakthrough", seq(HandSeal.TIGER, HandSeal.OX, HandSeal.DOG, HandSeal.HARE, HandSeal.SNAKE),
            25f, 70f, 2, 20, JutsuEffects::greatBreakthrough),
    /** Дотон: Дорюхеки — временная земляная стена, только на грунте или камне. Тигр → Заяц → Кабан → Собака. */
    EARTH_WALL("earth_wall", seq(HandSeal.TIGER, HandSeal.HARE, HandSeal.BOAR, HandSeal.DOG), 25f, 60f, 2, 20,
            JutsuEffects::earthWall),
    /** Райтон: разряд в точку взгляда (12–24 блока), урон и замедление. Бык → Заяц → Обезьяна. */
    LIGHTNING_STRIKE("lightning_strike", seq(HandSeal.OX, HandSeal.HARE, HandSeal.MONKEY), 35f, 90f, 3, 30,
            JutsuEffects::lightningStrike);

    @FunctionalInterface
    public interface Effect {
        /** power — от 0 (влит минимум) до 1 (влит максимум). */
        void cast(ServerPlayer player, float power);
    }

    private final String key;
    private final List<Set<HandSeal>> sequence;
    /** Меньше этого — техника не срабатывает. */
    public final float minChakra;
    /** Больше этого влить нельзя; столько даёт полную силу. */
    public final float maxChakra;
    /** Сложность 1–3: шанс осечки на первом применении = 10% × сложность. */
    public final int difficulty;
    /** Сколько успешных применений нужно, чтобы техника стала «своей». */
    public final int mastery;
    private final Effect effect;

    Jutsu(String key, List<Set<HandSeal>> sequence, float minChakra, float maxChakra, int difficulty, int mastery, Effect effect) {
        this.key = key;
        this.sequence = sequence;
        this.minChakra = minChakra;
        this.maxChakra = maxChakra;
        this.difficulty = difficulty;
        this.mastery = mastery;
        this.effect = effect;
    }

    private static List<Set<HandSeal>> seq(Object... steps) {
        List<Set<HandSeal>> out = new ArrayList<>();
        for (Object o : steps) {
            if (o instanceof HandSeal s) out.add(EnumSet.of(s));
            else {
                @SuppressWarnings("unchecked") Set<HandSeal> set = (Set<HandSeal>) o;
                out.add(set);
            }
        }
        return List.copyOf(out);
    }

    public String key() { return key; }

    public List<Set<HandSeal>> sequence() { return sequence; }

    /** Сила техники 0…1 по влитой чакре. */
    public float power(float infused) {
        return Math.max(0f, Math.min(1f, (infused - minChakra) / (maxChakra - minChakra)));
    }

    public void cast(ServerPlayer player, float infused) {
        effect.cast(player, power(infused));
    }

    public Component displayName() {
        return Component.translatable("jutsu.narutomod." + key);
    }

    /** «Тигр/Змея → Баран → …» — как записано в свитке. */
    public Component sealsText() {
        MutableComponent line = Component.empty();
        for (int i = 0; i < sequence.size(); i++) {
            if (i > 0) line.append(" → ");
            boolean first = true;
            for (HandSeal s : sequence.get(i)) {
                if (!first) line.append("/");
                line.append(s.displayName());
                first = false;
            }
        }
        return line;
    }

    public boolean matches(List<HandSeal> seals) {
        if (seals.size() != sequence.size()) return false;
        for (int i = 0; i < seals.size(); i++) {
            if (!sequence.get(i).contains(seals.get(i))) return false;
        }
        return true;
    }

    public static Jutsu byId(int id) {
        Jutsu[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }

    public static Jutsu byKey(String key) {
        for (Jutsu j : values()) if (j.key.equals(key)) return j;
        return null;
    }

    public static Jutsu match(List<HandSeal> seals) {
        for (Jutsu j : values()) {
            if (j.matches(seals)) return j;
        }
        return null;
    }
}
