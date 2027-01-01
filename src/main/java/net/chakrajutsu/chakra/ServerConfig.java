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
    private static final ModConfigSpec.DoubleValue OVERLOAD_TOUGHNESS = BUILDER.comment("Overload: seconds you can keep holding R past a full stance with no harm, at zero control.")
            .translation("config.chakrajutsu.overload_toughness").defineInRange("overloadSafeSeconds", 1.5, 0.0, 600.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_CONTROL = BUILDER.comment("Overload: the same at full control (God of Shinobi).")
            .translation("config.chakrajutsu.overload_control").defineInRange("overloadSafeSecondsMaster", 5.0, 0.0, 600.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_SPAN = BUILDER.comment("Overload: seconds of warnings after that until the blast, at zero control (shaking and sparks grow, wounds from a third of it).")
            .translation("config.chakrajutsu.overload_span").defineInRange("overloadBlastSeconds", 3.0, 0.05, 600.0);
    private static final ModConfigSpec.DoubleValue OVERLOAD_SPAN_MASTER = BUILDER.comment("Overload: the same at full control.")
            .translation("config.chakrajutsu.overload_span_master").defineInRange("overloadBlastSecondsMaster", 10.0, 0.05, 600.0);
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
    // Рост чакры по рангам (хозяин 23.12): у новичка как было (×1), почти весь прирост — между Санином и Богом шиноби.
    private static final ModConfigSpec.ConfigValue<java.util.List<? extends Double>> CHAKRA_CURVE = BUILDER
            .comment("Chakra growth by rank: multiplier at the Genin, Chunin, Jonin, Sannin and God of shinobi marks (a novice is x1). Between marks it grows smoothly (geometric). Applies to yin/yang reserve (volume), point capacity and pour speed (control), and recovery. Action costs do not change.")
            .translation("config.chakrajutsu.chakra_curve").defineList("chakraCurve", java.util.List.of(1.1, 1.25, 1.5, 2.0, 10.0), () -> 1.0, o -> o instanceof Double d && d >= 0.1 && d <= 1000.0);
    private static final ModConfigSpec.DoubleValue RAM_RETURN_SECONDS = BUILDER.comment("Ram: seconds to return the double of a full Ram charge back to the reserve.")
            .translation("config.chakrajutsu.ram_return_seconds").defineInRange("ramReturnSeconds", 30.0, 1.0, 3600.0);
    private static final ModConfigSpec.DoubleValue IDLE_LEAK = BUILDER.comment("Stance points at rest leak this share of their capacity per second at zero control; it falls with control and is zero for the God of shinobi.")
            .translation("config.chakrajutsu.idle_leak").defineInRange("idleLeak", 0.003, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue BODY_RUN = BUILDER.comment("Bodily strength (yang) growth per second of running on chakra. Strength and yang are one stat since 0.9.1.8; melee hits, wounds in a fight and grabs grow it too.")
            .translation("config.chakrajutsu.body_run").defineInRange("bodyRun", 0.0002, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue WB_MIN = BUILDER.comment("Wind blade from a kunai: longest blade (blocks) at zero control.")
            .translation("config.chakrajutsu.wind_blade_min").defineInRange("windBladeMin", 1.0, 0.0, 16.0);
    private static final ModConfigSpec.DoubleValue WB_MAX = BUILDER.comment("Wind blade: longest blade (blocks) for a God of shinobi.")
            .translation("config.chakrajutsu.wind_blade_max").defineInRange("windBladeMax", 3.0, 0.0, 16.0);
    private static final ModConfigSpec.DoubleValue WB_GROW = BUILDER.comment("Wind blade: growth, blocks per second while pouring.")
            .translation("config.chakrajutsu.wind_blade_grow").defineInRange("windBladeGrow", 1.0, 0.01, 16.0);
    private static final ModConfigSpec.DoubleValue WB_COST = BUILDER.comment("Wind blade: chakra per block of blade grown.")
            .translation("config.chakrajutsu.wind_blade_cost").defineInRange("windBladeCost", 20.0, 0.0, 1000.0);
    private static final ModConfigSpec.DoubleValue WB_UPKEEP = BUILDER.comment("Wind blade: kunai charge spent per second per block of blade.")
            .translation("config.chakrajutsu.wind_blade_upkeep").defineInRange("windBladeUpkeep", 1.0, 0.0, 100.0);
    private static final ModConfigSpec.DoubleValue WB_DAMAGE = BUILDER.comment("Wind blade: extra melee damage share per block of blade.")
            .translation("config.chakrajutsu.wind_blade_damage").defineInRange("windBladeDamage", 0.35, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue JUMP_AIM_SHARE = BUILDER.comment("Shift jump to the ghost crosshair: share of the Ctrl dash price for the same distance.")
            .translation("config.chakrajutsu.jump_aim_share").defineInRange("jumpAimShare", 0.5, 0.0, 2.0);
    private static final ModConfigSpec.DoubleValue AIM_SHORT = BUILDER.comment("Aimed Shift jump (Snake) and Ctrl dash (Tiger): share of the full reach without Bird; a full Bird gives the whole reach.")
            .translation("config.chakrajutsu.aim_short").defineInRange("aimShort", 0.4, 0.05, 1.0);
    private static final ModConfigSpec.DoubleValue FALL_SNAKE = BUILDER.comment("Fall: share of the fall a charged Snake takes alone.")
            .translation("config.chakrajutsu.fall_snake_share").defineInRange("fallSnakeShare", 0.5, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue FALL_OX = BUILDER.comment("Fall: share Snake together with Ox takes.")
            .translation("config.chakrajutsu.fall_ox_share").defineInRange("fallOxShare", 0.95, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue FALL_OX_COST = BUILDER.comment("Fall: Snake price per block with Ox (times the plain price).")
            .translation("config.chakrajutsu.fall_ox_cost").defineInRange("fallOxCost", 2.0, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue FALL_DOG_COST = BUILDER.comment("Fall: Snake price per block with Dog (times the plain price); the rest hits the Dog shield.")
            .translation("config.chakrajutsu.fall_dog_cost").defineInRange("fallDogCost", 0.5, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue NATURE_UPKEEP = BUILDER.comment("Nature in body points: chakra per second the point spends while its effect works.")
            .translation("config.chakrajutsu.nature_upkeep").defineInRange("natureUpkeep", 0.5, 0.0, 20.0);
    private static final ModConfigSpec.DoubleValue FIRE_HOLD = BUILDER.comment("Fireball: while you keep exhaling after the ball has grown, each second costs this share of the chakra poured in, per growth time (0 = free, as before 0.9.1.8).")
            .translation("config.chakrajutsu.fire_hold_cost").defineInRange("fireHoldCost", 0.5, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue FIRE_HOLD_FLOOR = BUILDER.comment("Fireball: exhaling costs at least this share of your full reserve per second (0.04 = a full reserve lasts 25 s at most, whatever your rank; 0 = no floor).")
            .translation("config.chakrajutsu.fire_hold_floor").defineInRange("fireHoldFloor", 0.04, 0.0, 1.0);

    private static final ModConfigSpec.DoubleValue CONTROL_GROWTH = BUILDER.comment("Chakra control growth speed (techniques, water, snow, walls): 1 = as designed, 0 = control does not grow.")
            .translation("config.chakrajutsu.control_growth").defineInRange("controlGrowth", 1.0, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue DRILL_GROWTH = BUILDER.comment("Control exercises (leaf, tree, water): control gained per second while the flow is kept near the wandering level (volume grows from the chakra spent).")
            .translation("config.chakrajutsu.drill_growth").defineInRange("drillGrowth", 0.0002, 0.0, 0.01);
    private static final ModConfigSpec.DoubleValue DRILL_CLEAN = BUILDER.comment("Control exercises: growth multiplier after 10 seconds in a row without a mistake.")
            .translation("config.chakrajutsu.drill_clean").defineInRange("drillClean", 1.5, 1.0, 5.0);
    private static final ModConfigSpec.DoubleValue DRILL_COST = BUILDER.comment("Control exercises: chakra per second at full flow (temporary: a novice's full reserve lasts about 3 minutes).")
            .translation("config.chakrajutsu.drill_cost").defineInRange("drillCost", 2.0, 0.0, 100.0);
    private static final ModConfigSpec.DoubleValue DRILL_IDLE_SHARE = BUILDER.comment("Control exercises: standing with the leaf without steering the flow grows control at this share of the usual rate.")
            .translation("config.chakrajutsu.drill_idle_share").defineInRange("drillIdleShare", 0.15, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue SURFACE_STAND_SHARE = BUILDER.comment("Standing still on water or a wall (no exercise) grows control at this share of the growth while moving.")
            .translation("config.chakrajutsu.surface_stand_share").defineInRange("surfaceStandShare", 0.15, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue DRILL_CLEAN_ERROR = BUILDER.comment("Control exercises: how far the flow may be from the wandering level (0..1) and still count as no mistake; only then it grows.")
            .translation("config.chakrajutsu.drill_clean_error").defineInRange("drillCleanError", 0.12, 0.01, 1.0);
    private static final ModConfigSpec.DoubleValue DRILL_FAIL = BUILDER.comment("Control exercises: the exercise breaks when the flow is further than this from the level...")
            .translation("config.chakrajutsu.drill_fail").defineInRange("drillFail", 0.35, 0.02, 1.0);
    private static final ModConfigSpec.DoubleValue DRILL_FAIL_SECONDS = BUILDER.comment("...for longer than this many seconds in a row.")
            .translation("config.chakrajutsu.drill_fail_seconds").defineInRange("drillFailSeconds", 1.0, 0.05, 30.0);
    private static final ModConfigSpec.DoubleValue DRILL_IDLE = BUILDER.comment("Control exercises: a flow not moved for this many seconds gives no growth.")
            .translation("config.chakrajutsu.drill_idle").defineInRange("drillIdle", 3.0, 0.5, 60.0);
    private static final ModConfigSpec.DoubleValue DRILL_CLEAN_AFTER = BUILDER.comment("Control exercises: seconds in a row without a mistake before the clean bonus (drillClean) applies.")
            .translation("config.chakrajutsu.drill_clean_after").defineInRange("drillCleanAfter", 10.0, 0.0, 600.0);
    private static final ModConfigSpec.DoubleValue VOLUME_GROWTH = BUILDER.comment("Yin volume growth speed from practice: 1 = keeps pace with control up to Sannin, 0 = only the exhaustion cycle and training bonus.")
            .translation("config.chakrajutsu.volume_growth").defineInRange("volumeGrowth", 1.0, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue SLEEP_REGEN = BUILDER.comment("Sleeping: yin and yang each recover this share of their maximum per tick (never slower than before 0.9.1.8). A night slept through fills both.")
            .translation("config.chakrajutsu.sleep_regen").defineInRange("sleepRegen", 0.0025, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue FOOD_YANG = BUILDER.comment("Eating: yang recovered per point of the food's nutrition, as a share of the yang maximum (steak 8 x 0.025 = 20%).")
            .translation("config.chakrajutsu.food_yang").defineInRange("foodYang", 0.025, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue FOOD_YIN = BUILDER.comment("Eating: yin recovered per point of the food's nutrition, as a share of the yin maximum.")
            .translation("config.chakrajutsu.food_yin").defineInRange("foodYin", 0.00625, 0.0, 1.0);
    private static final ModConfigSpec.BooleanValue RECOUNT_SKILLS = BUILDER.comment("Once per character on the first load with 0.9.1.8: cut agility, control and bodily strength gained before to match the slower growth. The old numbers go to the server log.")
            .translation("config.chakrajutsu.recount_skills").define("recountSkills", true);
    private static final ModConfigSpec.DoubleValue DUEL_SPEED_WINDOW = BUILDER.comment("Taijutsu: a faster attacker shortens the defence window by up to this share (4 speed ranks apart); 0 = off.")
            .translation("config.chakrajutsu.duel_speed_window").defineInRange("duelSpeedWindow", 0.25, 0.0, 0.9);
    private static final ModConfigSpec.DoubleValue AGILITY_GROWTH = BUILDER.comment("Agility growth speed (jumps, grabs, wall jumps, rolls, surfaces, course): 1 = as designed.")
            .translation("config.chakrajutsu.agility_growth").defineInRange("agilityGrowth", 1.0, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue SPEED_GROWTH = BUILDER.comment("Speed growth speed (running, tempo hops, flicker): 1 = as designed.")
            .translation("config.chakrajutsu.speed_growth").defineInRange("speedGrowth", 1.0, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue NATURE_SWIM = BUILDER.comment("Water in the legs: extra swim speed (share).")
            .translation("config.chakrajutsu.nature_swim").defineInRange("natureSwim", 0.6, 0.0, 5.0);
    private static final ModConfigSpec.DoubleValue NATURE_JUMP = BUILDER.comment("Wind in the legs: extra jump strength.")
            .translation("config.chakrajutsu.nature_jump").defineInRange("natureJump", 0.12, 0.0, 2.0);
    private static final ModConfigSpec.DoubleValue NATURE_DIG = BUILDER.comment("Earth in the hand (Monkey): digs faster, up to this extra share at a full point (from 30% of it at the lowest charge).")
            .translation("config.chakrajutsu.nature_dig").defineInRange("natureDig", 1.0, 0.0, 5.0);
    private static final ModConfigSpec.DoubleValue NATURE_EARTH_SHIELD = BUILDER.comment("Earth in the shield (Dog): the same damage costs this share less chakra.")
            .translation("config.chakrajutsu.nature_earth_shield").defineInRange("natureEarthShield", 0.25, 0.0, 0.9);
    private static final ModConfigSpec.DoubleValue NATURE_SPEED = BUILDER.comment("Lightning in the legs: extra movement speed (share).")
            .translation("config.chakrajutsu.nature_speed").defineInRange("natureSpeed", 0.2, 0.0, 3.0);
    private static final ModConfigSpec.DoubleValue WATER_WALL_MIN = BUILDER.comment("Water wall after a slide on water: height (blocks) after a slow slide.")
            .translation("config.chakrajutsu.water_wall_min").defineInRange("waterWallMin", 1.5, 0.5, 10.0);
    private static final ModConfigSpec.DoubleValue WATER_WALL_MAX = BUILDER.comment("Water wall after a slide on water: height (blocks) after a fast slide.")
            .translation("config.chakrajutsu.water_wall_max").defineInRange("waterWallMax", 5.0, 0.5, 12.0);
    private static final ModConfigSpec.DoubleValue WATER_WALL_MIN_SEC = BUILDER.comment("Water wall: how long (seconds) the lowest one stands.")
            .translation("config.chakrajutsu.water_wall_min_sec").defineInRange("waterWallMinSec", 1.0, 0.25, 10.0);
    private static final ModConfigSpec.DoubleValue WATER_WALL_MAX_SEC = BUILDER.comment("Water wall: how long (seconds) the highest one stands.")
            .translation("config.chakrajutsu.water_wall_max_sec").defineInRange("waterWallMaxSec", 4.0, 0.25, 15.0);
    private static final ModConfigSpec.DoubleValue YANG_REGEN_SEAL = BUILDER.comment("Seal that speeds up body (yang) chakra recovery while charged: extra yang per tick, before the yang growth boost.")
            .translation("config.chakrajutsu.yang_regen_seal").defineInRange("yangRegenSeal", 0.05, 0.0, 5.0);
    private static final ModConfigSpec.DoubleValue YANG_REGEN_SEAL_COST = BUILDER.comment("Seal that speeds up yang recovery: how much of its charge it spends per tick.")
            .translation("config.chakrajutsu.yang_regen_seal_cost").defineInRange("yangRegenSealCost", 0.02, 0.0, 5.0);
    private static final ModConfigSpec.DoubleValue HORSE_STEP = BUILDER.comment("Horse alone: the first chakra jump is a plain one; each next one in a row adds this much speed at the usual portion (0.05 = +5%), up to the Tiger's top speed.")
            .translation("config.chakrajutsu.horse_step").defineInRange("horseStep", 0.05, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue HORSE_STEP_LEAST = BUILDER.comment("Horse alone: the same at the smallest portion on the slider.")
            .translation("config.chakrajutsu.horse_step_least").defineInRange("horseStepLeast", 0.02, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue HORSE_STEP_MOST = BUILDER.comment("Horse alone: the same at the biggest portion on the slider.")
            .translation("config.chakrajutsu.horse_step_most").defineInRange("horseStepMost", 0.2, 0.0, 1.0);
    private static final ModConfigSpec.IntValue HORSE_MIN_JUMPS = BUILDER.comment("Horse alone: even at the biggest portion the top speed takes at least this many jumps after the first one.")
            .translation("config.chakrajutsu.horse_min_jumps").defineInRange("horseMinJumps", 2, 1, 20);
    private static final ModConfigSpec.DoubleValue HORSE_TEMPO = BUILDER.comment("Horse alone: tempo starts once the jumps reach this speed (1.2 = 120% of vanilla).")
            .translation("config.chakrajutsu.horse_tempo").defineInRange("horseTempoFrom", 1.2, 1.0, 3.0);
    private static final ModConfigSpec.DoubleValue HORSE_HOP_COST = BUILDER.comment("Horse alone: chakra of the Horse point spent on each chakra jump.")
            .translation("config.chakrajutsu.horse_hop_cost").defineInRange("horseHopCost", 3.0, 0.0, 100.0);
    private static final ModConfigSpec.BooleanValue WATER_WALL = BUILDER.comment("A slide on water raises a wall of water at the end (off until it is reworked).")
            .translation("config.chakrajutsu.water_wall").define("waterWall", false);
    private static final ModConfigSpec.DoubleValue WALL_TURN_ANGLE = BUILDER.comment("Wall run: from the wall in front (plane 2) onto the side wall of an inner corner (plane 4) only when your path turns at least this many degrees away from straight up the wall.")
            .translation("config.chakrajutsu.wall_turn_angle").defineInRange("wallTurnAngle", 60.0, 0.0, 90.0);
    private static final ModConfigSpec.BooleanValue FILL_BY_PORTION = BUILDER.comment("The portion slider also sets how fast R pours chakra into the points: above the usual portion faster, below it slower.")
            .translation("config.chakrajutsu.fill_by_portion").define("fillByPortion", true);
    private static final ModConfigSpec.DoubleValue FILL_PACE_LEAST = BUILDER.comment("Slowest pouring into the points, at the smallest portion (times the usual).")
            .translation("config.chakrajutsu.fill_pace_least").defineInRange("fillPaceLeast", 0.25, 0.01, 1.0);
    private static final ModConfigSpec.DoubleValue FILL_PACE_MOST = BUILDER.comment("Fastest pouring into the points, at the biggest portion (times the usual).")
            .translation("config.chakrajutsu.fill_pace_most").defineInRange("fillPaceMost", 2.0, 1.0, 10.0);
    private static final ModConfigSpec.DoubleValue MONKEY_HANG_COST = BUILDER.comment("Monkey: share of the usual palm cost while hanging on a wall or ceiling on Shift (1 = as before 0.9.0.7, smaller = hangs longer).")
            .translation("config.chakrajutsu.monkey_hang_cost").defineInRange("monkeyHangCost", 0.2, 0.01, 1.0);
    private static final ModConfigSpec.DoubleValue JUTSU_COST_MULT = BUILDER.comment("Techniques: how many times more chakra they take from your reserve than their own price (0.9.0.17).")
            .translation("config.chakrajutsu.jutsu_cost_mult").defineInRange("jutsuCostMult", 1.3, 0.1, 10.0);
    private static final ModConfigSpec.DoubleValue SHROUD_COST_MULT = BUILDER.comment("Shrouds (Ox point, Monkey palm and glove): how many times more chakra charging them takes.")
            .translation("config.chakrajutsu.shroud_cost_mult").defineInRange("shroudCostMult", 1.5, 0.1, 10.0);
    private static final ModConfigSpec.DoubleValue WEAPON_COST_MULT = BUILDER.comment("Charging a weapon (RMB on Monkey): how many times more chakra it takes from the body.")
            .translation("config.chakrajutsu.weapon_cost_mult").defineInRange("weaponCostMult", 1.5, 0.1, 10.0);
    private static final ModConfigSpec.DoubleValue OVERFILL_DAMAGE_EXP = BUILDER.comment("Technique poured past its normal maximum (up to maximum x the control growth of chakraCurve): damage grows as (poured / maximum) to this power. Fireball, Great Breakthrough, Earth Wall, Lightning Strike, Hiding Mist.")
            .translation("config.chakrajutsu.overfill_damage_exp").defineInRange("overfillDamageExp", 0.5, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue OVERFILL_SIZE_EXP = BUILDER.comment("Technique poured past its normal maximum: size and reach grow as (poured / maximum) to this power, never past x2.5.")
            .translation("config.chakrajutsu.overfill_size_exp").defineInRange("overfillSizeExp", 0.3, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue EYES_MINUTES_LEAST = BUILDER.comment("Sharingan and Byakugan, while lit, burn the Bird point: minutes a full point lasts for a novice (nothing else spent from it).")
            .translation("config.chakrajutsu.eyes_minutes_least").defineInRange("eyesMinutesLeast", 3.0, 0.1, 600.0);
    private static final ModConfigSpec.DoubleValue EYES_MINUTES_MOST = BUILDER.comment("The same for a God of Shinobi; between ranks it grows smoothly (3, 5, 8, 12, 18, 30 by default).")
            .translation("config.chakrajutsu.eyes_minutes_most").defineInRange("eyesMinutesMost", 30.0, 0.1, 600.0);
    private static final ModConfigSpec.DoubleValue SHARINGAN_1_BIRD = BUILDER.comment("Sharingan with 1 tomoe: how many times more chakra the Bird point (the eyes) holds.")
            .translation("config.chakrajutsu.sharingan_1_bird").defineInRange("sharingan1Bird", 1.2, 1.0, 5.0);
    private static final ModConfigSpec.DoubleValue SHARINGAN_2_BIRD = BUILDER.comment("Sharingan with 2 tomoe: how many times more chakra the Bird point holds.")
            .translation("config.chakrajutsu.sharingan_2_bird").defineInRange("sharingan2Bird", 1.35, 1.0, 5.0);
    private static final ModConfigSpec.DoubleValue SHARINGAN_3_BIRD = BUILDER.comment("Sharingan with 3 tomoe: how many times more chakra the Bird point holds.")
            .translation("config.chakrajutsu.sharingan_3_bird").defineInRange("sharingan3Bird", 1.5, 1.0, 5.0);
    private static final ModConfigSpec.DoubleValue BYAKUGAN_BIRD = BUILDER.comment("Byakugan: how many times more chakra the Bird point holds.")
            .translation("config.chakrajutsu.byakugan_bird").defineInRange("byakuganBird", 2.0, 1.0, 5.0);
    private static final ModConfigSpec.DoubleValue ELEMENT_PIERCE = BUILDER.comment("An attack whose element beats the element of the defence (fire > wind > lightning > earth > water > fire) ignores this share of the Dog shield and of the Ox shroud hearts.")
            .translation("config.chakrajutsu.element_pierce").defineInRange("elementPierce", 0.3, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue SENSE_BASE_LEAST = BUILDER.comment("Chakra sense range without the Hare, for a beginner in sensing (blocks).")
            .translation("config.chakrajutsu.sense_base_least").defineInRange("senseBaseLeast", 16.0, 4.0, 64.0);
    private static final ModConfigSpec.DoubleValue SENSE_BASE_MOST = BUILDER.comment("Chakra sense range without the Hare, for a God of Shinobi in sensing (blocks); grows smoothly through the ranks. The Hare still widens it up to 64.")
            .translation("config.chakrajutsu.sense_base_most").defineInRange("senseBaseMost", 32.0, 4.0, 64.0);
    private static final ModConfigSpec.DoubleValue SHROUD_HIT_MOST = BUILDER.comment("Hand shroud: how much stronger the chakra part of a bare-hand strike is while the shroud is lit, for a God of Shinobi (0.25 = +25%); grows smoothly with control from Genin.")
            .translation("config.chakrajutsu.shroud_hit_most").defineInRange("shroudHitMost", 0.25, 0.0, 2.0);
    private static final ModConfigSpec.IntValue KUNAI_GLOW_SECONDS = BUILDER.comment("Seconds a charged kunai keeps its chakra sheath after the throw (in flight and stuck), fading out smoothly. Looks only.")
            .translation("config.chakrajutsu.kunai_glow_seconds").defineInRange("kunaiGlowSeconds", 10, 0, 120);
    private static final ModConfigSpec.DoubleValue MOB_CHAKRA_PER_HEALTH = BUILDER.comment("Every mob has a little chakra: this much per point of its max health (a novice player has 100).")
            .translation("config.chakrajutsu.mob_chakra_per_health").defineInRange("mobChakraPerHealth", 1.0, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue MOB_CHAKRA_MOST = BUILDER.comment("Most chakra an ordinary mob can have (keep it below a novice, 100).")
            .translation("config.chakrajutsu.mob_chakra_most").defineInRange("mobChakraMost", 40.0, 0.0, 1000.0);
    private static final ModConfigSpec.DoubleValue BOSS_CHAKRA_MOST = BUILDER.comment("Most chakra a boss (wither, ender dragon, warden, elder guardian, other bosses) can have.")
            .translation("config.chakrajutsu.boss_chakra_most").defineInRange("bossChakraMost", 250.0, 0.0, 5000.0);
    private static final ModConfigSpec.DoubleValue HORSE_TIGER_RUN_LEAST = BUILDER.comment("Horse and Tiger together in the stance: running is this many times faster at the usual portion (Tiger or Horse alone: as before).")
            .translation("config.chakrajutsu.horse_tiger_run_least").defineInRange("horseTigerRunLeast", 1.15, 1.0, 4.0);
    private static final ModConfigSpec.DoubleValue HORSE_TIGER_RUN_MOST = BUILDER.comment("Horse and Tiger together: how many times faster running gets with the portion slider turned all the way up.")
            .translation("config.chakrajutsu.horse_tiger_run_most").defineInRange("horseTigerRunMost", 2.0, 1.0, 4.0);
    private static final ModConfigSpec.DoubleValue WATER_SLIDE_MOST = BUILDER.comment("Slide on water: top speed in blocks per tick (a slide on land stops at 1.0). The wave behind it grows with speed.")
            .translation("config.chakrajutsu.water_slide_most").defineInRange("waterSlideMost", 2.0, 0.5, 4.0);
    private static final ModConfigSpec.DoubleValue WATER_SLIDE_BOOST = BUILDER.comment("Slide on water: the speed you land or run onto the water with is multiplied by this (a slide on land: 1.25).")
            .translation("config.chakrajutsu.water_slide_boost").defineInRange("waterSlideBoost", 2.2, 1.0, 5.0);
    private static final ModConfigSpec.DoubleValue WATER_SLIDE_KEEP = BUILDER.comment("Slide on water: share of speed kept each tick (a slide on land: 0.95). Higher = slides farther.")
            .translation("config.chakrajutsu.water_slide_keep").defineInRange("waterSlideKeep", 0.97, 0.8, 0.995);
    private static final ModConfigSpec.DoubleValue BRAKE_WAVE_PUSH = BUILDER.comment("Sudden stop on water at top speed: how hard the wave pushes those ahead of you (blocks per tick, no damage). 0 = looks only.")
            .translation("config.chakrajutsu.brake_wave_push").defineInRange("brakeWavePush", 1.4, 0.0, 4.0);
    private static final ModConfigSpec.DoubleValue SLIDE_JUMP_HIGHER = BUILDER.comment("Jump out of a slide (during it and slideJumpTicks after): how much higher than a plain jump (0.25 = +25% height).")
            .translation("config.chakrajutsu.slide_jump_higher").defineInRange("slideJumpHigher", 0.25, 0.0, 2.0);
    private static final ModConfigSpec.DoubleValue SLIDE_JUMP_FARTHER = BUILDER.comment("Jump out of a slide: how much more forward speed it keeps (0.35 = +35%); never faster than the slide itself can go.")
            .translation("config.chakrajutsu.slide_jump_farther").defineInRange("slideJumpFarther", 0.35, 0.0, 2.0);
    private static final ModConfigSpec.IntValue SLIDE_JUMP_TICKS = BUILDER.comment("Ticks after a slide ends during which a jump still counts as a slide jump (6 = 0.3 s).")
            .translation("config.chakrajutsu.slide_jump_ticks").defineInRange("slideJumpTicks", 6, 0, 40);
    private static final ModConfigSpec.DoubleValue QUAKE_DAMAGE = BUILDER.comment("Snake + Ox landing: shockwave damage at the centre (less towards the edge; grows with the fall and the Ox charge).")
            .translation("config.chakrajutsu.quake_damage").defineInRange("quakeDamage", 8.0, 0.0, 200.0);
    private static final ModConfigSpec.DoubleValue QUAKE_MIN_FALL = BUILDER.comment("Snake + Ox landing: shockwave only from this many blocks above the safe fall.")
            .translation("config.chakrajutsu.quake_min_fall").defineInRange("quakeMinFall", 3.0, 0.0, 64.0);
    private static final ModConfigSpec.DoubleValue QUAKE_RADIUS = BUILDER.comment("Snake + Ox landing: largest shockwave radius (blocks).")
            .translation("config.chakrajutsu.quake_radius").defineInRange("quakeRadius", 8.0, 1.0, 32.0);
    private static final ModConfigSpec.DoubleValue QUAKE_POWER = BUILDER.comment("Snake + Ox landing: knockback at the centre.")
            .translation("config.chakrajutsu.quake_power").defineInRange("quakePower", 1.4, 0.0, 6.0);
    private static final ModConfigSpec.DoubleValue ANVIL_PER_BLOCK = BUILDER.comment("Snake + Ox landing right on someone: damage per block fallen, like an anvil.")
            .translation("config.chakrajutsu.anvil_per_block").defineInRange("anvilPerBlock", 2.0, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue ANVIL_MAX = BUILDER.comment("Snake + Ox landing right on someone: most damage.")
            .translation("config.chakrajutsu.anvil_max").defineInRange("anvilMax", 40.0, 0.0, 200.0);
    private static final ModConfigSpec.DoubleValue WEIGHTS_BOOST = BUILDER.comment("Leg weights dropped (B): extra speed afterwards, share (0.3 = +30%). 0 turns it off.")
            .translation("config.chakrajutsu.weights_boost").defineInRange("weightsBoost", 0.3, 0.0, 2.0);
    private static final ModConfigSpec.IntValue WEIGHTS_BOOST_SECONDS = BUILDER.comment("Leg weights dropped: how long the extra speed lasts (seconds).")
            .translation("config.chakrajutsu.weights_boost_seconds").defineInRange("weightsBoostSeconds", 10, 0, 120);
    private static final ModConfigSpec.IntValue WEIGHTS_WORN_MINUTES = BUILDER.comment("Leg weights dropped: the speed boost only comes if they were worn this many minutes in a row.")
            .translation("config.chakrajutsu.weights_worn_minutes").defineInRange("weightsWornMinutes", 5, 0, 120);
    private static final ModConfigSpec.IntValue WEIGHTS_TOSS_SECONDS = BUILDER.comment("Leg weights: thrown out of the inventory at most this many seconds after taking them off still counts as dropping them (thud, boost).")
            .translation("config.chakrajutsu.weights_toss_seconds").defineInRange("weightsTossSeconds", 10, 0, 600);
    private static final ModConfigSpec.IntValue WEIGHTS_SHAKE_COOLDOWN = BUILDER.comment("Leg weights dropped: seconds before the next drop can shake the ground again.")
            .translation("config.chakrajutsu.weights_shake_cooldown").defineInRange("weightsShakeCooldown", 10, 0, 600);
    private static final ModConfigSpec.BooleanValue CLONE_DECOY = BUILDER.comment("Order wheel: Decoy - one clone goes at the target head-on and draws it, the rest wait behind it and strike together once it is busy.")
            .translation("config.chakrajutsu.clone_decoy").define("cloneDecoy", true);
    private static final ModConfigSpec.BooleanValue CLONE_TOSS = BUILDER.comment("Order wheel: Toss - a clone near you throws you up when you jump, or leaps to you and pushes you instead of your first air dash (costs the clone's chakra).")
            .translation("config.chakrajutsu.clone_toss").define("cloneToss", true);
    private static final ModConfigSpec.BooleanValue CLONE_WEDGE = BUILDER.comment("Order wheel: Wedge - clones stand in a V ahead of you with a gap in your line of sight; the nearest strike your target first.")
            .translation("config.chakrajutsu.clone_wedge").define("cloneWedge", true);
    private static final ModConfigSpec.BooleanValue CLONE_CHAIN = BUILDER.comment("Order wheel: Chain - a line across your view on both sides; they stop whoever tries to pass and do not chase far.")
            .translation("config.chakrajutsu.clone_chain").define("cloneChain", true);
    private static final ModConfigSpec.BooleanValue CLONE_SCATTER = BUILDER.comment("Order wheel: Scatter - spread 6-8 blocks apart around you so one technique cannot hit them all; each takes its own nearest target.")
            .translation("config.chakrajutsu.clone_scatter").define("cloneScatter", true);
    private static final ModConfigSpec.BooleanValue CLONE_AMBUSH = BUILDER.comment("Order wheel: Ambush - take cover out of the enemy's sight, crouch and wait; all strike together when an enemy comes close, you strike or one of them is hit.")
            .translation("config.chakrajutsu.clone_ambush").define("cloneAmbush", true);
    private static final ModConfigSpec.BooleanValue CLONE_GUARD = BUILDER.comment("Shadow clones on Guard stand in a ring all around you, step between you and whoever comes at you and stay close while you weave seals; off = the old half ring behind you.")
            .translation("config.chakrajutsu.clone_guard").define("cloneGuard", true);
    private static final ModConfigSpec.BooleanValue CLONE_SURROUND = BUILDER.comment("Order wheel: shadow clones can be ordered to Surround a target - they stand evenly around it and strike in turn from different sides.")
            .translation("config.chakrajutsu.clone_surround").define("cloneSurround", true);
    private static final ModConfigSpec.IntValue KUNAI_PACK_MS = BUILDER.comment("Kunai stance: holding LMB this many milliseconds starts a pack (a second kunai between the fingers), and every further this many adds one more, up to the rank limit. A shorter click throws one kunai on release.")
            .translation("config.chakrajutsu.kunai_pack_ms").defineInRange("kunaiPackMs", 200, 50, 2000);
    private static final ModConfigSpec.IntValue KUNAI_WAVE_GAP = BUILDER.comment("Kunai throw in a jump with locked targets: ticks between the waves (front, right, left, behind).")
            .translation("config.chakrajutsu.kunai_wave_gap").defineInRange("kunaiWaveGap", 5, 1, 40);
    private static final ModConfigSpec.ConfigValue<String> KUNAI_WAVE_ORDER = BUILDER.comment("Order of those waves: front_sides_back (front first, then the sides, then behind) or random. Can be switched in game: /chakrajutsu kunaiwaves front_sides_back|random.")
            .translation("config.chakrajutsu.kunai_wave_order").define("kunaiWaveOrder", "front_sides_back");
    private static final ModConfigSpec.DoubleValue TREE_REACH = BUILDER.comment("Three Stars at a tree: how close the trunk must be, in blocks.")
            .translation("config.chakrajutsu.tree_reach").defineInRange("treeReach", 2.0, 1.0, 5.0);
    private static final ModConfigSpec.DoubleValue TREE_MIN_SERIES = BUILDER.comment("Three Stars: a series of six strikes faster than this many seconds is not counted.")
            .translation("config.chakrajutsu.tree_min_series").defineInRange("treeMinSeries", 3.0, 0.0, 60.0);
    private static final ModConfigSpec.DoubleValue TREE_STRENGTH = BUILDER.comment("Three Stars: body strength gained for a clean series.")
            .translation("config.chakrajutsu.tree_strength").defineInRange("treeStrength", 0.0012, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue TREE_EXHAUSTION = BUILDER.comment("Three Stars: food exhaustion for a clean series (4 = one hunger point).")
            .translation("config.chakrajutsu.tree_exhaustion").defineInRange("treeExhaustion", 0.8, 0.0, 40.0);    private static final ModConfigSpec.IntValue PAPER_NATIVE_SHEETS = BUILDER.comment("Element training with plain paper: successful sheets to open an element you have an affinity for (the chakra paper shows it).")
            .translation("config.chakrajutsu.paper_native_sheets").defineInRange("paperNativeSheets", 10, 1, 10000);
    private static final ModConfigSpec.IntValue PAPER_FOREIGN_SHEETS = BUILDER.comment("Element training: successful sheets to open any other element (the same for each, author 01.01).")
            .translation("config.chakrajutsu.paper_foreign_sheets").defineInRange("paperForeignSheets", 30, 1, 10000);
    private static final ModConfigSpec.DoubleValue PAPER_INTELLECT = BUILDER.comment("Element training: the Intellect genome divides the sheets needed by this.")
            .translation("config.chakrajutsu.paper_intellect").defineInRange("paperIntellect", 1.5, 1.0, 10.0);
    private static final ModConfigSpec.IntValue PAPER_MIN_SECONDS = BUILDER.comment("Element training: a sheet finished faster than this many seconds is not counted (guards against a cheating client).")
            .translation("config.chakrajutsu.paper_min_seconds").defineInRange("paperMinSeconds", 20, 0, 600);
    private static final ModConfigSpec.DoubleValue PAPER_PRESS_COST = BUILDER.comment("Element training: chakra per press of the chakra key (wind).")
            .translation("config.chakrajutsu.paper_press_cost").defineInRange("paperPressCost", 1.5, 0.0, 100.0);
    private static final ModConfigSpec.DoubleValue PAPER_FLOW_COST = BUILDER.comment("Element training: chakra per second while the chakra key is held (elements trained by a steady flow).")
            .translation("config.chakrajutsu.paper_flow_cost").defineInRange("paperFlowCost", 2.0, 0.0, 100.0);
    private static final ModConfigSpec.IntValue PAPER_WIND_HITS = BUILDER.comment("Wind training: good hits that cut the sheet in half.")
            .translation("config.chakrajutsu.paper_wind_hits").defineInRange("paperWindHits", 12, 1, 100);
    private static final ModConfigSpec.IntValue PAPER_WIND_MISSES = BUILDER.comment("Wind training: misses that tear the sheet out of the hands.")
            .translation("config.chakrajutsu.paper_wind_misses").defineInRange("paperWindMisses", 3, 1, 100);
    private static final ModConfigSpec.IntValue PAPER_WATER_PASSES = BUILDER.comment("Water training: passes of the wet spot from hand to hand that soak the sheet.")
            .translation("config.chakrajutsu.paper_water_passes").defineInRange("paperWaterPasses", 6, 1, 100);
    private static final ModConfigSpec.IntValue PAPER_LIGHTNING_SPARKS = BUILDER.comment("Lightning training: sparks caught that crumple the sheet.")
            .translation("config.chakrajutsu.paper_lightning_sparks").defineInRange("paperLightningSparks", 8, 1, 100);
    private static final ModConfigSpec.IntValue PAPER_LIGHTNING_MISSES = BUILDER.comment("Lightning training: sparks missed that burn the sheet.")
            .translation("config.chakrajutsu.paper_lightning_misses").defineInRange("paperLightningMisses", 1, 1, 100);
    private static final ModConfigSpec.DoubleValue PAPER_EARTH_SECONDS = BUILDER.comment("Earth training: seconds of pressing into the dark spot that rot the sheet.")
            .translation("config.chakrajutsu.paper_earth_seconds").defineInRange("paperEarthSeconds", 30.0, 1.0, 600.0);
    private static final ModConfigSpec.DoubleValue PAPER_FIRE_SWINGS = BUILDER.comment("Fire training: good pushes in rhythm that light the ember (each asks for a bigger swing).")
            .translation("config.chakrajutsu.paper_fire_swings").defineInRange("paperFireSwings", 18.0, 1.0, 200.0);
    private static final ModConfigSpec.BooleanValue PAPER_OPENS_NATIVE = BUILDER.comment("Chakra paper: besides showing the element you learn fastest, it opens it at once (the old way).")
            .translation("config.chakrajutsu.paper_opens_native").define("paperOpensNative", false);
    private static final ModConfigSpec.BooleanValue PROJECTILE_CLASH = BUILDER.comment("Thrown kunai and shuriken knock oncoming projectiles (kunai, shuriken, arrows, bolts, tridents) out of the air: both fly apart and fall.")
            .translation("config.chakrajutsu.projectile_clash").define("projectileClash", true);
    private static final ModConfigSpec.DoubleValue CLASH_RADIUS = BUILDER.comment("Projectiles meet in the air when their paths pass closer than this many blocks during one tick (only between projectiles; hits on mobs and blocks do not change).")
            .translation("config.chakrajutsu.clash_radius").defineInRange("clashRadius", 0.9, 0.1, 3.0);
    private static final ModConfigSpec.IntValue SEAL_BREAK_GUARD = BUILDER.comment("A shuriken hit breaks the seal chain a player is weaving; after that, this many ticks no shuriken can break it again (20 ticks = 1 s).")
            .translation("config.chakrajutsu.seal_break_guard").defineInRange("sealBreakGuardTicks", 30, 0, 200);
    private static final ModConfigSpec.IntValue SHURIKEN_STREAM_TICKS = BUILDER.comment("Shuriken: LMB held throws one after another with this many ticks between them (20 ticks = 1 s).")
            .translation("config.chakrajutsu.shuriken_stream_ticks").defineInRange("shurikenStreamTicks", 5, 2, 40);
    private static final ModConfigSpec.IntValue KUNAI_FAN_TICKS = BUILDER.comment("Kunai: Shift pressed less than this many ticks before the throw = a fan; held longer = aiming at targets (20 ticks = 1 s).")
            .translation("config.chakrajutsu.kunai_fan_ticks").defineInRange("kunaiFanTicks", 8, 0, 40);
    // Одиночные печати по ЛКМ (0.9.1.5, SoloSeals). Цена — в единицах чакры (у новичка запас около 100), с рангом не растёт.
    private static final ModConfigSpec.DoubleValue[] SOLO_COST = new ModConfigSpec.DoubleValue[12], SOLO_COOLDOWN = new ModConfigSpec.DoubleValue[12], SOLO_SECONDS = new ModConfigSpec.DoubleValue[12];
    private static final String[] SOLO_NAMES = {"rat", "ox", "tiger", "hare", "dragon", "snake", "horse", "ram", "monkey", "bird", "dog", "boar"};
    private static final double[][] SOLO_DEFAULTS = { // цена, откат (с), длительность (с); числа балансера, приняты автором 27.12 (0.9.1.9)
            {3, 25, 6}, {5, 20, 4}, {4, 4, 0}, {2, 20, 8}, {5, 35, 15}, {4, 25, 12}, {3, 25, 10}, {0, 30, 5}, {0, 0, 0}, {3, 20, 5}, {4, 15, 2.5}, {5, 8, 0}};
    /** Прежние значения по умолчанию (до 0.9.1.9): в старом файле настроек такие заменяются новыми, изменённые вручную остаются (migrateSolo). */
    private static final double[][] SOLO_OLD_DEFAULTS = {
            {3, 20, 2}, {5, 20, 4}, {4, 4, 0}, {2, 15, 6}, {5, 30, 10}, {4, 25, 10}, {3, 15, 8}, {0, 20, 3}, {0, 0, 0}, {3, 15, 2}, {4, 12, 1}, {5, 8, 0}};
    /** Какие умолчания одиночных печатей уже перенесены в файл; в новом и в старом файле сначала 0. */
    static final int SOLO_DEFAULTS_NOW = 2;
    private static final ModConfigSpec.IntValue SOLO_VERSION;
    static {
        BUILDER.push("soloSeals");
        for (int i = 0; i < 12; i++) {
            String n = SOLO_NAMES[i];
            SOLO_COST[i] = BUILDER.comment("Single seal (LMB) " + n + ": chakra it costs (a novice has about 100).").defineInRange(n + "Cost", SOLO_DEFAULTS[i][0], 0.0, 1000.0);
            SOLO_COOLDOWN[i] = BUILDER.comment("Single seal " + n + ": cooldown, seconds (less with the seal's mastery, see godCooldown).").defineInRange(n + "Cooldown", SOLO_DEFAULTS[i][1], 0.0, 3600.0);
            SOLO_SECONDS[i] = BUILDER.comment("Single seal " + n + ": how long the effect lasts, seconds.").defineInRange(n + "Seconds", SOLO_DEFAULTS[i][2], 0.0, 600.0);
        }
        SOLO_VERSION = BUILDER.comment("Service: which single-seal defaults this file already has. Below " + SOLO_DEFAULTS_NOW + ", values still equal to the old defaults are replaced by the new ones once; values changed by hand stay.")
                .defineInRange("soloDefaultsVersion", 0, 0, 1000);
    }
    // Ранги техник (0.9.1.9): ранг E1…S6 (осечка 10% × ранг), порог контроля (ниже — техника не получается), сколько удачных раз до освоения.
    private static final ModConfigSpec.IntValue[] JUTSU_RANK = new ModConfigSpec.IntValue[net.chakrajutsu.jutsu.Jutsu.values().length], JUTSU_USES = new ModConfigSpec.IntValue[JUTSU_RANK.length];
    private static final ModConfigSpec.DoubleValue[] JUTSU_CONTROL = new ModConfigSpec.DoubleValue[JUTSU_RANK.length];
    /** Техника без цепочки печатей: сколько печатей засчитать в рост контроля (теневой клон — Крест, 1; Расенган — 3). */
    private static final ModConfigSpec.IntValue[] JUTSU_SEALS_COUNTED = new ModConfigSpec.IntValue[JUTSU_RANK.length];
    /** По порядку Jutsu: ранг, порог контроля, N. Контроль: Генин 0,1, Чунин 0,3, Джонин 0,55, Санин 0,85. */
    private static final double[][] JUTSU_DEFAULTS = {
            {3, 0.3, 32}, {2, 0.05, 24}, {1, 0, 20}, {2, 0.3, 24}, {3, 0.3, 32}, {4, 0.3, 40}, {3, 0.3, 32},
            {1, 0, 20}, {4, 0.3, 40}, {4, 0.3, 40}, {4, 0.3, 40}, {5, 0.85, 60}, {5, 0.55, 60}, {1, 0, 20}};
    static {
        BUILDER.push("jutsuRanks");
        for (net.chakrajutsu.jutsu.Jutsu j : net.chakrajutsu.jutsu.Jutsu.values()) {
            int i = j.ordinal();
            double[] d = i < JUTSU_DEFAULTS.length ? JUTSU_DEFAULTS[i] : new double[] {3, 0.3, 32};
            String n = j.key();
            JUTSU_RANK[i] = BUILDER.comment("Technique " + n + ": rank 1-6 (E, D, C, B, A, S); misfire on the first try = 10% x rank.").defineInRange(n + "Rank", (int) d[0], 1, 6);
            JUTSU_CONTROL[i] = BUILDER.comment("Technique " + n + ": control it needs (Genin 0.1, Chunin 0.3, Jonin 0.55, Sannin 0.85); below it the technique does not come out. The concentration seal does not count.").defineInRange(n + "Control", d[1], 0.0, 1.0);
            JUTSU_USES[i] = BUILDER.comment("Technique " + n + ": successful uses to master it (N).").defineInRange(n + "Uses", (int) d[2], 1, 10000);
            int counted = j == net.chakrajutsu.jutsu.Jutsu.SHADOW_CLONE ? 1 : j == net.chakrajutsu.jutsu.Jutsu.RASENGAN ? 3 : 0;
            JUTSU_SEALS_COUNTED[i] = BUILDER.comment("Technique " + n + ": when cast without folded seals, this many seals count for control growth (0 = none).").defineInRange(n + "SealsCounted", counted, 0, 64);
        }
        BUILDER.pop();
    }
    private static final ModConfigSpec.DoubleValue RASENGAN_HELPED_CONTROL = BUILDER.comment("Rasengan held with a shadow clone: control it needs instead (Jonin 0.55).").defineInRange("rasenganHelpedControl", 0.55, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue CONTROL_PER_SEAL = BUILDER.comment("A successful technique grows control by this x rank x seals folded (skipped seals do not count).").defineInRange("controlPerSeal", 0.0004, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue VOLUME_PER_SPENT = BUILDER.comment("Chakra volume grows from all chakra spent (yin + yang): practice step = this x spent / yin volume. Chakra given back is taken off.").defineInRange("volumePerSpent", 0.02, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue SPEND_WINDOW = BUILDER.comment("Volume from spending: at most one full yin volume of spending counts per this many seconds.").defineInRange("spendWindowSeconds", 300.0, 1.0, 36000.0);
    private static final ModConfigSpec.DoubleValue INTELLECT_MASTERY = BUILDER.comment("Intellect genome: techniques are mastered this many times faster (1.5 = a fireball in 22 uses instead of 32).").defineInRange("intellectMastery", 1.5, 0.1, 10.0);
    private static final ModConfigSpec.DoubleValue NO_SCROLL_MASTERY = BUILDER.comment("Without the scroll unrolled, until a quarter of N, each success counts this much.").defineInRange("noScrollMastery", 0.5, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue SCROLL_ROLL_SHARE = BUILDER.comment("The scroll rolls itself up at this share of N; unrolled again later, a success grows nothing.").defineInRange("scrollRollShare", 0.25, 0.0, 1.0);
    private static final ModConfigSpec.IntValue SCROLL_HINT_USES = BUILDER.comment("Scroll: for this many first successes the wheel leads seal by seal; then the seals blink in order when the wheel opens; then only how many of each.").defineInRange("scrollHintUses", 3, 0, 1000);
    private static final ModConfigSpec.DoubleValue SOLO_GOD_COOLDOWN = BUILDER.comment("Single seals: share of the cooldown left at the Shinobi God level of the seal (lerps from 1 at the start).").defineInRange("godCooldown", 0.5, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue SOLO_TIGER_DISTANCE = BUILDER.comment("Single seal tiger: dash length, blocks.").defineInRange("tigerDistance", 6.0, 0.0, 32.0);
    private static final ModConfigSpec.IntValue SOLO_TIGER_TICKS = BUILDER.comment("Single seal tiger: the dash takes this many ticks (fewer = faster over the same length).").defineInRange("tigerDashTicks", 4, 1, 40);
    private static final ModConfigSpec.DoubleValue SOLO_TIGER_BOOST = BUILDER.comment("Single seal tiger: after the dash the next jump or chakra dash is this much stronger (0.4 = +40%), no damage added.").defineInRange("tigerJumpBoost", 0.4, 0.0, 4.0);
    private static final ModConfigSpec.DoubleValue SOLO_TIGER_BOOST_SECONDS = BUILDER.comment("Single seal tiger: how long the stronger next jump waits, seconds.").defineInRange("tigerBoostSeconds", 10.0, 0.0, 60.0);
    private static final ModConfigSpec.DoubleValue SOLO_BOAR_DISTANCE = BUILDER.comment("Single seal boar: ram length, blocks.").defineInRange("boarDistance", 4.0, 0.0, 32.0);
    private static final ModConfigSpec.DoubleValue SOLO_BOAR_DAMAGE = BUILDER.comment("Single seal boar: damage to the first one rammed.").defineInRange("boarDamage", 4.0, 0.0, 100.0);
    private static final ModConfigSpec.DoubleValue SOLO_BOAR_KNOCK = BUILDER.comment("Single seal boar: knockback.").defineInRange("boarKnock", 1.2, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue SOLO_BOAR_WALL_STUN = BUILDER.comment("Single seal boar: the rammed one hits a wall sideways in flight - stunned this many seconds (0 = off).").defineInRange("boarWallStun", 1.0, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue SOLO_BOAR_WALL_SPEED = BUILDER.comment("Single seal boar: least speed into the wall for the stun, blocks per tick.").defineInRange("boarWallSpeed", 0.2, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue SOLO_RAM_SHARE = BUILDER.comment("Single seal ram: share of the yin volume regained per second while standing still (0.04 = 4%).").defineInRange("ramShare", 0.04, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue SOLO_DOG_RADIUS = BUILDER.comment("Single seal dog: push radius, blocks.").defineInRange("dogRadius", 3.0, 0.0, 16.0);
    private static final ModConfigSpec.DoubleValue SOLO_DOG_KNOCK = BUILDER.comment("Single seal dog: push strength.").defineInRange("dogKnock", 1.2, 0.0, 10.0);
    private static final ModConfigSpec.DoubleValue SOLO_DOG_GUARD = BUILDER.comment("Single seal dog: share of damage taken away while it lasts.").defineInRange("dogGuard", 0.5, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue SOLO_BIRD_RADIUS = BUILDER.comment("Single seal bird: everyone alive this near shows through walls, blocks.").defineInRange("birdRadius", 24.0, 0.0, 128.0);
    private static final ModConfigSpec.DoubleValue SOLO_HARE_RANGE = BUILDER.comment("Single seal hare: how far steps are heard ahead, blocks.").defineInRange("hareRange", 48.0, 0.0, 256.0);
    private static final ModConfigSpec.DoubleValue SOLO_HARE_CONE = BUILDER.comment("Single seal hare: cone ahead, degrees.").defineInRange("hareCone", 40.0, 1.0, 180.0);
    static { BUILDER.pop(); }
    private static final ModConfigSpec SPEC = BUILDER.build();
    public static float soloCost(int seal) { return SPEC.isLoaded() ? (float) (double) SOLO_COST[seal].get() : (float) SOLO_DEFAULTS[seal][0]; }
    public static float soloCooldown(int seal) { return SPEC.isLoaded() ? (float) (double) SOLO_COOLDOWN[seal].get() : (float) SOLO_DEFAULTS[seal][1]; }
    public static float soloSeconds(int seal) { return SPEC.isLoaded() ? (float) (double) SOLO_SECONDS[seal].get() : (float) SOLO_DEFAULTS[seal][2]; }
    private static float d(ModConfigSpec.DoubleValue v, double def) { return SPEC.isLoaded() ? (float) (double) v.get() : (float) def; }
    public static float soloGodCooldown() { return d(SOLO_GOD_COOLDOWN, 0.5); }
    public static float soloTigerDistance() { return d(SOLO_TIGER_DISTANCE, 6); }
    public static int soloTigerTicks() { return SPEC.isLoaded() ? SOLO_TIGER_TICKS.get() : 4; }
    public static float soloTigerBoost() { return d(SOLO_TIGER_BOOST, 0.4); }
    public static float soloTigerBoostSeconds() { return d(SOLO_TIGER_BOOST_SECONDS, 10); }
    public static float soloBoarDistance() { return d(SOLO_BOAR_DISTANCE, 4); }
    public static float soloBoarDamage() { return d(SOLO_BOAR_DAMAGE, 4); }
    public static float soloBoarKnock() { return d(SOLO_BOAR_KNOCK, 1.2); }
    public static float soloBoarWallStun() { return d(SOLO_BOAR_WALL_STUN, 1); }
    public static float soloBoarWallSpeed() { return d(SOLO_BOAR_WALL_SPEED, 0.2); }
    public static float soloRamShare() { return d(SOLO_RAM_SHARE, 0.04); }
    public static float soloDogRadius() { return d(SOLO_DOG_RADIUS, 3); }
    public static float soloDogKnock() { return d(SOLO_DOG_KNOCK, 1.2); }
    public static float soloDogGuard() { return d(SOLO_DOG_GUARD, 0.5); }
    public static float soloBirdRadius() { return d(SOLO_BIRD_RADIUS, 24); }
    public static float soloHareRange() { return d(SOLO_HARE_RANGE, 48); }
    public static float soloHareCone() { return d(SOLO_HARE_CONE, 40); }
    public static int kunaiFanTicks() { return SPEC.isLoaded() ? KUNAI_FAN_TICKS.get() : 8; }
    public static float weightsBoost() { return SPEC.isLoaded() ? (float) (double) WEIGHTS_BOOST.get() : 0.3f; }
    public static int weightsBoostSeconds() { return SPEC.isLoaded() ? WEIGHTS_BOOST_SECONDS.get() : 10; }
    public static int weightsWornMinutes() { return SPEC.isLoaded() ? WEIGHTS_WORN_MINUTES.get() : 5; }
    public static int sealBreakGuardTicks() { return SPEC.isLoaded() ? SEAL_BREAK_GUARD.get() : 30; }
    public static boolean cloneSurround() { return !SPEC.isLoaded() || CLONE_SURROUND.get(); }
    public static long kunaiPackMs() { return SPEC.isLoaded() ? KUNAI_PACK_MS.get() : 200; }
    public static int kunaiWaveGap() { return SPEC.isLoaded() ? KUNAI_WAVE_GAP.get() : 5; }
    public static float treeReach() { return SPEC.isLoaded() ? num(TREE_REACH) : 2f; }
    public static float treeMinSeries() { return SPEC.isLoaded() ? num(TREE_MIN_SERIES) : 3f; }
    public static float treeStrength() { return SPEC.isLoaded() ? num(TREE_STRENGTH) : 0.0012f; }
    public static float treeExhaustion() { return SPEC.isLoaded() ? num(TREE_EXHAUSTION) : 0.8f; }    /** Тренировка стихий листом бумаги (0.9.1.10): удачных листов до открытия родной (предрасположенной) стихии. */
    public static int paperNativeSheets() { return SPEC.isLoaded() ? PAPER_NATIVE_SHEETS.get() : 10; }
    /** Удачных листов до открытия любой чужой стихии — одно число для всех (автор 01.01: путь с каждой новой стихией не растёт). */
    public static int paperForeignSheets() { return SPEC.isLoaded() ? PAPER_FOREIGN_SHEETS.get() : 30; }
    public static float paperIntellect() { return SPEC.isLoaded() ? (float) Math.max(1.0, PAPER_INTELLECT.get()) : 1.5f; }
    public static int paperMinSeconds() { return SPEC.isLoaded() ? PAPER_MIN_SECONDS.get() : 20; }
    public static float paperPressCost() { return SPEC.isLoaded() ? num(PAPER_PRESS_COST) : 1.5f; }
    public static float paperFlowCost() { return SPEC.isLoaded() ? num(PAPER_FLOW_COST) : 2f; }
    public static int paperWindHits() { return SPEC.isLoaded() ? PAPER_WIND_HITS.get() : 12; }
    public static int paperWindMisses() { return SPEC.isLoaded() ? PAPER_WIND_MISSES.get() : 3; }
    public static int paperWaterPasses() { return SPEC.isLoaded() ? PAPER_WATER_PASSES.get() : 6; }
    public static int paperLightningSparks() { return SPEC.isLoaded() ? PAPER_LIGHTNING_SPARKS.get() : 8; }
    public static int paperLightningMisses() { return SPEC.isLoaded() ? PAPER_LIGHTNING_MISSES.get() : 1; }
    public static float paperEarthSeconds() { return SPEC.isLoaded() ? num(PAPER_EARTH_SECONDS) : 30f; }
    public static float paperFireSwings() { return SPEC.isLoaded() ? num(PAPER_FIRE_SWINGS) : 18f; }
    public static boolean paperOpensNative() { return SPEC.isLoaded() && PAPER_OPENS_NATIVE.get(); }
    private static Boolean waveRandomNow;
    /** Порядок волн: из конфига, а после команды /chakrajutsu kunaiwaves — её выбор (без перезапуска). */
    public static boolean kunaiWaveRandom() { return waveRandomNow != null ? waveRandomNow : SPEC.isLoaded() && "random".equals(KUNAI_WAVE_ORDER.get()); }
    public static void setKunaiWaveRandom(boolean random) { waveRandomNow = random; if (SPEC.isLoaded()) KUNAI_WAVE_ORDER.set(random ? "random" : "front_sides_back"); }
    public static boolean cloneDecoy() { return !SPEC.isLoaded() || CLONE_DECOY.get(); }
    public static boolean cloneToss() { return !SPEC.isLoaded() || CLONE_TOSS.get(); }
    public static boolean cloneWedge() { return !SPEC.isLoaded() || CLONE_WEDGE.get(); }
    public static boolean cloneChain() { return !SPEC.isLoaded() || CLONE_CHAIN.get(); }
    public static boolean cloneScatter() { return !SPEC.isLoaded() || CLONE_SCATTER.get(); }
    public static boolean cloneAmbush() { return !SPEC.isLoaded() || CLONE_AMBUSH.get(); }
    public static boolean cloneGuard() { return !SPEC.isLoaded() || CLONE_GUARD.get(); }
    public static boolean projectileClash() { return !SPEC.isLoaded() || PROJECTILE_CLASH.get(); }
    public static double clashRadius() { return SPEC.isLoaded() ? CLASH_RADIUS.get() : 0.9; }
    public static int shurikenStreamTicks() { return SPEC.isLoaded() ? SHURIKEN_STREAM_TICKS.get() : 5; }
    public static int weightsTossSeconds() { return SPEC.isLoaded() ? WEIGHTS_TOSS_SECONDS.get() : 10; }
    public static int weightsShakeCooldown() { return SPEC.isLoaded() ? WEIGHTS_SHAKE_COOLDOWN.get() : 10; }
    public static float yangRegenSeal() { return num(YANG_REGEN_SEAL); }
    public static float yangRegenSealCost() { return num(YANG_REGEN_SEAL_COST); }
    public static float quakeMinFall() { return num(QUAKE_MIN_FALL); }
    public static float quakeRadius() { return num(QUAKE_RADIUS); }
    public static float quakeDamage() { return num(QUAKE_DAMAGE); }
    public static boolean waterWall() { return SPEC.isLoaded() && WATER_WALL.get(); }
    public static double horseStep() { return SPEC.isLoaded() ? HORSE_STEP.get() : HORSE_STEP.getDefault(); }
    public static double horseStepLeast() { return SPEC.isLoaded() ? HORSE_STEP_LEAST.get() : HORSE_STEP_LEAST.getDefault(); }
    public static double horseStepMost() { return SPEC.isLoaded() ? HORSE_STEP_MOST.get() : HORSE_STEP_MOST.getDefault(); }
    public static int horseMinJumps() { return SPEC.isLoaded() ? HORSE_MIN_JUMPS.get() : HORSE_MIN_JUMPS.getDefault(); }
    public static double horseTempoFrom() { return SPEC.isLoaded() ? HORSE_TEMPO.get() : HORSE_TEMPO.getDefault(); }
    public static float horseHopCost() { return num(HORSE_HOP_COST); }
    public static boolean fillByPortion() { return !SPEC.isLoaded() || FILL_BY_PORTION.get(); }
    public static double fillPaceLeast() { return SPEC.isLoaded() ? FILL_PACE_LEAST.get() : 0.25; }
    public static double fillPaceMost() { return SPEC.isLoaded() ? FILL_PACE_MOST.get() : 2.0; }
    public static int kunaiGlowSeconds() { return SPEC.isLoaded() ? KUNAI_GLOW_SECONDS.get() : 10; }
    public static double mobChakraPerHealth() { return SPEC.isLoaded() ? MOB_CHAKRA_PER_HEALTH.get() : 1.0; }
    public static double mobChakraMost() { return SPEC.isLoaded() ? MOB_CHAKRA_MOST.get() : 40.0; }
    public static double bossChakraMost() { return SPEC.isLoaded() ? BOSS_CHAKRA_MOST.get() : 250.0; }
    public static double horseTigerRunLeast() { return SPEC.isLoaded() ? HORSE_TIGER_RUN_LEAST.get() : 1.15; }
    public static double horseTigerRunMost() { return SPEC.isLoaded() ? HORSE_TIGER_RUN_MOST.get() : 2.0; }
    public static double waterSlideMost() { return SPEC.isLoaded() ? WATER_SLIDE_MOST.get() : 2.0; }
    public static double waterSlideBoost() { return SPEC.isLoaded() ? WATER_SLIDE_BOOST.get() : 2.2; }
    public static double waterSlideKeep() { return SPEC.isLoaded() ? WATER_SLIDE_KEEP.get() : 0.97; }
    public static double brakeWavePush() { return SPEC.isLoaded() ? BRAKE_WAVE_PUSH.get() : 1.4; }
    public static double slideJumpHigher() { return SPEC.isLoaded() ? SLIDE_JUMP_HIGHER.get() : 0.25; }
    public static double slideJumpFarther() { return SPEC.isLoaded() ? SLIDE_JUMP_FARTHER.get() : 0.35; }
    public static int slideJumpTicks() { return SPEC.isLoaded() ? SLIDE_JUMP_TICKS.get() : 6; }
    public static float jutsuCostMult() { return SPEC.isLoaded() ? (float) (double) JUTSU_COST_MULT.get() : 1.3f; }
    public static float shroudCostMult() { return SPEC.isLoaded() ? (float) (double) SHROUD_COST_MULT.get() : 1.5f; }
    public static float weaponCostMult() { return SPEC.isLoaded() ? (float) (double) WEAPON_COST_MULT.get() : 1.5f; }
    public static double overfillDamageExp() { return SPEC.isLoaded() ? OVERFILL_DAMAGE_EXP.get() : 0.5; }
    public static double overfillSizeExp() { return SPEC.isLoaded() ? OVERFILL_SIZE_EXP.get() : 0.3; }
    public static double eyesMinutesLeast() { return SPEC.isLoaded() ? EYES_MINUTES_LEAST.get() : 3.0; }
    public static double eyesMinutesMost() { return SPEC.isLoaded() ? EYES_MINUTES_MOST.get() : 30.0; }
    public static float sharinganBird(int tomoe) {
        var v = tomoe <= 1 ? SHARINGAN_1_BIRD : tomoe == 2 ? SHARINGAN_2_BIRD : SHARINGAN_3_BIRD;
        return SPEC.isLoaded() ? (float) (double) v.get() : tomoe <= 1 ? 1.2f : tomoe == 2 ? 1.35f : 1.5f;
    }
    public static float byakuganBird() { return SPEC.isLoaded() ? (float) (double) BYAKUGAN_BIRD.get() : 2f; }
    public static float elementPierce() { return SPEC.isLoaded() ? (float) (double) ELEMENT_PIERCE.get() : 0.3f; }
    public static double senseBaseLeast() { return SPEC.isLoaded() ? SENSE_BASE_LEAST.get() : 16.0; }
    public static double senseBaseMost() { return SPEC.isLoaded() ? SENSE_BASE_MOST.get() : 32.0; }
    public static float shroudHitMost() { return SPEC.isLoaded() ? (float) (double) SHROUD_HIT_MOST.get() : 0.25f; }
    public static float monkeyHangCost() { return SPEC.isLoaded() ? (float) (double) MONKEY_HANG_COST.get() : 0.2f; }
    public static float wallTurnAngle() { return SPEC.isLoaded() ? (float) (double) WALL_TURN_ANGLE.get() : 60f; }
    public static float quakePower() { return num(QUAKE_POWER); }
    public static float anvilPerBlock() { return num(ANVIL_PER_BLOCK); }
    public static float anvilMax() { return num(ANVIL_MAX); }
    public static float waterWallMin() { return num(WATER_WALL_MIN); }
    public static float waterWallMax() { return num(WATER_WALL_MAX); }
    public static float waterWallMinSec() { return num(WATER_WALL_MIN_SEC); }
    public static float waterWallMaxSec() { return num(WATER_WALL_MAX_SEC); }
    public static float natureUpkeep() { return num(NATURE_UPKEEP); }
    public static float fireHoldCost() { return num(FIRE_HOLD); }
    public static float fireHoldFloor() { return num(FIRE_HOLD_FLOOR); }
    public static float agilityGrowth() { return num(AGILITY_GROWTH); }
    public static boolean recountSkills() { return !SPEC.isLoaded() || RECOUNT_SKILLS.get(); }
    public static float duelSpeedWindow() { return SPEC.isLoaded() ? DUEL_SPEED_WINDOW.get().floatValue() : 0.25f; }
    public static float speedGrowth() { return num(SPEED_GROWTH); }
    public static float sleepRegen() { return num(SLEEP_REGEN); }
    public static float foodYang() { return num(FOOD_YANG); }
    public static float foodYin() { return num(FOOD_YIN); }
    public static float controlGrowth() { return num(CONTROL_GROWTH); }
    public static float drillGrowth() { return num(DRILL_GROWTH); }
    public static float drillClean() { return num(DRILL_CLEAN); }
    public static float drillCleanError() { return num(DRILL_CLEAN_ERROR); }
    public static float drillCost() { return num(DRILL_COST); }
    public static float drillIdleShare() { return num(DRILL_IDLE_SHARE); }
    public static float surfaceStandShare() { return num(SURFACE_STAND_SHARE); }
    public static float drillFail() { return num(DRILL_FAIL); }
    public static float drillFailSeconds() { return num(DRILL_FAIL_SECONDS); }
    public static float drillIdle() { return num(DRILL_IDLE); }
    public static float drillCleanAfter() { return num(DRILL_CLEAN_AFTER); }
    public static float volumeGrowth() { return num(VOLUME_GROWTH); }
    public static int jutsuRank(net.chakrajutsu.jutsu.Jutsu j) { return whole(JUTSU_RANK[j.ordinal()]); }
    public static float jutsuControl(net.chakrajutsu.jutsu.Jutsu j) { return num(JUTSU_CONTROL[j.ordinal()]); }
    public static int jutsuUses(net.chakrajutsu.jutsu.Jutsu j) { return whole(JUTSU_USES[j.ordinal()]); }
    public static int jutsuSealsCounted(net.chakrajutsu.jutsu.Jutsu j) { return whole(JUTSU_SEALS_COUNTED[j.ordinal()]); }
    public static float rasenganHelpedControl() { return num(RASENGAN_HELPED_CONTROL); }
    public static float controlPerSeal() { return num(CONTROL_PER_SEAL); }
    public static float volumePerSpent() { return num(VOLUME_PER_SPENT); }
    public static float spendWindowSeconds() { return num(SPEND_WINDOW); }
    public static float intellectMastery() { return num(INTELLECT_MASTERY); }
    public static float noScrollMastery() { return num(NO_SCROLL_MASTERY); }
    public static float scrollRollShare() { return num(SCROLL_ROLL_SHARE); }
    public static int scrollHintUses() { return whole(SCROLL_HINT_USES); }
    public static float natureSwim() { return num(NATURE_SWIM); }
    public static float natureJump() { return num(NATURE_JUMP); }
    public static float natureSpeed() { return num(NATURE_SPEED); }
    public static float natureDig() { return num(NATURE_DIG); }
    public static float natureEarthShield() { return num(NATURE_EARTH_SHIELD); }
    public static float fallSnakeShare() { return num(FALL_SNAKE); }
    public static float fallOxShare() { return num(FALL_OX); }
    public static float fallOxCost() { return num(FALL_OX_COST); }
    public static float fallDogCost() { return num(FALL_DOG_COST); }
    public static float aimShort() { return num(AIM_SHORT); }
    public static float jumpAimShare() { return SPEC.isLoaded() ? num(JUMP_AIM_SHARE) : 0.5f; }
    public static float windBladeMin() { return num(WB_MIN); }
    public static float windBladeMax() { return num(WB_MAX); }
    public static float windBladeGrow() { return num(WB_GROW); }
    public static float windBladeCost() { return num(WB_COST); }
    public static float windBladeUpkeep() { return num(WB_UPKEEP); }
    public static float windBladeDamage() { return num(WB_DAMAGE); }
    public static float bodyRun() { return num(BODY_RUN); }
    public static float idleLeak() { return num(IDLE_LEAK); }
    public static float ramReturnSeconds() { return num(RAM_RETURN_SECONDS); }

    private static final float[] CURVE_DEFAULT = {1.1f, 1.25f, 1.5f, 2.0f, 10.0f};

    /** Множители на метках Генин … Бог (5 чисел). */
    public static float[] chakraCurve() {
        if (!SPEC.isLoaded()) return CURVE_DEFAULT;
        java.util.List<? extends Double> l = CHAKRA_CURVE.get();
        if (l.size() != 5) return CURVE_DEFAULT;
        float[] out = new float[5];
        for (int i = 0; i < 5; i++) out[i] = (float) (double) l.get(i);
        return out;
    }

    private static int whole(ModConfigSpec.IntValue v) {
        return SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    private static float num(ModConfigSpec.DoubleValue v) {
        return (float) (double) (SPEC.isLoaded() ? v.get() : v.getDefault());
    }

    public static float overloadToughness() { return num(OVERLOAD_TOUGHNESS); }
    public static float overloadControlToughness() { return num(OVERLOAD_CONTROL); }
    public static float overloadSpan() { return num(OVERLOAD_SPAN); }
    public static float overloadSpanMaster() { return num(OVERLOAD_SPAN_MASTER); }
    public static float overloadRate() { return num(OVERLOAD_RATE); }
    public static float overloadDecay() { return num(OVERLOAD_DECAY); }
    public static float overloadWounds() { return num(OVERLOAD_WOUNDS); }
    public static float overloadRadius() { return num(OVERLOAD_RADIUS); }
    public static float overloadDamage() { return num(OVERLOAD_DAMAGE); }
    public static float overloadSelf() { return num(OVERLOAD_SELF); }
    public static boolean overloadBreaksBlocks() { return SPEC.isLoaded() && OVERLOAD_BREAKS.get(); }

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SPEC);
        if (container.getEventBus() != null) container.getEventBus().addListener(ServerConfig::onConfig);
    }

    private static void onConfig(net.neoforged.fml.event.config.ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC || event instanceof net.neoforged.fml.event.config.ModConfigEvent.Unloading) return;
        int moved = migrateSolo();
        if (moved >= 0) org.slf4j.LoggerFactory.getLogger(net.chakrajutsu.ChakraJutsuMod.MODID).info("Single seals: {} old default values replaced with the 0.9.1.9 ones", moved);
    }

    /**
     * Новые умолчания одиночных печатей (0.9.1.9) в уже существующем файле настроек: NeoForge не трогает записанные значения, поэтому
     * один раз заменяем те, что всё ещё равны прежним умолчаниям; изменённые вручную остаются. Сколько заменено, или −1, если уже сделано.
     */
    public static int migrateSolo() {
        if (!SPEC.isLoaded() || SOLO_VERSION.get() >= SOLO_DEFAULTS_NOW) return -1;
        int moved = 0;
        for (int i = 0; i < 12; i++) {
            moved += swap(SOLO_COST[i], SOLO_OLD_DEFAULTS[i][0], SOLO_DEFAULTS[i][0]);
            moved += swap(SOLO_COOLDOWN[i], SOLO_OLD_DEFAULTS[i][1], SOLO_DEFAULTS[i][1]);
            moved += swap(SOLO_SECONDS[i], SOLO_OLD_DEFAULTS[i][2], SOLO_DEFAULTS[i][2]);
        }
        moved += swap(SOLO_TIGER_BOOST_SECONDS, 5.0, 10.0);
        SOLO_VERSION.set(SOLO_DEFAULTS_NOW);
        SPEC.save();
        return moved;
    }

    private static int swap(ModConfigSpec.DoubleValue v, double old, double now) {
        if (old == now || Math.abs(v.get() - old) > 1e-9) return 0;
        v.set(now);
        return 1;
    }

    /** Для проверки: записать прежнее значение по умолчанию и сбросить отметку, как в старом файле. */
    public static void soloAsOld() {
        for (int i = 0; i < 12; i++) {
            SOLO_COST[i].set(SOLO_OLD_DEFAULTS[i][0]);
            SOLO_COOLDOWN[i].set(SOLO_OLD_DEFAULTS[i][1]);
            SOLO_SECONDS[i].set(SOLO_OLD_DEFAULTS[i][2]);
        }
        SOLO_TIGER_BOOST_SECONDS.set(5.0);
        SOLO_VERSION.set(0);
    }

    /** Для проверки: откат одиночной печати, как будто изменён вручную. */
    public static void soloCooldownSet(int seal, double seconds) {
        SOLO_COOLDOWN[seal].set(seconds);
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
