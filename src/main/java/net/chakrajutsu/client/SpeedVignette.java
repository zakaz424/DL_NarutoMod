package net.chakrajutsu.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Зрение сужается от скорости: в быстром беге, в прыжках и полёте на чакре сверху и снизу сходятся
 * чёрные полосы, как в кино, — чем быстрее, тем толще. От ужаса края краснеют, как у границы мира, и темнеют толчками в такт сердцу. Темноту ужаса даёт ванильный эффект вардена (Mobility.sense), сердце — его же звук.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class SpeedVignette {
    private static final ResourceLocation VIGNETTE = ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");
    /** С какой скорости (блоков в тик) края начинают темнеть — быстрее ванильного бега с прыжками — и где предел. */
    private static final float START = 0.45f, FULL = 2.4f;
    /** Предел затемнения краёв от скорости и от ужаса (1 — край чёрный). */
    private static final float FEAR_MAX = 1f;
    /** Дальше стольких блоков за тик — перенос, а не скорость. */
    private static final double TELEPORT = 8;
    /** Тиков между ударами сердца. */
    private static final int BEAT = 16;

    /**
     * Полосы в полёте на чакре, доля высоты экрана каждая: самые тонкие (в верхней точке прыжка тоже видны, чтобы не
     * мигали) и на скорости BARS_FULL блоков в тик и выше.
     */
    private static final float BAR_MIN = 0.045f, BAR_MAX = 0.15f, BARS_FULL = 2f;

    private static float speed, shown, bars, fear;
    private static int beat;
    private static long beatAt;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            speed = shown = bars = fear = 0f;
            beat = 0;
            return;
        }
        if (mc.isPaused()) return;
        Vec3 d = new Vec3(mc.player.getX() - mc.player.xo, mc.player.getY() - mc.player.yo, mc.player.getZ() - mc.player.zo);
        double v = d.length();
        if (v <= TELEPORT) speed += ((mc.player.isPassenger() || mc.player.isFallFlying() ? 0f : (float) v) - speed) * 0.3f;
        if (!ClientState.horror) {
            beat = 0;
        } else if (beat-- <= 0) {
            beat = BEAT;
            beatAt = Util.getMillis();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 1f, 1f));
        }
    }

    /** Насколько сужено зрение от скорости (0…1). */
    static float strength() {
        float t = Mth.clamp((speed - START) / (FULL - START), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    /** Толщина полосы в полёте на чакре при нынешней скорости (доля высоты экрана). */
    static float barSize() {
        return Mth.lerp(Mth.clamp(speed / BARS_FULL, 0f, 1f), BAR_MIN, BAR_MAX);
    }

    /** Чёрные полосы сверху и снизу; высота дробная, чтобы росла без рывков. */
    private static void bars(GuiGraphics g, float size) {
        for (int i = 0; i < 2; i++) {
            g.pose().pushPose();
            g.pose().translate(0f, i == 0 ? 0f : g.guiHeight() - size, 0f);
            g.pose().scale(1f, size, 1f);
            g.fill(0, 0, g.guiWidth(), 1, 0xFF000000);
            g.pose().popPose();
        }
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        if (Minecraft.getInstance().player == null) return;
        float part = Math.min(1f, delta.getRealtimeDeltaTicks());
        boolean flight = ClientMovement.chakraFlight(Minecraft.getInstance().player);
        // Быстрый бег по земле сужает экран теми же полосами, что прыжки на скорости (хозяин 24.12, 0.9.0.14):
        // толщина от скорости, края больше не темнеют.
        shown += ((flight ? 0f : strength()) - shown) * 0.25f * part;
        bars += ((flight ? barSize() : shown * barSize()) - bars) * 0.18f * part;
        if (bars > 0.002f) bars(g, bars * g.guiHeight());
        fear += ((ClientState.horror ? 1f : 0f) - fear) * 0.2f * part;
        if (fear > 0.01f) {
            // Удар сердца: края резко сходятся и медленно отпускают.
            float t = (Util.getMillis() - beatAt) / 1000f, pulse = (float) Math.exp(-4f * t);
            // Красного вычитается меньше, чем прочих цветов, — край красный, как у границы мира; в темноте его держит заливка.
            float k = FEAR_MAX * fear * (0.55f + 0.45f * pulse);
            dim(g, k * 0.3f, k, 2);
            int c = SpeedLines.argb((0.08f + 0.2f * pulse) * fear, 0x7A0000);
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), c);
        }
    }

    /** Ванильная виньетка: картинка светлая у краёв, вычитается из кадра; times раз — темнее и ближе к центру. */
    private static void dim(GuiGraphics g, float k, int times) {
        dim(g, k, k, times);
    }

    private static void dim(GuiGraphics g, float red, float k, int times) {
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        g.setColor(red, k, k, 1f);
        for (int i = 0; i < times; i++) {
            g.blit(VIGNETTE, 0, 0, 0, 0f, 0f, g.guiWidth(), g.guiHeight(), g.guiWidth(), g.guiHeight());
        }
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private SpeedVignette() {}
}