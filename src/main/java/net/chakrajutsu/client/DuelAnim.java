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
            SLASH = net.chakrajutsu.network.DuelPayload.ANIM_SLASH, BLOCK = net.chakrajutsu.network.DuelPayload.ANIM_BLOCK;
    /** Длительность удара, разреза и блока (мс); доля времени, за которую рука или нога выходит до конца. */
    private static final float PUNCH_MS = 320f, KICK_MS = 420f, SLASH_MS = 380f, BLOCK_MS = 360f, OUT = 0.35f;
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
            case SLASH -> SLASH_MS;
            case BLOCK -> BLOCK_MS;
            default -> PUNCH_MS;
        };
    }

    /** Руки и ноги модели после ванильной анимации и поз движения. */
    public static void pose(PlayerModel<?> m, Player p) {
        Anim a = ANIMS.get(p.getId());
        if (a == null) return;
        float t = (Util.getMillis() - a.start()) / length(a.kind());
        if (t >= 1f || t < 0f) {
            if (t >= 1f) ANIMS.remove(p.getId());
            return;
        }
        // Быстро выходит, медленнее возвращается.
        float w = t < OUT ? Mth.sin(t / OUT * Mth.HALF_PI) : Mth.cos((t - OUT) / (1f - OUT) * Mth.HALF_PI);
        boolean left = a.left();
        ModelPart hit = left ? m.leftArm : m.rightArm, guard = left ? m.rightArm : m.leftArm;
        float side = left ? -1f : 1f; // правая рука: к середине — отрицательный yRot
        switch (a.kind()) {
            case PUNCH -> {
                float v = a.v0();
                if (v >= HEAD_V) set(hit, w, -Mth.HALF_PI - 0.2f, -0.15f * side, 0f); // прямой в лицо
                else if (v >= LEGS_V) set(hit, w, -1.3f, -0.35f * side, 0.15f * side); // снизу в корпус
                else { // низкий, с наклоном
                    set(hit, w, -0.75f, -0.2f * side, 0f);
                    m.body.xRot = Mth.lerp(w, m.body.xRot, 0.35f);
                }
                set(guard, w, -1.1f, 0.5f * side, 0f);
                m.body.yRot = Mth.lerp(w, m.body.yRot, -0.35f * side);
            }
            case KICK -> {
                // Нога по ходу линии: вбок — с разворота, вверх — выше.
                ModelPart leg = left ? m.leftLeg : m.rightLeg;
                float du = a.u1() - a.u0(), up = Mth.clamp((a.v0() + a.v1()) * 0.5f, 0f, 2f);
                set(leg, w, -0.9f - 0.45f * up, 0f, (0.5f + 0.4f * Mth.clamp(Math.abs(du) * 2f, 0f, 1f)) * side);
                set(m.rightArm, w, -0.9f, 0.4f, 0f);
                set(m.leftArm, w, -0.9f, -0.4f, 0f);
                m.body.yRot = Mth.lerp(w, m.body.yRot, -0.5f * side);
            }
            case SLASH -> {
                // Разрез вдоль линии: рука с кунаем проходит от её начала к концу (у точки — косо сверху вниз).
                ModelPart arm = m.rightArm;
                float du = a.u1() - a.u0(), dv = a.v1() - a.v0();
                if (Math.abs(du) + Math.abs(dv) < 0.05f) {
                    du = 0.3f;
                    dv = -0.3f;
                }
                float len = Mth.sqrt(du * du + dv * dv), s = Mth.clamp(t / 0.6f, 0f, 1f);
                s = s * s * (3f - 2f * s);
                float along = Mth.lerp(s, -1f, 1f);
                // Взмах: по высоте — xRot, вбок — yRot; с замаха за плечом до конца разреза у другого бока.
                float x = -Mth.HALF_PI - 0.6f * along * (dv / len), y = 0.9f * along * (du / len);
                float k = Math.min(1f, w * 1.5f);
                set(arm, k, x, y, 0.2f);
                set(m.leftArm, k, -0.8f, 0.3f, 0f);
                m.body.yRot = Mth.lerp(k, m.body.yRot, -0.3f * along * Math.signum(du == 0f ? 1f : du));
            }
            case BLOCK -> { // предплечья крест-накрест перед собой
                set(m.rightArm, w, -1.9f, -0.55f, 0f);
                set(m.leftArm, w, -1.9f, 0.55f, 0f);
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

    private static void set(ModelPart part, float w, float x, float y, float z) {
        part.xRot = Mth.lerp(w, part.xRot, x);
        part.yRot = Mth.lerp(w, part.yRot, y);
        part.zRot = Mth.lerp(w, part.zRot, z);
    }

    private DuelAnim() {}
}
