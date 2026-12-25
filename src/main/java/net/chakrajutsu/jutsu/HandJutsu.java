package net.chakrajutsu.jutsu;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.network.HandJutsuPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Вид Расенгана и Чидори в ведущей руке (0.9.1). Только показ: на бой, чакру и цену не влияет. Техника зовёт show, когда набирает силу,
 * hit — когда попала, и hide — когда погасла; остальное (новым зрителям, при выходе и смерти) здесь само.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class HandJutsu {
    private record Held(int kind, float power) {}

    private static final Map<UUID, Held> HELD = new HashMap<>();
    /** Включили командой /dev jutsu: удар по любому показывает попадание. */
    private static final Set<UUID> DEV = new HashSet<>();

    private HandJutsu() {}

    /** Техника kind (HandJutsuPayload) горит в руке с силой 0…1. Можно звать каждый тик: шлёт, только когда сила заметно сменилась. */
    public static void show(ServerPlayer p, int kind, float power) {
        Held was = HELD.get(p.getUUID());
        if (was != null && was.kind == kind && Math.abs(was.power - power) < 0.04f) return;
        HELD.put(p.getUUID(), new Held(kind, power));
        send(p, kind, power, false);
    }

    /** Удар техникой, которая сейчас в руке. */
    public static void hit(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        if (h != null) send(p, h.kind, h.power, true);
    }

    public static void hide(ServerPlayer p) {
        DEV.remove(p.getUUID());
        if (HELD.remove(p.getUUID()) != null) send(p, HandJutsuPayload.NONE, 0f, false);
    }

    static void dev(ServerPlayer p, int kind) {
        if (kind == HandJutsuPayload.NONE) {
            hide(p);
            return;
        }
        DEV.add(p.getUUID());
        show(p, kind, 1f);
    }

    private static void send(ServerPlayer p, int kind, float power, boolean hit) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new HandJutsuPayload(p.getId(), kind, power, hit));
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && DEV.contains(p.getUUID())) hit(p);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof ServerPlayer t) || !(event.getEntity() instanceof ServerPlayer viewer)) return;
        Held h = HELD.get(t.getUUID());
        if (h != null) PacketDistributor.sendToPlayer(viewer, new HandJutsuPayload(t.getId(), h.kind, h.power, false));
    }

    /** Новое тело (смерть, другой мир) — рука пуста. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) hide(p);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) hide(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HELD.remove(event.getEntity().getUUID());
        DEV.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        HELD.clear();
        DEV.clear();
    }
}
