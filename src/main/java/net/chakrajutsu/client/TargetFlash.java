package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.course.TargetDisc;
import net.chakrajutsu.course.TrainingTargetBlock;
import net.chakrajutsu.network.TargetFlashPayload;

/**
 * Попадание в тренировочную мишень (0.9.1.7): короткая вспышка того кольца, куда попал, поверх диска, без чисел. Точка — золото
 * (точное попадание), остальные кольца — зелёные, тем бледнее, чем дальше от центра; мимо колец — едва заметная белая.
 */
public final class TargetFlash {
    private static final long MS = 350;

    private record Flash(Vec3 at, double radius, int ring, long when) {}

    private static final List<Flash> FLASHES = new ArrayList<>();

    public static void on(TargetFlashPayload m) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var state = level.getBlockState(m.pos());
        if (!(state.getBlock() instanceof TrainingTargetBlock)) return;
        var mount = state.getValue(TrainingTargetBlock.MOUNT);
        var f = state.getValue(TrainingTargetBlock.FACING);
        boolean d = state.getValue(TrainingTargetBlock.DIAG);
        Vec3 at = Vec3.atLowerCornerOf(m.pos()).add(TargetDisc.center(mount, f, d));
        double r = (m.ring() < TargetDisc.RINGS.length ? TargetDisc.RINGS[m.ring()] : 7.5) / 16.0;
        FLASHES.add(new Flash(at, r, m.ring(), Util.getMillis()));
        if (FLASHES.size() > 16) FLASHES.remove(0);
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        long now = Util.getMillis();
        FLASHES.removeIf(f -> now - f.when() > MS);
        if (FLASHES.isEmpty() || Minecraft.getInstance().options.hideGui) return;
        HudStyle.Ink ink = HudStyle.on(g);
        for (Flash f : FLASHES) {
            float k = 1f - (now - f.when()) / (float) MS;
            float[] at = HudStyle.screen(f.at(), (float) f.radius());
            if (at[0] < 0 || at[1] < 0) continue;
            boolean miss = f.ring() >= TargetDisc.RINGS.length;
            float[] c = f.ring() == 0 ? HudStyle.GOLD : miss ? HudStyle.WHITE : HudStyle.rgb(HudStyle.GREEN);
            float alpha = (miss ? 0.3f : 0.95f - 0.15f * f.ring()) * k;
            HudStyle.ring(ink, at[0], at[1], Math.max(4f, at[2] * 2f) * (1f + 0.25f * (1f - k)), c, alpha);
        }
        g.flush();
    }

    private TargetFlash() {}
}
