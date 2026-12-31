package net.chakrajutsu.client;

import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Настройки у самого игрока, файл chakrajutsu-client.toml; меняют их в меню мода (ModMenuScreen). */
@Mod(value = ChakraJutsuMod.MODID, dist = Dist.CLIENT)
public final class ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    /** Дальность камеры из-за плеча (блоки): по умолчанию прежние 2,4. */
    static final double SHOULDER_DIST_DEFAULT = 2.4, SHOULDER_DIST_MIN = 1.5, SHOULDER_DIST_MAX = 8.0;
    private static final ModConfigSpec.BooleanValue EYES_HINT = BUILDER.comment("Enemy in dash range but no chakra in your eyes: dim outline and a hint at the crosshair.")
            .translation("config.chakrajutsu.eyes_hint").define("eyesHint", true);
    private static final ModConfigSpec.BooleanValue AIM_PUNCH = BUILDER.comment("Taijutsu: a line that hits you gives the camera a light push.")
            .translation("config.chakrajutsu.aim_punch").define("aimPunch", true);
    private static final ModConfigSpec.BooleanValue LAND_SHAKE = BUILDER.comment("A hard landing on chakra gives the camera a short light shake.")
            .translation("config.chakrajutsu.land_shake").define("landShake", true);
    private static final ModConfigSpec.BooleanValue OLD_FIGURE = BUILDER.comment("Show the old body figure (legs, torso, hands, eyes) by the chakra orb instead of the 12 stance points.")
            .translation("config.chakrajutsu.old_figure").define("oldFigure", false);
    private static final ModConfigSpec.BooleanValue CHAKRA_LINES = BUILDER.comment("Thin chakra lines run from the orb to the stance points while they fill.")
            .translation("config.chakrajutsu.chakra_lines").define("chakraLines", true);
    private static final ModConfigSpec.BooleanValue SEAL_GUIDE = BUILDER.comment("Alpha/beta help: in meditation (lotus) show what each seal gives in the stance.")
            .translation("config.chakrajutsu.seal_guide").define("sealGuide", true);
    private static final ModConfigSpec.BooleanValue NATURE_BADGE = BUILDER.comment("Above the body scheme: the hexagon of the selected chakra element.")
            .translation("config.chakrajutsu.nature_badge").define("natureBadge", true);
    private static final ModConfigSpec.BooleanValue NATURE_LINES = BUILDER.comment("Element wheel: lines from each fusion to the elements it is made of.")
            .translation("config.chakrajutsu.nature_lines").define("natureLines", true);
    private static final ModConfigSpec.BooleanValue NATURE_ARROWS = BUILDER.comment("Element wheel: arrows showing which element beats which.")
            .translation("config.chakrajutsu.nature_arrows").define("natureArrows", true);
    private static final ModConfigSpec.BooleanValue SEAL_HINT = BUILDER.comment("Seal wheel: under the wheel, what the pointed seal gives on LMB (single seal) and on RMB (stance point).")
            .translation("config.chakrajutsu.seal_hint").define("sealHint", true);
    private static final ModConfigSpec.BooleanValue MOVE_CUES = BUILDER.comment("Right of the crosshair: which moves would work right now, an icon with its key (replaces the Shift hint).")
            .translation("config.chakrajutsu.move_cues").define("moveCues", true);
    private static final ModConfigSpec.BooleanValue CLONE_WHEEL = BUILDER.comment("H held: the order wheel for shadow clones (a short press still dispels them); off = H only dispels.")
            .translation("config.chakrajutsu.clone_wheel").define("cloneWheel", true);
    private static final ModConfigSpec.BooleanValue POINT_CHARGE = BUILDER.comment("RMB on a seal of your stance in the seal wheel: while held, chakra flows only into that point (trial, 0.9.1.5).")
            .translation("config.chakrajutsu.point_charge").define("pointCharge", true);
    private static final ModConfigSpec.BooleanValue SHIFT_HINT = BUILDER.comment("In the air: show where Shift would pull you.")
            .translation("config.chakrajutsu.shift_hint").define("shiftHint", true);
    private static final ModConfigSpec.BooleanValue JUMP_GHOST = BUILDER.comment("Holding Shift or Ctrl: a ghost crosshair shows where a chakra jump or dash would land.")
            .translation("config.chakrajutsu.jump_ghost").define("jumpGhost", true);
    private static final ModConfigSpec.BooleanValue KUNAI_SIGHT = BUILDER.comment("Kunai or shuriken in the main hand: a ghost crosshair whose size is the real spread of the next throw.")
            .translation("config.chakrajutsu.kunai_sight").define("kunaiSight", true);
    private static final ModConfigSpec.BooleanValue AIR_DASHES = BUILDER.comment("Dots under the crosshair: air dashes left.")
            .translation("config.chakrajutsu.air_dashes").define("airDashes", true);
    private static final ModConfigSpec.BooleanValue PORTION = BUILDER.comment("Thin scale by the crosshair: the share of chakra one move takes.")
            .translation("config.chakrajutsu.portion").define("portion", true);
    private static final ModConfigSpec.EnumValue<SealIcons.Style> SEAL_STYLE = BUILDER.comment("Seal pictures in the wheel: animals, your own arms in your skin, or pixel hands.")
            .translation("config.chakrajutsu.seal_style").defineEnum("sealStyle", SealIcons.Style.ANIMALS);
    private static final ModConfigSpec.EnumValue<SealHands.Look> SEAL_ARMS = BUILDER.comment("Hands of characters weaving seals: a silhouette of the model's own cubes, or the drawn seal in place of the hands.")
            .translation("config.chakrajutsu.seal_arms").defineEnum("sealArms", SealHands.Look.SILHOUETTE);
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
    private static final ModConfigSpec.BooleanValue WATER_WAKE = BUILDER.comment("A wake on the water behind anyone running or sliding on it (turned off by itself when the Wakes mod is installed).")
            .translation("config.chakrajutsu.water_wake").define("waterWake", true);
    private static final ModConfigSpec.BooleanValue WATER_SPLASH = BUILDER.comment("Splashes and waves on the water: steps, fast running, slides, falls and the tall columns at the highest speed. Turn off if they slow the game down.")
            .translation("config.chakrajutsu.water_splash").define("waterSplash", true);
    private static final ModConfigSpec.BooleanValue FIRST_PERSON_BODY = BUILDER.comment("Your own body (without the head) is visible in first person: look down to see your torso and feet, also on walls and ceilings. Off by itself when First-person Model or Real Camera is installed.")
            .translation("config.chakrajutsu.first_person_body").define("firstPersonBody", true);
    private static final ModConfigSpec.BooleanValue SHOULDER_CAM = BUILDER.comment("The over-the-shoulder view on its own key (F6 by default).")
            .translation("config.chakrajutsu.shoulder_cam").define("shoulderCam", true);
    private static final ModConfigSpec.BooleanValue SHOULDER_LEFT = BUILDER.comment("Over-the-shoulder view: over the left shoulder instead of the right.")
            .translation("config.chakrajutsu.shoulder_left").define("shoulderLeft", false);
    private static final ModConfigSpec.DoubleValue KUNAI_MARK_FAR = BUILDER.comment("How far (blocks) your own charged kunai mark is seen with full chakra in the eyes; with less, proportionally closer.")
            .translation("config.chakrajutsu.kunai_mark_far").defineInRange("kunaiMarkFar", 128.0, 16.0, 256.0);
    private static final ModConfigSpec.DoubleValue AIM_RANGE = BUILDER.comment("How far (blocks) the jump and dash aim looks for a block under the crosshair; nearer still if chakra does not reach.")
            .translation("config.chakrajutsu.aim_range").defineInRange("aimRange", 48.0, 8.0, 64.0);
    private static final ModConfigSpec.DoubleValue SPOT_ALPHA = BUILDER.comment("Chakra spots inside the body (seen with the Bird): how opaque, 1 = as drawn by the artist (0.9.0.14 default: half).")
            .translation("config.chakrajutsu.spot_alpha").defineInRange("spotAlpha", 0.5, 0.1, 1.0);
    private static final ModConfigSpec.BooleanValue DOJUTSU_VIEW = BUILDER.comment("Byakugan from first person: the world turns black and white while there is chakra in your eyes (the Bird point).")
            .translation("config.chakrajutsu.dojutsu_view").define("dojutsuView", true);
    private static final ModConfigSpec.DoubleValue DOJUTSU_VIEW_STRENGTH = BUILDER.comment("How black and white the Byakugan makes the world, 1 = fully.")
            .translation("config.chakrajutsu.dojutsu_view_strength").defineInRange("dojutsuViewStrength", 0.9, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue SPOT_WALL_ALPHA = BUILDER.comment("Chakra spots seen through walls (Bird): how opaque, 1 = as drawn by the artist (0.9.0.16 default: 0.40; it was 0.25 in 0.9.0.14-15).")
            .translation("config.chakrajutsu.spot_wall_alpha").defineInRange("spotWallAlpha", 0.4, 0.05, 1.0);
    private static final ModConfigSpec.DoubleValue SHOULDER_DIST = BUILDER.comment("Over-the-shoulder view: how far behind the camera stands (blocks); further keeps the tailed-beast cloak tails out of the way. Walls still pull it in.")
            .translation("config.chakrajutsu.shoulder_dist").defineInRange("shoulderDistance", SHOULDER_DIST_DEFAULT, SHOULDER_DIST_MIN, SHOULDER_DIST_MAX);
    /** Скорость переворота камеры и своего тела при переходе на стену, с неё, на потолок и между стенами, % (0.9.1.8, хозяин 27.12). */
    static final int FLIP_MIN = 25, FLIP_MAX = 300, FLIP_DEFAULT = 100;
    private static final ModConfigSpec.IntValue FLIP_SPEED = BUILDER.comment("Camera flip speed onto, off and between walls and the ceiling, percent: 100 = 0.25 s, 25 = 1 s, 300 = about 0.08 s. Only your own view and body; the movement itself does not change.")
            .translation("config.chakrajutsu.flip_speed").defineInRange("cameraFlipSpeed", FLIP_DEFAULT, FLIP_MIN, FLIP_MAX);
    /** Подсказки для новичка: сколько раз уже получилось (0.9.1.10) — после нескольких подсказка больше не показывается. */
    private static final ModConfigSpec.IntValue DRILL_SERIES = BUILDER.comment("Steady leaf series already done; the leaf drill hint hides after 3. Set to 0 to see it again.")
            .translation("config.chakrajutsu.drill_hint_series").defineInRange("drillHintSeries", 0, 0, 99);
    private static final ModConfigSpec.IntValue TRANSFORM_SEEN = BUILDER.comment("Successful transformations so far; the hint about choosing a form in the Techniques tab hides after 3. Set to 0 to see it again.")
            .translation("config.chakrajutsu.transform_hint_seen").defineInRange("transformHintSeen", 0, 0, 99);
    private static final ModConfigSpec SPEC = BUILDER.build();
    public static int flipSpeed() { return SPEC.isLoaded() ? FLIP_SPEED.get() : FLIP_DEFAULT; }
    static int drillSeries() { return SPEC.isLoaded() ? DRILL_SERIES.get() : 0; }
    static void drillSeries(int to) { put(DRILL_SERIES, Math.max(0, Math.min(99, to))); }
    static int transformSeen() { return SPEC.isLoaded() ? TRANSFORM_SEEN.get() : 0; }
    static void transformSeen(int to) { put(TRANSFORM_SEEN, Math.max(0, Math.min(99, to))); }
    static void flipSpeed(int to) { put(FLIP_SPEED, Math.max(FLIP_MIN, Math.min(FLIP_MAX, to))); }
    public static double shoulderDistance() { return SPEC.isLoaded() ? SHOULDER_DIST.get() : SHOULDER_DIST_DEFAULT; }
    static void shoulderDistance(double to) { put(SHOULDER_DIST, Math.max(SHOULDER_DIST_MIN, Math.min(SHOULDER_DIST_MAX, to))); }
    public static double aimRange() { return SPEC.isLoaded() ? AIM_RANGE.get() : 48.0; }
    public static double spotAlpha() { return SPEC.isLoaded() ? SPOT_ALPHA.get() : 0.5; }
    public static boolean dojutsuView() { return !SPEC.isLoaded() || DOJUTSU_VIEW.get(); }
    public static double dojutsuViewStrength() { return SPEC.isLoaded() ? DOJUTSU_VIEW_STRENGTH.get() : 0.9; }
    public static double spotWallAlpha() { return SPEC.isLoaded() ? SPOT_WALL_ALPHA.get() : 0.4; }
    public static double kunaiMarkFar() { return SPEC.isLoaded() ? KUNAI_MARK_FAR.get() : 128.0; }

    /** Что можно выключить на вкладке «Экран». */
    enum Switch {
        SHIFT_HINT(ClientConfig.SHIFT_HINT), JUMP_GHOST(ClientConfig.JUMP_GHOST), KUNAI_SIGHT(ClientConfig.KUNAI_SIGHT), AIR_DASHES(ClientConfig.AIR_DASHES), PORTION(ClientConfig.PORTION),
        EYES_HINT(ClientConfig.EYES_HINT), AIM_PUNCH(ClientConfig.AIM_PUNCH), LAND_SHAKE(ClientConfig.LAND_SHAKE), OLD_FIGURE(ClientConfig.OLD_FIGURE),
        CHAKRA_LINES(ClientConfig.CHAKRA_LINES), SEAL_GUIDE(ClientConfig.SEAL_GUIDE), WATER_WAKE(ClientConfig.WATER_WAKE), WATER_SPLASH(ClientConfig.WATER_SPLASH), FIRST_PERSON_BODY(ClientConfig.FIRST_PERSON_BODY),
        SHOULDER_CAM(ClientConfig.SHOULDER_CAM), SHOULDER_LEFT(ClientConfig.SHOULDER_LEFT), POINT_CHARGE(ClientConfig.POINT_CHARGE), CLONE_WHEEL(ClientConfig.CLONE_WHEEL), MOVE_CUES(ClientConfig.MOVE_CUES),
        NATURE_BADGE(ClientConfig.NATURE_BADGE), NATURE_LINES(ClientConfig.NATURE_LINES), NATURE_ARROWS(ClientConfig.NATURE_ARROWS), SEAL_HINT(ClientConfig.SEAL_HINT);

        private final ModConfigSpec.BooleanValue value;

        Switch(ModConfigSpec.BooleanValue value) {
            this.value = value;
        }

        String key() {
            return "config.chakrajutsu." + name().toLowerCase(java.util.Locale.ROOT);
        }

        boolean on() {
            return SPEC.isLoaded() ? value.get() : value.getDefault();
        }

        void set(boolean on) {
            put(value, on);
        }
    }

    /** Записать и сразу сохранить в файл. */
    private static <T> void put(ModConfigSpec.ConfigValue<T> value, T to) {
        if (!SPEC.isLoaded()) return;
        value.set(to);
        SPEC.save();
    }

    static void sealStyle(SealIcons.Style to) {
        put(SEAL_STYLE, to);
    }

    static SealHands.Look sealArms() {
        return SPEC.isLoaded() ? SEAL_ARMS.get() : SealHands.Look.SILHOUETTE;
    }

    static void sealArms(SealHands.Look to) {
        put(SEAL_ARMS, to);
    }

    static BloodColor.Preset myPreset() {
        return SPEC.isLoaded() ? MY_BLOOD.get() : BloodColor.Preset.DARK_RED;
    }

    static void myPreset(BloodColor.Preset to) {
        put(MY_BLOOD, to);
    }

    static String myHex() {
        return SPEC.isLoaded() ? MY_BLOOD_HEX.get() : MY_BLOOD_HEX.getDefault();
    }

    static void myHex(String to) {
        put(MY_BLOOD_HEX, to);
    }

    static BloodColor.Preset enemyPreset() {
        return SPEC.isLoaded() ? ENEMY_BLOOD.get() : BloodColor.Preset.DARK_RED;
    }

    static void enemyPreset(BloodColor.Preset to) {
        put(ENEMY_BLOOD, to);
    }

    static String enemyHex() {
        return SPEC.isLoaded() ? ENEMY_BLOOD_HEX.get() : ENEMY_BLOOD_HEX.getDefault();
    }

    static void enemyHex(String to) {
        put(ENEMY_BLOOD_HEX, to);
    }

    static void theirBlood(boolean to) {
        put(THEIR_BLOOD, to);
    }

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
    }

    /** Тусклый контур и подсказка, когда до врага достал бы рывок с ударом, но в глазах нет чакры. */
    static boolean eyesHint() {
        return SPEC.isLoaded() && EYES_HINT.get();
    }

    /** H держишь — колесо приказов клонам. */
    static boolean cloneWheel() {
        return !SPEC.isLoaded() || CLONE_WHEEL.get();
    }

    /** Толчок камеры от попавшей линии в тайдзюцу. */
    static boolean aimPunch() {
        return !SPEC.isLoaded() || AIM_PUNCH.get();
    }
}
