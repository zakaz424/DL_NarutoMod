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

    private ModAttachments() {}
}
