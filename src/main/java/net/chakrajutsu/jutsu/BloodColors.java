package net.chakrajutsu.jutsu;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.network.BloodColorPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Какого цвета кровь выбрал себе каждый игрок: сервер помнит и рассказывает остальным, а показывать ли её — решает смотрящий. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class BloodColors {
    /** Крови не видно (или цвет не выбран). */
    public static final int NONE = -1;
    private static final Map<UUID, Integer> CHOSEN = new ConcurrentHashMap<>();

    public static void onPayload(ServerPlayer p, int rgb) {
        int to = rgb < 0 ? NONE : rgb & 0xFFFFFF;
        Integer was = CHOSEN.put(p.getUUID(), to);
        if (was != null && was == to) return;
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            if (other != p) PacketDistributor.sendToPlayer(other, new BloodColorPayload(p.getUUID(), to));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CHOSEN.forEach((id, rgb) -> PacketDistributor.sendToPlayer(p, new BloodColorPayload(id, rgb)));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer) CHOSEN.remove(event.getEntity().getUUID());
    }

    /**
     * Какого цвета кровь противника на экране смотрящего: mine — цвет, выбранный им для противников, theirs — показывать ли их собственный,
     * sent — что выбрал сам противник. Смотрящий кровь выключил — её нет ни у кого; противник выключил свою только у себя на экране.
     */
    public static int enemy(int mine, boolean theirs, Integer sent) {
        return mine == NONE || !theirs || sent == null || sent == NONE ? mine : sent;
    }

    private BloodColors() {}
}
