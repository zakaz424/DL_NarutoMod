package net.chakrajutsu.jutsu;

import net.minecraft.server.level.ServerPlayer;

/**
 * Куда механика Расенгана и Чидори (PalmJutsu) сообщает о виде шара в руке. Сам вид рисует художник (HandJutsu, ветка fx-jutsu-0.9.1):
 * при слиянии эти три метода просто зовут HandJutsu.show/hit/hide. kind: PalmJutsu.RASENGAN или PalmJutsu.CHIDORI; power 0…1.
 * Пока ветки нет — в ладони обычное свечение и частицы (PalmJutsu.sparks).
 */
public final class PalmLook {
    public static void show(ServerPlayer p, int kind, float power) {}

    public static void hit(ServerPlayer p) {}

    public static void hide(ServerPlayer p) {}

    private PalmLook() {}
}