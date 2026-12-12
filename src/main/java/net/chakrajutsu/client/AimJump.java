package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.Rank;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Прыжок на цель: с ловкостью и контролем от чуунина персонаж сам рассчитывает прыжок или рывок на уступ или перекладину,
 * на которую смотрит, и приземляется точно сверху, тратя столько чакры, сколько нужно. Путь просчитывается заранее
 * по тикам и проверяется на столкновения; не долететь или не пройти — прыжок обычный.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class AimJump {
    /** Ниже ног: на перекладину можно и спрыгнуть. Выше ног: с какой высоты блок считается уступом (прыжок, рывок). */
    private static final double DROP = 6, LEDGE_JUMP = 0.9, LEDGE_DASH = 1.4;
    /** Сколько блоков по горизонтали пролетает усиленный прыжок за тик, скорость рывка не выше. */
    private static final double JUMP_SPEED = 0.45, DASH_SPEED = 2.2;
    /** Насколько мимо цели может смотреть прицел (градусы): тонкую перекладину трудно поймать точно. */
    private static final double[] AIM = {0, 1.5, 3};

    /** Куда прыгаем: точка для ступней, верх блока (для подсветки), путь по тикам, чакра. */
    private record Plan(AABB top, List<Vec3> path, float chakra) {}

    private static Plan plan, shown;
    private static int step;

    static boolean active() {
        return plan != null;
    }

    /** Сколько тиков до приземления (0 — не летит). */
    static int left() {
        return plan == null ? 0 : Math.max(0, plan.path.size() - 1 - step);
    }

    static void stop() {
        plan = null;
    }

    static boolean skilled() {
        return Rank.forAgility(ClientState.agility).ordinal() >= Rank.CHUNIN.ordinal()
                && Rank.forControl(ClientState.control).ordinal() >= Rank.CHUNIN.ordinal();
    }

    /**
     * Прыжок (dash = false) или рывок длиной reach на цель под прицелом. Возвращает потраченную чакру
     * или −1, если цели нет или до неё не долететь.
     */
    static float start(LocalPlayer p, boolean dash, float legs, double reach) {
        Plan found = find(p, dash, legs, reach);
        if (found == null) return -1f;
        plan = found;
        step = 0;
        p.setDeltaMovement(found.path.get(1).subtract(p.position()));
        return found.chakra;
    }

    /** Ведёт по пути: скорость следующего тика — ровно до следующей точки. Вызывается после движения. */
    static void tick(LocalPlayer p) {
        if (plan == null) return;
        step++;
        p.resetFallDistance();
        int last = plan.path.size() - 1;
        if (step >= last) {
            p.setDeltaMovement(0, -0.1, 0);
            if (p.onGround() || step > last + 2) plan = null;
            return;
        }
        // Сбили с пути (удар, поршень) — дальше обычный полёт.
        if (p.position().distanceToSqr(plan.path.get(step)) > 1.0) {
            plan = null;
            return;
        }
        p.setDeltaMovement(plan.path.get(step + 1).subtract(p.position()));
    }

    private static Plan find(LocalPlayer p, boolean dash, float legs, double reach) {
        if (!skilled() || legs < Limbs.BOOST_MIN) return null;
        double high = dash ? reach * 0.65 : Limbs.apex(Limbs.boostedJumpVelocity(legs));
        Vec3 eye = p.getEyePosition();
        List<BlockPos> tried = new ArrayList<>();
        for (double off : AIM) {
            for (int k = 0; k < (off == 0 ? 1 : 8); k++) {
                double a = k * Math.PI / 4;
                Vec3 look = Vec3.directionFromRotation((float) (p.getXRot() + off * Math.sin(a)), (float) (p.getYRot() + off * Math.cos(a)));
                BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(24)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                if (hit.getType() != HitResult.Type.BLOCK) continue;
                Vec3 to = landing(p, hit, look, dash, tried);
                if (to == null) continue;
                Plan path = route(p, to, dash, legs, reach, high);
                if (path != null) return path;
            }
        }
        return null;
    }

    /** Где встать на блоке под прицелом: на его верх, если это уступ или перекладина и сверху есть место. Иначе null. */
    private static Vec3 landing(LocalPlayer p, BlockHitResult hit, Vec3 look, boolean dash, List<BlockPos> tried) {
        BlockPos pos = hit.getBlockPos();
        // Прицел чуть ниже края: верх может быть у блока выше.
        BlockPos above = pos.above();
        if (hit.getDirection() != Direction.UP && !shape(p, above).isEmpty() && shape(p, above).max(Direction.Axis.Y) + above.getY() - hit.getLocation().y <= 1.25) pos = above;
        if (tried.contains(pos)) return null;
        tried.add(pos);
        VoxelShape s = shape(p, pos);
        if (s.isEmpty()) return null;
        double top = pos.getY() + s.max(Direction.Axis.Y), dy = top - p.getY();
        boolean raised = dy >= (dash ? LEDGE_DASH : LEDGE_JUMP);
        if (!raised && (dy < -DROP || !bar(p, pos))) return null;
        Vec3 at = hit.getLocation().add(look.x * 0.3, 0, look.z * 0.3);
        double x = inside(at.x - pos.getX(), s.min(Direction.Axis.X), s.max(Direction.Axis.X)) + pos.getX();
        double z = inside(at.z - pos.getZ(), s.min(Direction.Axis.Z), s.max(Direction.Axis.Z)) + pos.getZ();
        Vec3 to = new Vec3(x, top, z);
        return p.level().noCollision(p, body(p, to).move(0, 0.01, 0)) ? to : null;
    }

    /** Не у самого края; узкая опора — посередине. */
    private static double inside(double v, double min, double max) {
        return max - min < 0.6 ? (min + max) / 2 : Mth.clamp(v, min + 0.3, max - 0.3);
    }

    /** Перекладина: с двух противоположных сторон пусто. */
    private static boolean bar(LocalPlayer p, BlockPos pos) {
        return shape(p, pos.north()).isEmpty() && shape(p, pos.south()).isEmpty() || shape(p, pos.east()).isEmpty() && shape(p, pos.west()).isEmpty();
    }

    private static VoxelShape shape(LocalPlayer p, BlockPos pos) {
        return p.level().getBlockState(pos).getCollisionShape(p.level(), pos);
    }

    private static AABB body(LocalPlayer p, Vec3 feet) {
        return p.getDimensions(Pose.STANDING).makeBoundingBox(feet);
    }

    /** Самая низкая дуга, которая проходит без столкновений: прямо, с набором высоты вначале или сперва вверх, потом на край. */
    private static Plan route(LocalPlayer p, Vec3 to, boolean dash, float legs, double reach, double high) {
        Vec3 from = p.position();
        double dy = to.y - from.y, h = to.subtract(from).horizontalDistance();
        double far = Math.sqrt(h * h + Math.pow(Math.max(0, dy) / 0.65, 2));
        if (dy + 0.2 > high || dash && far > reach * 1.15) return null;
        double g = dash ? 0.2 : Limbs.GRAVITY;
        for (double apex = Math.max(dy, 0) + 0.2; apex <= high + 0.01; apex += 0.3) {
            double up = Math.sqrt(2 * apex / g), time = up + Math.sqrt(2 * (apex - dy) / g);
            if (!dash && h > time * JUMP_SPEED) continue; // с такой высоты не долететь — выше
            int n = (int) Math.ceil(Math.max(time, dash ? h / DASH_SPEED : 0));
            // Когда ступни выше цели: раньше над краем оказаться нельзя.
            double over = dy <= 0 ? 0 : (up - Math.sqrt(2 * (apex - dy) / g)) / time;
            for (int kind = 0; kind < 3; kind++) {
                List<Vec3> path = new ArrayList<>(n + 1);
                for (int i = 0; i <= n; i++) {
                    double u = i / (double) n, t = u * time;
                    double s = kind == 0 ? u : kind == 1 ? u * u : Math.max(0, (u - over) / (1 - over));
                    double y = i == n ? to.y : from.y + g * up * t - g * t * t / 2;
                    path.add(new Vec3(Mth.lerp(s, from.x, to.x), y, Mth.lerp(s, from.z, to.z)));
                }
                if (!free(p, path)) continue;
                float need = dash ? (float) (legs * Math.min(1, far / reach))
                        : (float) (Limbs.BOOST_MIN + (apex - Limbs.apex(Limbs.VANILLA_JUMP) - Limbs.JUMP_EXTRA_MIN)
                        / (Limbs.JUMP_EXTRA_FULL - Limbs.JUMP_EXTRA_MIN) * (Limbs.BASE_CAP - Limbs.BOOST_MIN));
                BlockPos at = BlockPos.containing(to.x, to.y - 0.01, to.z);
                VoxelShape shape = shape(p, at);
                if (shape.isEmpty()) shape = shape(p, at = at.below()); // забор выше своего блока
                // Подсветка — по видимому верху (у забора он на полблока ниже того, на чём стоят).
                VoxelShape seen = p.level().getBlockState(at).getShape(p.level(), at);
                AABB box = seen.isEmpty() ? new AABB(to, to).inflate(0.3, 0, 0.3) : seen.bounds().move(at);
                return new Plan(new AABB(box.minX, box.maxY, box.minZ, box.maxX, box.maxY, box.maxZ), path, Mth.clamp(need, Limbs.BOOST_MIN, legs));
            }
        }
        return null;
    }

    private static boolean free(LocalPlayer p, List<Vec3> path) {
        for (int i = 1; i < path.size(); i++) {
            Vec3 move = path.get(i).subtract(path.get(i - 1));
            AABB box = body(p, path.get(i - 1)).move(0, 0.001, 0);
            if (Entity.collideBoundingBox(p, move, box, p.level(), List.of()).distanceToSqr(move) > 1.0E-4) return false;
        }
        return true;
    }

    /** Цель подсвечена, пока зажат Shift или Ctrl на земле и чакры хватает, и в самом полёте. */
    static void preview(LocalPlayer p, boolean ready, boolean dash, float legs, double reach) {
        if (plan != null) shown = plan;
        else if (!ready) shown = null;
        else if (p.tickCount % 2 == 0) shown = find(p, dash, legs, reach);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || shown == null || mc.player == null || mc.options.hideGui) return;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        var buffers = mc.renderBuffers().bufferSource();
        // Светящаяся кромка: полоска по верху блока, видна и сбоку, и снизу.
        AABB rim = shown.top.inflate(0.01, 0, 0.01).setMinY(shown.top.minY - 0.12).setMaxY(shown.top.maxY + 0.015);
        LevelRenderer.addChainedFilledBoxVertices(ps, buffers.getBuffer(RenderType.debugFilledBox()), rim.minX, rim.minY, rim.minZ,
                rim.maxX, rim.maxY, rim.maxZ, 0.35f, 0.75f, 1f, 0.4f);
        buffers.endBatch(RenderType.debugFilledBox());
        LevelRenderer.renderLineBox(ps, buffers.getBuffer(RenderType.lines()), rim, 0.8f, 0.95f, 1f, 0.9f);
        buffers.endBatch(RenderType.lines());
        ps.popPose();
    }

    private AimJump() {}
}