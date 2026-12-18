package net.chakrajutsu.client;

import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Настройки у самого игрока: меню модов → Chakra & Jutsu → настройки (файл chakrajutsu-client.toml). */
@Mod(value = ChakraJutsuMod.MODID, dist = Dist.CLIENT)
public final class ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.BooleanValue EYES_HINT = BUILDER.comment("Enemy in dash range but no chakra in your eyes: dim outline and a hint at the crosshair.")
            .translation("config.chakrajutsu.eyes_hint").define("eyesHint", true);
    private static final ModConfigSpec.BooleanValue AIM_PUNCH = BUILDER.comment("Taijutsu: a line that hits you gives the camera a light push.")
            .translation("config.chakrajutsu.aim_punch").define("aimPunch", true);
    private static final ModConfigSpec.BooleanValue SKY_TUNE = BUILDER.comment("Sky tune: flying flat above Y=500 plays a note block tune (assets/chakrajutsu/easter/sky_tune.txt, or your own config/chakrajutsu-sky-tune.txt).")
            .translation("config.chakrajutsu.sky_tune").define("skyTune", true);
    private static final ModConfigSpec SPEC = BUILDER.build();

    public ClientConfig(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    /** Тусклый контур и подсказка, когда до врага достал бы рывок с ударом, но в глазах нет чакры. */
    static boolean eyesHint() {
        return SPEC.isLoaded() && EYES_HINT.get();
    }

    /** Мелодия в небе (easter.SkyTune). */
    public static boolean skyTune() {
        return !SPEC.isLoaded() || SKY_TUNE.get();
    }

    /** Толчок камеры от попавшей линии в тайдзюцу. */
    static boolean aimPunch() {
        return !SPEC.isLoaded() || AIM_PUNCH.get();
    }
}
