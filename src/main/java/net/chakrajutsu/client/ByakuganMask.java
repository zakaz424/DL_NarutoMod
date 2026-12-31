package net.chakrajutsu.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.chakrajutsu.ChakraJutsuMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.opengl.GL11;

/**
 * Что Бьякуган оставляет цветным (хозяин 25.12: «куски чакры и техники должны быть в бьякугане цветными»). Пока он горит, всё, что рисуют слои
 * чакры (типы отрисовки мода chakrajutsu_*: клочья, точки, каналы, покров, перчатка, кунай, вода Змеи, туман) и все частицы (огонь, молния,
 * ветер, пыль техник), ставит 1 в трафарет главного кадра, с проверкой глубины: за стеной — только то, что и так видно. ByakuganView
 * обесцвечивает кадр только там, где трафарет 0. Файлы художника не меняются: метка ставится вокруг отрисовки их типов.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ByakuganMask {
    /** Кадр с Бьякуганом: метить слои чакры. */
    private static boolean on, ready, marking;
    private static int depth;

    /** Трафарет главного кадра готов (включается один раз, при первом Бьякугане). */
    static boolean ensure() {
        if (ready) return true;
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (!main.isStencilEnabled()) main.enableStencil();
        ready = main.isStencilEnabled();
        return ready;
    }

    static boolean ready() {
        return ready;
    }

    public static boolean marks(String name) {
        if (name == null) return false;
        if (name.equals("lightning")) return true; // молния, порезы, удар молнии
        return name.startsWith("chakrajutsu_") && !name.startsWith("chakrajutsu_hud") && !name.equals("chakrajutsu_dev_sense") && !name.equals("chakrajutsu_see_box");
    }

    /** Вокруг отрисовки частиц (ParticleMaskMixin). */
    public static void particles(boolean start) {
        if (start) {
            if (!on || marking) return;
            marking = true;
            mark(true);
        } else if (marking) {
            marking = false;
            mark(false);
        }
    }

    public static void begin(RenderType type) {
        if (!on || marking || !marks(((net.chakrajutsu.mixin.RenderStateShardAccess) type).chakrajutsu$name())) return;
        depth++;
        mark(true);
    }

    /** Своя отрисовка, которую в Бьякугане видно в цвете, хотя её слой обычный (подсветка цели прыжка): закрывается end(). */
    public static void beginOwn() {
        if (!on || marking) return;
        depth++;
        mark(true);
    }

    public static void end() {
        if (depth <= 0) return;
        depth--;
        if (!marking) mark(false);
    }

    private static void mark(boolean start) {
        if (start) {
            GL11.glEnable(GL11.GL_STENCIL_TEST);
            RenderSystem.stencilMask(0xFF);
            RenderSystem.stencilFunc(GL11.GL_ALWAYS, 1, 0xFF);
            RenderSystem.stencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_REPLACE);
        } else {
            GL11.glDisable(GL11.GL_STENCIL_TEST);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onStage(RenderLevelStageEvent event) {
        var s = event.getStage();
        if (s == RenderLevelStageEvent.Stage.AFTER_SKY) on = ByakuganView.wants() && ensure();
        if (!on) return;
        if (s == RenderLevelStageEvent.Stage.AFTER_SKY) { // новый кадр: трафарет с нуля
            RenderSystem.stencilMask(0xFF);
            GL11.glClearStencil(0);
            GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);
        } else if (DEBUG && (s == RenderLevelStageEvent.Stage.AFTER_ENTITIES || s == RenderLevelStageEvent.Stage.AFTER_PARTICLES || s == RenderLevelStageEvent.Stage.AFTER_WEATHER)) {
            debug(s.toString());
        }
    }

    /** Только для проверки в тестовой копии (-Dchakrajutsu.maskdebug): сколько точек трафарета отмечено к этой стадии. */
    private static final boolean DEBUG = Boolean.getBoolean("chakrajutsu.maskdebug");
    private static long debugAt;
    public static String last = "";

    private static void debug(String stage) {
        long now = net.minecraft.Util.getMillis();
        if (now - debugAt < 500 && !stage.contains("WEATHER")) return;
        if (stage.contains("WEATHER")) debugAt = now;
        var main = Minecraft.getInstance().getMainRenderTarget();
        int w = main.width, h = main.height;
        java.nio.ByteBuffer buf = org.lwjgl.BufferUtils.createByteBuffer(w * h);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_STENCIL_INDEX, GL11.GL_UNSIGNED_BYTE, buf);
        int n = 0;
        for (int i = 0; i < w * h; i++) if (buf.get(i) != 0) n++;
        int bits = org.lwjgl.opengl.GL30.glGetFramebufferAttachmentParameteri(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER, org.lwjgl.opengl.GL30.GL_STENCIL_ATTACHMENT, org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_ATTACHMENT_STENCIL_SIZE);
        last = last + " " + stage + "=" + n + "(bits " + bits + ", err " + GL11.glGetError() + ")";
        if (last.length() > 600) last = last.substring(last.length() - 600);
    }

    /** Обесцветить только неотмеченное: тест трафарета на время последнего прохода (запись в главный кадр). */
    static void filterOn() {
        GL11.glEnable(GL11.GL_STENCIL_TEST);
        RenderSystem.stencilMask(0x00);
        RenderSystem.stencilFunc(GL11.GL_NOTEQUAL, 1, 0xFF);
        RenderSystem.stencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);
    }

    static void filterOff() {
        RenderSystem.stencilMask(0xFF);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
    }

    private ByakuganMask() {}
}