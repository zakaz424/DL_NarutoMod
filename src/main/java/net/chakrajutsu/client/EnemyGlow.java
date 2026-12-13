package net.chakrajutsu.client;

import net.minecraft.world.entity.Entity;

/** Контур противника, до которого достанет рывок с ударом (ЛКМ): видит только сам игрок, рисует ванильное свечение (миксины). */
public final class EnemyGlow {
    public static final int COLOR = 0x58B4FF;

    public static boolean lit(Entity e) {
        return e != null && e == Rhythm.prey() && e.isAlive();
    }

    private EnemyGlow() {}
}