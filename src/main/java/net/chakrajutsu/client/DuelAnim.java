package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.Util;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Тайдзюцу от третьего лица: чем бьёт нападающий и как закрывается защитник. Точка — удар рукой (в голову — прямой, в тело — снизу,
 * в ноги — низкий с наклоном), линия — удар ногой с разворота по ходу линии, с кунаем — разрез кунаем вдоль линии (не укол).
 * Отбил — блок предплечьями. Какой удар, сервер присылает всем, кто видит игрока (DuelPayload.ANIM), поэтому видно всем.
 */
public final class DuelAnim {
    private static final int PUNCH = net.chakrajutsu.network.DuelPayload.ANIM_PUNCH, KICK = net.chakrajutsu.network.DuelPayload.ANIM_KICK,
            SLASH = net.chakrajutsu.network.DuelPayload.ANIM_SLASH, BLOCK = net.chakrajutsu.network.DuelPayload.ANIM_BLOCK,
            UPPERCUT = net.chakrajutsu.network.DuelPayload.ANIM_UPPERCUT, RISING = net.chakrajutsu.network.DuelPayload.ANIM_RISING,
            AIR = net.chakrajutsu.network.DuelPayload.ANIM_AIR, SLAM = net.chakrajutsu.network.DuelPayload.ANIM_SLAM,
            STAGGER = net.chakrajutsu.network.DuelPayload.ANIM_STAGGER, COUNTER = net.chakrajutsu.network.DuelPayload.ANIM_COUNTER;
    /** Воздушная серия: апперкот, удар ногой в подбородок, удар в воздухе, добивание вниз (мс). */
    private static final float UPPERCUT_MS = 430f, RISING_MS = 520f, AIR_MS = 300f, SLAM_MS = 520f, STAGGER_MS = 1000f, COUNTER_MS = 260f;
    /** Длительность удара, разреза и блока (мс). */
    private static final float PUNCH_MS = 380f, KICK_MS = 500f, SLASH_MS = 430f, BLOCK_MS = 420f;
    /** Высота на теле (от ступней), выше которой удар в голову, ниже — в ноги. */
    private static final float HEAD_V = 1.45f, LEGS_V = 0.72f;

    private record Anim(int kind, long start, float u0, float v0, float u1, float v1, boolean left) {}

    private static final Map<Integer, Anim> ANIMS = new HashMap<>();
    private static final Map<Integer, Boolean> NEXT_LEFT = new HashMap<>();

    /** Сервер прислал: игрок id начал удар или блок. f — {kind, u0, v0, u1, v1}. */
    static void start(int id, float[] f) {
        if (f.length < 5) return;
        boolean left = NEXT_LEFT.getOrDefault(id, false); // руки и ноги чередуются
        NEXT_LEFT.put(id, !left);
        ANIMS.put(id, new Anim((int) f[0], Util.getMillis(), f[1], f[2], f[3], f[4], left));
    }

    static void clear() {
        ANIMS.clear();
        NEXT_LEFT.clear();
    }

    private static float length(int kind) {
        return switch (kind) {
            case KICK -> KICK_MS;
            case UPPERCUT -> UPPERCUT_MS;
            case RISING -> RISING_MS;
            case AIR -> AIR_MS;
            case SLAM -> SLAM_MS;
            case STAGGER -> STAGGER_MS;
            case COUNTER -> COUNTER_MS;
            case SLASH -> SLASH_MS;
            case BLOCK -> BLOCK_MS;
            default -> PUNCH_MS;
        };
    }

    /** Фазы: замах до WIND, рывок до HIT (быстро, с замедлением в конце), удержание до HOLD, плавный возврат до конца. */
    private static final float WIND = 0.22f, HIT = 0.36f, HOLD = 0.5f;

    /** Замах: плавно набирается, в момент рывка быстро уходит. */
    private static float wind(float t) {
        if (t < WIND) return smooth(t / WIND);
        if (t < HIT) return 1f - smooth((t - WIND) / (HIT - WIND));
        return 0f;
    }

