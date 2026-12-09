package net.narutomod.chakra;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Запас чакры игрока. Хранится в мире и переживает смерть. Игроку цифры не показываются. */
public class ChakraData {
    public static final Codec<ChakraData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.fieldOf("chakra").forGetter(d -> d.chakra),
            Codec.FLOAT.fieldOf("max").forGetter(d -> d.max)
    ).apply(i, ChakraData::new));

    public static final float DEFAULT_MAX = 100f;

    private float chakra;
    private float max;

    public ChakraData(float chakra, float max) {
        this.chakra = chakra;
        this.max = max;
    }

    public float get() { return chakra; }
    public float max() { return max; }

    public void set(float value) { chakra = Math.max(0f, Math.min(max, value)); }

    public void regen(float amount) { set(chakra + amount); }

    /** Забирает до amount чакры, возвращает сколько реально забрано. */
    public float drain(float amount) {
        float taken = Math.min(amount, chakra);
        chakra -= taken;
        return taken;
    }
}
