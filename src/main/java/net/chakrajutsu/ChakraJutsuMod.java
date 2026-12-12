package net.chakrajutsu;

import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.entity.ModEntities;
import net.chakrajutsu.item.ModItems;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.minecraft.resources.ResourceLocation;

@Mod(ChakraJutsuMod.MODID)
public class ChakraJutsuMod {
    public static final String MODID = "chakrajutsu";

    public ChakraJutsuMod(IEventBus modBus, ModContainer container) {
        ModAttachments.ATTACHMENTS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        net.chakrajutsu.effect.ModParticles.PARTICLES.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModItems.TABS.register(modBus);
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(ModGameRules::register));
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
