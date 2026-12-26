package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.WallState;
import net.chakrajutsu.network.BodyStatePayload;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Позы тела в движениях на чакре от третьего лица, без библиотек: прыжок, рывок, отскок, сальто назад, толчок от стены,
 * рывок вниз, приземление на скорости, замах и удар с налёта; под блоком персонаж раскачивается. Какое движение идёт,
 * решает клиент игрока (play/tick), остальным его пересылает сервер (BodyStatePayload), поэтому позы видны всем.
 * <p>
 * Руки и ноги ставит {@link #pose} сразу после ванильной анимации (PlayerModelMixin), наклон и сальто всего тела —
 * {@link #turn} перед отрисовкой. Печати, стена, лотос и бег ниндзя главнее или рисуются поверх.
 */
public final class MoveAnim {
    static final int NONE = 0, JUMP = 1, DASH = 2, HOP = 3, FLIP = 4, KICK = 5, DIVE = 6, LAND = 7, STRIKE = 8, HIT = 9, PUSH = 10;
    /** Перекат вперёд при приземлении (Shift у земли) и подкат на бегу (лёжа на спине, ногами вперёд). */
    static final int ROLL = 15, SLIDE = 16;
    /** Сколько длится перекат (секунды и тики). */
    private static final float ROLL_SPIN = 0.42f;
    private static final int ROLL_TICKS = 10;
    /**
     * Рывки R в воздухе: PUSH — первый, дальше по счёту до пятого (PUSH + 4). Толчок от облачка у всех один, а летит по-разному,
     * чтобы противник видел, сколько рывков уже потрачено: бежит по воздуху — винтом — сальто вперёд — руки крыльями — кулаком вперёд, крутясь.
     */
    static final int PUSH_LAST = PUSH + 4;
    /** Один оборот винта и сальто в рывке (секунды); оборот пятого рывка. */
    private static final float ROLL_TIME = 0.4f, DRILL_TIME = 0.3f;
    /** Сколько оборотов делает пятый рывок, прежде чем приготовиться к падению. */
    private static final int DRILL_TURNS = 2;
    /** Бег в полёте: шагов-циклов в секунду. Толчок от облачка: сколько секунд поджат и до какого времени ноги вытянуты. */
    private static final float STRIDE = 1.6f, TUCK_TIME = 0.1f, STRETCH_TIME = 0.38f;

    /** Быстрее этого (блоков в тик) коснулся земли — приседает, гася удар. Сколько тиков длится присед и удар. */
    private static final double LAND_SPEED = 0.9;
    private static final int LAND_TICKS = 8, HIT_TICKS = 8;
    /** Бежит дальше — приседает только от такого падения (блоков в тик, с 7–8 блоков); несколько приземлений подряд (за CHAIN тиков) — от ещё большего. */
    private static final double LAND_HARD = 1.1, LAND_HARDER = 1.6;
    private static final int CHAIN = 40;

    /** Скорость перехода между позами (в секунду), входа в позу и выхода из неё. */
    private static final float SMOOTH = 20f, ENTER = 12f, LEAVE = 6f;
    /** Длительность сальто и паузы перед ним, когда толкается от стены (секунды). */
    private static final float FLIP_TIME = 0.45f, KICK_TIME = 0.1f;
    /** Наклон по ходу движения: доля угла между вертикалью и скоростью; предел (радианы). */
    private static final float LEAN = 0.62f, LEAN_MAX = 2.1f;
    /** С такого наклона (радианы) тело от первого лица отодвигают, как при вращении. */
    private static final float SPIN_LEAN = 0.7f;
    /** На сколько блоков опускается тело в приземлении. */
    private static final float LAND_DROP = 0.4f;
    /** Вокруг чего крутится тело: высота середины роста. */
    private static final float CENTER = 0.95f;

    // ------------------------------------------------------------------ что делает свой игрок

    private static int move, seq, age, sinceLand = CHAIN;
    private static boolean grounded;

    /** Началось движение; то же самое подряд — анимация сначала. */
    static void play(int id) {
        move = id;
        seq ^= 1;
        age = 0;
    }

    /** Уточняет позу движения, начатого в этом же тике: анимация запускается один раз. */
    static void instead(int id) {
        if (age == 0 && move != NONE) move = id;
        else play(id);
    }

    /** Отскок: назад — сальто, от стены — толчок ногами, иначе широкий шаг. */
    static void playHop(Vec3 dir, float yaw, Vec3 surface) {
        Vec3 look = Vec3.directionFromRotation(0, yaw);
        boolean back = dir.horizontalDistance() > 0.2 && dir.x * look.x + dir.z * look.z < -0.5 * dir.horizontalDistance();
        play(surface != null ? KICK : back ? FLIP : HOP);
    }

    /** speed — с какой скоростью летел перед этим тиком, fall — с какой падал; runs — жмёт бег: в беге приземление гасит шаг (NinjaGait.land), а не присед; held — держится за стену, плывёт или летит на элитрах. */
    static void tick(LocalPlayer p, boolean onGround, boolean held, double speed, double fall, boolean runs, boolean striking) {
        age++;
        if (sinceLand < CHAIN) sinceLand++;
        boolean touched = onGround && !grounded;
        grounded = onGround;
        if (held) {
            move = NONE;
            return;
        }
        boolean deep = !runs || Rhythm.focusing() || fall >= (sinceLand < CHAIN ? LAND_HARDER : LAND_HARD);
        if (touched && deep && speed >= LAND_SPEED && move != STRIKE && move != HIT && move != ROLL && move != SLIDE) {
            play(LAND);
            sinceLand = 0;
            return;
        }
        switch (move) {
            case NONE -> { }
            case LAND -> {
                // Пока выбирает направление отскока, так и стоит пружиной.
                if (age > LAND_TICKS && !Rhythm.focusing()) move = NONE;
            }
            case STRIKE -> {
                if (!striking) move = onGround ? NONE : DASH;
            }
            case HIT -> {
                if (age > HIT_TICKS) move = NONE;
            }
            case ROLL -> {
                if (age > ROLL_TICKS) move = NONE;
            }
            case SLIDE -> {
                if (!ClientMovement.sliding()) move = NONE;
            }
            default -> {
                if (net.chakrajutsu.chakra.AirPose.ends(onGround, age, TargetDash.active())) move = NONE;
            }
        }
    }

    /** Летит бить или бьёт с налёта. */
    static boolean hitting() {
        return move == STRIKE || move == HIT;
    }

    static void stop() {
        move = NONE;
    }

    /** Движение и чётность запуска — для сервера и других игроков. */
    static int flags() {
        return move == NONE ? 0 : move | seq << 5;
    }

    static void reset() {
        STATES.clear();
        NinjaLeaps.reset();
        NinjaHangs.reset();
        move = NONE;
    }

    // ------------------------------------------------------------------ плавные состояния по игрокам

    private static final int PARTS = 11, R_ARM = 0, L_ARM = 3, R_LEG = 6, L_LEG = 8, HEAD = 10;

    private static final class State {
        int key;
        long start, last;
        float weight, leanX, leanZ, spin, roll, drop, hang;
        /** Лежал в подкате: опускание тела не тянется плавно (иначе тело уйдёт в пол). */
        boolean flat;
        /** Правая рука x, y, z; левая рука; правая нога x, z; левая нога; поправка головы. */
        final float[] shown = new float[PARTS];
        Vec3 dir = Vec3.ZERO;
        boolean swings;
        /** Другая нога впереди: меняется с каждым новым прыжком, рывком и отскоком. */
        boolean other;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    /** Движение на чакре, которое сейчас показывает тело игрока (JUMP, DASH …). */
    static int moveOf(Player p) {
        return flagsOf(p) & 31;
    }

    /** Прыжок, рывок или отскок под покровом хвостатого: вместо обычной позы скачет зверь (BijuRun). С занятыми руками и у стены остаётся обычная. */
    static boolean fox(net.minecraft.world.entity.LivingEntity e) {
        if (!(e instanceof net.minecraft.client.player.AbstractClientPlayer p) || FirstPersonBody.drawing) return false;
        int stage = BijuCloak.stage(p), id = moveOf(p);
        if (stage <= 0 || stage > 6 || stage == 5 || !leaps(id) && id != LAND && id != FLIP && id != DIVE) return false;
        return BijuPose.free(p, p);
    }

    private static int flagsOf(Player p) {
        return p == Minecraft.getInstance().player ? flags() : (ClientState.body(p.getId()) >> BodyStatePayload.MOVE_SHIFT) & BodyStatePayload.MOVE_MASK;
    }

    private static State update(Player p) {
        State s = STATES.computeIfAbsent(p.getId(), k -> new State());
        long now = Util.getMillis();
        if (now == s.last) return s;
        float dt = s.last == 0 ? 0f : Math.min(0.1f, (now - s.last) / 1000f);
        s.last = now;
        int key = flagsOf(p);
        if (key != s.key) {
            s.key = key;
            if ((key & 31) != NONE) s.start = now;
            if (leaps(key & 31)) s.other = !s.other;
        }
        int id = p.isSleeping() || p.isPassenger() || p.isFallFlying() || p.isSwimming() || fox(p) ? NONE : key & 31;
        Vec3 v = new Vec3(p.getX() - p.xo, p.getY() - p.yo, p.getZ() - p.zo);
        if (v.length() > 0.12) s.dir = v.normalize();
        float t = (now - s.start) / 1000f;

        boolean hangs = p instanceof net.minecraft.client.player.AbstractClientPlayer a && HandAnimation.grabSide(a) == WallState.CEILING;
        if (hangs && !s.swings) s.hang = 1f;
        s.swings = hangs;
        s.hang = Math.max(0f, s.hang - dt * 0.6f);

        NinjaLeaps.step(p, id, dt, t, v, s.dir, s.other, s.weight);
        float[] to = new float[PARTS];
        float[] body = new float[4]; // наклон по ходу (радианы), поворот сальто, опускание, поворот вокруг своей оси
        if (id != NONE) target(id, t, v, s.dir, p.yBodyRot, to, body);
        if (s.other && (leaps(id) || id == LAND)) mirror(to);
        s.weight = Mth.clamp(s.weight + (id != NONE ? ENTER : -LEAVE) * dt, 0f, 1f);
        float k = 1f - (float) Math.exp(-SMOOTH * dt);
        if (id != NONE) {
            for (int i = 0; i < PARTS; i++) s.shown[i] += (to[i] - s.shown[i]) * (s.weight < 0.15f ? 1f : k);
        }
        Vec3 flat = new Vec3(s.dir.x, 0, s.dir.z);
        flat = flat.lengthSqr() < 0.01 ? Vec3.ZERO : flat.normalize();
        s.leanX += ((float) flat.x * body[0] - s.leanX) * k;
        s.leanZ += ((float) flat.z * body[0] - s.leanZ) * k;
        if (s.flat || id == SLIDE) s.drop = body[2];
        else s.drop += (body[2] - s.drop) * k;
        s.flat = id == SLIDE;
        s.spin = body[1];
        s.roll = body[3];
        return s;
    }

    /** Движения, в которых отталкивается ногой: каждое следующее — с другой ноги. */
    private static boolean leaps(int id) {
        return id == JUMP || id == DASH || id == HOP || id == KICK || id >= PUSH && id <= PUSH_LAST;
    }

    /** Та же поза, но правая сторона меняется с левой. */
    private static void mirror(float[] o) {
        for (int i = 0; i < 3; i++) {
            float right = o[R_ARM + i];
            o[R_ARM + i] = i == 0 ? o[L_ARM + i] : -o[L_ARM + i];
            o[L_ARM + i] = i == 0 ? right : -right;
        }
        for (int i = 0; i < 2; i++) {
            float right = o[R_LEG + i];
            o[R_LEG + i] = i == 0 ? o[L_LEG + i] : -o[L_LEG + i];
            o[L_LEG + i] = i == 0 ? right : -right;
        }
    }

    /** Бег в полёте: 1 — правая нога отведена назад до конца, −1 — вынесена вперёд; начинается с толчка правой. */
    private static float stride(float t) {
        return (float) Math.cos(Math.max(0f, t) * STRIDE * 2f * Math.PI);
    }

    /** Бег ниндзя: руки отведены назад (радианы), лишь чуть покачиваются (SWAY); шаг короткий и частый (QUICK шагов-циклов в секунду). */
    private static final float ARMS_BACK = 1.25f, SWAY = 0.05f, QUICK = 2.8f;

    private static float quick(float t) {
        return (float) Math.cos(Math.max(0f, t) * QUICK * 2f * Math.PI);
    }

    /**
     * Бег ниндзя на земле и по воде (BodyPose.run): ноги ванильного бега — короче шаг, руки рисует HandAnimation отведёнными назад.
     * Без чакры — ванильная анимация.
     */
    public static void ninjaLegs(PlayerModel<?> m, Player p) {
        float run = BodyPose.run(p) * (1f - weight(p));
        if (run <= 0.01f) return;
        float k = 1f - 0.45f * run;
        m.rightLeg.xRot *= k;
        m.leftLeg.xRot *= k;
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    /** Поза движения id спустя t секунд; v — скорость, dir — куда летел последним. */
    private static void target(int id, float t, Vec3 v, Vec3 dir, float bodyYaw, float[] o, float[] body) {
        Vec3 look = Vec3.directionFromRotation(0, bodyYaw);
        double hl = Math.max(1.0E-4, dir.horizontalDistance());
        float ahead = (float) ((dir.x * look.x + dir.z * look.z) / hl);
        boolean back = hl > 0.2 && ahead < -0.4f, side = hl > 0.2 && Math.abs(ahead) <= 0.4f;
        // Наклон корпуса по ходу полёта; руки при этом вытянуты назад против скорости, а не торчат над спиной.
        float along = Math.min(LEAN_MAX, (float) (Math.PI / 2 - Math.asin(Mth.clamp(dir.y, -1, 1))) * LEAN), behind = Math.max(0.15f, 1.7f - along);
        float run = stride(t), quick = quick(t), sway = SWAY * quick;
        switch (id) {
            // Прыжки на чакре — как бег ниндзя: тело почти не раскачивается, руки отведены назад и неподвижны, ноги — коротким шагом.
            case JUMP -> {
                if (v.y > 0.05) arms(o, ARMS_BACK + sway, 0.25f, ARMS_BACK - sway, 0.25f).legs(o, -0.9f, 0.05f, 0.25f, 0.05f); // колено вверх
                else arms(o, ARMS_BACK + sway, 0.25f, ARMS_BACK - sway, 0.25f).legs(o, 0.3f * quick - 0.1f, 0.06f, -0.3f * quick - 0.1f, 0.06f);
                body[0] = v.y > 0.05 ? 0.3f : 0.25f;
            }
            case DASH -> {
                arms(o, behind + sway, 0.22f, behind - sway, 0.22f).legs(o, 0.45f * quick, 0.03f, -0.45f * quick, 0.03f); // бег ниндзя по воздуху
                body[0] = along;
            }
            case HOP -> {
                if (side) arms(o, ARMS_BACK, 0.45f, ARMS_BACK, 0.45f).legs(o, 0.3f * quick, 0.25f, -0.3f * quick, 0.25f);
                else arms(o, ARMS_BACK + sway, 0.25f, ARMS_BACK - sway, 0.25f).legs(o, 0.55f * quick, 0.03f, -0.55f * quick, 0.03f); // короткий быстрый шаг
                body[0] = Math.max(0.25f, along * 0.6f);
            }
            case FLIP -> flip(o, body, t, v);
            case KICK -> {
                if (t < KICK_TIME) {
                    arms(o, -0.8f, 0.3f, -0.8f, 0.3f).legs(o, -1.6f, 0.1f, -1.3f, 0.1f); // ноги упёрты в стену
                    body[2] = -0.15f;
                } else if (back) flip(o, body, t - KICK_TIME, v);
                else {
                    run = stride(t - KICK_TIME);
                    arms(o, -2.6f, 0.1f, 1.1f, 0.25f).legs(o, 0.65f * run, 0.04f, -0.65f * run, 0.04f); // вытянулся по ходу
                    body[0] = along;
                }
            }
            case PUSH, PUSH + 1, PUSH + 2, PUSH + 3, PUSH_LAST -> {
                if (t < TUCK_TIME) {
                    arms(o, -0.9f, 0.5f, -0.9f, 0.5f).legs(o, -1.5f, 0.12f, -1.2f, 0.12f); // колени поджаты, руки вперёд
                    body[2] = 0.1f;
                } else if (id > PUSH) {
                    pushed(id - PUSH + 1, t - TUCK_TIME, along, behind, dir, o, body);
                } else if (t < STRETCH_TIME) {
                    arms(o, behind + 0.3f, 0.45f, behind + 0.3f, 0.45f).legs(o, 0.55f, 0.06f, 0.35f, 0.06f); // толчок: ноги вытянуты к облачку
                    body[0] = along;
                } else {
                    run = dir.y < -0.6 ? 0.2f : stride(t - STRETCH_TIME);
                    arms(o, behind, 0.25f, behind, 0.25f).legs(o, 0.7f * run, 0.04f, -0.7f * run, 0.04f);
                    body[0] = along;
                }
            }
            case DIVE -> {
                arms(o, behind, 0.3f, behind, 0.3f).legs(o, 0.1f, 0.06f, 0.25f, 0.06f);
                body[0] = along;
            }
            case LAND -> {
                arms(o, -0.75f, 0.15f, 1.15f, 0.75f).legs(o, -1.25f, 0.1f, 0.85f, 0.15f); // рука к земле, вторая сзади
                body[0] = 0.4f;
                body[2] = -LAND_DROP;
            }
            case STRIKE -> {
                arms(o, 1.2f, 0.35f, -1.35f, 0.1f).legs(o, 0.6f, 0.04f, -0.7f, 0.04f); // кулак отведён
                body[0] = along * 0.8f;
            }
            case HIT -> {
                arms(o, -1.6f, -0.1f, 0.8f, 0.3f).legs(o, 0.55f, 0.04f, -0.6f, 0.04f); // кулак вперёд
                body[0] = 0.25f;
            }
            case ROLL -> {
                // Кувырок вперёд через плечо: сгруппировался, докрутил — встаёт на бегу.
                float f = Mth.clamp(t / ROLL_SPIN, 0f, 1f);
                if (f < 0.85f) arms(o, -1.2f, 0.25f, -1.0f, 0.25f).legs(o, -1.8f, 0.08f, -1.6f, 0.08f);
                else arms(o, ARMS_BACK, 0.25f, ARMS_BACK, 0.25f).legs(o, -0.6f, 0.05f, 0.3f, 0.05f);
                // Через голову вперёд по ходу движения: плюс вокруг оси (dir.z, 0, −dir.x) уводит голову вперёд и вниз, как наклон бега.
                body[1] = f >= 1f ? 0f : f * f * (3f - 2f * f) * 2f * (float) Math.PI;
                body[2] = f >= 1f ? 0f : -0.55f * (float) Math.sin(f * Math.PI);
            }
            case SLIDE -> {
                // Подкат: откинулся на спину, ноги вперёд, одна рука скользит по земле позади.
                arms(o, 0.7f, 0.5f, -0.4f, 0.35f).legs(o, -0.35f, 0.05f, 0.05f, 0.05f);
                body[0] = -1.35f;
                body[2] = -0.62f;
            }
            default -> { }
        }
        // Наклонился вперёд — голова смотрит туда же, куда и раньше.
        if (body[1] == 0f) o[HEAD] = -Math.max(0f, ahead) * Math.min(1.1f, body[0] * 0.7f);
    }

    /** Как летит второй…пятый рывок подряд, t секунд после толчка. */
    private static void pushed(int number, float t, float along, float behind, Vec3 dir, float[] o, float[] body) {
        body[0] = along;
        float run = dir.y < -0.6 ? 0.2f : stride(t);
        switch (number) {
            case 2 -> {
                // Винт: руки скрещены на груди, ноги вместе; докрутил — летит стрелой.
                float f = Mth.clamp(t / ROLL_TIME, 0f, 1f);
                if (f < 1f) arms(o, -1.1f, -0.5f, -1.1f, -0.5f).legs(o, 0.1f, 0f, 0.1f, 0f);
                else arms(o, behind, 0.1f, behind, 0.1f).legs(o, 0.15f, 0.02f, 0.3f, 0.02f);
                body[3] = f >= 1f ? 0f : f * 2f * (float) Math.PI;
            }
            case 3 -> {
                // Сальто вперёд, потом нога вперёд, как в прыжке через барьер.
                float f = Mth.clamp(t / FLIP_TIME, 0f, 1f);
                if (f < 1f) arms(o, -1.3f, 0.1f, -1.3f, 0.1f).legs(o, -1.8f, 0.05f, -1.8f, 0.05f);
                else arms(o, 0.9f, 0.5f, -1.2f, 0.3f).legs(o, -1.4f, 0.05f, 0.9f, 0.05f);
                body[0] = f < 1f ? 0f : along * 0.6f;
                body[1] = f >= 1f ? 0f : -f * 2f * (float) Math.PI;
            }
            case 4 -> arms(o, 0.15f, 1.5f, 0.15f, 1.5f).legs(o, 0.35f * run + 0.2f, 0.25f, -0.35f * run + 0.2f, 0.25f); // руки крыльями
            default -> {
                // Последний: кулак вперёд, всё тело сверлит воздух.
                if (t < DRILL_TIME * DRILL_TURNS) {
                    arms(o, -3.0f, 0f, behind, 0.1f).legs(o, 0.1f, 0f, 0.1f, 0f);
                    body[3] = (t / DRILL_TIME % 1f) * 2f * (float) Math.PI;
                } else {
                    // Докрутил: руки разошлись, ступни ищут землю.
                    arms(o, 0.3f, 1.3f, 0.3f, 1.3f).legs(o, -0.35f, 0.1f, 0.3f, 0.1f);
                    body[0] = 0.25f;
                }
            }
        }
    }

    private static void flip(float[] o, float[] body, float t, Vec3 v) {
        float f = Mth.clamp(t / FLIP_TIME, 0f, 1f);
        if (f < 0.85f) arms(o, -1.1f, 0.1f, -1.1f, 0.1f).legs(o, -1.75f, 0.05f, -1.6f, 0.05f); // сгруппировался
        else arms(o, -0.4f, 1.1f, -0.4f, 1.1f).legs(o, -0.45f, 0.12f, 0.2f, 0.12f);
        body[1] = f >= 1f ? 0f : f * f * (3f - 2f * f) * 2f * (float) Math.PI;
    }

    private static final Legs LEGS = new Legs();

    private static Legs arms(float[] o, float rx, float rOut, float lx, float lOut) {
        o[R_ARM] = rx;
        o[R_ARM + 2] = rOut;
        o[L_ARM] = lx;
        o[L_ARM + 2] = -lOut;
        return LEGS;
    }

    private static final class Legs {
        void legs(float[] o, float rx, float rOut, float lx, float lOut) {
            o[R_LEG] = rx;
            o[R_LEG + 1] = rOut;
            o[L_LEG] = lx;
            o[L_LEG + 1] = -lOut;
        }
    }

    // ------------------------------------------------------------------ модель

    /** Насколько тело занято позой движения (0…1): бег ниндзя на это время уступает. */
    static float weight(Player p) {
        State s = STATES.get(p.getId());
        return s == null || Util.getMillis() - s.last > 250 ? 0f : s.weight; // модель давно не рисовали — позы нет
    }

    /** Тело сейчас крутится (сальто, винт, вращение пятого рывка, кувырок): 1 — да, 0 — нет. От первого лица его тогда отодвигают от камеры. */
    static float spinning(Player p) {
        State s = STATES.get(p.getId());
        if (s == null || Util.getMillis() - s.last > 250) return 0f;
        // 0.9.0.9 (хозяин: «иногда всё равно лезет»): сильный наклон по ходу (нырок, полёт кулаком вперёд) тоже уводит плечи к камере.
        boolean leans = s.leanX * s.leanX + s.leanZ * s.leanZ > SPIN_LEAN * SPIN_LEAN;
        return s.spin != 0f || s.roll != 0f || leans ? 1f : 0f;
    }

    /** Чья модель сейчас рисуется целиком: руку от первого лица позы не трогают. */
    private static Player drawn;

    private static final org.joml.Matrix4f NAME_POSE = new org.joml.Matrix4f();
    private static final org.joml.Matrix3f NAME_NORMAL = new org.joml.Matrix3f();
    private static boolean upright;

    /** Имя над головой не наклоняется и не кувыркается вместе с телом: запоминает положение до поворотов. */
    static void keepName(PoseStack ps) {
        NAME_POSE.set(ps.last().pose());
        NAME_NORMAL.set(ps.last().normal());
        upright = true;
    }

    /** Рисуется имя игрока p: возвращает его в исходное положение (PlayerNameMixin). true — потом нужен popPose. */
    public static boolean nameUpright(Player p, PoseStack ps) {
        if (!upright || drawn != p) return false;
        ps.pushPose();
        ps.last().pose().set(NAME_POSE);
        ps.last().normal().set(NAME_NORMAL);
        return true;
    }

    /** Перед отрисовкой модели. false — поза движения сейчас не нужна. */
    static boolean begin(Player p) {
        State s = update(p);
        drawn = p;
        return s.weight > 0f || s.roll != 0f || Math.abs(s.leanX) + Math.abs(s.leanZ) > 0.01f || Math.abs(s.drop) > 0.01f;
    }

    /** Сейчас рисуется модель этого игрока целиком (не рука от первого лица). */
    static boolean drawing(Player p) {
        return drawn == p;
    }

    static void end() {
        drawn = null;
        upright = false;
    }

    /** Наклон, сальто и присед всего тела. */
    static void turn(Player p, PoseStack ps) {
        State s = STATES.get(p.getId());
        // Прыжок, приземление, перекат и рывки наклоняют и опускают части тела сами (NinjaLeaps).
        float whole = (1f - NinjaLeaps.share(p)) * (1f - ItachiThrow.weight(p));
        float lean = (float) Math.sqrt(s.leanX * s.leanX + s.leanZ * s.leanZ);
        ps.translate(0f, s.drop * whole + CENTER, 0f);
        if (lean > 0.001f) ps.mulPose(new Quaternionf().rotationAxis(lean * whole, new Vector3f(s.leanZ / lean, 0f, -s.leanX / lean)));
        if (s.spin != 0f) {
            Vec3 d = new Vec3(s.dir.x, 0, s.dir.z);
            d = d.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, p.yBodyRot).scale(-1) : d.normalize();
            ps.mulPose(new Quaternionf().rotationAxis(s.spin * whole, new Vector3f((float) d.z, 0f, (float) -d.x)));
        }
        if (s.roll != 0f) ps.mulPose(new Quaternionf().rotationY(s.roll * whole));
        ps.translate(0f, -CENTER, 0f);
    }

    /** Руки и ноги модели после ванильной анимации. */
    public static void pose(PlayerModel<?> m, Player p) {
        State s = STATES.get(p.getId());
        if (s == null || drawn != p) return;
        if (s.swings) {
            // Висит под блоком: ноги качаются, сперва сильно, потом чуть-чуть.
            float a = Util.getMillis() / 1000f, swing = (0.08f + 0.55f * s.hang * s.hang) * (float) Math.sin(a * 5.5f);
            m.rightLeg.xRot = swing - 0.12f;
            m.leftLeg.xRot = swing * 0.8f + 0.1f;
            m.rightLeg.zRot = 0.06f;
            m.leftLeg.zRot = -0.06f;
        } else if (s.weight > 0f) {
            float w = s.weight;
            float[] a = s.shown;
            // Присед от Shift в воздухе позе не мешает.
            m.body.xRot = Mth.lerp(w, m.body.xRot, 0f);
            m.body.y = Mth.lerp(w, m.body.y, 0f);
            m.head.y = Mth.lerp(w, m.head.y, 0f);
            m.rightArm.y = Mth.lerp(w, m.rightArm.y, 2f);
            m.leftArm.y = Mth.lerp(w, m.leftArm.y, 2f);
            m.rightLeg.y = Mth.lerp(w, m.rightLeg.y, 12f);
            m.leftLeg.y = Mth.lerp(w, m.leftLeg.y, 12f);
            m.rightLeg.z = Mth.lerp(w, m.rightLeg.z, 0.1f);
            m.leftLeg.z = Mth.lerp(w, m.leftLeg.z, 0.1f);
            set(m.rightArm, w, a[R_ARM], a[R_ARM + 1], a[R_ARM + 2]);
            set(m.leftArm, w, a[L_ARM], a[L_ARM + 1], a[L_ARM + 2]);
            set(m.rightLeg, w, a[R_LEG], 0f, a[R_LEG + 1]);
            set(m.leftLeg, w, a[L_LEG], 0f, a[L_LEG + 1]);
            m.head.xRot += a[HEAD] * w * (1f - NinjaLeaps.share(p));
        } else return;
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    private static void set(ModelPart part, float w, float x, float y, float z) {
        part.xRot = Mth.lerp(w, part.xRot, x);
        part.yRot = Mth.lerp(w, part.yRot, y);
        part.zRot = Mth.lerp(w, part.zRot, z);
    }

    private MoveAnim() {}
}
