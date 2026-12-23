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
    private static final ModConfigSpec SPEC = BUILDER.build();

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
