package net.chakrajutsu.chakra;

import java.util.function.Supplier;

import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ChakraJutsuMod.MODID);

    public static final Supplier<AttachmentType<ChakraData>> CHAKRA = ATTACHMENTS.register("chakra",
            () -> AttachmentType.builder(ChakraData::fresh)
                    .serialize(ChakraData.CODEC)
                    .copyOnDeath()
                    .build());

    public static final Supplier<AttachmentType<JutsuSkill>> SKILL = ATTACHMENTS.register("skill",
            () -> AttachmentType.builder(() -> new JutsuSkill())
                    .serialize(JutsuSkill.CODEC)
                    .copyOnDeath()
                    .build());

    public static final Supplier<AttachmentType<CastState>> CAST = ATTACHMENTS.register("cast",
            () -> AttachmentType.builder(() -> new CastState()).build());

    /** Предмет в слоте «в зубах» (item.Teeth). После смерти он уже выпал; с keepInventory — остаётся. */
    public static final Supplier<AttachmentType<net.minecraft.world.item.ItemStack>> TEETH = ATTACHMENTS.register("teeth",
            () -> AttachmentType.builder(() -> net.minecraft.world.item.ItemStack.EMPTY)
                    .serialize(net.minecraft.world.item.ItemStack.OPTIONAL_CODEC, s -> !s.isEmpty())
                    .copyOnDeath()
                    .build());

    /** Какие у игрока глаза (jutsu.Dojutsu): 0 — обычные. */
    public static final Supplier<AttachmentType<Integer>> EYES = ATTACHMENTS.register("eyes",
            () -> AttachmentType.builder(() -> 0)
                    .serialize(com.mojang.serialization.Codec.INT, v -> v != 0)
                    .copyOnDeath()
                    .build());

    /** Природа чакры: выбранная и открытые стихии одним числом (chakra.Nature). */
    public static final Supplier<AttachmentType<Integer>> NATURE = ATTACHMENTS.register("nature",
            () -> AttachmentType.builder(() -> 0)
                    .serialize(com.mojang.serialization.Codec.INT, v -> v != 0)
                    .copyOnDeath()
                    .build());

    /** Печати боевой стойки по номерам (chakra.Stance); по умолчанию — один Тигр. */
    /** Тренировка второй стихии листиком (0.9.1.8): [выбранная стихия, удачных попыток огня, ветра, молнии, земли, воды]. Переживает смерть. */
    /** Четвёртая стихия — выбранное слияние (NatureFusion.Fusion.id), "" — не выбрано. Старые сохранения его не имеют: будет "". */
    public static final Supplier<AttachmentType<String>> FUSION = ATTACHMENTS.register("fusion",
            () -> AttachmentType.builder(() -> "")
                    .serialize(com.mojang.serialization.Codec.STRING, s -> !s.isEmpty())
                    .copyOnDeath()
                    .build());
    public static final Supplier<AttachmentType<java.util.List<Integer>>> NATURE_TRAIN = ATTACHMENTS.register("nature_train",
            () -> AttachmentType.builder(() -> java.util.List.of(0, 0, 0, 0, 0, 0))
                    .serialize(com.mojang.serialization.Codec.INT.listOf())
                    .copyOnDeath()
                    .build());
    public static final Supplier<AttachmentType<java.util.List<Integer>>> STANCE = ATTACHMENTS.register("stance",
            () -> AttachmentType.builder(() -> Stance.ids(Stance.DEFAULT))
                    .serialize(com.mojang.serialization.Codec.INT.listOf())
                    .copyOnDeath()
                    .build());

    /** Геном: приоритеты роста и поле-заглушка кеккей генкая (chakra.Genome). Остаётся навсегда, как и в концепте. */
    public static final Supplier<AttachmentType<Genome>> GENOME = ATTACHMENTS.register("genome",
            () -> AttachmentType.builder(() -> Genome.EMPTY)
                    .serialize(Genome.CODEC, g -> !g.isEmpty())
                    .copyOnDeath()
                    .build());

    private ModAttachments() {}
}
