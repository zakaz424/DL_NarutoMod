package net.chakrajutsu.chakra;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Настройки мира (serverconfig/chakrajutsu-server.toml): то, что решает хозяин сервера, а не игрок. */
public final class ServerConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.IntValue GENOME_COUNT = BUILDER
            .comment("How many of the eight genomes a new character gets active (the rest are off). Marked preferred ones are likelier to come up.")
            .translation("config.chakrajutsu.genome_count").defineInRange("genomeCount", 4, 1, 8);
    private static final ModConfigSpec.BooleanValue GENOME_STUBS = BUILDER
            .comment("Let the placeholder genomes (kekkei genkai, second nature) come up and be marked. They give nothing yet.")
            .translation("config.chakrajutsu.genome_stubs").define("genomeStubs", false);
    private static final ModConfigSpec.BooleanValue LEGACY_CHARGE_KEYS = BUILDER
            .comment("Keep the old charge keys next to the stance: Shift + R fills the torso, Alt + chakra key fills the eyes, a held LMB in the seal wheel fills the hand. Off (0.9): Dog, Bird and Monkey in the stance do this, and R fills the stance; Tiger keeps the legs.")
            .translation("config.chakrajutsu.legacy_charge_keys").define("legacyChargeKeys", false);
    private static final ModConfigSpec.BooleanValue ELEMENT_MUST_MATCH = BUILDER
            .comment("A technique with a nature (fireball, great breakthrough, earth wall, lightning strike, hiding mist) needs that nature chosen on the left Alt before pouring chakra; otherwise it fizzles and half the chakra is lost.")
            .translation("config.chakrajutsu.element_must_match").define("elementMustMatch", true);
    // Перегруз чакры (Overload): все точки стойки полны, а R держат дальше.
    private static final ModConfigSpec.DoubleValue OVERLOAD_TOUGHNESS = BUILDER.comment("Overload: chakra you can pour past a full stance with no harm, at zero control.")
            .translation("config.chakrajutsu.overload_toughness").defineInRange("overloadToughness", 20.0, 0.0, 10000.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_CONTROL = BUILDER.comment("Overload: how much control adds to that (×(1 + this × control)). It always runs out.")
            .translation("config.chakrajutsu.overload_control").defineInRange("overloadControlToughness", 4.0, 0.0, 100.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_SPAN = BUILDER.comment("Overload: chakra past the toughness until the blast (warning first, wounds from a third of it).")
            .translation("config.chakrajutsu.overload_span").defineInRange("overloadSpan", 60.0, 1.0, 10000.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_RATE = BUILDER.comment("Overload: how fast chakra pours past full, in fill rates (1 = as fast as filling).")
            .translation("config.chakrajutsu.overload_rate").defineInRange("overloadRate", 1.0, 0.0, 100.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_DECAY = BUILDER.comment("Overload: how much fades per tick once you let go of R.")
            .translation("config.chakrajutsu.overload_decay").defineInRange("overloadDecay", 0.5, 0.0, 1000.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_WOUNDS = BUILDER.comment("Overload: total wound each stance point takes over the span (1 = shut down by the blast).")
            .translation("config.chakrajutsu.overload_wounds").defineInRange("overloadWounds", 0.9, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_RADIUS = BUILDER.comment("Overload blast radius, blocks.")
            .translation("config.chakrajutsu.overload_radius").defineInRange("overloadRadius", 5.0, 0.0, 32.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_DAMAGE = BUILDER.comment("Overload blast damage to everyone near (at the centre).")
            .translation("config.chakrajutsu.overload_damage").defineInRange("overloadDamage", 30.0, 0.0, 1000.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_SELF = BUILDER.comment("Overload blast damage to yourself, share of max health (1 = death).")
            .translation("config.chakrajutsu.overload_self").defineInRange("overloadSelf", 1.0, 0.0, 10.0);
    private static final ModConfigSpec.BooleanValue OVERLOAD_BREAKS = BUILDER.comment("Overload blast breaks blocks (off by default against griefing).")
            .translation("config.chakrajutsu.overload_breaks_blocks").define("overloadBreaksBlocks", false);
    private static final ModConfigSpec SPEC = BUILDER.build();

    private static float num(ModConfigSpec.DoubleValue v) {
        return (float) (double) (SPEC.isLoaded() ? v.get() : v.getDefault());
    }

    public static float overloadToughness() { return num(OVERLOAD_TOUGHNESS); }
    public static float overloadControlToughness() { return num(OVERLOAD_CONTROL); }
    public static float overloadSpan() { return num(OVERLOAD_SPAN); }
    public static float overloadRate() { return num(OVERLOAD_RATE); }
    public static float overloadDecay() { return num(OVERLOAD_DECAY); }
    public static float overloadWounds() { return num(OVERLOAD_WOUNDS); }
    public static float overloadRadius() { return num(OVERLOAD_RADIUS); }
    public static float overloadDamage() { return num(OVERLOAD_DAMAGE); }
    public static float overloadSelf() { return num(OVERLOAD_SELF); }
    public static boolean overloadBreaksBlocks() { return SPEC.isLoaded() && OVERLOAD_BREAKS.get(); }

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SPEC);
    }

    /** Сколько геномов выпадает новому персонажу; до загрузки мира — по умолчанию 4. */
    public static int genomeCount() {
        return SPEC.isLoaded() ? GENOME_COUNT.get() : 4;
    }

    /** Выпадают ли геномы-заглушки. Нет — маска запрещённых для Genome.draw. */
    public static int genomeBanned() {
        return SPEC.isLoaded() && GENOME_STUBS.get() ? 0 : net.chakrajutsu.chakra.Genome.STUBS;
    }

    /** Старые клавиши заряда (Shift + R — туловище, Alt — глаза, ЛКМ в колесе — рука) рядом со стойкой; по умолчанию выключены (0.9: Собака, Птица, Обезьяна в стойке). */
    public static boolean legacyChargeKeys() {
        return SPEC.isLoaded() && LEGACY_CHARGE_KEYS.get();
    }

    /** Стихийной технике нужна выбранная на Alt та же стихия (хозяин 23.12); до загрузки мира — да. */
    public static boolean elementMustMatch() {
        return !SPEC.isLoaded() || ELEMENT_MUST_MATCH.get();
    }

    private ServerConfig() {}
}
