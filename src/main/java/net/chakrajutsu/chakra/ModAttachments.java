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

    private ModAttachments() {}
}
