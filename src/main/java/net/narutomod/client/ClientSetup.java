package net.narutomod.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.narutomod.NarutoMod;
import net.narutomod.entity.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

// Шина (MOD/GAME) определяется NeoForge автоматически по типу события.
@EventBusSubscriber(modid = NarutoMod.MODID, value = Dist.CLIENT)
public final class ClientSetup {
    public static final String CATEGORY = "key.categories.narutomod";

    /** Удерживать — открыто радиальное меню печатей, отпустить — печати сложены. */
    public static final KeyMapping SEAL_MENU = new KeyMapping("key.narutomod.seal_menu",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    /** Удерживать — вливать чакру в сложенную технику, отпустить — применить. */
    public static final KeyMapping CHAKRA_INFUSE = new KeyMapping("key.narutomod.chakra_infuse",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(SEAL_MENU);
        event.register(CHAKRA_INFUSE);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // Огненный шар целиком из частиц пламени (рисует сама сущность).
        event.registerEntityRenderer(ModEntities.FIREBALL.get(), NoopRenderer::new);
        event.registerEntityRenderer(ModEntities.CLONE.get(), CloneRenderer::new);
    }

    private ClientSetup() {}
}
