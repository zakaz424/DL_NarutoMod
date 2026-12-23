package net.chakrajutsu.chakra;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Хождение по стене как смена «низа» (идея — как в модах на смену гравитации, код свой):
 * пока игрок стоит на стене, его «низ» — в стену. Позиция (ступни) лежит на поверхности стены,
 * хитбокс повёрнут — 1,8 блока от стены наружу, 0,6 × 0,6 поперёк; глаза — в 1,62 от стены.
 * Сторона стены на сервере — в CastState (с клиента приходит в MovementStatePayload), на клиенте —
 * в CLIENT (свой игрок — из ClientMovement, другие — из BodyStatePayload).
 * Сторона 4 (CEILING) — потолок: полная инверсия, ступни на потолке, голова вниз.
 */
public final class WallState {
    /** Прибавка бега на чакре к скорости (ставит сервер, Mobility) и ванильный спринт. */
    public static final net.minecraft.resources.ResourceLocation RUN_ID = net.chakrajutsu.ChakraJutsuMod.id("chakra_sprint");
    private static final net.minecraft.resources.ResourceLocation SPRINT = net.minecraft.resources.ResourceLocation.withDefaultNamespace("sprinting");
    private static final double SPRINT_BOOST = 0.3;

    /**
     * Скорость на стене и потолке (блоков в тик): та же, с какой этот игрок шёл бы или бежал по ровной земле, — со всеми прибавками и помехами.
     * Ванильный спринт на стене не держится, поэтому его прибавка считается сама.
     */
    public static double pace(net.minecraft.world.entity.LivingEntity e, boolean runs) {
        double speed = e.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        var attr = e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        boolean sprint = attr != null && attr.hasModifier(SPRINT);
        if (runs && !sprint) speed *= 1 + SPRINT_BOOST;
        if (!runs && sprint) speed /= 1 + SPRINT_BOOST;
        if (!runs && attr != null && attr.hasModifier(RUN_ID)) speed /= 1 + attr.getModifier(RUN_ID).amount();
        return Limbs.groundPace(speed);
    }

    public static final int CEILING = 4;
    public static final double EYE = 1.62, LENGTH = 1.8, HALF = 0.3;
    /**
     * Встал на стену с земли: ступни выше прежних на столько — тело ложится горизонтально на уровне прежних глаз,
     * камера по высоте почти не меняется, только поворачивается. Зацеп в воздухе — на уровне груди (AIR_RAISE).
     */
    public static final double RAISE = 1.5, AIR_RAISE = 0.9;
    /** На стене линия тела (глаза) не ближе этого к земле и не ближе CEIL_CLEAR к потолку. */
    public static final double GROUND_CLEAR = 1.4, CEIL_CLEAR = 1.0;
    /** Клиент: id игрока → сторона стены (Direction 2D). */
    public static final Map<Integer, Integer> CLIENT = new ConcurrentHashMap<>();

    /** Клиент: свой игрок стоит на воде. */
    public static boolean clientOnWater;

    /** Клиент: чакры и контроля своего игрока хватает, чтобы рыхлый снег его держал. */
    public static boolean clientOnSnow;

    /** Держит ли игрока рыхлый снег — на тех же условиях, что и вода. Клиент знает это только о себе. */
    public static boolean holdsSnow(Player p) {
        if (p.level() == null || p.isSpectator()) return false;
        if (p.level().isClientSide()) return clientOnSnow && p.isLocalPlayer();
        if (!p.hasData(ModAttachments.CAST) || !p.hasData(ModAttachments.CHAKRA)) return false;
        CastState st = p.getData(ModAttachments.CAST);
        // Держит только заряженная Змея (хозяин 23.12), она и платит (StanceEffects.surface). Старые клавиши — ноги, как было.
        boolean held = ServerConfig.legacyChargeKeys() ? st.legs >= Limbs.WATER_MIN : st.points[net.chakrajutsu.jutsu.HandSeal.SNAKE.ordinal()] > 0.5f;
        return held && Access.walksSurfaces(p.getData(ModAttachments.CHAKRA).control(), st.concentration);
    }

    /** Стоит на воде или лаве на чакре: на клиенте — свой игрок, на сервере — по его сообщению. */
    public static boolean onWater(Player p) {
        if (p.level().isClientSide()) return clientOnWater && p.isLocalPlayer();
        return p.hasData(ModAttachments.CAST) && p.getData(ModAttachments.CAST).waterWalking;
    }

    /**
     * Стоит на опоре, а не летит: на земле (в том числе на кунае в стене), на воде или лаве на чакре, на стене или потолке, держится за край.
     * Для игры стоящий на воде — «не на земле» и всё время падает, поэтому «в воздухе ли» спрашивают здесь, а не у onGround().
     */
    public static boolean stands(Entity e) {
        if (e.onGround() || side(e) >= 0) return true;
        if (!(e instanceof Player p) || e.level() == null) return false;
        if (onWater(p)) return true;
        if (!e.level().isClientSide()) return p.hasData(ModAttachments.CAST) && p.getData(ModAttachments.CAST).grabSide > 0;
        // Чужой игрок на воде: клиент знает только, что он не падает, а под самыми ступнями — вода.
        return !p.isLocalPlayer() && !p.isInWater() && Math.abs(p.getY() - p.yo) < 0.02
                && !p.level().getFluidState(net.minecraft.core.BlockPos.containing(p.getX(), p.getY() - 0.15, p.getZ())).isEmpty();
    }

