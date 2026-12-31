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
import net.chakrajutsu.chakra.Access;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.jutsu.KunaiSpots;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Прыжок на цель: персонаж сам рассчитывает прыжок, рывок или отскок в ритме на уступ,
 * стену (достаточно смотреть на неё — запрыгнет на верх) или перекладину, на которую смотрит, и приземляется точно сверху, тратя столько чакры, сколько нужно. Путь просчитывается заранее
 * по тикам и проверяется на столкновения. Рывком и отскоком так же попадает к воткнутому кунаю (KunaiMark); не долететь или не пройти — прыжок обычный. Без навыка приземляется мимо:
 * промах тает с ловкостью и контролем (Access.miss).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class AimJump {
    /** Ниже ног: на перекладину можно и спрыгнуть. Выше ног: с какой высоты блок считается уступом (прыжок, рывок). */
    private static final double DROP = 6, LEDGE_JUMP = 0.9, LEDGE_DASH = 1.4;
    /** Сколько блоков по горизонтали пролетает усиленный прыжок за тик; с какой скоростью бежит дальше, приземлившись на широкий уступ. */
    private static final double JUMP_SPEED = 0.45, CARRY = 0.6;
    /** Медленнее обычного прыжка с разбега не летит и новичок. */
    private static final double JUMP_SPEED_MIN = 0.3;

    /** Усиленный прыжок (Shift), рывок (Ctrl), отскок в ритме (ЛКМ), рывок в воздухе — только к воткнутому кунаю. */
    enum Kind { JUMP, DASH, HOP, KUNAI }

    /** Насколько мимо цели может смотреть прицел (градусы): тонкую перекладину трудно поймать точно. */
    private static final double[] AIM = {0, 1.5, 3};

    /** Куда прыгаем: верх блока (для подсветки), путь по тикам до точки для ступней, чакра, дальность и скорость, с которыми считали; кунай, если цель — он. */
    private record Plan(AABB top, List<Vec3> path, float chakra, double reach, double speed, ThrownKunai kunai) {
        Plan at(AABB top, ThrownKunai kunai) {
            return new Plan(top, path, chakra, reach, speed, kunai);
        }
    }

    private static Plan plan, shown;
    private static int step;
    private static Kind flying = Kind.JUMP;
    /** Приземлился на цель прыжком или рывком: столько тиков выбирает следующую (подсветка тусклее). Отскок в ритме — без паузы. */
    static final int REST = 10;
    private static int rest;
    private static boolean sprinting;
    private static Vec3 carry = Vec3.ZERO;

    static boolean active() {
        return plan != null;
    }

    /**
     * Прыжок Shift к призрачному прицелу (Змея) в полёте можно прервать рывком в воздухе или к кунаю (хозяин 24.12, 0.9.0.9): раньше управление
     * возвращалось только на земле. Рывок к цели, к кунаю и отскок по пути не прерываются.
     */
    static boolean interruptible() {
        return plan != null && flying == Kind.JUMP;
    }

    /** Рывок в воздухе забирает управление у прыжка к прицелу; true — путь был и снят. */
    static boolean yieldToDash() {
        return net.chakrajutsu.chakra.AirDashRule.yields(plan != null, flying == Kind.JUMP) && clear();
    }

    private static boolean clear() {
        plan = null;
        rest = 0;
        return true;
    }

    static void stop() {
        plan = null;
        rest = 0;
    }

    /** Куда на самом деле приведёт подсвеченный прыжок: ступни (у неопытного — с его промахом) или сам кунай. null — не подсвечен. */
    static Vec3 goal() {
        return shown == null ? null : goal;
    }

    private static Vec3 goal;
    /** Промах следующего прыжка на цель: куда и какая доля от наибольшего. Известен заранее, чтобы призрачный прицел не врал (JumpGhost). */
    private static double missAngle, missFar = 0.5;

    /** Цель сейчас подсвечена. */
    static boolean lit() {
        return shown != null;
    }

    /** Пауза после приземления на цель. */
    static boolean resting() {
        return rest > 0;
    }

    static boolean skilled() {
        return Access.aims(ClientState.agility, ClientState.control);
    }

    /** Промах неопытного: путь в точку рядом с целью. Туда не пролететь — ближе к цели, совсем никак — точно на неё. К кунаю — всегда точно. */
    private static Plan astray(LocalPlayer p, Plan found, Kind kind, float legs) {
        return astray(p, found, kind, legs, missAngle, missFar);
    }

    private static Plan astray(LocalPlayer p, Plan found, Kind kind, float legs, double angle, double far) {
        double most = Access.miss(ClientState.agility, ClientState.control);
        if (most < 0.05 || found.kunai != null) return found;
        Vec3 to = found.path.get(found.path.size() - 1);
        double off = most * far;
        for (double part = 1; part > 0.2; part /= 2) {
            Vec3 near = to.add(Math.cos(angle) * off * part, 0, Math.sin(angle) * off * part);
            Plan path = route(p, near, kind, legs, found.reach, high(kind, legs, found.reach), found.speed);
            if (path != null) return path.at(found.top, null);
        }
        return found;
    }

    /** Вверх рывок достаёт на такую долю своей длины; к воткнутому кунаю он тянет, и вверх — почти так же далеко, как вперёд. */
    private static final double CLIMB = 0.65, CLIMB_KUNAI = 0.95;

    /** На какую высоту можно запрыгнуть. */
    private static double high(Kind kind, float legs, double reach) {
        return kind != Kind.JUMP ? reach * CLIMB : Limbs.apex(Limbs.boostedJumpVelocity(legs, ClientMovement.nimble()));
    }

    /**
     * Прыжок, рывок или отскок длиной reach со скоростью speed (блоков в тик) на цель под прицелом. Возвращает нужную
     * чакру или −1, если цели нет или до неё не долететь.
     */
    /** Доля дальности прыжка и рывка к прицелу: без Птицы aimShort (конфиг), с полной Птицей — 1. */
    static double sight() {
        float bird = StanceMove.has(net.chakrajutsu.jutsu.HandSeal.BIRD) ? Math.min(1f, ClientState.pointFill[net.chakrajutsu.jutsu.HandSeal.BIRD.ordinal()]) : 0f;
        double lo = net.chakrajutsu.chakra.ServerConfig.aimShort();
        return lo + (1 - lo) * bird;
    }

    static float start(LocalPlayer p, Kind kind, float legs, double reach, double speed) {
        // Рывок на цель и к кунаю — от Тигра; прыжок Shift к призрачному прицелу — от Змеи (хозяин 23.12). Даль обоих растёт с Птицей (sight).
        if (kind == Kind.JUMP ? !StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.SNAKE) : !StanceMove.tiger()) return -1f;
        // Точная дуга — один раз, по нажатию; проверок не больше START_BUDGET (не дольше пары мс). Не нашлась — обычный прыжок или рывок.
        budget = START_BUDGET;
        Plan found;
        try {
            found = find(p, kind, legs, reach, speed);
            if (found != null) found = astray(p, found, kind, legs);
        } finally {
            budget = Integer.MAX_VALUE;
        }
        if (found == null) return -1f;
        missAngle = p.getRandom().nextDouble() * Math.PI * 2;
        missFar = Math.sqrt(p.getRandom().nextDouble());
        plan = found;
        step = 0;
        rest = 0;
        flying = kind;
        sprinting = p.isSprinting();
        carry = carry(p, found);
        p.setDeltaMovement(found.path.get(1).subtract(p.position()));
        if (kind == Kind.KUNAI) net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new net.chakrajutsu.network.MoveBoostPayload(net.chakrajutsu.network.MoveBoostPayload.KUNAI_FLIGHT, found.path.size()));
        return found.chakra;
    }

    /** Уступ широкий и клавиша движения зажата — с него бегут дальше, не теряя хода; на перекладине и у края останавливаются. */
    private static Vec3 carry(LocalPlayer p, Plan found) {
        Vec3 to = found.path.get(found.path.size() - 1), way = to.subtract(p.position()).multiply(1, 0, 1);
        if (way.lengthSqr() < 0.01 || ClientMovement.inputForward() <= 0) return Vec3.ZERO;
        way = way.normalize();
        for (double d = 1; d <= 2; d++) {
            if (shape(p, BlockPos.containing(to.x + way.x * d, to.y - 0.1, to.z + way.z * d)).isEmpty()) return Vec3.ZERO;
        }
        return way.scale(CARRY * ClientMovement.nimble());
    }

    /** Ведёт по пути: скорость следующего тика — ровно до следующей точки. Вызывается после движения. */
    static void tick(LocalPlayer p) {
        if (plan == null) return;
        step++;
        p.resetFallDistance();
        int last = plan.path.size() - 1;
        if (step >= last) {
            boolean down = step > last && p.onGround();
            p.setDeltaMovement(carry.x, down ? 0 : -0.1, carry.z);
            if (down || step > last + 2) {
                plan = null;
                if (down && flying != Kind.HOP) rest = REST;
                if (sprinting && ClientMovement.inputForward() > 0) p.setSprinting(true);
            }
            return;
        }
        // Сбили с пути (удар, поршень) — дальше обычный полёт.
        if (p.position().distanceToSqr(plan.path.get(step)) > 1.0) {
            plan = null;
            return;
        }
        p.setDeltaMovement(plan.path.get(step + 1).subtract(p.position()));
    }

    private static Plan find(LocalPlayer p, Kind kind, float legs, double reach, double speed) {
        if (!skilled() || kind != Kind.HOP && legs < Limbs.BOOST_MIN) return null;
        if (kind != Kind.JUMP) {
            Plan kunai = toKunai(p, kind, legs, reach, speed);
            if (kunai != null || kind == Kind.KUNAI) return kunai;
        }
        if (kind == Kind.JUMP || kind == Kind.DASH) reach *= sight(); // без Птицы — коротко, с полной — во всю даль
        double high = high(kind, legs, reach);
        Vec3 eye = p.getEyePosition();
        // Луч не длиннее досягаемости (сфера от чакры и ползунка, хозяин 24.12) и предела в настройках (48): дальше — сразу «нет».
        double ray = Math.min(ClientConfig.aimRange(), Math.max(reach * 1.15, kind == Kind.JUMP ? jumpFar(high, reach) : 0) + high + 2);
        List<BlockPos> tried = new ArrayList<>();
        for (double off : AIM) {
            for (int k = 0; k < (off == 0 ? 1 : 8); k++) {
                double a = k * Math.PI / 4;
                Vec3 look = Vec3.directionFromRotation((float) (p.getXRot() + off * Math.sin(a)), (float) (p.getYRot() + off * Math.cos(a)));
                BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(ray)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                if (hit.getType() != HitResult.Type.BLOCK) continue;
                Vec3 to = landing(p, hit, look, kind, high, tried);
                if (to == null) continue;
                Plan path = route(p, to, kind, legs, reach, high, speed);
                if (path != null) return path;
            }
        }
        return null;
    }

    /** Рывок к воткнутому кунаю под прицелом; остаток чакры в нём прибавляет и дальность, и немного скорости. */
    private static Plan toKunai(LocalPlayer p, Kind kind, float legs, double reach, double speed) {
        for (ThrownKunai k : KunaiMark.aimed(p, reach)) {
            double pull = KunaiMark.pull(k), far = reach * pull;
            for (Vec3 to : KunaiSpots.spots(p, k)) {
                Plan path = route(p, to, kind, legs, far, far * CLIMB_KUNAI, speed * Math.sqrt(pull), CLIMB_KUNAI);
                if (path != null) return path.at(new AABB(k.position(), k.position()).inflate(0.25, 0, 0.25).move(0, 0.12, 0), k);
            }
        }
        return null;
    }

    private static ThrownKunai near;

    /** Воткнутый кунай, к которому сейчас привёл бы рывок (Ctrl + прыжок или отпущенная в воздухе чакра), — для значка у прицела. */
    static ThrownKunai kunai() {
        if (plan != null) return null;
        ThrownKunai k = shown != null && shown.kunai != null ? shown.kunai : near;
        return k != null && k.isAlive() ? k : null;
    }

    /** Значок видно и до нажатия, стоит навести прицел: able — рывок доступен прямо сейчас. */
    static void look(LocalPlayer p, boolean able, float legs, double reach, double speed) {
        able &= StanceMove.tiger(); // на блок и к кунаю — от Тигра
        if (!able || plan != null) near = null;
        else if (p.tickCount % 2 == 0) {
            Plan found = findLimited(p, Kind.KUNAI, legs, reach, speed);
            if (found != null) found = real(p, found, Kind.KUNAI, legs);
            near = found == null ? null : found.kunai;
        }
    }

    /** К этому кунаю сейчас привёл бы рывок. */
    static boolean aimsAt(ThrownKunai kunai) {
        return shown != null && shown.kunai == kunai;
    }

    /** Где встать на блоке под прицелом: на его верх, если это уступ или перекладина и сверху есть место. Иначе null. */
    private static Vec3 landing(LocalPlayer p, BlockHitResult hit, Vec3 look, Kind kind, double high, List<BlockPos> tried) {
        BlockPos pos = hit.getBlockPos();
        Direction face = hit.getDirection();
        // Смотришь на стену — цель её верх, если он не выше, чем можно допрыгнуть.
        if (face.getAxis().isHorizontal()) {
            while (pos.getY() - p.getY() <= high && !shape(p, pos.above()).isEmpty()) pos = pos.above();
        }
        if (tried.contains(pos)) return null;
        tried.add(pos);
        VoxelShape s = shape(p, pos);
        if (s.isEmpty()) return null;
        double top = pos.getY() + s.max(Direction.Axis.Y), dy = top - p.getY();
        boolean raised = dy >= (kind == Kind.JUMP ? LEDGE_JUMP : LEDGE_DASH);
        // Отскок начинается в воздухе, и уступ бывает вровень с ногами: важно, что перед ним обрыв хотя бы в два блока.
        if (kind == Kind.HOP && face.getAxis().isHorizontal() && dy >= -3) {
            BlockPos front = pos.relative(face);
            raised |= shape(p, front).isEmpty() && shape(p, front.below()).isEmpty();
        }
        // Ниже ног: перекладина — всегда, обычный блок — если смотришь на него сверху (спрыгнуть или рвануть вниз).
        boolean lower = net.chakrajutsu.chakra.Reach.lower(dy, p.getXRot());
        if (!raised && (dy < -DROP || !lower && !bar(p, pos))) return null;
        Vec3 at = hit.getLocation().add(look.x * 0.3, 0, look.z * 0.3);
        double x = inside(at.x - pos.getX(), s.min(Direction.Axis.X), s.max(Direction.Axis.X)) + pos.getX();
        double z = inside(at.z - pos.getZ(), s.min(Direction.Axis.Z), s.max(Direction.Axis.Z)) + pos.getZ();
        Vec3 to = new Vec3(x, top, z);
        // От стены или потолка, которых коснулся, ЛКМ только отталкивает: наверх той же стены — Shift.
        Vec3 off = kind == Kind.HOP ? Rhythm.surface(p) : null;
        if (off != null && to.subtract(p.position()).dot(off) < (off.y < 0 ? -p.getBbHeight() : -0.3)) return null;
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
    private static Plan route(LocalPlayer p, Vec3 to, Kind kind, float legs, double reach, double high, double speed) {
        return route(p, to, kind, legs, reach, high, speed, CLIMB);
    }

    private static Plan route(LocalPlayer p, Vec3 to, Kind kind, float legs, double reach, double high, double speed, double climb) {
        boolean dash = kind != Kind.JUMP;
        Vec3 from = p.position();
        double dy = to.y - from.y, h = to.subtract(from).horizontalDistance();
        double far = Math.sqrt(h * h + Math.pow(Math.max(0, dy) / climb, 2));
        if (dy + 0.2 > high || dash && far > reach * 1.15) return null;
        // Подсветка (0.9.0.12, хозяин 24.12): только «высота × даль» — допрыгнуть ли вообще, без проверки дуги на препятствия.
        // Саму дугу ищут один раз — по нажатию (start).
        if (cheap) return dash || h <= jumpFar(high, reach) ? straight(p, from, to, dash, legs, reach, speed, far, high) : null;
        // Рывок и отскок летят по дуге со своей полной скоростью; не проходит (слишком резкий поворот) — чуть медленнее.
        for (double slow : dash ? new double[]{1, 1.4, 2} : new double[]{1}) {
            Plan path = arc(p, from, to, dash, legs, reach, high, speed / slow, climb);
            if (path != null) return path;
        }
        return null;
    }

    /** Как далеко вбок долетает прыжок к прицелу с самой высокой дугой (high над ногами): то же условие, что в arc. */
    private static double jumpFar(double high, double reach) {
        double g = Limbs.GRAVITY, time = 2 * Math.sqrt(2 * Math.max(0.2, high) / g);
        return Math.max(time * Math.max(JUMP_SPEED_MIN, JUMP_SPEED * ClientMovement.nimble()), reach);
    }

    /** Цель для подсветки без дуги: путь — две точки, верх блока и цена — как у найденной дуги. */
    private static Plan straight(LocalPlayer p, Vec3 from, Vec3 to, boolean dash, float legs, double reach, double speed, double far, double high) {
        float need = dash ? (float) (legs * Math.min(1, far / reach))
                : Math.max(Limbs.jumpLegs(Math.max(0, to.y - from.y) + 0.2 - Limbs.apex(Limbs.VANILLA_JUMP), ClientMovement.nimble()),
                        reach > 0 ? (float) (net.chakrajutsu.chakra.ServerConfig.jumpAimShare() * legs * Math.min(1, far / reach)) : 0f);
        return new Plan(top(p, to), List.of(from, to), Math.max(Limbs.BOOST_MIN, Math.min(need, legs)), reach, speed, null);
    }

    /** Подсветка — по видимому верху блока под ступнями цели (у забора он на полблока ниже того, на чём стоят). */
    private static AABB top(LocalPlayer p, Vec3 to) {
        BlockPos at = BlockPos.containing(to.x, to.y - 0.01, to.z);
        VoxelShape shape = shape(p, at);
        if (shape.isEmpty()) at = at.below();
        VoxelShape seen = p.level().getBlockState(at).getShape(p.level(), at);
        AABB box = seen.isEmpty() ? new AABB(to, to).inflate(0.3, 0, 0.3) : seen.bounds().move(at);
        return new AABB(box.minX, box.maxY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    /** Подсветка: дешёвая проверка вместо дуги. */
    private static boolean cheap;

    private static Plan arc(LocalPlayer p, Vec3 from, Vec3 to, boolean dash, float legs, double reach, double high, double speed, double climb) {
        double dy = to.y - from.y, h = to.subtract(from).horizontalDistance(), g = Limbs.GRAVITY;
        double far = Math.sqrt(h * h + Math.pow(Math.max(0, dy) / climb, 2));
        for (double apex = Math.max(dy, 0) + 0.2; apex <= high + 0.01; apex += 0.3) {
            double up = Math.sqrt(2 * apex / g), time = up + Math.sqrt(2 * (apex - dy) / g);
            // С такой высоты не долететь — выше. Прыжок к прицелу долетает и так далеко, как рывок Ctrl (reach), если она дана.
            if (!dash && h > Math.max(time * Math.max(JUMP_SPEED_MIN, JUMP_SPEED * ClientMovement.nimble()), reach)) continue;
            // Длина дуги — почти ломаная через верхнюю точку.
            double length = Math.hypot(h * up / time, apex) + Math.hypot(h * (1 - up / time), apex - dy);
            int n = (int) Math.ceil(dash ? Math.max(3, length / speed) : time);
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
                // Прыжок дешевле рывка той же длины: доля jumpAimShare (конфиг) от его цены, но не меньше, чем стоит сама высота.
                float need = dash ? (float) (legs * Math.min(1, far / reach))
                        : Math.max(Limbs.jumpLegs(apex - Limbs.apex(Limbs.VANILLA_JUMP), ClientMovement.nimble()),
                                reach > 0 ? (float) (net.chakrajutsu.chakra.ServerConfig.jumpAimShare() * legs * Math.min(1, far / reach)) : 0f);
                BlockPos at = BlockPos.containing(to.x, to.y - 0.01, to.z);
                VoxelShape shape = shape(p, at);
                if (shape.isEmpty()) shape = shape(p, at = at.below()); // забор выше своего блока
                // Подсветка — по видимому верху (у забора он на полблока ниже того, на чём стоят).
                VoxelShape seen = p.level().getBlockState(at).getShape(p.level(), at);
                AABB box = seen.isEmpty() ? new AABB(to, to).inflate(0.3, 0, 0.3) : seen.bounds().move(at);
                return new Plan(new AABB(box.minX, box.maxY, box.minZ, box.maxX, box.maxY, box.maxZ), path,
                        Math.max(Limbs.BOOST_MIN, Math.min(need, legs)), reach, speed, null);
            }
        }
        return null;
    }

    private static boolean free(LocalPlayer p, List<Vec3> path) {
        for (int i = 1; i < path.size(); i++) {
            if (--budget < 0) return false; // подсветка: проверок на тик не больше PREVIEW_BUDGET
            Vec3 move = path.get(i).subtract(path.get(i - 1));
            AABB box = body(p, path.get(i - 1)).move(0, 0.001, 0);
            if (Entity.collideBoundingBox(p, move, box, p.level(), List.of()).distanceToSqr(move) > 1.0E-4) return false;
        }
        return true;
    }

    /**
     * Сколько шагов пути проверить на столкновения за тик ради подсветки (0.9.0.10). Поиск перебирает до 17 лучей, высоты дуги и её виды,
     * и без цели под прицелом (блоки есть, пути нет) это доходило до сотен тысяч проверок за тик — игра подвисала (снимки потоков 24.12).
     * Сам прыжок по нажатию (start) ищет без предела, поэтому подсветка может только не показать дальнюю цель, а прыжок не меняется.
     */
    static final int PREVIEW_BUDGET = 3000, START_BUDGET = 20000;
    private static int budget = Integer.MAX_VALUE;
    /** Тот же игрок, взгляд, чакра и дальность, что в прошлый раз: подсветку не ищут заново, но не реже чем раз в REFRESH тиков. */
    private record Key(Kind kind, long x, long y, long z, int yaw, int pitch, int legs, int reach, int speed, int sight) {}
    private static Key lastKey;
    private static int sinceSearch;
    static final int REFRESH = 10;

    private static Key key(LocalPlayer p, Kind kind, float legs, double reach, double speed) {
        return new Key(kind, Math.round(p.getX() * 20), Math.round(p.getY() * 20), Math.round(p.getZ() * 20), Math.round(p.getYRot() * 2), Math.round(p.getXRot() * 2),
                Math.round(legs * 20), (int) Math.round(reach * 20), (int) Math.round(speed * 100), (int) Math.round(sight() * 20));
    }

    /** Поиск для подсветки: с пределом проверок. */
    private static Plan findLimited(LocalPlayer p, Kind kind, float legs, double reach, double speed) {
        budget = PREVIEW_BUDGET;
        cheap = true;
        try {
            return find(p, kind, legs, reach, speed);
        } finally {
            budget = Integer.MAX_VALUE;
            cheap = false;
        }
    }

    /**
     * Подсветка обещает только то, что сделает нажатие (хозяин 27.12, 0.9.1.7: у новичка светилась листва, до которой прыжок не долетал).
     * Дешёвый поиск нашёл первую цель, до которой хватает «высоты × дали»; для неё один раз ищется настоящая дуга, как в start, и тот же
     * промах (astray). Раньше неё дешёвая проверка отсеяла все цели, а у них и дуги нет, — значит, start выберет эту же. Дуги нет, проверок
     * не хватило (PREVIEW_BUDGET) или промах уводит с опоры — не светим. Светится место, где ступни правда встанут.
     */
    private static Plan real(LocalPlayer p, Plan cand, Kind kind, float legs) {
        if (kind == Kind.JUMP ? !StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.SNAKE) : !StanceMove.tiger()) return null; // как в start
        Vec3 to = cand.path.get(cand.path.size() - 1);
        boolean kunai = cand.kunai != null;
        budget = PREVIEW_BUDGET;
        try {
            Plan arc = route(p, to, kind, legs, cand.reach, kunai ? cand.reach * CLIMB_KUNAI : high(kind, legs, cand.reach), cand.speed, kunai ? CLIMB_KUNAI : CLIMB);
            if (arc == null || budget < 0) return null;
            if (kunai) return arc.at(cand.top, cand.kunai);
            Plan aimed = arc.at(cand.top, null);
            // 0.9.1.8 (хозяин 27.12: «чтоб не показывало, куда можешь прыгнуть, если есть шанс промахнуться»): худшие промахи — полный
            // Access.miss в 8 сторон — все должны встать туда же (тот же блок или соседний на той же высоте, не дальше блока). Иначе метки нет.
            if (Access.miss(ClientState.agility, ClientState.control) >= 0.05) {
                for (int i = 0; i < SURE_SIDES; i++) {
                    Plan went = astray(p, aimed, kind, legs, Math.PI * 2 * i / SURE_SIDES, 1.0);
                    if (budget < 0 || !same(p, went.path.get(went.path.size() - 1), to)) return null;
                }
            }
            if (p.level().noCollision(p, body(p, to).move(0, -0.1, 0))) return null; // под ступнями пусто — упадёт мимо
            return aimed.at(top(p, to), null);
        } finally {
            budget = Integer.MAX_VALUE;
        }
    }

    /** Сколько худших промахов проверяет подсветка. */
    static final int SURE_SIDES = 8;

    /** Промах кончится там же: не дальше блока по горизонтали, на той же высоте и с опорой под ступнями. */
    static boolean same(LocalPlayer p, Vec3 land, Vec3 mark) {
        double dx = land.x - mark.x, dz = land.z - mark.z;
        return dx * dx + dz * dz <= 1.0 + 1e-6 && Math.abs(land.y - mark.y) < 0.5 && !p.level().noCollision(p, body(p, land).move(0, -0.1, 0));
    }

    /** Цель подсвечена, пока зажат Shift или Ctrl на земле и чакры хватает, в окне ритма и в самом полёте. */
    static void preview(LocalPlayer p, boolean ready, Kind kind, float legs, double reach, double speed) {
        if (rest > 0) rest--;
        if (plan != null) shown = plan;
        else if (!ready) {
            shown = null;
            lastKey = null;
        } else {
            Key key = key(p, kind, legs, reach, speed);
            if (key.equals(lastKey) && ++sinceSearch < REFRESH) return; // ничего не сдвинулось — прошлый ответ в силе
            lastKey = key;
            sinceSearch = 0;
            Plan cand = findLimited(p, kind, legs, reach, speed);
            shown = cand == null ? null : real(p, cand, kind, legs);
            if (shown != null) {
                // Рывок к кунаю — прицел на самом кунае; иначе — там, где прыжок правда кончится (с промахом неопытного).
                goal = shown.kunai != null ? KunaiSpots.center(shown.kunai) : shown.path.get(shown.path.size() - 1);
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || shown == null || mc.player == null || mc.options.hideGui) return;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        // Чем менее точен прыжок, тем бледнее цель.
        float bright = (rest > 0 ? 0.35f : 1f) * (0.4f + 0.6f * Access.precision(ClientState.agility, ClientState.control));
        var buffers = mc.renderBuffers().bufferSource();
        // Светящаяся кромка: полоска по верху блока, видна и сбоку, и снизу.
        AABB rim = shown.top.inflate(0.01, 0, 0.01).setMinY(shown.top.minY - 0.12).setMaxY(shown.top.maxY + 0.015);
        AABB shade = rim.inflate(0.03, 0.03, 0.03);
        // В Бьякугане цель прыжка и рывка цветная (автор 31.12): метим в трафарете только эту отрисовку, обычные рамки (lines) остаются серыми.
        ByakuganMask.beginOwn();
        LevelRenderer.addChainedFilledBoxVertices(ps, buffers.getBuffer(CourseGateRenderer.SEE_BOX), shade.minX, shade.minY, shade.minZ,
                shade.maxX, shade.maxY, shade.maxZ, 0.02f, 0.05f, 0.1f, 0.3f * bright);
        buffers.endBatch(CourseGateRenderer.SEE_BOX);
        LevelRenderer.addChainedFilledBoxVertices(ps, buffers.getBuffer(CourseGateRenderer.SEE_BOX), rim.minX, rim.minY, rim.minZ,
                rim.maxX, rim.maxY, rim.maxZ, 0.25f, 0.66f, 1f, 0.45f * bright);
        buffers.endBatch(CourseGateRenderer.SEE_BOX);
        LevelRenderer.renderLineBox(ps, buffers.getBuffer(RenderType.lines()), rim, 0.8f, 0.95f, 1f, 0.9f * bright);
        buffers.endBatch(RenderType.lines());
        ByakuganMask.end();
        ps.popPose();
    }

    private AimJump() {}
}