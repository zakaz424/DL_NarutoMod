package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;
import net.chakrajutsu.ChakraJutsuMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Надписи из мира (подписи /dev sense, ники игроков) рисуются на экране поверх всех виньеток (хозяин 25.12: «виньетка не должна закрывать
 * надписи»). Мир только запоминает точку; кадр GUI проецирует её той же камерой и пишет текст ровно, без затемнения.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class WorldLabels {
    private record Label(Vec3 at, Component text, int argb, float size, int line) {}

    private static final List<Label> LABELS = new ArrayList<>();
    private static final Matrix4f VIEW = new Matrix4f(), PROJ = new Matrix4f();
    private static Vec3 cam = Vec3.ZERO;
    /** Ники дальше этого не пишутся (как у ванили). */
    private static final double NAME_FAR = 64;

    /** Подписать точку мира (в мировых координатах) на этот кадр. size — размер шрифта вблизи. */
    static void add(Vec3 at, Component text, int argb, float size) {
        LABELS.add(new Label(at, text, argb, size, 0));
    }

    /** line — строка под точкой (0 — первая): несколько строк у одной точки не наезжают друг на друга с любого угла. */
    static void add(Vec3 at, String text, int argb, float size, int line) {
        LABELS.add(new Label(at, Component.literal(text), argb, size, line));
    }

    static void add(Vec3 at, String text, int argb, float size) {
        add(at, text, argb, size, 0);
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        LABELS.clear();
        VIEW.set(event.getModelViewMatrix());
        PROJ.set(event.getProjectionMatrix());
        cam = event.getCamera().getPosition();
    }

    /** Ники других игроков — тоже поверх виньеток: ванильный ник не рисуется, его место проецируется на экран. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onName(RenderNameTagEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!(event.getEntity() instanceof AbstractClientPlayer p) || p == mc.player || mc.player == null) return;
        if (event.canRender() == TriState.FALSE) return; // спрятал кто-то другой (стена воды)
        event.setCanRender(TriState.FALSE);
        if (!Minecraft.renderNames() || p.isInvisibleTo(mc.player) || p.distanceTo(mc.player) > NAME_FAR || p.isSpectator() && !mc.player.isSpectator()) return;
        float t = event.getPartialTick();
        Vec3 at = p.getPosition(t).add(0, p.getBbHeight() + 0.5, 0);
        boolean seen = p.level().clip(new ClipContext(cam, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
        if (!seen && p.isDiscrete()) return; // присел за стеной — не видно, как у ванили
        add(at, event.getContent(), seen ? 0xFFFFFFFF : 0x60FFFFFF, 1f);
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (LABELS.isEmpty() || mc.options.hideGui) return;
        Font font = mc.font;
        Vector4f v = new Vector4f();
        for (Label l : LABELS) {
            Vec3 rel = l.at.subtract(cam);
            v.set((float) rel.x, (float) rel.y, (float) rel.z, 1f);
            VIEW.transform(v);
            PROJ.transform(v);
            if (v.w <= 0.05f) continue; // за спиной
            float x = (v.x / v.w * 0.5f + 0.5f) * g.guiWidth(), y = (0.5f - v.y / v.w * 0.5f) * g.guiHeight();
            if (x < -200 || x > g.guiWidth() + 200 || y < -50 || y > g.guiHeight() + 50) continue;
            float k = l.size * (float) Math.max(0.55, Math.min(1.3, 6.0 / Math.max(0.5, rel.length())));
            int w = font.width(l.text);
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(k, k, 1f);
            g.pose().translate(0, l.line * (font.lineHeight + 3), 0);
            int back = ((l.argb >>> 24) * 0x40 / 0xFF) << 24;
            g.fill(-w / 2 - 2, -2, w / 2 + 2, font.lineHeight, back);
            g.drawString(font, l.text, -w / 2, 0, l.argb, false);
            g.pose().popPose();
        }
        LABELS.clear();
    }

    private WorldLabels() {}
}