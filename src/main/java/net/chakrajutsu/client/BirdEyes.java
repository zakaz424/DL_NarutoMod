package net.chakrajutsu.client;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.network.BodyStatePayload;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static net.chakrajutsu.client.ChakraPixels.DEEP;
import static net.chakrajutsu.client.ChakraPixels.HOT;
import static net.chakrajutsu.client.ChakraPixels.MID;
import static net.chakrajutsu.client.ChakraPixels.clamp;
import static net.chakrajutsu.client.ChakraPixels.mix;

/**
 * Глаза с чакрой Птицы (хозяин 24.12: «как от шарингана, но синим»): разгораются, пока копится, вспыхивают, набравшись целиком, потом горят ровно;
 * за поворотом головы тянется свет. Включённое додзюцу важнее: тогда рисует EyeGlow. Место глаз — как там.
 */
final class BirdEyes {
    /** Показанный заряд 0…1, когда считали и когда наполнились (секунды). */
    private static final Map<AbstractClientPlayer, double[]> SHOWN = new WeakHashMap<>();
    static final double GONE = 64;

    private BirdEyes() {}

    /** {заряд 0…1, вспышка 0…1, дрожь 0…1} или null: чакры в глазах нет. */
    static double[] of(AbstractClientPlayer p, double now) {
        double want = ClientState.legacyKeys ? 0 : (ClientState.points(p.getId()) >> HandSeal.BIRD.ordinal() * 2 & 3) / 3.0;
        double[] v = SHOWN.get(p);
        if (v == null) {
            if (want <= 0) return null;
            SHOWN.put(p, v = new double[]{0, now, -100});
        }
        double dt = clamp((now - v[1]) * 4) / 4;
        v[1] = now;
        double was = v[0];
        v[0] += (want - was) * Math.min(1, dt * 3);
        if (was < .97 && v[0] >= .97) v[2] = now;
        if (want <= 0 && v[0] < .03) {
            SHOWN.remove(p);
            return null;
        }
        boolean feeding = want < 1 && (ClientState.body(p.getId()) & BodyStatePayload.FILLING) != 0;
        return new double[]{v[0], now < v[2] ? 0 : Math.exp(-(now - v[2]) * 4.5), feeding ? 1 : 0};
    }

    /** head — матрица головы, камера в начале координат; past — на сколько радиан голова была повёрнута иначе столько секунд назад. */
    static void draw(VertexConsumer vc, Matrix4f head, Vector3f right, Vector3f up, double[] s, double t, Function<Float, Float> past) {
        double g = s[0], full = s[1], br = ((.25 + .75 * g) * (1 - s[2] * .1 * (1 - Math.sin(t * 22)))) * .85 + full * .25;
        double dist = head.getTranslation(new Vector3f()).length(), unit = head.transformDirection(new Vector3f(0, 1, 0)).length() / 16;
        boolean far = dist > 14;
        double z = .3 * (1 + .5 * clamp((dist - 4) / 11)) * (far ? 2 : 1) * unit, half = far ? .5 : 1;
        for (int k = far ? 0 : 5; k >= 0; k--) {
            float turned = k == 0 ? 0 : past.apply(k * .035f);
            if (k > 0 && Math.abs(turned) < .03f) continue;
            for (int e = -1; e <= 1; e += 2) {
                Vector3f c = place(head, e * 2, 4.55f, turned), n = place(head, e * 2, 5.55f, turned).sub(c).normalize();
                double see = clamp(-n.dot(new Vector3f(c).normalize()) * 1.5);
                if (see <= 0) continue;
                c.fma(-(float) (unit / c.length()), new Vector3f(c)); // на пиксель ближе к камере
                if (k > 0) {
                    for (int i = -3; i < 3; i++) for (int j = -1; j < 2; j++) cell(vc, c, right, up, (i + .5) * z, j * z, z, .34 * g * (1 - k / 6.0) * see, mix(MID, DEEP, k / 6.0));
                    continue;
                }
                int R = (int) Math.round((4 + 6 * g + 3 * full) * half);
                for (int i = -R - 4; i < R + 4; i++) for (int j = -R - 1; j <= R + 1; j++) {
                    double dx = Math.max(Math.abs(i + .5) - 2.6 * half, 0), dy = Math.max(Math.abs(j) - 1.2 * half, 0), d = Math.hypot(dx, dy * 1.25);
                    if (d < .6) {
                        cell(vc, c, right, up, (i + .5) * z, j * z, z, Math.min(1, .45 + .6 * br) * see, mix(MID, HOT, clamp(br)));
                        continue;
                    }
                    double q = d / (R * .95);
                    if (q <= 1) cell(vc, c, right, up, (i + .5) * z, j * z, z, (q < .22 ? .72 : q < .45 ? .44 : q < .7 ? .24 : .11) * br * see, q < .22 ? mix(MID, HOT, .45) : q < .5 ? MID : DEEP);
                }
                int L = (int) ((26 * full + 8 * g) * half);
                for (int i = 0; i < L; i++) for (int m = -1; m <= 1; m += 2)
                    cell(vc, c, right, up, m * (3 * half + i) * z, 0, z, (1 - i / (double) L) * .85 * Math.max(full, .35 * g) * see, i < L / 3 ? HOT : MID);
            }
        }
    }

    private static Vector3f place(Matrix4f head, float x, float z, float turned) {
        float c = (float) Math.cos(turned), s = (float) Math.sin(turned);
        return head.transformPosition(new Vector3f(x * c - z * s, -3.5f, -x * s - z * c).div(16f));
    }

    private static void cell(VertexConsumer vc, Vector3f o, Vector3f right, Vector3f up, double x, double y, double s, double alpha, int rgb) {
        if (alpha <= .02) return;
        int c = ChakraPixels.argb(alpha, rgb);
        Vector3f q = new Vector3f();
        for (int i = 0; i < 4; i++) {
            q.set(o).fma((float) (x + (i == 1 || i == 2 ? s / 2 : -s / 2)), right).fma((float) (y + (i > 1 ? s / 2 : -s / 2)), up);
            ChakraPixels.vertex(vc, q, c);
        }
    }
}
