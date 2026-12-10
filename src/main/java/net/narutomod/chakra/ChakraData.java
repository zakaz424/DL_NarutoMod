package net.narutomod.chakra;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Две энергии игрока, как на индикаторе инь-ян:
 * синяя 精 (духовная) — её тратят ниндзюцу; красная 身 (телесная) — восстанавливается от сытости.
 * Хранится в мире и переживает смерть. Игроку цифры не показываются.
 */
public class ChakraData {
    public static final float DEFAULT_MAX = 100f;
    public static final float SPIRIT_CAP = 200f;

    /** Поля "chakra"/"max" — из версии 0.1 (тогда шкала была одна, она стала синей). */
    public static final Codec<ChakraData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("chakra", DEFAULT_MAX).forGetter(d -> d.spirit),
            Codec.FLOAT.optionalFieldOf("max", DEFAULT_MAX).forGetter(d -> d.spiritMax),
            Codec.FLOAT.optionalFieldOf("body", DEFAULT_MAX).forGetter(d -> d.body),
            Codec.FLOAT.optionalFieldOf("body_max", DEFAULT_MAX).forGetter(d -> d.bodyMax)
    ).apply(i, ChakraData::new));

    private float spirit, spiritMax, body, bodyMax;

    public ChakraData(float spirit, float spiritMax, float body, float bodyMax) {
        this.spiritMax = spiritMax;
        this.bodyMax = bodyMax;
        this.spirit = clamp(spirit, spiritMax);
        this.body = clamp(body, bodyMax);
    }

    public static ChakraData fresh() {
        return new ChakraData(DEFAULT_MAX, DEFAULT_MAX, DEFAULT_MAX, DEFAULT_MAX);
    }

    private static float clamp(float v, float max) { return Math.max(0f, Math.min(max, v)); }

    public float spirit() { return spirit; }
    public float spiritMax() { return spiritMax; }
    public float body() { return body; }
    public float bodyMax() { return bodyMax; }

    public void setSpirit(float v) { spirit = clamp(v, spiritMax); }
    public void setBody(float v) { body = clamp(v, bodyMax); }
    public void regenSpirit(float amount) { setSpirit(spirit + amount); }
    public void regenBody(float amount) { setBody(body + amount); }

    /** Рост духовного объёма (тренировка техник). */
    public void growSpiritMax(float amount) {
        spiritMax = Math.min(SPIRIT_CAP, spiritMax + amount);
    }

    /** Забирает до amount синей чакры, возвращает сколько реально забрано. */
    public float drainSpirit(float amount) {
        float taken = Math.max(0f, Math.min(amount, spirit));
        spirit -= taken;
        return taken;
    }
}
