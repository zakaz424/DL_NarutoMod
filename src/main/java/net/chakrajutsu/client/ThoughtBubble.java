package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.DEEP;
import static net.chakrajutsu.client.ChakraPixels.HOT;
import static net.chakrajutsu.client.ChakraPixels.MID;
import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.argb;
import static net.chakrajutsu.client.ChakraPixels.hash;
import static net.chakrajutsu.client.ChakraPixels.mix;
import static net.chakrajutsu.client.PointReply.ease;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/**
 * Пузырёк-мысль в медитации (0.9.1.11): плавает вокруг, внутри предмет, о котором подумал; наведён — светлеет и растёт, лопнул — кольцо и брызги.
 * Предмет рисует тот, кто зовёт, между back и front, размером ITEM. Камера в начале координат. Классов игры здесь нет.
 */
final class ThoughtBubble {
    /** Радиус в пузырьковых пикселях и сам пиксель в блоках. */
    static final int R = 8;
    static final double PX = 1 / 32.0, POP = .45, ITEM = 9 * PX;

    private ThoughtBubble() {}

    /** Место пузырька i из n: медленно плывёт по дуге перед сидящим. yaw — куда он смотрит, радианы; в блоках от глаз. */
    static Vector3f place(int i, int n, double yaw, double sec) {
        double a = yaw + (n < 2 ? 0 : (i / (n - 1.0) - .5) * 1.7) + .07 * Math.sin(sec * .5 + i * 2.1), r = 1.5 + .12 * Math.sin(sec * .4 + i);
        return new Vector3f((float) (Math.sin(a) * r), (float) (-.12 + .22 * hash(i, 3) + .07 * Math.sin(sec * 1.1 + i * 1.7)), (float) (Math.cos(a) * r));
    }

    private static void dot(VertexConsumer vc, Vector3f c, Vector3f right, Vector3f up, double x, double y, double size, double a, int rgb) {
        PointReply.dot(vc, new Vector3f(c).fma((float) (x * PX), right).fma((float) (y * PX), up), right, up, size * PX * 16, argb(a, rgb));
    }

    /** Дымка за предметом. age — секунды с появления; aim 0…1 — наведён. */
    static void back(VertexConsumer vc, Vector3f c, Vector3f right, Vector3f up, double age, double aim) {
        double r = R * size(age, aim);
        for (int x = -R - 2; x <= R + 2; x++) for (int y = -R - 2; y <= R + 2; y++) if (Math.hypot(x, y) < r) dot(vc, c, right, up, x, y, 1, .3 + .15 * aim, mix(DEEP, MID, .5 + y / 20.0));
    }

    /** Плёнка: ободок, блик, переливы. */
    static void front(VertexConsumer vc, Vector3f c, Vector3f right, Vector3f up, double age, double aim) {
        double r = R * size(age, aim);
        for (int x = -R - 2; x <= R + 2; x++) for (int y = -R - 2; y <= R + 2; y++) {
            double d = Math.hypot(x, y), q = Math.atan2(y, x), shine = .5 + .5 * Math.sin(q * 2 + age * 1.6);
            if (d >= r + .5 || d < r - 2.4) continue;
            boolean rim = d >= r - .75;
            dot(vc, c, right, up, x, y, 1, rim ? .95 : .3 + .25 * aim, rim ? mix(mix(MID, HOT, shine), 0xFFFFFF, .6 * aim) : HOT);
        }
        int[][] gloss = {{-4, 4}, {-5, 3}, {-3, 5}, {-5, 2}, {4, -4}};
        for (int[] g : gloss) dot(vc, c, right, up, g[0], g[1], 1, .95, 0xFFFFFF);
    }

    /** Размер: выпрыгивает, дышит, при наведении больше. */
    static double size(double age, double aim) {
        double f = Math.min(1, age / .25);
        return (f < .7 ? f / .7 * 1.12 : 1.12 - .12 * (f - .7) / .3) * (1 + .03 * Math.sin(age * 2.4)) * (1 + .15 * aim);
    }

    /** Лопнул sec назад. */
    static void pop(VertexConsumer vc, Vector3f c, Vector3f right, Vector3f up, double sec, int seed) {
        if (sec < 0 || sec >= POP) return;
        double f = sec / POP, r = R * (1.1 + .9 * (1 - (1 - f) * (1 - f)));
        for (int i = 0; i < 44; i++) {
            double q = TAU * i / 44;
            if (hash(i, seed) > f) dot(vc, c, right, up, Math.round(Math.cos(q) * r), Math.round(Math.sin(q) * r), 1.2, 1 - ease(f), i % 3 == 0 ? 0xFFFFFF : HOT);
        }
        for (int i = 0; i < 16; i++) {
            double q = hash(i, seed, 1) * TAU, d = R * (.8 + 1.9 * hash(i, seed, 2) * f);
            dot(vc, c, right, up, Math.cos(q) * d, Math.sin(q) * d - 7 * f * f, 1.8 * (1 - .6 * f), 1 - f, i % 2 == 0 ? HOT : MID);
        }
    }
}