    public static int side(Entity e) {
        if (!(e instanceof Player p) || e.level() == null) return -1;
        if (e.level().isClientSide()) return CLIENT.getOrDefault(e.getId(), -1);
        if (!p.hasData(ModAttachments.CAST)) return -1;
        return p.getData(ModAttachments.CAST).wallSide - 1;
    }

    /** Направление «вниз» для стоящего на поверхности: в стену или вверх, в потолок. */
    public static Direction into(int side) {
        return side == CEILING ? Direction.UP : Direction.from2DDataValue(side);
    }

    /** Нормаль стены (потолка) наружу. */
    public static Vec3 out(int side) {
        Direction d = into(side);
        return new Vec3(-d.getStepX(), -d.getStepY(), -d.getStepZ());
    }

    public static AABB box(Vec3 feet, int side) {
        if (side == CEILING) return new AABB(feet.x - HALF, feet.y - LENGTH, feet.z - HALF, feet.x + HALF, feet.y, feet.z + HALF);
        Vec3 n = out(side);
        double x0 = feet.x, x1 = feet.x + n.x * LENGTH, z0 = feet.z, z1 = feet.z + n.z * LENGTH;
        if (n.x == 0) { x0 = feet.x - HALF; x1 = feet.x + HALF; }
        if (n.z == 0) { z0 = feet.z - HALF; z1 = feet.z + HALF; }
        return new AABB(Math.min(x0, x1), feet.y - HALF, Math.min(z0, z1), Math.max(x0, x1), feet.y + HALF, Math.max(z0, z1));
    }

    /** Сдвиг, заданный для стоящего на полу (y — вверх от ступней), — для стоящего на этой стене или потолке: y — от неё. */
    public static Vec3 turn(Vec3 v, int side) {
        if (side < 0) return v;
        return new Vec3(WallFrame.turn(WallFrame.up(-1), WallFrame.up(side), new org.joml.Vector3f(1, 0, 0)).transform(v.toVector3f()));
    }

    /** Куда повёрнут корпус (градусы), если мысленно поставить игрока на пол: вместе с turn даёт место у его тела на любой опоре. */
    public static float bodyYaw(Player p) {
        int side = side(p);
        if (side < 0) return p.yBodyRot;
        var look = WallFrame.turn(WallFrame.up(-1), WallFrame.up(side), new org.joml.Vector3f(1, 0, 0)).conjugate().transform(p.getLookAngle().toVector3f());
        return (float) Math.toDegrees(Math.atan2(-look.x, look.z));
    }

    public static Vec3 eye(Vec3 feet, int side) {
        return feet.add(out(side).scale(EYE));
    }

    /** Встал на стену: ступни переносятся на поверхность стены (центр был в 0,3 от неё). */
    public static Vec3 onWall(Vec3 pos, int side) {
        return onWall(pos, side, RAISE);
    }

    public static Vec3 onWall(Vec3 pos, int side, double raise) {
        return pos.add(out(side).scale(-HALF)).add(0, raise, 0);
    }

    /** Пространство под телом на стене до GROUND_CLEAR (от линии тела); чуть отодвинуто от самой стены. */
    public static AABB below(Vec3 feet, int side) {
        AABB b = box(feet, side).move(out(side).scale(0.01)).deflate(0.001);
        return new AABB(b.minX, feet.y - GROUND_CLEAR, b.minZ, b.maxX, b.minY, b.maxZ);
    }

    /** Тело на стене с запасом до земли и потолка (для входа и зацепа). */
    public static AABB clearance(Vec3 feet, int side) {
        AABB b = box(feet, side).move(out(side).scale(0.01)).deflate(0.001);
        return new AABB(b.minX, feet.y - GROUND_CLEAR, b.minZ, b.maxX, feet.y + CEIL_CLEAR, b.maxZ);
    }

    /** Сошёл со стены: обратно в обычную стойку у стены (чуть ниже, чтобы не задеть потолок). */
    public static Vec3 offWall(Vec3 pos, int side) {
        return pos.add(out(side).scale(HALF)).add(0, -0.3, 0);
    }

    /** На столько от края ступни встают на новой грани; насколько далеко за край можно зайти. */
    private static final double INSET = 0.1, PAST = 0.9;