    /** Сам удар: резкий выход (ease-out), удержание и плавный возврат (ease-in-out). */
    private static float strike(float t) {
        if (t < WIND) return 0f;
        if (t < HIT) {
            float x = 1f - (t - WIND) / (HIT - WIND);
            return 1f - x * x * x;
        }
        if (t < HOLD) return 1f;
        return 1f - smooth((t - HOLD) / (1f - HOLD));
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0f, 1f);
        return x * x * (3f - 2f * x);
    }

    /** Руки, ноги, корпус и голова модели после ванильной анимации и поз движения. */
    public static void pose(PlayerModel<?> m, Player p) {
        Anim a = ANIMS.get(p.getId());
        if (a == null) return;
        float t = (Util.getMillis() - a.start()) / length(a.kind());
        if (t >= 1f || t < 0f) {
            if (t >= 1f) ANIMS.remove(p.getId());
            return;
        }
        float wu = wind(t), st = strike(t), any = Math.max(wu, st);
        boolean left = a.left();
        ModelPart hit = left ? m.leftArm : m.rightArm, free = left ? m.rightArm : m.leftArm;
        ModelPart lead = left ? m.rightLeg : m.leftLeg, rear = left ? m.leftLeg : m.rightLeg; // шаг — нога напротив бьющей руки
        float side = left ? -1f : 1f; // правая рука/нога: +1; наружу у правой — +zRot, у левой — -zRot
        switch (a.kind()) {
            case PUNCH -> {
                float v = a.v0();
                // Замах: локоть назад, корпус отворачивается, вес на задней ноге.
                to(hit, wu, 0.55f, 0.25f * side, 0.25f * side);
                twist(m, 0.35f * side * wu - 0.55f * side * st);
                // Удар: рука выходит по высоте цели, плечо вперёд, свободная рука назад для равновесия.
                if (v >= HEAD_V) to(hit, st, -Mth.HALF_PI - 0.2f, -0.1f * side, 0f); // прямой в лицо
                else if (v >= LEGS_V) to(hit, st, -1.3f, -0.3f * side, 0.15f * side); // снизу в корпус
                else { // низкий, с глубоким наклоном
                    to(hit, st, -0.7f, -0.2f * side, 0f);
                    m.body.xRot += 0.3f * st;
                    m.head.xRot += 0.2f * st;
                }
                to(free, any, 0.5f * st - 0.9f * wu, 0f, -0.35f * side * st);
                // Шаг вперёд передней ногой, толчок задней; корпус подаётся вперёд, голова — за ударом.
                lead.xRot += -0.45f * st + 0.15f * wu;
                rear.xRot += 0.35f * st - 0.1f * wu;
                m.body.xRot += 0.14f * st - 0.06f * wu;
                m.head.zRot += -0.12f * side * st;
                m.head.xRot += 0.1f * st;
            }
            case KICK -> {
                // Нога по ходу линии: вбок — с разворота, вверх — выше. Замах — колено к груди, удар — выпрямить.
                ModelPart leg = left ? m.leftLeg : m.rightLeg, base = left ? m.rightLeg : m.leftLeg;
                float du = a.u1() - a.u0(), up = Mth.clamp((a.v0() + a.v1()) * 0.5f, 0f, 2f);
                float wide = Mth.clamp(Math.abs(du) * 2f, 0f, 1f);
                to(leg, wu, -1.5f, 0.3f * side, 0.15f * side);
                to(leg, st, -1.0f - 0.5f * up, 0f, (0.45f + 0.45f * wide) * side);
                // Разворот корпуса на опорной ноге, корпус отклоняется от ноги назад.
                twist(m, 0.25f * side * wu - (0.5f + 0.35f * wide) * side * st);
                m.body.xRot += -0.25f * st + 0.1f * wu;
                m.body.zRot += -0.12f * side * st;
                base.xRot = Mth.lerp(any, base.xRot, 0.15f);
                base.zRot += -0.12f * side * st;
                // Руки в стороны для равновесия, голова смотрит на ногу.
                to(m.rightArm, any, -0.5f - 0.3f * wu, 0.2f, 0.7f * st + 0.2f);
                to(m.leftArm, any, -0.5f - 0.3f * wu, -0.2f, -0.7f * st - 0.2f);
                m.head.zRot += 0.15f * side * st;
                m.head.xRot += 0.15f * st;
            }
            case SLASH -> {
                // Разрез вдоль линии: рука с кунаем с замаха за плечом проходит от начала линии к концу (у точки — косо сверху вниз).
                ModelPart arm = m.rightArm;
                float du = a.u1() - a.u0(), dv = a.v1() - a.v0();
                if (Math.abs(du) + Math.abs(dv) < 0.05f) {
                    du = 0.3f;
                    dv = -0.3f;
                }
                float len = Mth.sqrt(du * du + dv * dv), s = smooth(Mth.clamp((t - WIND * 0.6f) / 0.4f, 0f, 1f));
                float along = Mth.lerp(s, -1.25f, 1f);
                float x = -Mth.HALF_PI - 0.7f * along * (dv / len), y = 1.0f * along * (du / len);
                float k = Math.min(1f, Math.max(wu, st) * 1.4f);
                to(arm, k, x, y, 0.2f);
                to(m.leftArm, k, 0.4f * s - 0.6f, 0.2f, -0.35f * s);
                float turn = -0.45f * along * Math.signum(du == 0f ? 1f : du);
                twist(m, turn * k);
                m.leftLeg.xRot += -0.35f * k;
                m.rightLeg.xRot += 0.3f * k;
                m.body.xRot += 0.12f * k;
                m.head.zRot += -0.1f * along * k;
            }
            case STAGGER -> {
                // Оглушён: шатается из стороны в сторону, голова болтается, руки повисли, колени подгибаются; к концу приходит в себя.
                float fade = 1f - smooth((t - 0.7f) / 0.3f), w = Mth.sin(t * 22f) * fade, w2 = Mth.sin(t * 15f + 1f) * fade;
                m.body.zRot += 0.12f * w;
                m.body.xRot += 0.1f * fade;
                m.head.zRot += 0.3f * w2;
                m.head.xRot += 0.25f * fade + 0.1f * w;
                m.rightArm.xRot = Mth.lerp(fade, m.rightArm.xRot, 0.15f);
                m.leftArm.xRot = Mth.lerp(fade, m.leftArm.xRot, 0.15f);
                m.rightArm.zRot += 0.2f * fade + 0.1f * w;
                m.leftArm.zRot += -0.2f * fade + 0.1f * w;
                m.rightLeg.xRot += -0.2f * fade + 0.1f * w2;
                m.leftLeg.xRot += -0.2f * fade - 0.1f * w2;
            }
            case COUNTER -> {
                // Контратака: короткий резкий встречный — рука с разворота, корпус подаётся навстречу.
                to(hit, st, -Mth.HALF_PI - 0.25f, -0.2f * side, 0.1f * side);
                twist(m, -0.6f * side * st);
                to(free, any, 0.6f, 0f, -0.4f * side);
                lead.xRot += -0.5f * st;
                rear.xRot += 0.4f * st;
                m.body.xRot += 0.2f * st;
                m.head.xRot += 0.1f * st;
            }
            case UPPERCUT -> {                // Апперкот: присел и опустил кулак, потом снизу вверх в подбородок, встаёт на носки, корпус откидывается назад.
                crouch(m, 0.5f * wu);
                to(hit, wu, 0.5f, 0.2f * side, 0.2f * side);
                to(hit, st, -2.7f, -0.15f * side, 0.1f * side);
                twist(m, 0.3f * side * wu - 0.45f * side * st);
                to(free, any, 0.6f * st - 0.8f * wu, 0f, -0.3f * side * st);
                lead.xRot += -0.35f * st;
                rear.xRot += 0.45f * st;
                m.body.xRot += 0.15f * wu - 0.2f * st;
                m.head.xRot += -0.25f * st;
            }
            case RISING -> {
                // Удар ногой в подбородок: колено к груди, нога выстреливает вертикально вверх, корпус откидывается назад, руки в стороны.
                ModelPart leg = left ? m.leftLeg : m.rightLeg, base = left ? m.rightLeg : m.leftLeg;
                to(leg, wu, -1.6f, 0f, 0.1f * side);
                to(leg, st, -2.8f, 0f, 0.05f * side);
                m.body.xRot += -0.4f * st + 0.15f * wu;
                base.xRot = Mth.lerp(any, base.xRot, 0.25f);
                to(m.rightArm, any, 0.4f * st - 0.3f, 0f, 0.9f * st + 0.2f);
                to(m.leftArm, any, 0.4f * st - 0.3f, 0f, -0.9f * st - 0.2f);
                m.head.xRot += -0.3f * st;
            }
            case AIR -> {
                // В воздухе: ноги поджаты, удар то рукой, то ногой с разворотом.
                m.rightLeg.xRot = Mth.lerp(any, m.rightLeg.xRot, -0.9f);
                m.leftLeg.xRot = Mth.lerp(any, m.leftLeg.xRot, -0.5f);
                if (left) {
                    ModelPart leg = m.leftLeg;
                    to(leg, st, -1.3f, 0f, -0.8f);
                    twist(m, 0.25f * wu + 0.6f * st);
                    to(m.rightArm, any, -0.6f, 0.2f, 0.7f);
                    to(m.leftArm, any, -0.6f, -0.2f, -0.7f);
                } else {
                    to(hit, wu, 0.6f, 0.2f, 0.2f);
                    to(hit, st, -Mth.HALF_PI - 0.1f, -0.1f, 0f);
                    twist(m, 0.3f * wu - 0.55f * st);
                    to(free, any, 0.5f, 0f, -0.4f);
                }
                m.body.xRot += 0.15f * st;
                m.head.xRot += 0.1f * st;
            }
            case SLAM -> {
                // Добивание вниз: нога заносится высоко над головой и рубит вниз, корпус складывается вперёд, руки с маха вниз.
                ModelPart leg = left ? m.leftLeg : m.rightLeg;
                to(leg, wu, -2.9f, 0f, 0.1f * side);
                to(leg, st, -0.4f, 0f, 0.05f * side);
                m.body.xRot += -0.3f * wu + 0.55f * st;
                to(m.rightArm, any, -2.6f * wu + 0.3f * st, 0f, 0.3f);
                to(m.leftArm, any, -2.6f * wu + 0.3f * st, 0f, -0.3f);
                m.head.xRot += 0.4f * st;
            }
            case BLOCK -> {                // Присед с наклоном корпуса, предплечья крест-накрест перед лицом, голова прячется.
                float w = Math.max(st, wu * 0.6f);
                crouch(m, w);
                to(m.rightArm, w, -2.0f, -0.6f, 0f);
                to(m.leftArm, w, -2.0f, 0.6f, 0f);
                m.body.zRot += 0.1f * side * w;
                m.head.xRot += 0.35f * w;
                m.rightLeg.xRot += -0.25f * w;
                m.leftLeg.xRot += 0.2f * w;
            }
            default -> { }
        }
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    /** Поворот корпуса: тело вокруг оси, плечи (руки) идут за ним по кругу. */
    private static void twist(PlayerModel<?> m, float a) {
        if (a == 0f) return;
        m.body.yRot += a;
        float sin = Mth.sin(a), cos = Mth.cos(a);
        for (ModelPart arm : new ModelPart[] {m.rightArm, m.leftArm}) {
            float x = arm.x, z = arm.z;
            arm.x = x * cos + z * sin;
            arm.z = -x * sin + z * cos;
            arm.yRot += a;
        }
        m.head.yRot += a * 0.3f;
    }

    /** Присед долей w — как ванильный, но плавно. */
    private static void crouch(PlayerModel<?> m, float w) {
        if (m.crouching) return;
        m.body.xRot += 0.5f * w;
        m.rightArm.xRot += 0.4f * w;
        m.leftArm.xRot += 0.4f * w;
        m.head.y += 4.2f * w;
        m.body.y += 3.2f * w;
        m.rightArm.y += 3.2f * w;
        m.leftArm.y += 3.2f * w;
        m.rightLeg.z += 4f * w;
        m.leftLeg.z += 4f * w;
        m.rightLeg.y += 0.2f * w;
        m.leftLeg.y += 0.2f * w;
    }

    private static void to(ModelPart part, float w, float x, float y, float z) {
        if (w <= 0f) return;
        part.xRot = Mth.lerp(w, part.xRot, x);
        part.yRot = Mth.lerp(w, part.yRot, y);
        part.zRot = Mth.lerp(w, part.zRot, z);
    }
    private DuelAnim() {}
}
