package net.narutomod.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.narutomod.NarutoMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Индикатор духовной и телесной энергии — шар инь-ян из концепт-арта.
 * Наполненность показывается только прозрачностью половин: ни чисел, ни полос.
 * Стоит по центру между левым краем экрана и хотбаром.
 */
@EventBusSubscriber(modid = NarutoMod.MODID, value = Dist.CLIENT)
public final class ChakraHud {
    private static final ResourceLocation RING = NarutoMod.id("textures/gui/chakra_ring.png");
    private static final ResourceLocation SPIRIT = NarutoMod.id("textures/gui/chakra_spirit.png");
    private static final ResourceLocation BODY = NarutoMod.id("textures/gui/chakra_body.png");
    private static final int TEX = 64;
    /** Диаметр шара в пикселях интерфейса (чуть меньше руки игрока на экране). */
    private static final int SIZE = 40;
    /** Даже пустая половина чуть видна, чтобы игрок понимал, где индикатор. */
    private static final float MIN_ALPHA = 0.06f;

    /** Плавное изменение прозрачности, чтобы шар не «мигал» на синхронизациях. */
    private static float shownSpirit = 1f, shownBody = 1f;

    @SubscribeEvent
    public static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, NarutoMod.id("chakra"), ChakraHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        int w = g.guiWidth(), h = g.guiHeight();

        float spirit = ClientState.spiritMax > 0 ? ClientState.spirit / ClientState.spiritMax : 0f;
        float body = ClientState.bodyMax > 0 ? ClientState.body / ClientState.bodyMax : 0f;
        shownSpirit += (spirit - shownSpirit) * 0.15f;
        shownBody += (body - shownBody) * 0.15f;

        int hotbarLeft = w / 2 - 91;
        int x = hotbarLeft / 2 - SIZE / 2;
        int y = h - SIZE - 4;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        draw(g, RING, x, y, 0.85f);
        draw(g, SPIRIT, x, y, MIN_ALPHA + (1f - MIN_ALPHA) * shownSpirit);
        draw(g, BODY, x, y, MIN_ALPHA + (1f - MIN_ALPHA) * shownBody);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();

        // Название сложенной техники держится, пока техника не применена.
        if (ClientState.prepared != null) {
            int color = ClientState.infusing ? 0xFF9FD8FF : 0xFFFFE0A0;
            g.drawCenteredString(mc.font, ClientState.prepared.displayName(), w / 2, h - 80, color);
        }
    }

    private static void draw(GuiGraphics g, ResourceLocation tex, int x, int y, float alpha) {
        RenderSystem.setShaderColor(1f, 1f, 1f, Math.max(0f, Math.min(1f, alpha)));
        g.blit(tex, x, y, SIZE, SIZE, 0f, 0f, TEX, TEX, TEX, TEX);
    }

    private ChakraHud() {}
}
