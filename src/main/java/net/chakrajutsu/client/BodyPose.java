package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.WallFrame;
import net.chakrajutsu.chakra.WallState;
import net.chakrajutsu.network.BodyStatePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Положение тела: хождение по стене и бег ниндзя.
 * <ul>
 *   <li>Стена: персонаж разворачивается горизонтально, ногами на стену. Модель поворачивается на 90° вокруг
 *       оси вдоль стены (ступни касаются стены), камера — вместе с ним: стена становится «полом», мышь водит
 *       взгляд относительно новой ориентации. Переход ~0,25 с. Хитбокс остаётся вертикальным.</li>
 *   <li>Потолок: то же, но поворот на 180° — полная инверсия, пол становится небом.</li>
 *   <li>Бег ниндзя: при спринте с чакрой в ногах корпус наклонён вперёд, руки отведены назад (руки рисует
 *       HandAnimation). Переход ~0,15 с. Печати и стена главнее бега.</li>
 * </ul>
 * Ориентация — кватернион F(t): кратчайший поворот от прежнего «верха» тела к нормали новой опоры (пол, стена, потолок,
 * соседняя грань блока). С пола на стену он переводит направление «в стену» в мировой верх, с верха стены на блок — обратно. Взгляд игрока хранится в локальных
 * углах (до поворота), мировые yRot/xRot выставляются из F · локальное направление — по ним работают
 * прицел, удары и техники. Сошёл с опоры — мировые углы сразу равны локальным (settle): камера доворачивается
 * ровно на угол опоры, а шаг и поправки сервера в переходе уже смотрят туда, куда она придёт.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class BodyPose {
    private static final float WALL_TIME = 0.25f, RUN_TIME = 0.15f, SIT_TIME = 0.45f;

    /** Время переворота на стену: у своего игрока — по ползунку «Скорость переворота камеры» (100% = WALL_TIME), у чужих — как есть. */
    static float wallTime(net.minecraft.world.entity.Entity e) {
        return e == net.minecraft.client.Minecraft.getInstance().player ? WALL_TIME * 100f / ClientConfig.flipSpeed() : WALL_TIME;
    }
    /** Лотос: насколько ниже таз (модель) и глаза (камера), в блоках. */
    static final float SIT_DROP = 0.59f;
    private static final float LEAN = (float) Math.toRadians(25);

    /**
     * Плавные состояния по игрокам. Ориентация — поворот от base вокруг оси axis на total, пройдено t (0…1). Стоя в конце
     * поворота всегда единичная. shift — откуда «приехала» опора модели (в блоках от новой),
     * сходит к нулю вместе с поворотом.
     */
    private static final class Blend {
        float run, sit, total, t = 1f;
        int side = -1;
        Quaternionf base = new Quaternionf();
        Vector3f axis = new Vector3f(1, 0, 0);
        Vector3f shift = new Vector3f();
        long last;
        /** Грани под ступнями и плоскость, по которой стоят камера и тело (side — она же). */
        final WallFrame wall = new WallFrame();
        /** На боку выступа тело стоит по прежней плоскости: отодвинуто от бока на полкорпуса (LEAN_OUT). slide — остаток рывка ступней, за WALL_TIME сходит к нулю. */
        Vector3f lean = new Vector3f(), slide = new Vector3f();
        long slideAt;

        Vector3f slid() {
            return new Vector3f(slide).mul(Math.max(0f, 1f - (Util.getMillis() - slideAt) / 1000f / WALL_TIME));
        }

        /** Опора модели сдвинулась рывком на by: этот сдвиг сходит плавно. */
        void slide(Vector3f by) {
            slide = slid().add(by);
            slideAt = Util.getMillis();
        }

        Quaternionf frame() {
            return unit(new Quaternionf().rotationAxis(total * t, axis).mul(base));
        }

        /** Чем поворот кончится. */
        Quaternionf goal() {
            return unit(new Quaternionf().rotationAxis(total, axis).mul(base));
        }

        /** Стоит на полу, и поворот закончен. */
        boolean upright() {
            return side < 0 && t >= 1f;
        }

        /** Сколько перехода осталось: 1 — только начался, 0 — закончился. */
        float left() {
            return 1f - t;
        }
    }

    /**
     * Поворот единичной длины. mulPose с неединичным кватернионом масштабирует модель на |q|²: на каждом сходе со стены ошибка float
     * возводилась в квадрат, и через 20–50 сходов тело сжималось в точку (невидимое) или раздувалось, потом NaN (хозяин 27.12, 0.9.1.7).
     * Вырожденный (не конечный или почти нулевой) — без поворота.
     */
    static Quaternionf unit(Quaternionf q) {
        float l = q.lengthSquared();
        return Float.isFinite(l) && l > 0.25f ? q.normalize() : q.identity();
    }

    private static final float PI = (float) Math.PI;
    private static final float LEAN_OUT = 0.3f;

    private static final Map<Integer, Blend> BLENDS = new HashMap<>();

    // Свой игрок: локальные углы взгляда и прошлое положение мыши.
    private static boolean camActive;
    private static float localYaw, localPitch;
    private static double lastMouseX = Double.NaN, lastMouseY;

    // ------------------------------------------------------------------ математика

    /** Нормаль стены наружу (от стены к игроку). */
    static Vector3f outward(int side) {
        Direction d = WallState.into(side);
        return new Vector3f(-d.getStepX(), -d.getStepY(), -d.getStepZ());
    }

    /** Ось поворота стены: up × n. */
    private static Vector3f wallAxis(int side2d) {
        return new Vector3f(0, 1, 0).cross(outward(side2d)).normalize();
    }

    /** Полный поворот тела на стене (90°) или потолке (180°; вокруг какой горизонтальной оси — для движения всё равно). */
    static Quaternionf frame(int side) {
        return side == WallState.CEILING ? new Quaternionf().rotationAxis(PI, new Vector3f(1, 0, 0))
                : new Quaternionf().rotationAxis(PI / 2, wallAxis(side));
    }

    /** Направление взгляда Minecraft по углам (градусы). */
    static Vector3f dir(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new Vector3f((float) (-Math.sin(y) * Math.cos(p)), (float) -Math.sin(p), (float) (Math.cos(y) * Math.cos(p)));
    }

    static float yawOf(Vector3f d) {
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    static float pitchOf(Vector3f d) {
        float len = d.length();
        if (!(len > 1.0E-6f)) return 0f; // нулевой вектор — 0, а не NaN (из сжатого поворота NaN застывал взгляд)
        return (float) Math.toDegrees(Math.asin(Math.max(-1f, Math.min(1f, -d.y / len))));
    }

    /** Ориентация камеры Minecraft для углов (как Camera.setRotation). */
    static Quaternionf camera(float yaw, float pitch) {
        return new Quaternionf().rotationYXZ((float) Math.PI - (float) Math.toRadians(yaw), -(float) Math.toRadians(pitch), 0f);
    }

    /**
     * Камера на стене: {yaw, pitch, roll} в градусах. Мировой поворот камеры = F · камера(локальные углы);
     * yaw/pitch — по её направлению, roll — остаток вокруг оси взгляда (как его применяет ViewportEvent).
     */
    static float[] cameraAngles(Quaternionf f, float localYaw, float localPitch) {
        Quaternionf world = new Quaternionf(f).mul(camera(localYaw, localPitch));
        Vector3f fwd = f.transform(dir(localYaw, localPitch));
        float yaw = yawOf(fwd), pitch = pitchOf(fwd);
        Quaternionf rest = camera(yaw, pitch).conjugate().mul(world);
        Vector3f up = rest.transform(new Vector3f(0, 1, 0));
        float roll = (float) Math.toDegrees(Math.atan2(up.x, up.y));
        return new float[]{yaw, pitch, roll};
    }

    /**
     * Движение своего игрока по стене: ввод (вперёд/вбок) относительно локального взгляда, повёрнутый на стену.
     * Локальный взгляд — тот, что ведёт камеру: мировой, пока камера ещё поворачивается, для этого не годится.
     * Возвращает мировой вектор длиной до 1 (в плоскости стены).
     */
    static net.minecraft.world.phys.Vec3 wallMove(LocalPlayer p, int side, float forward, float strafe) {
        Blend b = BLENDS.get(p.getId());
        Quaternionf f = b == null || b.wall.side() != side ? frame(side) : b.wall.path();
        double yaw = Math.toRadians(camActive ? localYaw : p.getYRot());
        double sin = Math.sin(yaw), cos = Math.cos(yaw);
        Vector3f m = new Vector3f((float) (strafe * cos - forward * sin), 0, (float) (forward * cos + strafe * sin));
        if (m.lengthSquared() > 1f) m.normalize();
        f.transform(m);
        return new net.minecraft.world.phys.Vec3(m.x, m.y, m.z);
    }

    /** Шаги ног на стене: ванильная анимация ходьбы считает только горизонталь — добавляем вертикаль. */
    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (!p.level().isClientSide()) return;
        Blend b = BLENDS.get(p.getId());
        if (b == null || b.side < 0 || b.left() > 0.5f) return;
        double dx = p.getX() - p.xo, dy = p.getY() - p.yo, dz = p.getZ() - p.zo;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        p.walkAnimation.update(Math.min(dist * 4f, 1f), 0.4f);
    }

    // ------------------------------------------------------------------ состояния

    /** Сторона стены (2D) и бег — у своего игрока из клиента, у остальных — с сервера. */
    private static int[] target(Player p) {
        if (p == Minecraft.getInstance().player) {
            int side = ClientMovement.wallSide();
            // По воде на чакре — тоже бег ниндзя, даже без спринта: тело не раскачивается.
            boolean running = side < 0 ? p.isSprinting() || ClientMovement.onWater() && moving(p, 0.12) : ClientMovement.wallRunning();
            // Бег на чакре — от того же, от чего сервер даёт скорость (Mobility): с Лошадью в стойке — её точка, без неё — ноги (0.9.0.14).
            // Раньше смотрели только на ноги: на стене с Лошадью без заряда ног бег был, а рук назад — нет.
            boolean fuel = !ClientState.legacyKeys && StanceMove.has(net.chakrajutsu.jutsu.HandSeal.HORSE)
                    ? StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.HORSE) : ClientState.legs > 1f;
            boolean run = running && fuel && HandAnimation.localPose()[0] == 0;
            return new int[]{side, run ? 1 : 0};
        }
        int flags = ClientState.body(p.getId());
        int side = (flags & BodyStatePayload.SIDE_MASK) - 1;
        boolean run = ((flags & BodyStatePayload.RUN) != 0 && (side >= 0 || p.isSprinting())
                || (flags & BodyStatePayload.LEGS) != 0 && side < 0 && moving(p, 0.25) && !p.isCrouching()) && ClientState.pose(p.getId())[0] == 0;
        return new int[]{side, run ? 1 : 0};
    }

    /** Идёт заметно быстрее шага (блоков в тик по горизонтали). */
    private static boolean moving(Player p, double min) {
        double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
        return dx * dx + dz * dz > min * min;
    }

    /** Куда смотрит «верх» своего тела сейчас (на полу — вверх, на стене — от стены): для тела от первого лица. */
    static boolean upright() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        Blend b = p == null ? null : BLENDS.get(p.getId());
        return b == null || b.upright();
    }

    /** Поворот своего тела на стене или потолке; null — стоит на полу. */
    static Quaternionf selfFrame() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        Blend b = p == null ? null : BLENDS.get(p.getId());
        return b == null || b.upright() ? null : b.frame();
    }

    /** Свои углы взгляда на стене или потолке (рысканье, наклон — как у Minecraft, но в повёрнутом теле); null — на полу или камера не своя. */
    static float[] selfLocal() {
        return camActive && selfFrame() != null ? new float[]{localYaw, localPitch} : null;
    }

    static Vector3f selfUp() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        Blend b = p == null ? null : BLENDS.get(p.getId());
        return b == null || b.upright() ? new Vector3f(0, 1, 0) : b.frame().transform(new Vector3f(0, 1, 0));
    }

    private static Blend update(Player p) {
        Blend b = BLENDS.computeIfAbsent(p.getId(), k -> new Blend());
        heal(p);
        float len = b.base.lengthSquared();
        if (!(Math.abs(len - 1f) < 1.0E-3f)) { warnOnce("scale", p.getName().getString() + " base length² " + len); unit(b.base); }
        long now = Util.getMillis();
        float dt = b.last == 0 ? 1f : Math.min(0.1f, (now - b.last) / 1000f);
        b.last = now;
        int[] t = target(p);
        int was = b.wall.side(), show = b.wall.update(p, t[0], heading(p, new Vector3f(1, 0, 0)));
        if (show != b.side) change(p, b, was, show);
        Vector3f lean = b.wall.held() ? outward(b.wall.side()).mul(LEAN_OUT) : new Vector3f();
        if (!lean.equals(b.lean)) {
            b.slide(new Vector3f(b.lean).sub(lean));
            b.lean = lean;
        }
        float rate = PI / 2 / wallTime(p) * (b.total > PI * 0.6f ? 1.5f : 1f); // переворот на 180° — чуть быстрее
        b.t = b.total < 1.0E-3f ? 1f : Math.min(1f, b.t + dt * rate / b.total);
        b.run = approach(b.run, MoveAnim.weight(p) > 0.3f && b.side < 0 ? 0 : t[1], dt / RUN_TIME); // в полёте — поза движения
        b.sit = approach(b.sit, Lotus.sitting(p) ? 1f : 0f, dt / SIT_TIME);
        // Отсечка по коробке: хитбокс стоит отвесно над ступнями, а модель на стене и потолке лежит поперёк него, на зацепе сдвинута.
        // Коробка уходит за край экрана раньше тела — и видимое тело не рисовалось. На стене, в переходе и на зацепе не отсекаем.
        cull(p, b);
        return b;
    }

    private static void cull(Player p, Blend b) {
        boolean grab = p instanceof net.minecraft.client.player.AbstractClientPlayer cp && HandAnimation.grabSide(cp) >= 0;
        p.noCulling = b != null && !b.upright() || target(p)[0] >= 0 || grab;
    }

    /** Отсечку решают до отрисовки (а update зовётся из неё): для всех игроков — каждый тик. */
    @SubscribeEvent
    public static void onTickCull(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        for (Player p : mc.level.players()) cull(p, BLENDS.get(p.getId()));
    }

    /**
     * Смена опоры (пол ↔ стена ↔ потолок ↔ соседняя грань): тело поворачивается кратчайшим путём, взгляд относительно тела
     * не меняется — камера поворачивается ровно на угол между гранями, и «вперёд» остаётся «вперёд».
     */
    /** Следующий переход стена → потолок — изнутри угла (ClientMovement, дошёл по стене до потолка). */
    static boolean innerCeiling;

    /**
     * Взгляд в мире, который держится, пока тело поворачивается на новую грань (хозяин 23.12: на любом переходе взгляд сам не
     * поворачивается — раньше доворот наклона зависел от стороны, угла и того, какой пакет пришёл первым). Мышь его по-прежнему ведёт.
     */
    private static Vector3f hold;

    private static void change(Player p, Blend b, int was, int to) {
        int from = b.side;
        if (p == Minecraft.getInstance().player) {
            // Переворот камеры на переходе есть, но взгляд поворачивается вместе с телом: куда шёл, туда и идёшь дальше —
            // вверх по стене → по потолку от стены, без разворота назад (хозяин 23.12). Мировой взгляд больше не держим.
            hold = null;
        }
        Quaternionf now = b.frame(), turned = b.wall.path().mul(new Quaternionf(now).conjugate()).normalize();
        if (!turned.isFinite()) { warnOnce("turn", b.wall.path() + " " + now); turned.identity(); } // вырожденный путь — без поворота, а не NaN в теле
        if (turned.w < 0) turned.set(-turned.x, -turned.y, -turned.z, -turned.w);
        // Пол ↔ потолок — кувырок через бок: вперёд остаётся впереди (WallFrame.turn).
        b.total = 2f * (float) Math.acos(Math.min(1f, turned.w));
        if (b.total > 1.0E-3f) b.axis = new Vector3f(turned.x, turned.y, turned.z).normalize();
        b.base = now;
        b.t = 0f;
        b.side = to;
        boolean self = p == Minecraft.getInstance().player;
        if (to < 0) {
            // Обошёл блок по нескольким граням — тело вышло повёрнутым вокруг вертикали: этот поворот уходит во взгляд.
            Quaternionf turn = b.goal();
            b.base.mul(new Quaternionf(turn).conjugate());
            unit(b.base); // без этого длина base возводилась в квадрат на каждом сходе: модель сжималась в точку или раздувалась (хозяин 27.12)
            if (self && camActive) localYaw = yawOf(turn.transform(dir(localYaw, 0f)));
            b.wall.upright();
        }
        if (self) {
            // Чтобы лезть по стене, на неё смотрят снизу вверх: эта часть поворота уже сделана взглядом, камера доворачивает
            // только остаток — до «вверх по стене», а не дальше, назад.
            float pitch = camActive ? localPitch : p.getXRot();
            // Пол ↔ потолок: наклон зеркалится (WallFrame.pitchAfter), чтобы смотреть туда же, куда до кувырка, — тоже по ходу поворота.
            lift = from < 0 && to >= 0 && to != WallState.CEILING ? Math.max(0f, -pitch) : WallFrame.pitchAfter(from, to, pitch) - pitch;
            // Долез по стене до потолка (внутренний угол): тело откидывается на 90°, взгляд в мире остаётся прежним —
            // смотрел на потолок, на который лезешь, и стоя на нём смотришь на него же (хозяин 23.12).
            innerCeiling = false;
            lifted = 0f;
        }
        if (was == to || was >= 0 && to >= 0 && was != WallState.CEILING && to != WallState.CEILING) {
            b.shift = new Vector3f();
        } else if (to == WallState.CEILING) {
            b.shift = was < 0 ? new Vector3f(0, -1.8f, 0) : outward(was).mul(-0.31f).add(0, -0.3f, 0);
        } else if (was == WallState.CEILING) {
            b.shift = to < 0 ? new Vector3f(0, 1.8f, 0) : outward(to).mul(0.3f).add(0, 0.31f, 0);
        } else if (to >= 0) {
            b.shift = outward(to).mul(0.3f).add(0, -0.9f, 0);
        } else {
            b.shift = outward(was).mul(-0.3f).add(0, 0.3f, 0);
        }
    }

    /**
     * Свой игрок сменил опору в этом тике: ось и локальный взгляд пересчитываются сразу, не дожидаясь кадра.
     * Сошёл на пол — взгляд и тело уже смотрят туда, куда придёт камера: этот же тик уходит на сервер, и его
     * поправка места не вернёт взгляд со стены (он мог смотреть назад).
     */
    static void settle(LocalPlayer p) {
        settle(p, null);
    }

    /** То же; moved — насколько прежние ступни были в стороне от новых (переход через край блока). */
    static void settle(LocalPlayer p, net.minecraft.world.phys.Vec3 moved) {
        Blend b = update(p);
        if (moved != null) {
            b.shift = new Vector3f();
            b.slide(moved.toVector3f());
        }
        if (b.side >= 0 || !camActive) return;
        if (!Float.isFinite(localYaw) || !Float.isFinite(localPitch)) { // NaN отсюда уходил в yBodyRot, и тело не рисовалось (0.9.1.8)
            warnOnce("settle", localYaw + " " + localPitch);
            localYaw = Float.isFinite(p.getYRot()) ? p.getYRot() : 0f;
            localPitch = Float.isFinite(p.getXRot()) ? p.getXRot() : 0f;
        }
        face(p, localYaw, localPitch);
        p.yBodyRot = p.yBodyRotO = localYaw;
    }

    /**
     * Углы тела и головы конечные. Раз попав в yBodyRot, NaN сам не уходит (ваниль доворачивает тело от прежнего значения),
     * а модель с NaN в повороте не рисуется вовсе: игрок невидим, пока новый переход на стену не перезапишет угол (хозяин 27.12, 0.9.1.7).
     */
    static void heal(Player p) {
        if (Float.isFinite(p.yBodyRot) && Float.isFinite(p.yBodyRotO) && Float.isFinite(p.yHeadRot) && Float.isFinite(p.yHeadRotO)) return;
        warnOnce("body", p.getName().getString() + " body " + p.yBodyRot + "/" + p.yBodyRotO + " head " + p.yHeadRot + "/" + p.yHeadRotO);
        float yaw = Float.isFinite(p.getYRot()) ? p.getYRot() : 0f;
        p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = yaw;
    }

    private static final java.util.Set<String> WARNED = new java.util.HashSet<>();

    /** Одна строка в лог на каждый вид сбоя за сессию. */
    private static void warnOnce(String what, String detail) {
        if (WARNED.add(what)) org.slf4j.LoggerFactory.getLogger(net.chakrajutsu.ChakraJutsuMod.MODID).warn("Body pose got NaN ({}): {}; reset", what, detail);
    }

    private static void face(LocalPlayer p, float yaw, float pitch) {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) return; // NaN во взгляде вешал игру (кадр не строится, Frustum крутится вечно)
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yRotO = yaw;
        p.xRotO = pitch;
        p.setYHeadRot(yaw);
        p.yHeadRotO = yaw;
        // Без покачивания камеры и раскачки рук на стене: мировой yaw у взгляда «вверх по стене» скачет,
        // ванильная раскачка рук (xBob/yBob) и шаги (bob) давали бы дрожь.
        p.xBob = p.xBobO = pitch;
        p.yBob = p.yBobO = yaw;
        p.bob = p.oBob = 0f;
    }

    /** Горизонтальное направление взгляда в мире. */
    private static Vector3f heading(Player p, Vector3f fallback) {
        // По одному yaw: отвесный взгляд вверх (повис под блоком и смотрит на него) не вырождает ось кувырка в «на восток».
        // Свой игрок на потолке — «вперёд» тела в мире, а не yaw камеры (он при взгляде отвесно в пол не определён).
        Blend b = p == Minecraft.getInstance().player && camActive ? BLENDS.get(p.getId()) : null;
        Vector3f d = b != null ? b.frame().transform(WallFrame.flat(localYaw)) : WallFrame.flat(p.getYRot());
        d.y = 0;
        return d.length() < 0.05f ? fallback : d.normalize();
    }

    /** Сколько градусов взгляда вверх снять за поворот на стену и какая доля уже снята. */
    private static float lift, lifted;

    private static float approach(float v, float target, float step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }

    /**
     * Позиция камеры от первого лица (из миксина Camera): на стене — глаза повёрнутого тела (1,62 от стены),
     * в переходе — плавно от прежних глаз. null — не трогать.
     */
    public static net.minecraft.world.phys.Vec3 cameraEye(net.minecraft.world.entity.Entity e, net.minecraft.world.phys.Vec3 feet,
                                                         net.minecraft.world.phys.Vec3 vanilla) {
        if (!(e instanceof Player)) return null;
        int side = WallState.side(e);
        Blend sb = BLENDS.get(e.getId());
        float sit = sb == null ? 0f : smooth(sb.sit);
        // На боку выступа глаза остаются над прежней плоскостью стены, как и камера.
        int show = side >= 0 && sb != null && sb.wall.side() == side ? sb.side : side;
        net.minecraft.world.phys.Vec3 eye = side < 0 ? vanilla.add(0, -SIT_DROP * sit, 0)
                : WallState.eye(show == side ? feet : feet.add(WallState.out(side).scale(LEAN_OUT)), show);
        long now = Util.getMillis();
        if (side >= 0) eye = steady(eye, show, now, eyeId != e.getId() || show != steadySide);
        if (e == Minecraft.getInstance().player) { // присед на стене и потолке с Shift: глаза ближе к поверхности, плавно, как ванильный присед
            float want = side >= 0 && ClientMovement.wallCrouch() ? 1f : 0f, dt = Math.min(0.1f, (now - crouchAt) / 1000f);
            crouchAt = now;
            wallCrouch += (want - wallCrouch) * Math.min(1f, dt * CROUCH_PACE);
            if (side >= 0 && wallCrouch > 0.001f) eye = eye.subtract(WallState.out(show).scale(CROUCH_DROP * wallCrouch));
        }
        else steadySide = -1;
        if (eyeId != e.getId() || lastEye == null) {
            eyeId = e.getId();
            eyeSide = side;
            eyeDelta = net.minecraft.world.phys.Vec3.ZERO;
        } else if (side != eyeSide || show != eyeShow) {
            // Опора сменилась: глаза плавно переезжают из прежней точки в новую.
            eyeTime = wallTime(e) * (side + eyeSide == WallState.CEILING - 1 ? 1.33f : 1f);
            eyeSide = side;
            eyeDelta = lastEye.subtract(eye);
            if (eyeDelta.lengthSqr() > 16) eyeDelta = net.minecraft.world.phys.Vec3.ZERO;
            eyeStart = now;
        }
        eyeShow = show;
        double left = Math.max(0, 1 - (now - eyeStart) / 1000.0 / eyeTime);
        if (left <= 0) eyeDelta = net.minecraft.world.phys.Vec3.ZERO;
        lastEye = eye.add(eyeDelta.scale(left));
        return side < 0 && left <= 0 && sit <= 0f ? null : lastEye;
    }

    /** Насколько ниже глаза в приседе (как у ванили: 1,62 → 1,27) и как быстро опускаются. */
    private static final double CROUCH_DROP = 0.35;
    private static final float CROUCH_PACE = 12f;
    private static float wallCrouch;
    private static long crouchAt;

    /** Доля приседа на стене (0…1) — для позы тела. */
    static float wallCrouch() {
        return wallCrouch;
    }

    /** Высота глаз над стеной на выступах и ямках: догоняет за STEADY секунд, отстаёт не больше STEADY_MOST блоков. На ровной стене не меняется ничего. */
    private static final double STEADY = 0.1, STEADY_MOST = 0.6;
    private static int steadySide = -1, eyeShow = -1;
    private static long steadyAt;
    private static double steadyHeight;

    private static net.minecraft.world.phys.Vec3 steady(net.minecraft.world.phys.Vec3 eye, int show, long now, boolean fresh) {
        net.minecraft.world.phys.Vec3 out = WallState.out(show);
        double height = eye.dot(out);
        if (fresh || Math.abs(height - steadyHeight) > 4) steadyHeight = height;
        else steadyHeight += (height - steadyHeight) * (1 - Math.exp(-(now - steadyAt) / 1000.0 / STEADY));
        steadyHeight = net.minecraft.util.Mth.clamp(steadyHeight, height - STEADY_MOST, height + STEADY_MOST);
        steadySide = show;
        steadyAt = now;
        return eye.add(out.scale(steadyHeight - height));
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    /** Насколько игрок сел в лотос (0…1) — для ног в HandAnimation. */
    static float sit(Player p) {
        Blend b = BLENDS.get(p.getId());
        return b == null ? 0f : smooth(b.sit);
    }

    private static int eyeId, eyeSide = -1;
    private static float eyeTime = WALL_TIME;
    private static long eyeStart;
    private static net.minecraft.world.phys.Vec3 lastEye, eyeDelta = net.minecraft.world.phys.Vec3.ZERO;

    /** Стоит или бежит по стене или потолку. */
    static boolean onWall(Player p) {
        return target(p)[0] >= 0;
    }

    /** Сторона стены под ступнями видимого игрока (WallState); меньше нуля — не на стене. */
    static int side(Player p) {
        return target(p)[0];
    }

    /** Насколько игрок в позе бега ниндзя (0…1) — для рук в HandAnimation. */
    static float run(Player p) {
        Blend b = BLENDS.get(p.getId());
        return b == null ? 0f : b.run;
    }

    /** Свой игрок на стене или в переходе — мышь ведёт этот класс, ванильный поворот стоит. */
    static boolean cameraActive() {
        return camActive;
    }

    // ------------------------------------------------------------------ камера

    /** Поворот тела и взгляд без NaN: иначе камера получает NaN, и ванильный Frustum.offsetToFullyIncludeCameraCube крутится вечно. */
    private static boolean sane(Blend b) {
        Quaternionf f = b.frame();
        return Float.isFinite(f.x) && Float.isFinite(f.y) && Float.isFinite(f.z) && Float.isFinite(f.w) && Float.isFinite(b.t)
                && Math.abs(b.base.lengthSquared() - 1f) < 1.0E-2f && Math.abs(f.lengthSquared() - 1f) < 1.0E-2f
                && Float.isFinite(localYaw) && Float.isFinite(localPitch) && (hold == null || Float.isFinite(hold.x + hold.y + hold.z)) && Float.isFinite(lift);
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        Blend b = update(p);
        if (!sane(b)) {
            org.slf4j.LoggerFactory.getLogger(net.chakrajutsu.ChakraJutsuMod.MODID).warn("Wall camera got NaN (side {}, t {}, total {}, axis {}, local {} {}): reset", b.side, b.t, b.total, b.axis, localYaw, localPitch);
            b.base = new Quaternionf();
            b.axis = new Vector3f(1, 0, 0);
            b.total = 0f;
            b.t = 1f;
            hold = null;
            lift = 0f;
            if (!Float.isFinite(localYaw)) localYaw = Float.isFinite(p.getYRot()) ? p.getYRot() : 0f;
            if (!Float.isFinite(localPitch)) localPitch = Float.isFinite(p.getXRot()) ? p.getXRot() : 0f;
        }
        if (b.upright()) {
            // Последний кадр перехода на пол: недовёрнутый остаток наклона — сразу, и взгляд остаётся тем, что был в камере.
            if (camActive && lift != 0f && lifted < 1f) {
                localPitch = Math.max(-90f, Math.min(90f, localPitch + lift * (1f - lifted)));
                lifted = 1f;
                face(p, localYaw, localPitch);
            }
            camActive = false;
            hold = null;
            lastMouseX = Double.NaN;
            return;
        }
        if (!camActive) {
            // Вход на стену: пока F = I, локальные углы равны мировым — без скачка.
            camActive = true;
            localYaw = p.getYRot();
            localPitch = p.getXRot();
        }
        if (hold != null) {
            // Тело ещё поворачивается: локальный взгляд ставится так, чтобы в мире он смотрел туда же (hold), потом его ведёт мышь.
            Vector3f local = b.frame().conjugate(new Quaternionf()).transform(new Vector3f(hold));
            float lp = pitchOf(local);
            if (Math.abs(lp) < 89f) localYaw = yawOf(local);
            localPitch = Math.max(-90f, Math.min(90f, lp));
        }
        turnByMouse(mc);
        if (hold != null) hold = b.t >= 1f ? null : b.frame().transform(dir(localYaw, localPitch));
        if (lift != 0f && b.t > lifted) {
            localPitch = Math.max(-90f, Math.min(90f, localPitch + lift * (b.t - lifted)));
            lifted = b.t;
        }
        Quaternionf f = b.frame();
        Vector3f look = f.transform(dir(localYaw, localPitch));
        float yaw = yawOf(look), pitch = pitchOf(look);
        if (b.side < 0) face(p, localYaw, localPitch);
        else face(p, yaw, pitch);
        // Пока тело поворачивается на новую грань, туловище сразу смотрит туда же, куда взгляд: иначе ваниль доворачивает его, только
        // когда водишь мышью, и до того тело стоит криво (хозяин 23.12, 0.9.0.3).
        if (b.t < 1f && Float.isFinite(yaw)) p.yBodyRot = p.yBodyRotO = b.side < 0 ? localYaw : yaw;
        if (mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) { // вид спереди — без крена
            event.setYaw(yaw);
            event.setPitch(pitch);
            return;
        }
        float[] a = cameraAngles(f, localYaw, localPitch);
        if (!Float.isFinite(a[0]) || !Float.isFinite(a[1]) || !Float.isFinite(a[2])) {
            // Не return: тогда камера стояла, а мышь крутила только невидимый взгляд (у друга хозяина 27.12 «перестала крутить»). Кадр — по самой грани.
            warnOnce("camera", a[0] + " " + a[1] + " " + a[2]);
            a = cameraAngles(b.side >= 0 ? frame(b.side) : new Quaternionf(), localYaw, localPitch);
            if (!Float.isFinite(a[0]) || !Float.isFinite(a[1]) || !Float.isFinite(a[2])) { event.setYaw(localYaw); event.setPitch(localPitch); return; }
        }
        event.setYaw(a[0]);
        event.setPitch(a[1]);
        event.setRoll(event.getRoll() + a[2]);
    }

    /**
     * Ваниль закрывает экран текстурой блока, если голова в блоке, а голову ищет над ступнями: на стене это сама стена.
     * Судим по камере: она снаружи — экран чистый.
     */
    @SubscribeEvent
    public static void onBlockOverlay(net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent event) {
        if (event.getOverlayType() != net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent.OverlayType.BLOCK) return;
        Player p = event.getPlayer();
        if (!camActive && WallState.side(p) < 0) return;
        var at = net.minecraft.core.BlockPos.containing(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        if (!p.level().getBlockState(at).isViewBlocking(p.level(), at)) event.setCanceled(true);
    }

    /** Поворот мышью в локальных углах — как ванильный (чувствительность, инверсия). */
    private static void turnByMouse(Minecraft mc) {
        double x = mc.mouseHandler.xpos(), y = mc.mouseHandler.ypos();
        if (Double.isNaN(lastMouseX) || !mc.mouseHandler.isMouseGrabbed() || SealWheel.active() || mc.screen != null) {
            lastMouseX = x;
            lastMouseY = y;
            return;
        }
        double dx = x - lastMouseX, dy = y - lastMouseY;
        lastMouseX = x;
        lastMouseY = y;
        double s = mc.options.sensitivity().get() * 0.6 + 0.2;
        double k = s * s * s * 8.0 * 0.15;
        if (mc.options.invertYMouse().get()) dy = -dy;
        localYaw += (float) (dx * k);
        localPitch = Math.max(-90f, Math.min(90f, localPitch + (float) (dy * k)));
    }

    // ------------------------------------------------------------------ модель

    /** Модель этого игрока сейчас рисуется на стене или потолке. */
    private static Player wallDrawn;

    static boolean wallDrawn(Player p) {
        return wallDrawn == p;
    }

    /** Что подменили на время отрисовки модели: {yBodyRot, yBodyRotO, yHeadRot, yHeadRotO, xRot, xRotO}. */
    private static final Map<Integer, float[]> SAVED = new HashMap<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPre(RenderPlayerEvent.Pre event) {
        if (event.isCanceled() || !(event.getEntity() instanceof AbstractClientPlayer p)) return;
        Blend b = update(p);
        boolean wall = !b.upright();
        float ninja = NinjaRun.share(p);
        wallDrawn = wall ? p : null; // на стене поза рук бега тоже ставится (HandAnimation.arms), хотя поза движения — нет
        boolean moves = !wall && b.sit <= 0f && MoveAnim.begin(p);
        if (!wall && b.run <= 0f && b.sit <= 0f && !moves) return;
        PoseStack ps = event.getPoseStack();
        if (!wall) MoveAnim.keepName(ps);
        ps.pushPose();
        SAVED.put(p.getId(), new float[]{p.yBodyRot, p.yBodyRotO, p.yHeadRot, p.yHeadRotO, p.getXRot(), p.xRotO});
        if (wall) {
            Quaternionf f = b.frame();
            // Позиция игрока уже на новой опоре; в переходе модель плавно съезжает к ней от прежних ступней.
            float k = b.left();
            Vector3f slid = b.slid().add(b.lean);
            ps.translate(b.shift.x * k + slid.x, b.shift.y * k + slid.y, b.shift.z * k + slid.z);
            ps.mulPose(f);
            // Тело смотрит по локальному взгляду; сошёл с опоры — углы игрока уже локальные.
            float yaw = p.getYRot(), pitch = p.getXRot();
            if (b.side >= 0 && p == Minecraft.getInstance().player && camActive && Float.isFinite(localYaw)) {
                // Свой игрок: локальные углы камеры как есть. Пересчёт из мировых терял поворот, когда смотришь в стену (локальный наклон
                // около 90°): тело под камерой разворачивалось как попало и на переходе 2 → 4 перескакивало (хозяин 24.12, 0.9.0.10).
                yaw = localYaw;
                pitch = localPitch;
            } else if (b.side >= 0) {
                Vector3f local = new Quaternionf(f).conjugate().transform(dir(yaw, pitch));
                yaw = yawOf(local);
                pitch = pitchOf(local);
            }
            p.yBodyRot = p.yBodyRotO = yaw;
            p.yHeadRot = p.yHeadRotO = yaw;
            p.setXRot(pitch);
            p.xRotO = pitch;
            // Здесь тело лежит ровно по оси хитбокса; наклон от скорости ставит NinjaRun частями тела.
        } else if (b.sit > 0f) {
            ps.translate(0f, -SIT_DROP * smooth(b.sit), 0f);
        } else {
            // Бег ниндзя: корпус наклонён вперёд по направлению тела. Там, где позу ставит NinjaRun, наклон от скорости уже в ней.
            float bodyYaw = (float) Math.toRadians(p.yBodyRotO + (p.yBodyRot - p.yBodyRotO) * event.getPartialTick());
            Vector3f axis = new Vector3f((float) Math.cos(bodyYaw), 0, (float) Math.sin(bodyYaw));
            ps.mulPose(new Quaternionf().rotationAxis(LEAN * b.run * (1f - MoveAnim.weight(p)) * (1f - BijuPose.four(p)) * (1f - ninja) * (1f - ItachiThrow.weight(p)), axis));
            if (moves) MoveAnim.turn(p, ps);
        }
    }

    @SubscribeEvent
    public static void onRenderPost(RenderPlayerEvent.Post event) {
        MoveAnim.end();
        wallDrawn = null;
        float[] s = SAVED.remove(event.getEntity().getId());
        if (s == null) return;
        Player p = event.getEntity();
        p.yBodyRot = s[0];
        p.yBodyRotO = s[1];
        p.yHeadRot = s[2];
        p.yHeadRotO = s[3];
        p.setXRot(s[4]);
        p.xRotO = s[5];
        event.getPoseStack().popPose();
    }

    static void reset() {
        BLENDS.clear();
        MoveAnim.reset();
        SAVED.clear();
        camActive = false;
        hold = null;
        lastMouseX = Double.NaN;
        lastEye = null;
    }

    private BodyPose() {}
}
