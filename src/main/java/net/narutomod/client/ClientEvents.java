package net.narutomod.client;

import net.minecraft.client.Minecraft;
import net.narutomod.NarutoMod;
import net.narutomod.network.ChakraInfusePayload;
import net.narutomod.network.DispelPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = NarutoMod.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    /** Кнопка вливания сейчас зажата (отправлено на сервер). */
    static boolean infusing;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            infusing = false;
            ClientState.concentration = false;
            return;
        }

        while (ClientSetup.SEAL_MENU.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new SealRadialScreen());
        }
        while (ClientSetup.DISPEL.consumeClick()) {
            PacketDistributor.sendToServer(DispelPayload.INSTANCE);
        }

        // Вливать чакру можно и с открытым меню печатей (мобильность во время складывания).
        boolean wheel = mc.screen instanceof SealRadialScreen;
        boolean down = (mc.screen == null && ClientSetup.CHAKRA_INFUSE.isDown()) || (wheel && ClientSetup.isHeld(ClientSetup.CHAKRA_INFUSE));
        if (down != infusing) {
            infusing = down;
            if (!down) ClientMovement.onChargeRelease(mc.player);
            PacketDistributor.sendToServer(new ChakraInfusePayload(down));
        }
        if (!wheel) ClientState.concentration = false;
    }

    /** R зажата и техника не сложена — чакра копится в конечностях. */
    static boolean charging() {
        return infusing && ClientState.prepared == null;
    }

    private ClientEvents() {}
}
