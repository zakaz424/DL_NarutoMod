package net.narutomod.jutsu;

import net.minecraft.network.chat.Component;

/** Двенадцать базовых ручных печатей (по знакам зодиака). Порядок = порядок в радиальном меню. */
public enum HandSeal {
    RAT, OX, TIGER, HARE, DRAGON, SNAKE, HORSE, RAM, MONKEY, BIRD, DOG, BOAR;

    private static final HandSeal[] VALUES = values();

    public Component displayName() {
        return Component.translatable("seal.narutomod." + name().toLowerCase(java.util.Locale.ROOT));
    }

    public static HandSeal byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : null;
    }
}
