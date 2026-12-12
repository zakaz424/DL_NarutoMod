package net.narutomod;

import net.narutomod.chakra.ModAttachments;
import net.narutomod.entity.ModEntities;
import net.narutomod.item.ModItems;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.minecraft.resources.ResourceLocation;

@Mod(NarutoMod.MODID)
public class NarutoMod {
    public static final String MODID = "narutomod";

    public NarutoMod(IEventBus modBus, ModContainer container) {
        ModAttachments.ATTACHMENTS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        net.narutomod.effect.ModParticles.PARTICLES.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModItems.TABS.register(modBus);
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(ModGameRules::register));
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
