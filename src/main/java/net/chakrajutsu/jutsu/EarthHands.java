package net.chakrajutsu.jutsu;

import java.util.List;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.chakra.Stance;

/**
 * Земля в руке (Обезьяна, 0.9.1.8, хозяин 27.12: «чакре земли можно дать ускоренное копание и защиту»): копает быстрее —
 * от +30% до +100% (natureDig) по доле заряда точки, любым инструментом и пустой рукой; что выпадет, решает инструмент, как и раньше.
 * Одинаково на сервере (точный заряд) и у себя (заряд печатей из PointsPayload и стихия покрова рук). Пока копаешь, точка тратит natureUpkeep.
 * Щит Собаки с землёй — в Mobility.onDamage (natureEarthShield).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class EarthHands {
    private EarthHands() {}

    /** Во сколько раз быстрее копает при такой доле заряда (0 — земли в руке нет). */
    public static float dig(float fill) {
        if (fill <= 0f) return 1f;
        return 1f + ServerConfig.natureDig() * (0.3f + 0.7f * Math.min(1f, fill));
    }

    /** Доля заряда Обезьяны с землёй у игрока (0 — нет). На клиенте — по синхронизированному. */
    static float fill(Player p) {
        if (ServerConfig.legacyChargeKeys()) return 0f;
        if (p instanceof ServerPlayer sp) {
            CastState st = sp.getData(ModAttachments.CAST);
            List<HandSeal> stance = StanceServer.stance(sp);
            if (!stance.contains(HandSeal.MONKEY) || BodyNature.of(st, HandSeal.MONKEY) != Nature.EARTH) return 0f;
            var chakra = sp.getData(ModAttachments.CHAKRA);
            return Math.min(1f, Stance.charge(st, HandSeal.MONKEY) / Math.max(1f, Stance.capacity(chakra, stance, HandSeal.MONKEY)));
        }
        return p.level().isClientSide ? Client.fill(p) : 0f;
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player p = event.getEntity();
        float fill = fill(p);
        if (fill <= 0f) return;
        event.setNewSpeed(event.getNewSpeed() * dig(fill));
        if (p instanceof ServerPlayer sp) { // копает: раз в тик точка тратит поддержку
            CastState st = sp.getData(ModAttachments.CAST);
            long now = sp.level().getGameTime();
            if (st.earthDigPaid != now) {
                st.earthDigPaid = now;
                Stance.add(st, HandSeal.MONKEY, -Math.min(ServerConfig.natureUpkeep() / 20f, Stance.charge(st, HandSeal.MONKEY)));
            }
        }
    }

    /** Клиентская часть отдельно, чтобы сервер не грузил клиентские классы. */
    static final class Client {
        static float fill(Player p) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (p != mc.player || !net.chakrajutsu.client.StanceMove.hasSeal(HandSeal.MONKEY)) return 0f;
            int region = net.chakrajutsu.client.ClientState.shroud(p.getId()) >>> BodyNature.HANDS * 3 & 7;
            if (region != 1 + Nature.EARTH.ordinal()) return 0f;
            return Math.min(1f, net.chakrajutsu.client.ClientState.pointFill[HandSeal.MONKEY.ordinal()]);
        }
    }
}