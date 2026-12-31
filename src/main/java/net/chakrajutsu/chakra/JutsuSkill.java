package net.chakrajutsu.chakra;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.Jutsu;

/**
 * Скрытый навык игрока: какие свитки он разворачивал, сколько раз успешно применил каждую технику
 * и сколько раз каждая печать участвовала в удачной технике. Игроку числа не показываются:
 * он чувствует их по скорости складывания печатей, по осечкам и по описанию свитка.
 */
public class JutsuSkill {
    public static final Codec<JutsuSkill> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("training", "").forGetter(s -> s.training),
            Codec.STRING.listOf().optionalFieldOf("unlocked", List.of()).forGetter(s -> List.copyOf(s.unlocked)),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("counts", Map.of()).forGetter(s -> s.counts),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("seal_uses", Map.of()).forGetter(s -> s.sealUses),
            Codec.BOOL.optionalFieldOf("journal_given", false).forGetter(s -> s.journalGiven),
            Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("carry", Map.of()).forGetter(s -> s.carry)
    ).apply(i, JutsuSkill::new));

    private String training;
    private final Set<String> unlocked;
    private final Map<String, Integer> counts;
    private final Map<String, Integer> sealUses;
    /** Дневник шиноби уже выдан (при первом входе в мир). */
    private boolean journalGiven;

    public JutsuSkill() {
        this("", List.of(), Map.of(), Map.of(), false);
    }

    /** Дробная часть роста владения (интеллект ×1,5, без свитка ×0,5): копится, целое уходит в counts. */
    private final Map<String, Float> carry;

    private JutsuSkill(String training, List<String> unlocked, Map<String, Integer> counts, Map<String, Integer> sealUses, boolean journalGiven) {
        this(training, unlocked, counts, sealUses, journalGiven, Map.of());
    }

    private JutsuSkill(String training, List<String> unlocked, Map<String, Integer> counts, Map<String, Integer> sealUses, boolean journalGiven, Map<String, Float> carry) {
        this.carry = new HashMap<>(carry);
        this.journalGiven = journalGiven;
        this.training = training;
        this.unlocked = new HashSet<>(unlocked);
        this.counts = new HashMap<>(counts);
        this.sealUses = new HashMap<>(sealUses);
    }

    private static String sealKey(HandSeal s) {
        return s.name().toLowerCase(java.util.Locale.ROOT);
    }

    public Jutsu training() {
        return training.isEmpty() ? null : Jutsu.byKey(training);
    }

    public void setTraining(Jutsu j) {
        training = j == null ? "" : j.key();
    }

    public boolean isUnlocked(Jutsu j) {
        return unlocked.contains(j.key());
    }

    public void unlock(Jutsu j) {
        unlocked.add(j.key());
    }

    /** Команды: задать счётчики напрямую. */
    public void setCount(Jutsu j, int n) {
        counts.put(j.key(), n);
        carry.remove(j.key());
    }

    public void setSealUses(HandSeal s, int n) {
        sealUses.put(sealKey(s), n);
    }

    public int count(Jutsu j) {
        return counts.getOrDefault(j.key(), 0);
    }

    /** Работа точки печати в стойке тоже качает её уровень (хозяин 23.12). */
    public void addSealUses(HandSeal s, int n) {
        if (n > 0) sealUses.merge(sealKey(s), n, Integer::sum);
    }

    public int sealUses(HandSeal s) {
        return sealUses.getOrDefault(sealKey(s), 0);
    }

    /** Удачное применение: растёт счётчик техники и каждой печати, что в ней была сложена. */
    public void recordSuccess(Jutsu j, List<HandSeal> seals) {
        recordSuccess(j, seals, 1f);
    }

    /** gain — сколько засчитать владения (интеллект, свиток); печати растут всегда на одну. */
    public void recordSuccess(Jutsu j, List<HandSeal> seals, float gain) {
        float c = carry.getOrDefault(j.key(), 0f) + Math.max(0f, gain);
        int whole = (int) Math.floor(c + 1e-4f);
        if (whole > 0) counts.merge(j.key(), whole, Integer::sum);
        c -= whole;
        if (c > 1e-4f) carry.put(j.key(), c);
        else carry.remove(j.key());
        for (HandSeal s : seals) sealUses.merge(sealKey(s), 1, Integer::sum);
    }

    /** Владение с дробью (для свитка: где сейчас подсказки). */
    public float progress(Jutsu j) {
        return count(j) + carry.getOrDefault(j.key(), 0f);
    }

    /** Шанс осечки при правильных печатях: 10% × сложность на первом применении, линейно до 0 к N-му. */
    public float misfireChance(Jutsu j) {
        float progress = Math.min(1f, count(j) / (float) j.requiredUses());
        return 0.10f * j.rank() * (1f - progress);
    }

    public boolean journalGiven() {
        return journalGiven;
    }

    public void setJournalGiven() {
        journalGiven = true;
    }

    public long unlockedMask() {
        long mask = 0;
        for (Jutsu j : Jutsu.values()) if (isUnlocked(j)) mask |= 1L << j.ordinal();
        return mask;
    }
}
