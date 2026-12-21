package net.chakrajutsu.course;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.network.CoursePayloads;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Бег по трассе на сервере. Встал в ворота старта — таймер на нуле; вышел из них — пошёл. Отметки — в любом порядке, все до финиша;
 * сорвался — клавиша «Заново» (CoursePayloads.Retry) ставит к последней пройденной отметке (время идёт) или на старт (таймер на нуль).
 * Вернулся в ворота старта — бег начнётся заново. Ловкость на трассе растёт чуть быстрее обычного (Mobility, TRAIN) и даётся за финиш.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class CourseRuns {
    /** Множитель учёбы ловкости от прыжков и рывков на трассе; ловкость за отметку и за финиш. */
    public static final float TRAIN = 1.5f, CHECKPOINT_AGILITY = 0.001f, FINISH_AGILITY = 0.004f;
    /** Дальше стольких блоков от всех ворот — бег отменён. */
    private static final double LEAVE = 160;

    private static final class Run {
        final UUID course;
        long started = -1;
        final Set<BlockPos> passed = new HashSet<>();
        Gate last;

        Run(UUID course) {
            this.course = course;
        }
    }

    private static final Map<UUID, Run> RUNS = new HashMap<>();

    /** Бежит по трассе (таймер идёт). */
    public static boolean running(Player p) {
        Run r = RUNS.get(p.getUUID());
        return r != null && r.started >= 0;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) tick(p);
    }

    public static void tick(ServerPlayer p) {
        Run run = RUNS.get(p.getUUID());
        if (p.isSpectator() || !p.isAlive()) {
            if (run != null) cancel(p);
            return;
        }
        CourseData data = CourseData.get(p.server);
        AABB box = p.getBoundingBox();
        long now = p.level().getGameTime();
        if (run != null) {
            Course c = data.get(run.course);
            if (c == null || !c.ready() || !c.dimension.equals(p.level().dimension()) || far(c, p.position())) {
                cancel(p);
                return;
            }
            // Круговая трасса: финиш в воротах старта засчитывается раньше, чем старт обнулит таймер.
            if (run.started >= 0 && now - run.started > 20 && run.passed.size() >= c.checkpoints.size() && box.intersects(c.finish.zone())) {
                finish(p, c, run, now);
                return;
            }
            if (box.intersects(c.start.zone())) { // в воротах старта: таймер на нуле
                if (run.started >= 0) {
                    run.started = -1;
                    run.passed.clear();
                    run.last = null;
                    send(p, CoursePayloads.Run.ARMED, 0, 0, c, false);
                }
                return;
            }
            if (run.started < 0) {
                run.started = now;
                send(p, CoursePayloads.Run.STARTED, 0, 0, c, false);
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.6f, 1.4f);
                return;
            }
            for (Gate g : c.checkpoints) {
                if (run.passed.contains(g.pos()) || !box.intersects(g.zone())) continue;
                run.passed.add(g.pos());
                run.last = g;
                p.getData(ModAttachments.CHAKRA).trainAgility(CHECKPOINT_AGILITY);
                send(p, CoursePayloads.Run.CHECKPOINT, (int) (now - run.started), run.passed.size(), c, false);
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.6f, 1.2f);
            }
            if (box.intersects(c.finish.zone())) {
                if (run.passed.size() >= c.checkpoints.size()) finish(p, c, run, now);
                else if (now % 20 == 0) p.displayClientMessage(Component.translatable("msg.chakrajutsu.course.missed", c.checkpoints.size() - run.passed.size()), true);
            }
            return;
        }
        for (Course c : data.in(p.level().dimension())) {
            if (!box.intersects(c.start.zone())) continue;
            RUNS.put(p.getUUID(), new Run(c.id));
            send(p, CoursePayloads.Run.ARMED, 0, 0, c, false);
            return;
        }
    }

    private static boolean far(Course c, Vec3 at) {
        double most = LEAVE * LEAVE;
        if (c.start.pos().getCenter().distanceToSqr(at) < most || c.finish.pos().getCenter().distanceToSqr(at) < most) return false;
        for (Gate g : c.checkpoints) if (g.pos().getCenter().distanceToSqr(at) < most) return false;
        return true;
    }

    private static void finish(ServerPlayer p, Course c, Run run, long now) {
        int ticks = (int) (now - run.started);
        boolean record = c.submit(p.getUUID(), p.getGameProfile().getName(), ticks);
        CourseData.get(p.server).setDirty();
        RUNS.remove(p.getUUID());
        p.getData(ModAttachments.CHAKRA).trainAgility(FINISH_AGILITY);
        send(p, CoursePayloads.Run.FINISH, ticks, run.passed.size(), c, record);
        p.displayClientMessage(Component.translatable(record ? "msg.chakrajutsu.course.record" : "msg.chakrajutsu.course.finish", c.name, Course.time(ticks),
                Course.time(c.records.get(p.getUUID()).ticks())), false);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), record ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.7f, record ? 1.2f : 1.8f);
    }

    private static void send(ServerPlayer p, int state, int ticks, int passed, Course c, boolean record) {
        Course.Record best = c.records.get(p.getUUID());
        PacketDistributor.sendToPlayer(p, new CoursePayloads.Run(state, ticks, passed, c.checkpoints.size(), best == null ? -1 : best.ticks(), record, c.name));
    }

    public static void cancel(ServerPlayer p) {
        if (RUNS.remove(p.getUUID()) != null) PacketDistributor.sendToPlayer(p, new CoursePayloads.Run(CoursePayloads.Run.CANCEL, 0, 0, 0, -1, false, ""));
    }

    /** Куда поставит «Заново»: последняя пройденная отметка, иначе старт; null — не на трассе. */
    public static Gate retryGate(ServerPlayer p) {
        Run run = RUNS.get(p.getUUID());
        Course c = run == null ? null : CourseData.get(p.server).get(run.course);
        if (c == null || !c.ready()) return null;
        return run.last != null ? run.last : c.start;
    }

    /** Клавиша «Заново»: к последней пройденной отметке (время идёт) или на старт (таймер на нуль). */
    public static void retry(ServerPlayer p) {
        Run run = RUNS.get(p.getUUID());
        Gate to = retryGate(p);
        Course c = run == null ? null : CourseData.get(p.server).get(run.course);
        if (to == null || c == null || !(p.level() instanceof ServerLevel level)) return;
        if (run.last == null) {
            run.started = -1;
            run.passed.clear();
            send(p, CoursePayloads.Run.ARMED, 0, 0, c, false);
        }
        Vec3 at = to.spawn();
        p.teleportTo(level, at.x, at.y, at.z, to.yaw(), p.getXRot());
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        p.resetFallDistance();
        p.level().playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.4f, 1.6f);
    }

    // ------------------------------------------------------------------ блоки

    private static String base(LivingEntity who) {
        return who instanceof ServerPlayer sp && sp.clientInformation().language().startsWith("ru") ? "Трасса" : "Course";
    }

    static void placed(ServerLevel level, BlockPos pos, CourseBlock.Kind kind, Direction facing, LivingEntity placer) {
        CourseData data = CourseData.get(level.getServer());
        Gate gate = new Gate(pos, facing, Gate.WIDTH_DEFAULT, Gate.HEIGHT_DEFAULT);
        Course c;
        if (kind == CourseBlock.Kind.START) {
            c = data.add(new Course(UUID.randomUUID(), data.freeName(base(placer)), level.dimension(), gate));
            tell(placer, Component.translatable("msg.chakrajutsu.course.created", c.name));
        } else {
            UUID keyed = placer instanceof Player pl ? CourseKeyItem.bound(pl.getOffhandItem()) : null;
            c = keyed != null ? data.get(keyed) : null;
            if (c == null || !c.dimension.equals(level.dimension())) c = data.nearest(level.dimension(), pos, CourseData.LINK);
            if (c == null) {
                tell(placer, Component.translatable("msg.chakrajutsu.course.no_start"));
                return;
            }
            attach(c, gate, kind);
            data.setDirty();
            tell(placer, Component.translatable(kind == CourseBlock.Kind.FINISH ? "msg.chakrajutsu.course.finish_set" : "msg.chakrajutsu.course.checkpoint_set", c.name));
        }
        if (level.getBlockEntity(pos) instanceof CourseBlockEntity be) {
            be.course = c.id;
            be.setChanged();
        }
    }

    private static void attach(Course c, Gate gate, CourseBlock.Kind kind) {
        if (kind == CourseBlock.Kind.FINISH) c.finish = gate;
        else if (c.gateAt(gate.pos()) == null) c.checkpoints.add(gate);
    }

    static void removed(ServerLevel level, BlockPos pos, CourseBlock.Kind kind) {
        CourseData data = CourseData.get(level.getServer());
        Course c = data.owner(level.dimension(), pos);
        if (c == null) return;
        if (kind == CourseBlock.Kind.START && c.start != null && c.start.pos().equals(pos)) data.remove(c.id);
        else {
            c.remove(pos);
            data.setDirty();
        }
    }

    /** ПКМ ключом: по старту — ключ запоминает трассу; по финишу или отметке — блок переходит к ней. */
    static void key(ServerPlayer p, BlockPos pos, CourseBlock.Kind kind, ItemStack stack) {
        CourseData data = CourseData.get(p.server);
        Course owner = data.owner(p.level().dimension(), pos);
        if (kind == CourseBlock.Kind.START) {
            if (owner == null) return;
            CourseKeyItem.bind(stack, owner);
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.course.key_bound", owner.name), true);
            return;
        }
        Course to = data.get(CourseKeyItem.bound(stack));
        if (to == null || !to.dimension.equals(p.level().dimension()) || !p.isCreative() && !p.hasPermissions(2)) {
            open(p, pos, kind);
            return;
        }
        Gate gate = owner != null ? owner.gateAt(pos) : null;
        if (gate == null) gate = new Gate(pos, p.level().getBlockState(pos).getValue(CourseBlock.FACING), Gate.WIDTH_DEFAULT, Gate.HEIGHT_DEFAULT);
        if (owner != null) owner.remove(pos);
        attach(to, gate, kind);
        data.setDirty();
        if (p.level().getBlockEntity(pos) instanceof CourseBlockEntity be) {
            be.course = to.id;
            be.setChanged();
        }
        p.displayClientMessage(Component.translatable(kind == CourseBlock.Kind.FINISH ? "msg.chakrajutsu.course.finish_set" : "msg.chakrajutsu.course.checkpoint_set", to.name), true);
    }

    /** ПКМ по блоку: окно ворот — размер (в творческом) и рекорды. */
    static void open(ServerPlayer p, BlockPos pos, CourseBlock.Kind kind) {
        Course c = CourseData.get(p.server).owner(p.level().dimension(), pos);
        Gate g = c == null ? null : c.gateAt(pos);
        int w = g != null ? g.width() : Gate.WIDTH_DEFAULT, h = g != null ? g.height() : Gate.HEIGHT_DEFAULT;
        List<String> rows = new ArrayList<>();
        int best = -1;
        if (c != null) {
            for (var e : c.top(Course.TOP)) rows.add(e.getValue().name() + "\t" + e.getValue().ticks());
            Course.Record mine = c.records.get(p.getUUID());
            best = mine == null ? -1 : mine.ticks();
        }
        PacketDistributor.sendToPlayer(p, new CoursePayloads.Info(pos, kind.ordinal(), w, h, c == null ? "" : c.name, p.isCreative() && c != null, rows, best));
    }

    /** Окно прислало новый размер ворот и имя. Только в творческом и рядом с блоком. */
    public static void edit(ServerPlayer p, CoursePayloads.Edit m) {
        if (!p.isCreative() || p.distanceToSqr(m.pos().getCenter()) > 64) return;
        CourseData data = CourseData.get(p.server);
        Course c = data.owner(p.level().dimension(), m.pos());
        Gate g = c == null ? null : c.gateAt(m.pos());
        if (g == null) return;
        boolean start = g == c.start;
        Gate now = g.withSize(m.width(), m.height());
        c.replace(now);
        String name = m.name().strip();
        if (start &&!name.isEmpty() && (data.byName(name) == null || data.byName(name) == c)) c.name = name;
        data.setDirty();
        if (p.level().getBlockEntity(m.pos()) instanceof CourseBlockEntity be) be.resize(now.width(), now.height());
    }

    private static void tell(LivingEntity who, Component text) {
        if (who instanceof Player p) p.displayClientMessage(text, true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        RUNS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) cancel(p);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) cancel(p);
    }

    private CourseRuns() {}
}
