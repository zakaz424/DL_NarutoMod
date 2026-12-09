package net.narutomod.client;

import net.minecraft.client.Minecraft;
import net.narutomod.NarutoMod;
import net.narutomod.network.ChakraInfusePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = NarutoMod.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    private static boolean infusing;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            infusing = false;
            return;
        }

        while (ClientSetup.SEAL_MENU.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new SealRadialScreen());
        }

        boolean down = mc.screen == null && ClientSetup.CHAKRA_INFUSE.isDown();
        if (down != infusing) {
            infusing = down;
            PacketDistributor.sendToServer(new ChakraInfusePayload(down));
        }
    }

    private ClientEvents() {}
}
