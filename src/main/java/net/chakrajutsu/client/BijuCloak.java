package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.network.BijuPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** Покровы хвостатых у игроков рядом: что прислал сервер (jutsu.TailedBeast). Рисует BijuFx, на четвереньки ставит BijuPose. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class BijuCloak {
    private static final Map<Integer, Integer> STAGES = new HashMap<>();

    private BijuCloak() {}

    public static void set(BijuPayload m) {
        if (m.stage() == 0) STAGES.remove(m.entityId());
        else STAGES.put(m.entityId(), m.stage());
    }

    /** Сколько хвостов на игроке: 0 — покрова нет; у Курамы 1, 2, 3, 4, 6, 9. */
    static int stage(Player p) {
        return STAGES.isEmpty() ? 0 : STAGES.getOrDefault(p.getId(), 0);
    }

    /** На игроке покров: синяя чакра тела под ним не рисуется. */
    static boolean on(AbstractClientPlayer p) {
        return p != null && stage(p) > 0;
    }

    /** Лицо закрыто: глаз додзюцу не видно. */
    static boolean hidesFace(AbstractClientPlayer p) {
        int stage = p == null ? 0 : stage(p);
        return stage >= 4 && stage < 9;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        STAGES.clear();
    }
}