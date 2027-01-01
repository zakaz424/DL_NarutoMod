package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.DEEP;
import static net.chakrajutsu.client.ChakraPixels.HOT;
import static net.chakrajutsu.client.ChakraPixels.MID;
import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.floor;
import static net.chakrajutsu.client.ChakraPixels.hash;
import static net.chakrajutsu.client.ChakraPixels.mix;
import static net.chakrajutsu.client.PointReply.ease;
import static net.chakrajutsu.client.PointScenes.WHITE;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Одиночные печати (0.9.1.11): грубо и понятно на вид. hold — пока заряд ждёт или действует, use — миг, когда он сработал. Образы те же, что в откликах
 * точек (PointScenes), чтобы печать и точка связались в голове. Дракон — ползунок в интерфейсе, здесь его только видно по ровным точкам. Классов игры здесь нет.
 */
final class SoloShapes {
    static final double USE = .9;

    private final PointScenes s;
    private final VertexConsumer vc;
    private final Matrix4f[] parts;
    private final Vector3f right, up;
    private final boolean own;
    private final double sec;

    /** Как у PointReply.draw; sec — секунды от сложенной печати (hold) или от срабатывания (use). */
    SoloShapes(VertexConsumer vc, Matrix4f[] parts, Matrix4f root, Vector3f right, Vector3f up, boolean own, double sec) {
        s = new PointScenes(vc, parts, root, right, up, own, Math.min(sec, 1.5));
        this.vc = vc;
        this.parts = parts;
        this.right = right;
        this.up = up;
        this.own = own;
        this.sec = sec;
    }

    /** Ладонь или место правой руки перед глазами. */
    private Vector3f hand(double along) {
        return own ? s.eye(.42 - along * .012, -.42 + along * .035, .9 + along * .012) : PointReply.at(parts, 2, -1, 10.5 + along, 0);
    }

    void hold(int seal) {
        double a = ease(sec / .15), k = own ? .55 : 1, calm = own ? a * (1 - .75 * ease((sec - .9) / .5)) : a; // calm — из глаз бледнеет, чтобы не мешать смотреть
        switch (seal) {
            case 2 -> { // Тигр: ноги в пружинах чакры
                for (int i = 0; i < 44; i++) {
                    double f = i / 44.0, q = f * TAU * 3.5 - sec * 11, r = 2.9 + .5 * Math.sin(sec * 9);
                    for (int leg = -2; leg <= 2; leg += 4) s.dot(s.at(leg + Math.cos(q) * r, 23.4 - 11 * f, Math.sin(q) * r), 1.25, a * (.95 - .5 * f), i % 6 == floor(sec * 14) % 6 ? WHITE : i % 2 == 0 ? HOT : MID);
                }
                s.ring(0, 0, 9 + 2 * Math.sin(sec * 9), .7 * a, MID, 3);
            }
            case 5 -> { // Змея: подошвы светятся и липнут нитями
                for (int leg = -2; leg <= 2; leg += 4) for (int i = -2; i <= 2; i++) for (int j = -3; j <= 2; j++) s.tile(leg + i * 1.05, 23.7, j * 1.05, 1.1, false, a * (hash(i, j, floor(sec * 8)) > .3 ? .95 : .5), (i + j) % 2 == 0 ? HOT : MID);
                for (int i = 0; i < 14; i++) {
                    double q = TAU * i / 14, r = 4 + 3 * hash(i, 4) + Math.sin(sec * 6 + i);
                    for (int j = 0; j < 4; j++) s.tile(Math.cos(q) * (r - j) * 1.4, 23.75, Math.sin(q) * (r - j), 1, false, a * (.3 + .2 * j), j == 3 ? HOT : MID);
                }
            }
            case 10 -> PointReply.shield(vc, parts, sec + .62, -1, calm); // Собака: щит ждёт удара
            case 1 -> { // Бык: ряд сердец вокруг тела
                for (int i = 0; i < 9; i++) {
                    double q = (i - 4) * .37, r = own ? 17 : 14;
                    s.heart(s.at(Math.sin(q) * r, own ? 8 : 6 - 1.5 * Math.sin(sec * 5 + i * .7), -Math.cos(q) * r), .8, calm, 0xFFD140, 0xFFF2B0);
                }
            }
            case 11 -> { // Кабан: на кулаке глыба чакры
                Vector3f c = hand(own ? 4 : 1);
                for (int i = 0; i < 60; i++) {
                    double x = hash(i, 1) * 2 - 1, y = hash(i, 2) * 2 - 1, r = (own ? 3.6 : 4.6) * (1 + .12 * Math.sin(sec * 16 + i));
                    if (Math.max(Math.abs(x), Math.abs(y)) < .45) continue;
                    s.dot(new Vector3f(c).fma((float) (x * r / 16), right).fma((float) (y * r / 16), up), 1.5 * k, a * .95, i % 4 == floor(sec * 12) % 4 ? WHITE : i % 2 == 0 ? HOT : DEEP);
                }
                s.dot(c, 7 * k, .4 * a, MID);
            }
            case 8 -> { // Обезьяна: клинок из ладони
                int n = (int) (17 * a);
                for (int i = 0; i < n; i++) {
                    double w = (i > 14 ? .9 : 2.1) * k;
                    s.dot(hand(i), w * 1.7, .35, DEEP);
                    s.dot(hand(i), w, .75 + .25 * Math.sin(sec * 30 + i), i == n - 1 || i % 5 == floor(sec * 18) % 5 ? WHITE : HOT);
                }
            }
            case 6 -> { // Лошадь: стук сердца и ветер мимо
                double beat = Math.pow(Math.max(0, 1 - sec * 2.6 % 1 * 1.6), 2);
                s.heart(own ? s.eye(0, -.34, 1) : s.at(0, 4, -5), k * 1.05 * (1 + .5 * beat), a, mix(0x2E8CFF, WHITE, beat * .7), WHITE);
                for (int i = 0; i < 26; i++) {
                    double f = (sec * (2.2 + hash(i, 1)) + hash(i, 2)) % 1, q = hash(i, 3) * TAU, r = 13 + 10 * hash(i, 4);
                    for (int j = 0; j < 8; j++) s.dot(s.at(Math.cos(q) * r, 8 + Math.sin(q) * r * .8, -46 + 92 * f - j * 1.5), 1, a * Math.sin(Math.PI * f) * (1 - j / 8.0), j == 0 ? WHITE : HOT);
                }
            }
            case 0 -> { // Крыса: от тебя осталась редкая рябь
                for (int i = 0; i < 26; i++) {
                    double f = (sec * .9 + hash(i, 1)) % 1, q = hash(i, 2) * TAU, r = own ? 15 : 6;
                    s.dot(s.at(Math.cos(q) * r, 22 - 30 * hash(i, 3) - 5 * f, Math.sin(q) * r), 1.1 * (1 - f), .7 * a * (1 - f), i % 2 == 0 ? DEEP : 0x22305A);
                }
            }
            case 4 -> { // Дракон: точки горят ровно
                if (!own) for (float[][] p : PointReply.POINTS) for (float[] g : p) PointReply.point(vc, PointReply.at(parts, (int) g[0], g[1], g[2], g[3]), right, up, 1.1, .9 * a);
            }
            default -> { }
        }
    }

