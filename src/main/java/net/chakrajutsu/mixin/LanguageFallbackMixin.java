package net.chakrajutsu.mixin;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.resources.language.LanguageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Языки мода «Русский (2x2)» и «Русский (Анкорд)» меняют только названия техник и пару слов: всё остальное, в том числе сама игра,
 * берётся из обычного русского (ru_ru), а не из английского, как было бы без этой вставки.
 */
@Mixin(LanguageManager.class)
public abstract class LanguageFallbackMixin {
    @ModifyArg(method = "onResourceManagerReload", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/language/ClientLanguage;loadFrom(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/List;Z)Lnet/minecraft/client/resources/language/ClientLanguage;"),
            index = 1)
    private List<String> chakrajutsu$russianFirst(List<String> codes) {
        if (!codes.contains("ru_2x2") && !codes.contains("ru_ancord")) return codes;
        List<String> out = new ArrayList<>(codes);
        out.add(out.size() - 1, "ru_ru");
        return out;
    }
}