package net.chakrajutsu.chakra;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Где у идущего по стене «низ». Ступни обходят каждую грань, но камера и тело держатся плоскости стены: выступ, ямка или ступенька в один блок
 * её не меняют, иначе на неровной скале экран крутило бы на 90° туда и обратно по несколько раз в секунду. Настоящий угол, грань глубже блока,
 * пол и потолок меняют сразу; застрял на боку выступа — тоже, через WAIT.
 */
public final class WallFrame {
    /** Глубина выступа (блоков), который ещё не новая стена; сколько тиков можно простоять на его боку. */
    private static final double BUMP = 1.1;
    private static final int WAIT = 14;

    /** Грань под ступнями и та, по которой стоит камера (−1 — пол). */
    private int side = -1, view = -1;
    private long since;
    /** Поворот с пола на грань под ступнями, пройденный по всем граням по очереди: «вперёд» на каждом ребре остаётся «вперёд». */
    private final Quaternionf path = new Quaternionf();

    public int side() {
        return side;
    }

    public int view() {
        return view;
    }

    public Quaternionf path() {
        return new Quaternionf(path);
    }

    /** На боку выступа: камера стоит по прежней плоскости. */
    public boolean held() {
        return side != view;
    }

    public static Vector3f up(int side) {
        return side < 0 ? new Vector3f(0, 1, 0) : WallState.out(side).toVector3f();
    }

    /** Кратчайший поворот, который приводит «верх» from в to; ровно назад — вокруг flip. */
    public static Quaternionf turn(Vector3f from, Vector3f to, Vector3f flip) {
        float angle = (float) Math.acos(Math.max(-1f, Math.min(1f, from.dot(to))));
        if (angle < 1.0E-3f) return new Quaternionf();
        Vector3f axis = angle > (float) Math.PI - 0.05f ? new Vector3f(flip) : from.cross(to, new Vector3f());
        // Ровно назад (стена ↔ противоположная стена в узком тоннеле, пол ↔ потолок): ось — flip без составляющей вдоль from;
        // если flip смотрит вдоль from или он NaN, берём любую перпендикулярную ось. Иначе поворот выходил NaN и вешал камеру.
        axis.sub(new Vector3f(from).mul(axis.dot(from)));
        if (!(axis.lengthSquared() > 1.0E-6f)) {
            axis = Math.abs(from.y) < 0.9f ? new Vector3f(0, 1, 0).cross(from) : new Vector3f(1, 0, 0).cross(from);
        }
        return new Quaternionf().rotationAxis(angle, axis.normalize());
    }

    /** Направление взгляда Minecraft по углам (градусы). */
    public static Vector3f look(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new Vector3f((float) (-Math.sin(y) * Math.cos(p)), (float) -Math.sin(p), (float) (Math.cos(y) * Math.cos(p)));
    }

    /** Ось кувырка пол ↔ потолок: куда смотрит по горизонтали (по одному yaw — не вырождается, даже когда смотрит отвесно вверх). */
    public static Vector3f flat(float yaw) {
        return look(yaw, 0f);
    }

    /**
     * Наклон взгляда (локальный, относительно тела) после перехода с грани from на to. Пол ↔ потолок — кувырок через бок вокруг
     * направления взгляда: «вперёд» остаётся впереди, а верх и низ меняются местами. Чтобы взгляд в мире остался прежним (смотрел на
     * потолок — и стоя на нём смотришь на него же), наклон зеркалится. На стену и с неё — как был.
     */
    public static float pitchAfter(int from, int to, float pitch) {
        boolean flip = from < 0 && to == WallState.CEILING || from == WallState.CEILING && to < 0;
        return flip ? -pitch : pitch;
    }

    /** Теперь под ступнями грань next; flip — куда он смотрит (ось кувырка пол ↔ потолок). Возвращает грань для камеры. */
    public int update(Entity e, int next, Vector3f flip) {
        long now = e.level().getGameTime();
        if (next != side) {
            path.premul(turn(up(side), up(next), flip)).normalize();
            side = next;
            since = now;
        }
        if (side != view && !(now - since < WAIT && bump(e, e.position(), side, view))) view = side;
        return view;
    }

    /** На полу поворота нет: остаток вокруг вертикали ушёл во взгляд. */
    public void upright() {
        path.identity();
    }

    /** Грань side — бок выступа, ямки или ступеньки не глубже блока на стене view. */
    public static boolean bump(Entity e, Vec3 feet, int side, int view) {
        if (side < 0 || view < 0) return false;
        Direction in = WallState.into(view), into = WallState.into(side);
        if (in.getAxis() == into.getAxis()) return false;
        Vec3 out = WallState.out(side), start = feet.add(out.scale(0.05)), deep = feet.add(out.scale(-0.1)), back = WallState.out(view);
        BlockHitResult floor = e.level().clip(new ClipContext(start, start.add(back.scale(-BUMP)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        if (floor.getType() != HitResult.Type.BLOCK || floor.isInside() || floor.getDirection() != in.getOpposite()) return false;
        double left = BUMP - floor.getLocation().distanceTo(start);
        for (double d = 0; d <= left; d += 0.05) {
            BlockPos pos = BlockPos.containing(deep.add(back.scale(d)));
            if (e.level().getBlockState(pos).getCollisionShape(e.level(), pos).isEmpty()) return true;
        }
        return false;
    }
}
