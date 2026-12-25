package net.chakrajutsu.client;

import net.minecraft.world.entity.player.Player;

/** Заглушка ветки с рисунком: настоящий файл (стадия от сервера) — в ветке с командой, при слиянии брать его. */
public final class BijuCloak {
    private BijuCloak() {}

    /** Сколько хвостов на игроке: 0 — покрова нет; у Курамы 1, 2, 3, 4, 6, 9. */
    static int stage(Player p) {
        return 0;
    }
}
