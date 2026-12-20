package net.chakrajutsu.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.network.chat.Component;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/** Только на клиенте: кнопка «Настройки» мода в списке модов и кнопка в «Настройках» игры открывают меню мода, кнопка в «Управлении» — его клавиши. */
@Mod(value = ChakraJutsuMod.MODID, dist = Dist.CLIENT)
public final class ChakraJutsuClient {
    public ChakraJutsuClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> ModMenuScreen.of(ModMenuScreen.Tab.VIEW, parent));
        NeoForge.EVENT_BUS.addListener(ChakraJutsuClient::onScreenInit);
    }

    /** В левом верхнем углу: в «Настройках» — меню мода, в «Настройки → Управление» — его клавиши. */
    private static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof OptionsScreen options) {
            event.addListener(Button.builder(Component.translatable("screen.chakrajutsu.menu.open"), b -> ModMenuScreen.show(ModMenuScreen.Tab.VIEW, options))
                    .bounds(5, 5, 110, 20).build());
            return;
        }
        if (!(event.getScreen() instanceof ControlsScreen screen)) return;
        event.addListener(Button.builder(Component.translatable("screen.chakrajutsu.keys.open"), b -> ModKeysScreen.open())
                .bounds(5, 5, 110, 20).build());
    }
}
