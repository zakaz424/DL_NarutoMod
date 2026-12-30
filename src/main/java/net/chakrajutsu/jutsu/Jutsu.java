package net.chakrajutsu.jutsu;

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
    // Значения — из таблицы «Стартовые техники» (печати; чакра мин–макс; сложность 1–5; N).

    /** 6. Катон: Гокакю. (Тигр|Змея) → Баран → Обезьяна → Кабан → Лошадь → Тигр; 30–80; 3; N30. */
    FIRE_FIREBALL("fire_fireball", seq(EnumSet.of(HandSeal.TIGER, HandSeal.SNAKE), HandSeal.RAM, HandSeal.MONKEY,
            HandSeal.BOAR, HandSeal.HORSE, HandSeal.TIGER), 30f, 80f, 3, 30, JutsuEffects::fireball),
    /** 1. Телесное мерцание: телепорт 4–10 блоков по клавишам движения. Тигр; 8–20; 1; N10; заряжается в 3,5 раза быстрее. */
    BODY_FLICKER("body_flicker", seq(HandSeal.TIGER), 8f, 20f, 1, 10, JutsuEffects::bodyFlicker),
    /** 3. Клонирование: 1–3 двойника. Баран → Змея → Тигр; 10–30; 1; N12. */
    CLONE("clone", seq(HandSeal.RAM, HandSeal.SNAKE, HandSeal.TIGER), 10f, 30f, 1, 12, JutsuEffects::clone),
    /** 5. Сокрытие в тумане: радиус 6–14 на 20–60 с. Бык → Змея → Кабан; 20–50; 2; N20. */
    HIDING_MIST("hiding_mist", seq(HandSeal.OX, HandSeal.SNAKE, HandSeal.BOAR), 20f, 50f, 2, 20, JutsuEffects::hidingMist),
    /** 7. Великий порыв: отброс 6–14 блоков, тушит огонь, сбивает снаряды. Тигр → Бык → Собака → Заяц → Змея; 25–60; 3; N25. */
    GREAT_BREAKTHROUGH("great_breakthrough", seq(HandSeal.TIGER, HandSeal.OX, HandSeal.DOG, HandSeal.HARE, HandSeal.SNAKE),
            25f, 60f, 3, 25, JutsuEffects::greatBreakthrough),
    /** 8. Земляная стена: от 5×3 до 9×5, стоит 30–90 с. Тигр → Заяц → Кабан → Собака; 30–90; 3; N30. */
    EARTH_WALL("earth_wall", seq(HandSeal.TIGER, HandSeal.HARE, HandSeal.BOAR, HandSeal.DOG), 30f, 90f, 3, 30,
            JutsuEffects::earthWall),
    /** 10. Удар молнии: разряд 12–24 блока, урон и оглушение 1–2 с, в грозу на 25% дешевле.
     *  Тигр → Змея → Тигр → Птица → Тигр → Баран; 35–90; 4; N40. */
    LIGHTNING_STRIKE("lightning_strike", seq(HandSeal.TIGER, HandSeal.SNAKE, HandSeal.TIGER, HandSeal.BIRD, HandSeal.TIGER,
            HandSeal.RAM), 35f, 90f, 4, 40, net.chakrajutsu.chakra.Rank.GENIN, JutsuEffects::lightningStrike),
    /**
     * 11. Подмена (Каварими): взвод на 15 с, первый удар уходит в бревно, сам — назад от удара на 3–9 блоков.
     * Баран → Кабан → Бык → Собака → Змея (Seals.SUBSTITUTION); 6–18; 1; N12.
     */
    SUBSTITUTION("substitution", seq(Seals.SUBSTITUTION), 6f, 18f, 1, 12, Substitution::arm),
    /**
     * 12. Великое огненное уничтожение (Катон: Гока Мэккяку, 0.9.1): стена огня катится вперёд (GreatJutsu). В каноне — одна печать Лошади;
     * у нас техника рангом выше просит больше: начало огненного шара, а в конце Лошадь дважды. 75–400 (минимум по силам и новичку, но ниже Джонина срывается); 4; N40.
     */
    FIRE_ANNIHILATION("fire_annihilation", seq(HandSeal.TIGER, HandSeal.RAM, HandSeal.MONKEY, HandSeal.BOAR, HandSeal.HORSE, HandSeal.HORSE),
            75f, 400f, 4, 40, net.chakrajutsu.chakra.Rank.JONIN, GreatJutsu::fireAnnihilation),
    /**
     * 13. Водяной дракон (Суитон: Суирюдан, 0.9.1): поток воды змеёй в цель под прицелом (GreatJutsu). В каноне 44 печати; у нас первые шесть
     * (Бык → Обезьяна → Заяц → Крыса → Кабан → Птица) и Дракон в конце. 70–250 (ниже Чунина срывается); 4; N35.
     */
    WATER_DRAGON("water_dragon", seq(HandSeal.OX, HandSeal.MONKEY, HandSeal.HARE, HandSeal.RAT, HandSeal.BOAR, HandSeal.BIRD, HandSeal.DRAGON),
            70f, 250f, 4, 35, net.chakrajutsu.chakra.Rank.CHUNIN, GreatJutsu::waterDragon),
    /**
     * 14. Теневое клонирование (Кагэ Бушин, 0.9.1): те же печати, что у клонирования, и крест в конце (ЛКМ в колесе после Тигра). Клоны плотные,
     * бьют по-настоящему, но слабее хозяина. Одна печать Креста (ПКМ по кольцу в колесе, 0.9.1.3); порция — на клона, время впуска — сколько их (ShadowClones). 12–200; 3; N30.
     */
    SHADOW_CLONE("shadow_clone", List.of(), 12f, 200f, 3, 30, net.chakrajutsu.chakra.Rank.GENIN, ShadowClones::cast),
    /**
     * 15. Расенган (0.9.1): без печатей — ПКМ на Обезьяне с пустой рукой, растёт, пока держишь, удар ЛКМ (PalmJutsu). Без стихии, контроль Саннина
     * (ниже Джонина — с теневым клоном).
     * 16. Чидори (0.9.1.9): 11 печатей, стихия молния; влил чакру — молния в руке, удар ЛКМ, как прежде (PalmJutsu.grant). Контроль Джонина.
     * ПКМ на Обезьяне остаётся только Расенгану.
     */
    RASENGAN("rasengan", List.of(), 40f, 200f, 5, 40, net.chakrajutsu.chakra.Rank.SANNIN, PalmJutsu::castRasengan),
    CHIDORI("chidori", seq(HandSeal.OX, HandSeal.HARE, HandSeal.MONKEY, HandSeal.DRAGON, HandSeal.RAT, HandSeal.BIRD, HandSeal.OX, HandSeal.SNAKE, HandSeal.DOG, HandSeal.TIGER, HandSeal.MONKEY), 45f, 220f, 5, 40, net.chakrajutsu.chakra.Rank.JONIN, PalmJutsu::castChidori),
    /** 17. Хенге: Превращение (0.9.1.9). Собака → Кабан → Баран; облик существа, которое ты побеждал, на 60–180 с (Transform). 10–30; ранг E; N20. */
    TRANSFORM("transformation", seq(HandSeal.DOG, HandSeal.BOAR, HandSeal.RAM), 10f, 30f, 1, 20, Transform::cast);

    /** Печати подмены — менять здесь (шаг — печать или EnumSet нескольких допустимых). */
    private static final class Seals {
        static final Object[] SUBSTITUTION = {HandSeal.RAM, HandSeal.BOAR, HandSeal.OX, HandSeal.DOG, HandSeal.SNAKE};
    }

    /** Стихия техники: её надо выбрать на Alt перед впуском чакры (ServerConfig.elementMustMatch). NONE — техника без стихии. */
    public net.chakrajutsu.chakra.Nature nature() {
        return switch (this) {
            case FIRE_FIREBALL, FIRE_ANNIHILATION -> net.chakrajutsu.chakra.Nature.FIRE;
            case WATER_DRAGON -> net.chakrajutsu.chakra.Nature.WATER;
            case GREAT_BREAKTHROUGH -> net.chakrajutsu.chakra.Nature.WIND;
            case EARTH_WALL -> net.chakrajutsu.chakra.Nature.EARTH;
            case LIGHTNING_STRIKE, CHIDORI -> net.chakrajutsu.chakra.Nature.LIGHTNING;
            case HIDING_MIST -> net.chakrajutsu.chakra.Nature.WATER;
            default -> net.chakrajutsu.chakra.Nature.NONE;
        };
    }

    /** Подходит ли выбранная стихия: у техники без стихии — любая. */
    public boolean natureFits(net.chakrajutsu.chakra.Nature chosen) {
        return nature() == net.chakrajutsu.chakra.Nature.NONE || nature() == chosen;
    }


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
    /** Сложность 1–5: шанс осечки на первом применении = 10% × сложность. */
    public final int difficulty;
    /** Сколько успешных применений нужно, чтобы техника стала «своей». */
    public final int mastery;
    private final Effect effect;
    /**
     * С какой метки контроля техника уже не срывается. Ниже пробовать можно, но чакра может «не удержать форму»: чем
     * меньше контроля, тем чаще техника срывается при вливании (Access.slip). Для будущих: Расенган — Чунин, Райкири — Джонин (HandStrike).
     */
    public final net.chakrajutsu.chakra.Rank minControl;

    Jutsu(String key, List<Set<HandSeal>> sequence, float minChakra, float maxChakra, int difficulty, int mastery, Effect effect) {
        this(key, sequence, minChakra, maxChakra, difficulty, mastery, net.chakrajutsu.chakra.Rank.ACADEMY, effect);
    }

    Jutsu(String key, List<Set<HandSeal>> sequence, float minChakra, float maxChakra, int difficulty, int mastery,
          net.chakrajutsu.chakra.Rank minControl, Effect effect) {
        this.minControl = minControl;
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

    /** Сколько удачных применений нужно для освоения (N, настройка сервера jutsuRanks). Интеллект ускоряет сам рост (JutsuSkill.recordSuccess). */
    public int requiredUses() {
        return Math.max(1, net.chakrajutsu.chakra.ServerConfig.jutsuUses(this));
    }

    /** Ранг техники 1…6 (E, D, C, B, A, S), настройка сервера. Осечка на первом применении — 10% × ранг. */
    public int rank() {
        return net.chakrajutsu.chakra.ServerConfig.jutsuRank(this);
    }

    /** Буква ранга: E, D, C, B, A, S. */
    public String rankLetter() {
        return letter(rank());
    }

    public static String letter(int rank) {
        return switch (Math.max(1, Math.min(6, rank))) { case 1 -> "E"; case 2 -> "D"; case 3 -> "C"; case 4 -> "B"; case 5 -> "A"; default -> "S"; };
    }

    /** Порог контроля: ниже техника не получается (жёстко, без шанса). Печать концентрации к нему не прибавляется. */
    public float controlNeed() {
        return net.chakrajutsu.chakra.ServerConfig.jutsuControl(this);
    }

    /** Метка контроля, которой хватает на порог (для подсказки словами): первая, не ниже порога. */
    public static net.chakrajutsu.chakra.Rank rankFor(float control) {
        for (net.chakrajutsu.chakra.Rank r : net.chakrajutsu.chakra.Rank.values()) if (net.chakrajutsu.chakra.Rank.controlMark(r) >= control - 1e-6f) return r;
        return net.chakrajutsu.chakra.Rank.GOD;
    }

    /** Мерцание без печатей: сколько чакры ног стоит единица чакры техники. Самое дальнее берёт порцию движения. */
    public float legPrice(float control) {
        return net.chakrajutsu.chakra.Limbs.capacity(control) / maxChakra;
    }

    /** Во сколько раз чакра «дешевле» сейчас (молния в грозу — 0.75; множитель сервера jutsuCost). */
    public float costFactor(ServerPlayer player) {
        float weather = this == LIGHTNING_STRIKE && player.level().isThundering() ? 0.75f : 1f;
        return weather * net.chakrajutsu.ModGameRules.cost(player.level()) * net.chakrajutsu.chakra.Costs.jutsu(player.getData(net.chakrajutsu.chakra.ModAttachments.CHAKRA));
    }

    public List<Set<HandSeal>> sequence() { return sequence; }

    /** Во сколько раз быстрее обычного вливается чакра: Телесное мерцание заряжается почти мгновенно. */
    public float fillMult() {
        return this == BODY_FLICKER ? 3.5f : 1f;
    }

    /** Предел вливания для игрока — по владению этой техникой. */
    public float maxFor(net.chakrajutsu.chakra.JutsuSkill skill) {
        return net.chakrajutsu.chakra.Limbs.jutsuMax(minChakra, maxChakra, net.chakrajutsu.chakra.Rank.jutsuScale(skill.count(this), requiredUses()));
    }

    /** Сила техники 0…1 по влитой чакре. */
    public float power(float infused) {
        return Math.max(0f, Math.min(1f, (infused - minChakra) / (maxChakra - minChakra)));
    }

    public void cast(ServerPlayer player, float infused) {
        SoloSeals.onTechnique(player);
        if (this != TRANSFORM) Transform.end(player); // другая техника снимает облик
        if (this == SHADOW_CLONE) ShadowClones.infusedNow = infused;
        if (this == FIRE_FIREBALL) FireBreath.infusedNow = infused;
        Overfill.during(Overfill.ratioOf(this, infused), () -> effect.cast(player, power(infused)));
    }

    public Component displayName() {
        return Component.translatable("jutsu.chakrajutsu." + key);
    }

    /** «Тигр/Змея → Баран → …» — как записано в свитке. */
    /** Печати строками по perLine шагов: длинная цепочка (Чидори, 11) не растягивает подсказку за экран. Следующие строки начинаются со стрелки. */
    public List<Component> sealsLines(int perLine) {
        if (sequence.size() <= perLine) return List.of(sealsText());
        List<Component> out = new java.util.ArrayList<>();
        MutableComponent line = Component.empty();
        for (int i = 0; i < sequence.size(); i++) {
            if (i > 0 && i % perLine == 0) { out.add(line); line = Component.literal("   "); }
            if (i > 0) line.append(" → ");
            boolean first = true;
            for (HandSeal s : sequence.get(i)) {
                if (!first) line.append("/");
                line.append(s.displayName());
                first = false;
            }
        }
        out.add(line);
        return out;
    }

    public Component sealsText() {
        if (this == SHADOW_CLONE) return Component.translatable("seal.chakrajutsu.cross_only"); // одна печать Креста — ПКМ по кольцу в колесе
        if (sequence.isEmpty()) return Component.translatable("jutsu.chakrajutsu.palm_seals");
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