    /** Сработал. Баран, Птица и Заяц действуют сразу: у них use — само действие (Птица и Заяц рисуются сценкой точки). */
    void use(int seal) {
        double a = 1 - ease((sec - .25) / (USE - .25));
        if (sec < 0 || sec > USE) return;
        switch (seal) {
            case 2 -> { // рывок: тройное кольцо и столб
                for (int i = 0; i < 3; i++) s.ring(0, 0, (30 + 14 * i) * (1 - Math.exp(-6 * sec)), a, i == 0 ? WHITE : i == 1 ? HOT : MID, i);
                for (int i = 0; i < 60; i++) {
                    double q = hash(i, 1) * TAU, r = 3 + 26 * hash(i, 2) * (1 - Math.exp(-5 * sec));
                    s.dot(s.at(Math.cos(q) * r, 23 - 20 * hash(i, 3) * Math.sin(Math.PI * Math.min(1, sec / .6)), Math.sin(q) * r), 2 * (1 - sec / USE) + .5, a, i % 3 == 0 ? WHITE : HOT);
                }
            }
            case 10 -> { // удар отскочил
                PointReply.shield(vc, parts, sec + 1, sec, a);
                s.shards(s.at(0, 4.5, -8.5), sec / .6, 20, 30, HOT);
            }
            case 1 -> { // сердце разбилось
                s.shards(s.at(0, own ? 8 : 6, -15), sec / .6, 14, 26, 0xFFD140);
            }
            case 11, 8 -> { // удар: круг поперёк; у Обезьяны — разрез
                Vector3f c = s.at(0, 5, -26);
                s.shards(c, sec / .6, seal == 11 ? 30 : 18, 34, HOT);
                if (seal == 11) for (int j = 0; j < 2; j++) for (int i = 0; i < 64; i++) {
                    double r = 30 * (1 - Math.exp(-7 * (sec - j * .07))), q = TAU * i / 64;
                    if (r > 0) s.tile(Math.cos(q) * r, 5 + Math.sin(q) * r, -26, 1.9, true, a * (1 - .4 * j), j == 0 ? WHITE : MID);
                }
                else for (int i = 0; i < 46 * Math.min(1, sec / .12); i++) {
                    double q = -1.25 + i * 2.5 / 46, thick = 4 * Math.sin(Math.PI * i / 46);
                    for (int j = 0; j < thick + 1; j++) s.dot(s.at(4 - Math.cos(q) * 5, 5 + Math.sin(q) * 18, -14 - Math.cos(q) * (14 - j)), 1.25, a * (1 - .2 * j), j == 0 ? WHITE : j < 3 ? HOT : MID);
                }
            }
            case 7 -> { // Баран: один глубокий вдох
                Vector3f c = own ? s.at(0, 6, -17) : s.at(0, 5, -3);
                for (int i = 0; i < 110; i++) {
                    double f = (sec - .3 * hash(i, 1)) / .45;
                    if (f <= 0 || f >= 1) continue;
                    double q = hash(i, 2) * TAU + 2.5 * f, r = (26 + 24 * hash(i, 4)) * (1 - f * f) / 16;
                    for (int j = 0; j < 4; j++) s.dot(new Vector3f(c).add((float) (Math.cos(q - j * .06) * r), (float) ((hash(i, 3) - .5) * 1.5 * r), (float) (Math.sin(q - j * .06) * r)), 1.5 - .3 * j, Math.min(1, f * 5) * (1 - .22 * j), j == 0 ? WHITE : j == 1 ? HOT : MID);
                }
                double flash = Math.max(0, 1 - Math.abs(sec - .55) / .25);
                s.dot(c, 9 * flash, .5 * flash, MID);
                s.dot(new Vector3f(c).mul(.995f), 5 * flash, flash, WHITE);
                if (!own) s.body(0, 0, 0, .5, .8 * flash, HOT);
            }
            default -> { }
        }
    }
}
