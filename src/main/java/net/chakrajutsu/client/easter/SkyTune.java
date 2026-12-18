package net.chakrajutsu.client.easter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.client.ClientConfig;
import net.chakrajutsu.client.MoveAnim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Пасхалка «Мелодия в небе»: летишь плашмя (тело почти горизонтально, как после темпа) выше Y = 500 — у тебя одного играет мелодия
 * нотными блоками, по кругу; вышел из позы или опустился — плавно стихает. Ноты — из файла (assets/chakrajutsu/easter/sky_tune.txt
 * или свой config/chakrajutsu-sky-tune.txt). Выключается в настройках мода. Вся пасхалка — этот пакет и одна строка в ClientConfig.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class SkyTune {
    /** Выше этой высоты мира. */
    private static final double HEIGHT = 500.0;
    /** Плашмя: наклон тела от вертикали (радианы) в этих пределах. */
    private static final float FLAT_MIN = 0.85f, FLAT_MAX = 1.65f;
    /** Громкость нарастает и стихает за столько тиков. */
    private static final float FADE_TICKS = 30f;

    /** semis — полутонов от F#4 (средняя нота нотного блока, нота 12). */
    private record Note(int tick, NoteBlockInstrument instrument, float semis, float volume) {}

    private static List<Note> notes;
    private static int length;
    private static int at;
    private static float gain;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        boolean on = p != null && mc.level != null && !mc.isPaused() && ClientConfig.skyTune() && flying(p);
        gain = Mth.clamp(gain + (on ? 1f : -1f) / FADE_TICKS, 0f, 1f);
        if (gain <= 0f) {
            at = 0;
            return;
        }
        if (notes == null) load(mc);
        if (notes.isEmpty() || length <= 0) return;
        for (Note n : notes) if (n.tick() == at) play(mc, n);
        at = (at + 1) % length;
    }

    private static boolean flying(LocalPlayer p) {
        if (p.getY() <= HEIGHT || p.onGround() || p.isInWater() || p.isPassenger() || p.getAbilities().flying) return false;
        float lean = MoveAnim.lean(p);
        return lean >= FLAT_MIN && lean <= FLAT_MAX;
    }

    private static void play(Minecraft mc, Note n) {
        float pitch = Mth.clamp((float) Math.pow(2.0, n.semis() / 12.0), 0.5f, 2f);
        ResourceLocation sound = n.instrument().getSoundEvent().value().getLocation();
        mc.getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.RECORDS, n.volume() * gain, pitch, RandomSource.create(), false, 0,
                SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true));
    }

    /**
     * Читает ноты: свой config/chakrajutsu-sky-tune.nbs (Note Block Studio), иначе свой config/chakrajutsu-sky-tune.txt, иначе встроенный.
     * Перечитать — перезайти в мир (сбрасывается при выходе).
     */
    private static void load(Minecraft mc) {
        notes = new ArrayList<>();
        length = 0;
        Path nbs = FMLPaths.CONFIGDIR.get().resolve("chakrajutsu-sky-tune.nbs");
        if (Files.exists(nbs)) {
            try {
                Nbs.read(Files.readAllBytes(nbs), notes);
                for (Note n : notes) length = Math.max(length, n.tick() + 1);
                length += 4;
                return;
            } catch (IOException | RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().warn("Sky tune: cannot read {}", nbs, e);
                notes.clear();
            }
        }
        Path own = FMLPaths.CONFIGDIR.get().resolve("chakrajutsu-sky-tune.txt");
        try (Reader r = Files.exists(own) ? Files.newBufferedReader(own, StandardCharsets.UTF_8)
                : new InputStreamReader(mc.getResourceManager().open(ResourceLocation.fromNamespaceAndPath(ChakraJutsuMod.MODID, "easter/sky_tune.txt")),
                StandardCharsets.UTF_8)) {
            parse(new BufferedReader(r));
        } catch (IOException | RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Sky tune: cannot read notes", e);
        }
    }

    private static void parse(BufferedReader in) throws IOException {
        int last = 0;
        for (String line; (line = in.readLine()) != null; ) {
            int hash = line.indexOf('#');
            String s = (hash >= 0 ? line.substring(0, hash) : line).trim();
            if (s.isEmpty()) continue;
            String[] w = s.split("\\s+");
            if (w[0].equalsIgnoreCase("length")) {
                length = Integer.parseInt(w[1]);
                continue;
            }
            if (w.length < 3) continue;
            NoteBlockInstrument inst = instrument(w[1]);
            if (inst == null) continue;
            int tick = Integer.parseInt(w[0]);
            Note n = new Note(tick, inst, Mth.clamp(Integer.parseInt(w[2]), 0, 24) - 12, w.length > 3 ? Mth.clamp(Float.parseFloat(w[3]), 0f, 1f) : 1f);
            notes.add(n);
            last = Math.max(last, tick);
        }
        if (length <= last) length = last + 8;
    }

    /** Инструменты нотных блоков в порядке Note Block Studio (0–15). */
    private static final String[] NBS_INSTRUMENTS = {"harp", "bass", "basedrum", "snare", "hat", "guitar", "flute", "bell", "chime", "xylophone",
            "iron_xylophone", "cow_bell", "didgeridoo", "bit", "banjo", "pling"};

    private static NoteBlockInstrument instrument(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (!java.util.Arrays.asList(NBS_INSTRUMENTS).contains(n)) return null; // головы мобов — не инструменты
        for (NoteBlockInstrument i : NoteBlockInstrument.values()) if (i.getSerializedName().equals(n)) return i;
        return null;
    }

    /** Файл Open Note Block Studio (.nbs): новый формат (версии 1–5) и старый классический. Ноты по тикам игры (20 в секунду). */
    private static final class Nbs {
        private final java.nio.ByteBuffer b;

        private Nbs(byte[] data) {
            b = java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        }

        private int u8() {
            return b.get() & 0xFF;
        }

        private String str() {
            int len = b.getInt();
            byte[] s = new byte[Math.max(0, len)];
            b.get(s);
            return new String(s, StandardCharsets.UTF_8);
        }

        static void read(byte[] data, List<Note> out) {
            Nbs r = new Nbs(data);
            java.nio.ByteBuffer b = r.b;
            int first = b.getShort() & 0xFFFF, version = 0;
            if (first == 0) { // новый формат
                version = r.u8();
                r.u8(); // число ванильных инструментов
                if (version >= 3) b.getShort(); // длина песни
            }
            int layers = b.getShort() & 0xFFFF;
            r.str(); r.str(); r.str(); r.str(); // название, автор, исходный автор, описание
            float tps = Math.max(0.01f, (b.getShort() & 0xFFFF) / 100f);
            r.u8(); r.u8(); r.u8(); // автосохранение, его период, размер такта
            b.getInt(); b.getInt(); b.getInt(); b.getInt(); b.getInt(); // минуты, клики, добавлено и убрано блоков
            r.str(); // импортированный файл
            if (version >= 4) {
                r.u8(); r.u8(); b.getShort(); // повтор: вкл, сколько раз, с какого тика
            }
            record Raw(int tick, int layer, int instrument, int key, int velocity, int fine) {}
            List<Raw> raw = new ArrayList<>();
            int tick = -1;
            for (int jump; (jump = b.getShort() & 0xFFFF) != 0; ) {
                tick += jump;
                int layer = -1;
                for (int step; (step = b.getShort() & 0xFFFF) != 0; ) {
                    layer += step;
                    int inst = r.u8(), key = r.u8(), velocity = 100, fine = 0;
                    if (version >= 4) {
                        velocity = r.u8();
                        r.u8(); // панорама
                        fine = b.getShort();
                    }
                    raw.add(new Raw(tick, layer, inst, key, velocity, fine));
                }
            }
            float[] volume = new float[Math.max(layers, 1)];
            java.util.Arrays.fill(volume, 1f);
            for (int i = 0; i < layers && b.remaining() > 4; i++) { // слои: громкость
                r.str();
                if (version >= 4) r.u8(); // замок
                volume[i] = r.u8() / 100f;
                if (version >= 2) r.u8(); // стерео
            }
            for (Raw n : raw) {
                if (n.instrument() >= NBS_INSTRUMENTS.length) continue; // свои звуки из Note Block Studio не поддерживаются
                NoteBlockInstrument inst = instrument(NBS_INSTRUMENTS[n.instrument()]);
                if (inst == null) continue;
                float vol = Mth.clamp(n.velocity() / 100f * (n.layer() < volume.length ? volume[n.layer()] : 1f), 0f, 1f);
                if (vol <= 0f) continue;
                out.add(new Note(Math.round(n.tick() * 20f / tps), inst, n.key() - 45 + n.fine() / 100f, vol));
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        notes = null;
        gain = 0f;
        at = 0;
    }

    private SkyTune() {}
}