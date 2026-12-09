package net.narutomod.chakra;

import java.util.function.Supplier;

import net.narutomod.NarutoMod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, NarutoMod.MODID);

    public static final Supplier<AttachmentType<ChakraData>> CHAKRA = ATTACHMENTS.register("chakra",
            () -> AttachmentType.builder(() -> new ChakraData(ChakraData.DEFAULT_MAX, ChakraData.DEFAULT_MAX))
                    .serialize(ChakraData.CODEC)
                    .copyOnDeath()
                    .build());

    public static final Supplier<AttachmentType<CastState>> CAST = ATTACHMENTS.register("cast",
            () -> AttachmentType.builder(() -> new CastState()).build());

    private ModAttachments() {}
}
