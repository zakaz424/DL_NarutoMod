package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.BloodColors;
import net.chakrajutsu.network.BloodColorPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.TranslatableEnum;
import net.neoforged.neoforge.network.PacketDistributor;

/** Цвет крови на этом экране: своей и чужой (настройки мода, ClientConfig). Свой выбор уходит на сервер, чужие приходят с него. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class BloodColor {
    /** Готовые цвета; CUSTOM — из поля с HEX, NONE — крови нет. */
    public enum Preset implements TranslatableEnum {
        DARK_RED(0x730508), RED(0xC8141E), BLUE(0x1E50DC), GREEN(0x28A032), YELLOW(0xE6BE1E), PURPLE(0x8C28C8), BLACK_OIL(0x121214), WHITE(0xF0F0F0),
        CUSTOM(0), NONE(BloodColors.NONE);

        final int rgb;

        Preset(int rgb) {
            this.rgb = rgb;
        }

        @Override
        public Component getTranslatedName() {
            return Component.translatable("config.chakrajutsu.blood." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final Map<UUID, Integer> THEIRS = new HashMap<>();
    private static Integer sent;

    /** «#RRGGBB» или «RRGGBB». */
    static boolean hex(Object o) {
        return o instanceof String s && s.matches("#?[0-9a-fA-F]{6}");
    }

    static int rgb(Preset preset, String hex) {
        return preset != Preset.CUSTOM ? preset.rgb : hex(hex) ? Integer.parseInt(hex.substring(hex.length() - 6), 16) : Preset.DARK_RED.rgb;
    }

    /** Цвет крови этого тела на этом экране или BloodColors.NONE — не рисовать. Манекен — как противник, цвета не выбиравший. */
    static int of(LivingEntity e) {
        if (e == Minecraft.getInstance().player) return ClientConfig.myBlood();
        return BloodColors.enemy(ClientConfig.enemyBlood(), ClientConfig.theirBlood(), THEIRS.get(e.getUUID()));
    }

    public static void set(UUID player, int rgb) {
        THEIRS.put(player, rgb);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().player == null || Minecraft.getInstance().getConnection() == null) return;
        int mine = ClientConfig.myBlood();
        if (sent != null && sent == mine) return;
        sent = mine;
        PacketDistributor.sendToServer(new BloodColorPayload(Minecraft.getInstance().player.getUUID(), mine));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        THEIRS.clear();
        sent = null;
    }

    private BloodColor() {}
}
