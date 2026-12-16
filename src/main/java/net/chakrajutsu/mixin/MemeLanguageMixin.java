package net.chakrajutsu.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.LanguageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Мемный язык ru_meme (озвучка BANKETNIY) переводит только строки мода. Чтобы ванильное меню не откатывалось
 * на английский, подкладываем под него обычный русский: en_us → ru_ru → ru_meme.
 * require = 0: если цель в другой версии не найдётся, игра не падает, просто ваниль будет по-английски.
 */
@Mixin(LanguageManager.class)
public abstract class MemeLanguageMixin {
    @ModifyArg(method = "onResourceManagerReload",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/resources/language/ClientLanguage;loadFrom(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/List;Z)Lnet/minecraft/client/resources/language/ClientLanguage;"),
            index = 1, require = 0)
    private List<String> chakrajutsu$russianUnderMeme(List<String> codes) {
        int i = codes.indexOf("ru_meme");
        if (i < 0 || codes.contains("ru_ru")) return codes;
        List<String> out = new ArrayList<>(codes);
        out.add(i, "ru_ru");
        return out;
    }
}
