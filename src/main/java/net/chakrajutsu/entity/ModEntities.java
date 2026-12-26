package net.chakrajutsu.entity;

import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, ChakraJutsuMod.MODID);

    public static final Supplier<EntityType<CloneEntity>> CLONE = ENTITIES.register("clone",
            () -> EntityType.Builder.<CloneEntity>of(CloneEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("clone"));

    public static final Supplier<EntityType<ThrownKunai>> KUNAI = ENTITIES.register("kunai",
            () -> EntityType.Builder.<ThrownKunai>of(ThrownKunai::new, MobCategory.MISC)
                    .sized(0.4f, 0.4f)
                    .eyeHeight(0.13f)
                    .clientTrackingRange(10)
                    .updateInterval(20)
                    .build("kunai"));

    public static final Supplier<EntityType<DummyEntity>> DUMMY = ENTITIES.register("training_dummy",
            () -> EntityType.Builder.<DummyEntity>of(DummyEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("training_dummy"));

    /** Пятно чакры тренировочной мишени (0.9.1.7): невидимое, не сохраняется, его ставит блок. */
    public static final Supplier<EntityType<TargetMark>> TARGET_MARK = ENTITIES.register("target_mark",
            () -> EntityType.Builder.<TargetMark>of(TargetMark::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .noSave()
                    .noSummon()
                    .fireImmune()
                    .clientTrackingRange(6)
                    .updateInterval(100)
                    .build("target_mark"));

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(CLONE.get(), CloneEntity.createAttributes().build());
        event.put(DUMMY.get(), DummyEntity.createAttributes().build());
        event.put(TARGET_MARK.get(), TargetMark.createAttributes().build());
    }

    private ModEntities() {}
}
