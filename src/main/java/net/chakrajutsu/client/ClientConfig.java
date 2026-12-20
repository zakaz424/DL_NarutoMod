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
    private static final ModConfigSpec.EnumValue<SealIcons.Style> SEAL_STYLE = BUILDER.comment("Seal pictures in the wheel: animals, drawn hands or your own arms in your skin.")
            .translation("config.chakrajutsu.seal_style").defineEnum("sealStyle", SealIcons.Style.ANIMALS);
    private static final ModConfigSpec.EnumValue<BloodColor.Preset> MY_BLOOD = BUILDER.comment("Colour of your own blood. Others see it if they turned on \"theirBlood\".")
            .translation("config.chakrajutsu.my_blood").defineEnum("myBlood", BloodColor.Preset.DARK_RED);
    private static final ModConfigSpec.ConfigValue<String> MY_BLOOD_HEX = BUILDER.comment("Colour for myBlood = CUSTOM, RRGGBB.")
            .translation("config.chakrajutsu.my_blood_hex").define("myBloodHex", "730508", BloodColor::hex);
    private static final ModConfigSpec.EnumValue<BloodColor.Preset> ENEMY_BLOOD = BUILDER.comment("Colour of everybody else's blood on your screen. NONE hides it completely.")
            .translation("config.chakrajutsu.enemy_blood").defineEnum("enemyBlood", BloodColor.Preset.DARK_RED);
    private static final ModConfigSpec.ConfigValue<String> ENEMY_BLOOD_HEX = BUILDER.comment("Colour for enemyBlood = CUSTOM, RRGGBB.")
            .translation("config.chakrajutsu.enemy_blood_hex").define("enemyBloodHex", "730508", BloodColor::hex);
    private static final ModConfigSpec.BooleanValue THEIR_BLOOD = BUILDER.comment("Show every player's blood in the colour that player chose.")
            .translation("config.chakrajutsu.their_blood").define("theirBlood", false);
    private static final ModConfigSpec SPEC = BUILDER.build();

    static SealIcons.Style sealStyle() {
        return SPEC.isLoaded() ? SEAL_STYLE.get() : SealIcons.Style.ANIMALS;
    }

    static int myBlood() {
        return SPEC.isLoaded() ? BloodColor.rgb(MY_BLOOD.get(), MY_BLOOD_HEX.get()) : BloodColor.Preset.DARK_RED.rgb;
    }

    static int enemyBlood() {
        return SPEC.isLoaded() ? BloodColor.rgb(ENEMY_BLOOD.get(), ENEMY_BLOOD_HEX.get()) : BloodColor.Preset.DARK_RED.rgb;
    }

    static boolean theirBlood() {
        return SPEC.isLoaded() && THEIR_BLOOD.get();
    }

    public ClientConfig(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    /** Тусклый контур и подсказка, когда до врага достал бы рывок с ударом, но в глазах нет чакры. */
    static boolean eyesHint() {
        return SPEC.isLoaded() && EYES_HINT.get();
    }

    /** Толчок камеры от попавшей линии в тайдзюцу. */
    static boolean aimPunch() {
        return !SPEC.isLoaded() || AIM_PUNCH.get();
    }
}
