package net.chakrajutsu.jutsu;

import net.minecraft.server.level.ServerPlayer;

/**
 * Куда механика Расенгана и Чидори (PalmJutsu) сообщает о виде шара в руке. Сам вид рисует художник (HandJutsu, ветка fx-jutsu-0.9.1):
 * при слиянии эти три метода просто зовут HandJutsu.show/hit/hide. kind: PalmJutsu.RASENGAN или PalmJutsu.CHIDORI; power 0…1.
 * Ветка влита (0.9.1.2): методы зовут HandJutsu.
 */
public final class PalmLook {
    public static void show(ServerPlayer p, int kind, float power) {
        HandJutsu.show(p, kind == PalmJutsu.CHIDORI ? net.chakrajutsu.network.HandJutsuPayload.CHIDORI : net.chakrajutsu.network.HandJutsuPayload.RASENGAN, power);
    }

    public static void hit(ServerPlayer p) {
        HandJutsu.hit(p);
    }

    public static void hide(ServerPlayer p) {
        HandJutsu.hide(p);
    }

    private PalmLook() {}
}