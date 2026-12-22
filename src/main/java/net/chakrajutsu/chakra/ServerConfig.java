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

    private ServerConfig() {}
}
