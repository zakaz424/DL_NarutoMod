package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Stance;
import net.chakrajutsu.network.DevChakraPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * /dev chakra (0.9.0.17, хозяин 25.12: «команду, которая включит мне показатели, сколько чакры где (тело, точки, сколько я напитал в технику)»).
 * Раз в 5 тиков сервер собирает строки и шлёт их клиенту (DevChakraHud): инь/ян и пределы, каждая точка стойки, ладонь и оружие, влив в технику
 * (влито / обычный max / нынешний предел / множители перелива) и расход в секунду по разнице запаса.
 */
public final class DevChakra {
    private static final Map<UUID, Float> ON = new HashMap<>();
    private static final int EVERY = 5;

    private DevChakra() {}

    /** Вкл/выкл; true — стало включено. */
    public static boolean toggle(ServerPlayer p) {
        if (ON.remove(p.getUUID()) != null) {
            PacketDistributor.sendToPlayer(p, new DevChakraPayload(List.of()));
            return false;
        }
        ON.put(p.getUUID(), Float.NaN);
        return true;
    }

    public static void tick(ServerPlayer p, long now) {
        if (now % EVERY != 0 || ON.isEmpty() || !ON.containsKey(p.getUUID())) return;
        ChakraData c = p.getData(ModAttachments.CHAKRA);
        CastState st = p.getData(ModAttachments.CAST);
        float total = c.spirit() + c.body(), was = ON.put(p.getUUID(), total);
        List<String> out = new ArrayList<>();
        out.add(String.format("инь %.1f / %.1f   ян %.1f / %.1f (сейчас до %.1f)   расход %.1f/с", c.spirit(), c.spiritMax(), c.body(), c.bodyMax(), c.bodyCap(),
                Float.isNaN(was) ? 0f : (was - total) * 20f / EVERY));
        List<HandSeal> held = StanceServer.stance(p);
        for (HandSeal s : HandSeal.values()) {
            float q = Stance.charge(st, s), cap = Stance.capacity(c, held, s);
            if (q <= 0.01f && !held.contains(s)) continue;
            out.add(String.format("%s%s %.1f / %.1f  %.0f%%", held.contains(s) ? "● " : "○ ", s.name(), q, cap, cap > 0 ? 100f * q / cap : 0f));
        }
        if (st.hand > 0.01f || st.weapon > 0.01f) out.add(String.format("ладонь %.1f   оружие %.1f", st.hand, st.weapon));
        if (st.prepared != null) {
            Jutsu j = st.prepared;
            float r = Overfill.ratioOf(j, st.infused);
            out.add(String.format("%s: влито %.1f / max %.0f / предел %.1f   урон ×%.2f размер ×%.2f   цена ×%.2f", j.name(), st.infused, j.maxChakra,
                    Overfill.limit(j, p), Overfill.damage(r), Overfill.size(r), j.costFactor(p)));
        }
        if (c.dojutsu() != 0) out.add(String.format("глаза %d: Птица жжёт %.3f/с (полной на %.1f мин)", c.dojutsu(),
                Mobility.eyesBurn(c, Stance.capacity(c, held, HandSeal.BIRD)) * 20f, Mobility.eyesMinutes(net.chakrajutsu.chakra.Rank.controlScale(c.control()))));
        PacketDistributor.sendToPlayer(p, new DevChakraPayload(out));
    }

    public static void forget(UUID id) {
        ON.remove(id);
    }
}