    /**
     * Дошёл до края грани и идёт дальше: точка ступней на следующей грани или null, если её там нет.
     * from, to — стороны (−1 — верх блока, обычная стойка).
     */
    public static Vec3 over(Entity e, Vec3 feet, int from, int to) {
        Direction in = from < 0 ? Direction.DOWN : into(from), next = to < 0 ? Direction.DOWN : into(to);
        if (in.getAxis() == next.getAxis()) return null;
        // Чуть вглубь блока и обратно через край: луч упирается в новую грань.
        Vec3 deep = feet.add(in.getStepX() * INSET, in.getStepY() * INSET, in.getStepZ() * INSET);
        Vec3 back = new Vec3(next.getStepX(), next.getStepY(), next.getStepZ());
        var hit = e.level().clip(new net.minecraft.world.level.ClipContext(deep.subtract(back.scale(0.05)), deep.add(back.scale(PAST)),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || hit.isInside() || hit.getDirection() != next.getOpposite()) return null;
        return to == CEILING ? hit.getLocation().add(0, -0.001, 0) : hit.getLocation();
    }

    /**
     * Насколько клиент мог уйти за край дальше, чем уже знает сервер: шаг самого быстрого бега по стене с запасом. Не нашёл грань — сервер ставил
     * игрока не туда и отбрасывал назад, а тот снова бежал к краю: экран качало между двумя гранями.
     */
    private static final double AHEAD = 1.2;

    /**
     * То же для сервера: последний шаг клиента до него мог ещё не дойти — смотрит и дальше по ходу. inner — клиент не зашёл за край, а упёрся
     * в соседний блок: искать надо в другую сторону.
     */
    public static Vec3 overAhead(Entity e, Vec3 feet, int from, int to, boolean inner) {
        if (inner) {
            Vec3 at = inner(e, feet, from, to, PAST + AHEAD);
            return at != null && fits(e, at, to) ? at : null;
        }
        Direction next = to < 0 ? Direction.DOWN : into(to);
        for (double more = 0; more <= AHEAD; more += 0.05) {
            Vec3 at = over(e, feet.add(-next.getStepX() * more, -next.getStepY() * more, -next.getStepZ() * more), from, to);
            if (at != null && fits(e, at, to)) return at;
        }
        return null;
    }

    /** Внутренний угол: со стены — на стену соседнего блока, в которую упёрся; тело по высоте не сдвигается. */
    public static Vec3 inner(Entity e, Vec3 feet, int from, int to) {
        return inner(e, feet, from, to, PAST);
    }

    private static Vec3 inner(Entity e, Vec3 feet, int from, int to, double reach) {
        if (from < 0 || to < 0 || from == CEILING || to == CEILING) return null;
        Direction next = into(to);
        Vec3 start = feet.add(out(from).scale(HALF + 0.01));
        var hit = e.level().clip(new net.minecraft.world.level.ClipContext(start, start.add(next.getStepX() * reach, 0, next.getStepZ() * reach),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && !hit.isInside() && hit.getDirection() == next.getOpposite() ? hit.getLocation() : null;
    }

    /** Поместится ли тело на этой грани. */
    public static boolean fits(Entity e, Vec3 feet, int side) {
        if (side < 0) return e.level().noCollision(e, e.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(feet).deflate(0.01));
        if (side == CEILING) return e.level().noCollision(e, box(feet, side).deflate(0.01));
        return e.level().noCollision(e, box(feet, side).move(out(side).scale(0.01)).deflate(0.01)) && e.level().noCollision(e, below(feet, side));
    }

    /**
     * Перенос ступней при смене опоры (−1 — обычная стойка). Клиент и сервер вызывают его с одной и той же позицией,
     * поэтому приходят в одну точку и сервер не «отдёргивает» игрока.
     */
    /** Прыжок со стены или потолка — рывок по взгляду; взгляд в стену отражается наружу (ClientMovement, призрачный прицел). */
    public static Vec3 kickDir(int side, Vec3 look) {
        Vec3 out = out(side);
        double away = look.dot(out);
        return away < 0.3 ? look.add(out.scale(0.3 - away)) : look;
    }

    public static Vec3 transition(Entity e, Vec3 pos, int from, int to) {
        if (from == to) return pos;
        if (to == CEILING) {
            Vec3 base = from >= 0 ? pos.add(out(from).scale(HALF + 0.01)) : pos;
            double fallback = from >= 0 ? pos.y + HALF : pos.y + LENGTH;
            Vec3 start = from >= 0 ? base : base.add(0, 1.0, 0);
            var hit = e.level().clip(new net.minecraft.world.level.ClipContext(start, start.add(0, 3, 0),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e));
            double y = hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? hit.getLocation().y : fallback;
            return new Vec3(base.x, y - 0.001, base.z);
        }
        if (from == CEILING) {
            // Вниз головой → стоя: тело занимает то же место; на стену — ступни на её поверхность, под самый потолок.
            return to < 0 ? pos.add(0, -LENGTH, 0) : pos.add(out(to).scale(-HALF)).add(0, -HALF - 0.01, 0);
        }
        Vec3 upright = from >= 0 ? offWall(pos, from) : pos;
        return to >= 0 ? onWall(upright, to) : from >= 0 ? headroom(e, upright) : upright;
    }

    /** Сходит со стены под самым потолком: встаёт ниже, чтобы голова не оказалась в блоке. */
    private static Vec3 headroom(Entity e, Vec3 feet) {
        for (double down = 0; down <= 1.0; down += 0.1) {
            Vec3 at = feet.add(0, -down, 0);
            if (e.level().noCollision(e, e.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(at).deflate(0.01))) return at;
        }
        return feet;
    }

    private WallState() {}
}