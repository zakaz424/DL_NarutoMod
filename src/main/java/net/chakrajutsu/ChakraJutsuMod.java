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
    /** Прежний id мода (до 0.6.0-alpha): миры с ним открываются без потерь. */
    private static final String OLD_MODID = "narutomod";

    public ChakraJutsuMod(IEventBus modBus, ModContainer container) {
        // В среде разработки: короткий ввод (пропуск печатей) не должен подходить двум техникам сразу.
        if (!net.neoforged.fml.loading.FMLEnvironment.production) for (String clash : net.chakrajutsu.jutsu.SealSkip.collisions())
            org.slf4j.LoggerFactory.getLogger(MODID).warn("Seal input fits two techniques: {}", clash);
        keepOldWorlds(ModAttachments.ATTACHMENTS);
        keepOldWorlds(ModEntities.ENTITIES);
        keepOldWorlds(ModItems.ITEMS);
        net.chakrajutsu.course.ModBlocks.BLOCKS.register(modBus);
        net.chakrajutsu.course.ModBlocks.BLOCK_ENTITIES.register(modBus);
        ModAttachments.ATTACHMENTS.register(modBus);
        net.chakrajutsu.chakra.ServerConfig.register(container);
        ModEntities.ENTITIES.register(modBus);
        net.chakrajutsu.effect.ModParticles.PARTICLES.register(modBus);
        net.chakrajutsu.item.LegWeights.MATERIALS.register(modBus);
        net.chakrajutsu.item.KunaiLook.COMPONENTS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModItems.TABS.register(modBus);
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(() -> { ModGameRules.register(); net.chakrajutsu.item.KunaiItem.registerDispenser(); }));
    }

    /** Старые имена narutomod:… ведут на нынешние: прогресс игрока, предметы и существа из старых миров. */
    private static void keepOldWorlds(net.neoforged.neoforge.registries.DeferredRegister<?> register) {
        for (var entry : register.getEntries()) {
            String path = entry.getId().getPath();
            register.addAlias(ResourceLocation.fromNamespaceAndPath(OLD_MODID, path), id(path));
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
