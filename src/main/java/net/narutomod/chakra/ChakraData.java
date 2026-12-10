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
    /** Предел роста объёма (ранг Санин начинается с 600). */
    public static final float SPIRIT_CAP = 800f;

    /** Поля "chakra"/"max" — из версии 0.1 (тогда шкала была одна, она стала синей). */
    public static final Codec<ChakraData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("chakra", DEFAULT_MAX).forGetter(d -> d.spirit),
            Codec.FLOAT.optionalFieldOf("max", DEFAULT_MAX).forGetter(d -> d.spiritMax),
            Codec.FLOAT.optionalFieldOf("body", DEFAULT_MAX).forGetter(d -> d.body),
            Codec.FLOAT.optionalFieldOf("body_max", DEFAULT_MAX).forGetter(d -> d.bodyMax),
            Codec.FLOAT.optionalFieldOf("control", 0f).forGetter(d -> d.control)
    ).apply(i, ChakraData::new));

    private float spirit, spiritMax, body, bodyMax;
    /** Контроль чакры 0…1 (скрытый). Растёт от удачных техник, ходьбы по воде и стенам. */
    private float control;

    public ChakraData(float spirit, float spiritMax, float body, float bodyMax, float control) {
        this.spiritMax = spiritMax;
        this.bodyMax = bodyMax;
        this.spirit = clamp(spirit, spiritMax);
        this.body = clamp(body, bodyMax);
        this.control = Math.max(0f, Math.min(1f, control));
    }

    public static ChakraData fresh() {
        return new ChakraData(DEFAULT_MAX, DEFAULT_MAX, DEFAULT_MAX, DEFAULT_MAX, 0f);
    }

    public float control() { return control; }

    /** Прирост контроля замедляется к максимуму. */
    public void trainControl(float amount) {
        control = Math.min(1f, control + amount * (1f - control * 0.5f));
    }

    public void setControl(float v) { control = Math.max(0f, Math.min(1f, v)); }

    /** Новый максимальный объём синей чакры (запас обрезается по нему). */
    public void setSpiritMax(float v) {
        spiritMax = Math.max(1f, v);
        spirit = clamp(spirit, spiritMax);
    }

    /** Забирает до amount красной (телесной) энергии, возвращает сколько реально забрано. */
    public float drainBody(float amount) {
        float taken = Math.max(0f, Math.min(amount, body));
        body -= taken;
        return taken;
    }

    /** Условная «мощь» для распознавания силы: объём × (1 + контроль). */
    public float might() {
        return spiritMax / DEFAULT_MAX * (1f + control);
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
