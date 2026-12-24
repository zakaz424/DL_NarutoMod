package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Перо для пикселей в мире: вода (WaterShapes) и вспышки чакры (ChakraShapes). Точки мира переводит в координаты от камеры, пиксель — 1/16 блока.
 * Классов игры здесь нет: рисунок можно снять без запуска.
 */
final class PixelPen {
    static final float PX = 1 / 16f;
    static final Vector3f X = new Vector3f(1, 0, 0), Y = new Vector3f(0, 1, 0), Z = new Vector3f(0, 0, 1);

    private final Matrix4f m;
    private final double cx, cy, cz;
    /** Экран: вправо и вверх; across — вправо без наклона камеры, для всего, что стоит на земле. */
    final Vector3f right, up, across;
    /** Прозрачность и свет для того, что рисуется дальше. */
    double alpha = 1, shade = 1;
    VertexConsumer vc;
    private final Vector3f q = new Vector3f();

    PixelPen(Matrix4f m, double cx, double cy, double cz, Vector3f right, Vector3f up) {
        this.m = m;
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        this.right = right;
        this.up = up;
        Vector3f flat = new Vector3f(right.x, 0, right.z);
        across = flat.length() < .1f ? new Vector3f(right) : flat.normalize();
    }

    Vector3f at(double x, double y, double z) {
        return new Vector3f((float) (x - cx), (float) (y - cy), (float) (z - cz));
    }

    int color(double al, int rgb) {
        if (shade < 1) rgb = ChakraPixels.round((rgb >> 16 & 255) * shade) << 16 | ChakraPixels.round((rgb >> 8 & 255) * shade) << 8 | ChakraPixels.round((rgb & 255) * Math.min(1, shade * 1.12));
        return ChakraPixels.argb(al * alpha, rgb);
    }

    /** Прямоугольник от o: r0…r1 вдоль r и u0…u1 вдоль u, в блоках. */
    void rect(Vector3f o, Vector3f r, double r0, double r1, Vector3f u, double u0, double u1, int c) {
        for (int i = 0; i < 4; i++) {
            q.set(o).fma((float) (i == 1 || i == 2 ? r1 : r0), r).fma((float) (i > 1 ? u1 : u0), u);
            vc.addVertex(m, q.x, q.y, q.z).setColor(c);
        }
    }

    /** Квадрат в s пикселей с серединой o. */
    void square(Vector3f o, Vector3f r, Vector3f u, double s, double al, int rgb) {
        if (al <= .02) return;
        double h = s * PX / 2;
        rect(o, r, -h, h, u, -h, h, color(al, rgb));
    }

    /** Пиксель, лежащий на поверхности; привязан к сетке пикселей мира. */
    void flat(double x, double y, double z, double s, double al, int rgb) {
        square(at((Math.floor(x * 16) + .5) / 16, y, (Math.floor(z * 16) + .5) / 16), X, Z, s, al, rgb);
    }

    /** Пиксель лицом к камере, сдвинут от o на i вправо и j вверх (в пикселях). */
    void face(Vector3f o, double i, double j, double s, double al, int rgb) {
        square(new Vector3f(o).fma((float) (i * PX), right).fma((float) (j * PX), up), right, up, s, al, rgb);
    }

    /** Полоса строки j, клетки i0…i1: стоит вертикально, повёрнута к камере; клетка — cell блока. */
    void strip(Vector3f o, double i0, double i1, double j, double cell, double al, int rgb) {
        if (i1 - i0 < .01 || al <= .02) return;
        rect(o, across, i0 * cell, i1 * cell, Y, j * cell, (j + 1) * cell, color(al, rgb));
    }
}
