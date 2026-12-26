package net.chakrajutsu.client;

import org.joml.Vector3f;

/**
 * Точки и коробки рук и ног после сгиба локтя, колена и запястья (BendPart): для чакры, видимой с Птицей и глазами додзюцу.
 * Сам сустав — косой срез, общий для обеих половин (как DuelRig.bend), поэтому между кусками нет ни щели, ни нахлёста.
 */
final class LimbBend {
    /** Насколько косой срез может быть толще самой конечности. */
    private static final float MITER = 1.35f;
    private static final float ON = 1e-3f;

    private LimbBend() {}

    /** Границы кусков части от y0 до y1 (пиксели от её шарнира): прямая — один кусок, согнутая режется в суставах. b = null — не гнётся. */
    static float[] cuts(BendPart b, float y0, float y1) {
        if (b == null) return new float[]{y0, y1};
        float at = b.chakrajutsu$bendAt(), wrist = b.chakrajutsu$wristAt();
        boolean first = b.chakrajutsu$bendAngle() != 0f && at > y0 + ON && at < y1 - ON;
        boolean second = b.chakrajutsu$wrist() != 0f && wrist > Math.max(y0, first ? at : y0) + ON && wrist < y1 - ON;
        if (first && second) return new float[]{y0, at, wrist, y1};
        return first ? new float[]{y0, at, y1} : second ? new float[]{y0, wrist, y1} : new float[]{y0, y1};
    }

    /** Точка части (пиксели от её шарнира) после сгибов; меняет и возвращает p. */
    static Vector3f move(Vector3f p, BendPart b) {
        if (b == null) return p;
        float y = p.y, wrist = b.chakrajutsu$wristAt();
        if (wrist > 0f) hinge(p, y, wrist, b.chakrajutsu$wrist());
        hinge(p, y, b.chakrajutsu$bendAt(), b.chakrajutsu$bendAngle());
        return p;
    }

    /** y — высота точки до всех сгибов: по ней видно, за суставом ли она. */
    private static void hinge(Vector3f p, float y, float at, float angle) {
        if (angle == 0f || y < at - ON) return;
        if (y > at + ON) {
            p.sub(0f, at, 0f).rotateX(angle).add(0f, at, 0f);
            return;
        }
        float half = angle * 0.5f;
        p.z *= Math.min(1f / (float) Math.cos(half), MITER);
        p.sub(0f, at, 0f).rotateX(half).add(0f, at, 0f);
    }
}
