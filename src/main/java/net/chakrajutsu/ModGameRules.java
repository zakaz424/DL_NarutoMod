package net.chakrajutsu;

import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;

/**
 * Настройки баланса для сервера (/gamerule): цена и урон техник в процентах от обычных, индикатор чакры, порча блоков.
 * Игроку эти числа нигде не показываются.
 */
public final class ModGameRules {
    public static GameRules.Key<GameRules.IntegerValue> COST, DAMAGE;
    public static GameRules.Key<GameRules.BooleanValue> HUD, GRIEFING, DUEL_DEFENSE;

    static void register() {
        COST = GameRules.register("jutsuCost", GameRules.Category.PLAYER, GameRules.IntegerValue.create(100));
        DAMAGE = GameRules.register("jutsuDamage", GameRules.Category.PLAYER, GameRules.IntegerValue.create(100));
        HUD = GameRules.register("jutsuHud", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));
        GRIEFING = GameRules.register("jutsuGriefing", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));
        DUEL_DEFENSE = GameRules.register("taijutsuDefensePoints", GameRules.Category.PLAYER, GameRules.BooleanValue.create(false));
    }

    /** Множитель чакры на технику: 1 при 100. */
    public static float cost(Level level) {
        return Math.max(0, level.getGameRules().getInt(COST)) / 100f;
    }

    /** Множитель урона техник: 1 при 100. */
    public static float damage(Level level) {
        return Math.max(0, level.getGameRules().getInt(DAMAGE)) / 100f;
    }

    public static boolean hud(Level level) {
        return level.getGameRules().getBoolean(HUD);
    }

    /** Может ли огонь техник поджигать блоки. */
    public static boolean griefing(Level level) {
        return level.getGameRules().getBoolean(GRIEFING);
    }

    /** В тайдзюцу защита тоже стоит очко (по умолчанию нет: защита — чистое умение). */
    public static boolean duelDefensePoints(Level level) {
        return level.getGameRules().getBoolean(DUEL_DEFENSE);
    }

    private ModGameRules() {}
}