package net.chakrajutsu.course;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/** Все трассы сервера, хранятся в мире (chakrajutsu_courses). Отсюда же их будет создавать генерация мира. */
public final class CourseData extends SavedData {
    private static final String FILE = "chakrajutsu_courses";
    private static final SavedData.Factory<CourseData> FACTORY = new SavedData.Factory<>(CourseData::new, CourseData::load);
    /** Финиш и отметка без ключа достаются ближайшему старту не дальше стольких блоков. */
    public static final double LINK = 256;

    private final Map<UUID, Course> courses = new LinkedHashMap<>();

    public static CourseData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    private static CourseData load(CompoundTag tag, HolderLookup.Provider lookup) {
        CourseData out = new CourseData();
        for (Tag t : tag.getList("courses", Tag.TAG_COMPOUND)) {
            Course c = Course.load((CompoundTag) t);
            out.courses.put(c.id, c);
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (Course c : courses.values()) list.add(c.save());
        tag.put("courses", list);
        return tag;
    }

    public Collection<Course> all() {
        return courses.values();
    }

    public Course get(UUID id) {
        return id == null ? null : courses.get(id);
    }

    /** Новая трасса (блок старта или генерация мира). */
    public Course add(Course c) {
        courses.put(c.id, c);
        setDirty();
        return c;
    }

    public void remove(UUID id) {
        if (courses.remove(id) != null) setDirty();
    }

    /** Имя для новой трассы: «Трасса N» с первым свободным номером. */
    public String freeName(String base) {
        for (int n = 1; ; n++) {
            String name = base + " " + n;
            if (byName(name) == null) return name;
        }
    }

    public Course byName(String name) {
        for (Course c : courses.values()) if (c.name.equalsIgnoreCase(name)) return c;
        return null;
    }

    /** Ближайшая к pos трасса этого мира (по старту) не дальше range; null — нет. */
    public Course nearest(ResourceKey<Level> dim, BlockPos pos, double range) {
        Course best = null;
        double near = range * range;
        for (Course c : courses.values()) {
            if (!c.dimension.equals(dim) || c.start == null) continue;
            double d = c.start.pos().distSqr(pos);
            if (d <= near) {
                near = d;
                best = c;
            }
        }
        return best;
    }

    /** Трасса, к которой относятся ворота на этом блоке. */
    public Course owner(ResourceKey<Level> dim, BlockPos pos) {
        for (Course c : courses.values()) if (c.dimension.equals(dim) && c.gateAt(pos) != null) return c;
        return null;
    }

    public java.util.List<Course> in(ResourceKey<Level> dim) {
        java.util.List<Course> out = new ArrayList<>();
        for (Course c : courses.values()) if (c.dimension.equals(dim) && c.ready()) out.add(c);
        return out;
    }
}
