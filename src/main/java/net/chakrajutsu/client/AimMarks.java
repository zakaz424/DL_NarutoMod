package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** Прицел кунаев сводится на целях (KunaiVolley): на каждой красная метка, круг сжимается к ней, пока прицел сводится. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class AimMarks {
    private static final Map<Integer, Float> LOCKS = new HashMap<>();

    public static void set(int[] ids, float[] locks) {
        LOCKS.clear();
        for (int i = 0; i < ids.length; i++) LOCKS.put(ids[i], locks[i]);
    }

    public static boolean any() {
        return !LOCKS.isEmpty();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        LOCKS.clear();
    }

    /** Когда прицел на этой цели свёлся до конца — для вспышки. */
    private static final Map<Integer, HudStyle.Filled> READY = new HashMap<>();

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        READY.keySet().retainAll(LOCKS.keySet());
        if (LOCKS.isEmpty() || mc.level == null || mc.player == null || mc.options.hideGui) return;
        if (!(mc.player.getMainHandItem().getItem() instanceof net.chakrajutsu.item.KunaiItem) && !(mc.player.getOffhandItem().getItem() instanceof net.chakrajutsu.item.KunaiItem)) return; // без куная меток нет
        float partial = delta.getGameTimeDeltaPartialTick(false);
        long now = Util.getMillis();
        for (var e : LOCKS.entrySet()) {
            Entity t = mc.level.getEntity(e.getKey());
            if (t == null) continue;
            float[] at = HudStyle.screen(t.getPosition(partial).add(0, t.getBbHeight() * 0.55, 0), t.getBbHeight() * 0.42f);
            HudStyle.Filled ready = READY.computeIfAbsent(e.getKey(), k -> new HudStyle.Filled());
            long full = ready.see(e.getValue() >= 0.99f, now);
            draw(g, at[0], at[1], Math.max(7f, at[2]), e.getValue(), HudStyle.flash(full, now));
        }
        g.flush();
    }

    /** Метка вокруг цели радиуса r: круг сжимается к рамке, пока прицел сводится (lock до 1); свёлся — вспышка и свечение. */
    static void draw(GuiGraphics g, float x, float y, float r, float lock, float flash) {
        HudStyle.Ink ink = HudStyle.on(g);
        float[] c = HudStyle.mix(HudStyle.rgb(HudStyle.RED), HudStyle.WHITE, flash);
        boolean full = lock >= 0.99f;
        ink.put(HudStyle.GLOW, x, y, r * 3f, c, 0.12f + 0.25f * lock + 0.4f * flash);
        ink.put(HudStyle.FRAME, x, y, r * 2f, c, 0.35f + 0.6f * lock);
        if (!full) HudStyle.approach(ink, x, y, r, c, 1f - lock, 0.95f);
        for (int i = 0; i < 4; i++) { // клинья смотрят на цель: чем точнее, тем ближе к рамке
            float a = (float) Math.PI * (0.25f + 0.5f * i), d = r + 3f + 9f * (1f - lock);
            HudStyle.arrow(ink, x + (float) Math.cos(a) * d, y + (float) Math.sin(a) * d, 7f, a + (float) Math.PI, c, 0.5f + 0.5f * lock, full);
        }
    }

    private AimMarks() {}
}