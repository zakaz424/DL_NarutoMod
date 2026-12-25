package net.chakrajutsu.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.settings.KeyModifier;

/**
 * Клавиши мода живут отдельно от ванильных: их нет во вкладке «Управление» (там многие нарочно совпадают с ЛКМ, ПКМ, Shift и горели
 * бы красным), настраиваются в своём окне (ModKeysScreen) и хранятся в config/chakrajutsu-keys.txt. Работают они как обычные
 * KeyMapping: конструктор KeyMapping сам заносит их в общий список, и игра нажимает их наравне со своими.
 */
public final class ModKeys {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve(ChakraJutsuMod.MODID + "-keys.txt");

    /** Все клавиши мода в порядке окна настройки. */
    static List<KeyMapping> all() {
        List<KeyMapping> keys = new ArrayList<>(List.of(ClientSetup.SEAL_MENU, ClientSetup.CHAKRA_INFUSE, ClientSetup.AIR_DASH,
                ClientSetup.CHAKRA_TECHNIQUE, ClientSetup.EYES, ClientSetup.DISPEL, ClientSetup.DISPEL_CLONES, ClientSetup.TEETH, ClientSetup.CLAN, ClientSetup.SHOULDER_VIEW, ClientSetup.TEMPO,
                ClientSetup.DUEL_ATTACK, ClientSetup.DUEL_DEFEND, ClientSetup.DUEL_LAUNCH, ClientSetup.DUEL_UPPERCUT, ClientSetup.DUEL_THROW, ClientSetup.DUEL_SWEEP,
                ClientSetup.COURSE_RETRY));
        keys.addAll(List.of(ClientSetup.SEAL_KEYS));
        return keys;
    }

    /**
     * Пары, которые нарочно на одной клавише: красным их не отмечать. Чакра в ноги и в технику могут делить клавишу, рывок в воздухе
     * по умолчанию — отпускание клавиши чакры, темп и атака тайдзюцу — обе ЛКМ (в бою темпа нет).
     */
    static boolean together(KeyMapping a, KeyMapping b) {
        Set<KeyMapping> pair = Set.of(a, b);
        return pair.equals(Set.of(ClientSetup.CHAKRA_INFUSE, ClientSetup.CHAKRA_TECHNIQUE))
                || pair.equals(Set.of(ClientSetup.CHAKRA_INFUSE, ClientSetup.AIR_DASH))
                || pair.equals(Set.of(ClientSetup.CHAKRA_TECHNIQUE, ClientSetup.AIR_DASH))
                || pair.equals(Set.of(ClientSetup.TEMPO, ClientSetup.DUEL_ATTACK));
    }

    /** Загрузить сохранённое; файла ещё нет — взять то, что было сохранено в options.txt, когда клавиши жили во вкладке «Управление». */
    static void load() {
        Map<String, String> saved = new HashMap<>();
        boolean fresh = !Files.exists(FILE);
        try {
            if (!fresh) {
                for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
                    int eq = line.indexOf('=');
                    if (eq > 0 && !line.startsWith("#")) saved.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
                }
            } else {
                Path options = FMLPaths.GAMEDIR.get().resolve("options.txt");
                if (Files.exists(options)) for (String line : Files.readAllLines(options, StandardCharsets.UTF_8)) {
                    if (!line.startsWith("key_key." + ChakraJutsuMod.MODID + ".")) continue;
                    int colon = line.indexOf(':');
                    if (colon > 0) saved.put(line.substring(4, colon), line.substring(colon + 1));
                }
            }
        } catch (IOException e) {
            LOGGER.warn("Chakra & Jutsu: keys not read", e);
        }
        // 0.9.0.14: влив в технику по умолчанию — на R, как заряд точек (хозяин 24.12). Один раз переносим только прежнее
        // умолчание (мышь 5); клавишу, которую игрок выбрал сам, не трогаем.
        boolean moved = !saved.containsKey(TECHNIQUE_ON_R);
        if (moved && "key.mouse.5".equals(saved.get(ClientSetup.CHAKRA_TECHNIQUE.getName()))) saved.remove(ClientSetup.CHAKRA_TECHNIQUE.getName());
        for (KeyMapping k : all()) {
            String v = saved.get(k.getName());
            if (v == null) continue;
            KeyModifier modifier = KeyModifier.NONE;
            int colon = v.lastIndexOf(':');
            if (colon > 0) { // «key.keyboard.r:SHIFT» — клавиша с модификатором
                String tail = v.substring(colon + 1);
                for (KeyModifier m : KeyModifier.MODIFIER_VALUES) if (m.name().equals(tail)) modifier = m;
                if (modifier != KeyModifier.NONE || tail.equals(KeyModifier.NONE.name())) v = v.substring(0, colon);
            }
            try {
                k.setKeyModifierAndCode(modifier, InputConstants.getKey(v));
            } catch (IllegalArgumentException ignored) { // неизвестная клавиша — остаётся по умолчанию
            }
        }
        KeyMapping.resetMapping();
        if (fresh || moved) save();
    }

    /** Отметка в файле клавиш: перенос клавиши техники на R уже сделан. */
    static final String TECHNIQUE_ON_R = "moved.technique_on_r";

    static void save() {
        List<String> lines = new ArrayList<>();
        lines.add("# Chakra & Jutsu keys. Change them in game: Mods > Chakra & Jutsu > Config, or Options > Controls.");
        for (KeyMapping k : all()) {
            String v = k.saveString();
            if (k.getKeyModifier() != KeyModifier.NONE) v += ":" + k.getKeyModifier().name();
            lines.add(k.getName() + "=" + v);
        }
        lines.add(TECHNIQUE_ON_R + "=1"); // перенос влива в технику с мыши 5 на R уже сделан (0.9.0.14)
        try {
            Files.createDirectories(FILE.getParent());
            Files.write(FILE, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("Chakra & Jutsu: keys not saved", e);
        }
    }

    private ModKeys() {}
}
