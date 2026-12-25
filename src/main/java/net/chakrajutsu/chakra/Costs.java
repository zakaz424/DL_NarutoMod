package net.chakrajutsu.chakra;

/**
 * Во сколько раз дороже обычного (0.9.0.17, хозяин 25.12: «Техники, покровы и зарядка оружия жрет больше чакры»): техники, покровы (Бык и перчатка
 * Обезьяны) и зарядка оружия. Одно место на всё: если цена станет зависеть от ранга, менять только здесь (c — чакра игрока, его контроль и ранги).
 */
public final class Costs {
    public static float jutsu(ChakraData c) {
        return ServerConfig.jutsuCostMult();
    }

    public static float shroud(ChakraData c) {
        return ServerConfig.shroudCostMult();
    }

    public static float weapon(ChakraData c) {
        return ServerConfig.weaponCostMult();
    }

    private Costs() {}
}