package net.narutomod.network;

import net.minecraft.server.level.ServerPlayer;
import net.narutomod.NarutoMod;
import net.narutomod.jutsu.JutsuServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Шина (MOD/GAME) определяется NeoForge автоматически по типу события.
@EventBusSubscriber(modid = NarutoMod.MODID)
public final class ModNetwork {
    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(SealSequencePayload.TYPE, SealSequencePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) JutsuServer.onSeals(player, payload.toSeals());
            });
        });
        registrar.playToServer(ChakraInfusePayload.TYPE, ChakraInfusePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) JutsuServer.onInfuse(player, payload.pressed());
            });
        });
    }

    private ModNetwork() {}
}
