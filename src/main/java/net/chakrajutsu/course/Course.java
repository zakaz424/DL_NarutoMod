package net.chakrajutsu.course;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;

/**
 * Трасса — отдельная от блоков структура: id, имя, мир, ворота старта, отметки, финиш и рекорды игроков. Блоки только ссылаются на неё,
 * поэтому позже трассу сможет создать и генерация мира (данж вокруг неё): CourseData.add.
 */
public final class Course {
    /** Сколько строк в таблице рекордов. */
    public static final int TOP = 10;

    public final UUID id;
    public String name;
    public final ResourceKey<Level> dimension;
    public Gate start, finish;
    public final List<Gate> checkpoints = new ArrayList<>();
    /** Лучшее время каждого (тики) и имя, с каким он его поставил. */
    public final Map<UUID, Record> records = new LinkedHashMap<>();

    public record Record(String name, int ticks) {}

    public Course(UUID id, String name, ResourceKey<Level> dimension, Gate start) {
        this.id = id;
        this.name = name;
        this.dimension = dimension;
        this.start = start;
    }

    /** Трассу можно пройти: есть и старт, и финиш. */
    public boolean ready() {
        return start != null && finish != null;
    }

    /** Ворота на этом блоке (старт, финиш или отметка) или null. */
    public Gate gateAt(BlockPos pos) {
        if (start != null && start.pos().equals(pos)) return start;
        if (finish != null && finish.pos().equals(pos)) return finish;
        for (Gate g : checkpoints) if (g.pos().equals(pos)) return g;
        return null;
    }

    /** Заменить ворота на этом блоке (новый размер). */
    public void replace(Gate gate) {
        if (start != null && start.pos().equals(gate.pos())) start = gate;
        else if (finish != null && finish.pos().equals(gate.pos())) finish = gate;
        else for (int i = 0; i < checkpoints.size(); i++) if (checkpoints.get(i).pos().equals(gate.pos())) checkpoints.set(i, gate);
    }

    /** Убрать ворота с этого блока. */
    public void remove(BlockPos pos) {
        if (finish != null && finish.pos().equals(pos)) finish = null;
        checkpoints.removeIf(g -> g.pos().equals(pos));
    }

    /** Новое время: true — это рекорд игрока (и он записан). */
    public boolean submit(UUID who, String name, int ticks) {
        Record was = records.get(who);
        if (was != null && was.ticks() <= ticks) return false;
        records.put(who, new Record(name, ticks));
        return true;
    }

    /** Лучшие по времени. */
    public List<Map.Entry<UUID, Record>> top(int n) {
        List<Map.Entry<UUID, Record>> all = new ArrayList<>(records.entrySet());
        all.sort(Comparator.comparingInt(e -> e.getValue().ticks()));
        return all.subList(0, Math.min(n, all.size()));
    }

    /** Время как на табло: 1:05.35 (минуты, секунды, сотые). */
    public static String time(int ticks) {
        int ms = ticks * 50, min = ms / 60000, sec = ms / 1000 % 60, hund = ms / 10 % 100;
        return min > 0 ? String.format("%d:%02d.%02d", min, sec, hund) : String.format("%d.%02d", sec, hund);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("name", name);
        t.putString("dimension", dimension.location().toString());
        if (start != null) t.put("start", start.save());
        if (finish != null) t.put("finish", finish.save());
        ListTag cps = new ListTag();
        for (Gate g : checkpoints) cps.add(g.save());
        t.put("checkpoints", cps);
        ListTag recs = new ListTag();
        records.forEach((who, r) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("who", who);
            c.putString("name", r.name());
            c.putInt("ticks", r.ticks());
            recs.add(c);
        });
        t.put("records", recs);
        return t;
    }

    public static Course load(CompoundTag t) {
        ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("dimension")));
        Course c = new Course(t.getUUID("id"), t.getString("name"), dim, t.contains("start") ? Gate.load(t.getCompound("start")) : null);
        if (t.contains("finish")) c.finish = Gate.load(t.getCompound("finish"));
        for (Tag g : t.getList("checkpoints", Tag.TAG_COMPOUND)) c.checkpoints.add(Gate.load((CompoundTag) g));
        for (Tag r : t.getList("records", Tag.TAG_COMPOUND)) {
            CompoundTag rc = (CompoundTag) r;
            if (rc.hasUUID("who")) c.records.put(rc.getUUID("who"), new Record(rc.getString("name"), rc.getInt("ticks")));
        }
        return c;
    }
}
