package net.chakrajutsu.client;

import static net.chakrajutsu.client.ChakraPixels.TAU;
import static net.chakrajutsu.client.ChakraPixels.argb;
import static net.chakrajutsu.client.ChakraPixels.clamp;
import static net.chakrajutsu.client.ChakraPixels.floor;
import static net.chakrajutsu.client.ChakraPixels.hash;
import static net.chakrajutsu.client.ChakraPixels.lerp;
import static net.chakrajutsu.client.JutsuSheet.noise;
import static net.chakrajutsu.client.JutsuSheet.square;

import java.util.List;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Великий огненный шар из пикселей, в том же духе, что Расенган (JutsuShapes): сетка лицом к камере, раскалённая середина, вихри внутри, языки по краю.
 * Камера в начале координат, все размеры в блоках. Классов игры здесь нет: рисунок можно снять без запуска.
 */
final class FireShapes {
    /** Жар ступенями: от белого к тёмно-красному; порог, цвет, непрозрачность. */
    private static final double[] STEP = {.9, .72, .53, .36, .2, .08};
    private static final int[] HEAT = {0xFFFBE0, 0xFFE884, 0xFFBE38, 0xFF861E, 0xE64A10, 0xA81E08};
    private static final double[] SOLID = {1, 1, .97, .94, .88, .66};
    private static final float PX = 1 / 16f;
    /** Сколько импульсов в секунду уходит ото рта вперёд. */
    private static final double PULSE = 2.2;

    private FireShapes() {}

    private static final JutsuSheet SHEET = new JutsuSheet(STEP, HEAT, SOLID), LOW = new JutsuSheet(STEP, HEAT, SOLID), TAIL = new JutsuSheet(STEP, HEAT, SOLID);
    /** Сколько секунд за огнём держится след в воздухе и сколько догорает земля, где он прошёл. */
    static final double TRAIL = .42, SCORCH = .7;

    // ------------------------------------------------------------------ шар

    private static final Vector3f EAST = new Vector3f(1, 0, 0), SOUTH = new Vector3f(0, 0, 1);

    /** Высота пола в точке мира или NaN, если пола рядом нет. */
    interface Floor {
        double at(double x, double z);
    }

    /** Где огонь был age секунд назад: рот и середина шара от нынешней камеры; spread — радиус шара без преграды: по земле растекается весь огонь. */
    record Pose(Vector3f mouth, Vector3f at, double r, double spread, double age) {}

    /** Радиус шара, который упёрся в преграду в hit блоках ото рта: чем ближе, тем меньше, чтобы не накрыть самого себя. */
    static double burst(double r, double hit) {
        return Math.min(r, .12 + .45 * hit);
    }

    /** На сколько при этом растекается по земле. */
    static double spill(double r, double hit) {
        return Math.min(r, .5 + .65 * hit);
    }

    /** Земля глазами камеры: высота пола относительно глаз в точке, заданной от глаз. */
    private record Earth(Floor floor, double eye, JutsuShapes.View v) {
        /** Высота точки над полом; пола нет — очень высоко. */
        double above(double x, double y, double z) {
            double g = floor.at(x + v.camX(), z + v.camZ());
            return Double.isNaN(g) ? 99 : y - (g - eye);
        }
    }

    /**
     * Шар целиком за один вызов. mouth — рот, at — середина шара, r — радиус (блоки); chaos — насколько рваный 0…1 (слабый контроль); out — распад 0…1,
     * меньше нуля — ещё дуют; near — свой шар от первого лица: прозрачнее, чтобы видеть врага. В игре тело считается отдельно (Tape), см. FireFx.
     */
    static void ball(VertexConsumer vc, JutsuShapes.View v, Vector3f mouth, Vector3f at, double r, double chaos, double out, boolean near, double t) {
        if (r < .05) return;
        Floor floor = (x, z) -> v.ground();
        light(vc, v, floor, 0, at, r, out, near);
        wake(vc, v, floor, 0, mouth, at, r, r, List.of(), out, near, t);
        flame(vc, v, floor, 0, mouth, at, r, chaos, out, near, t);
        embers(vc, v, at, new Vector3f(at).sub(mouth).normalize(), r, Math.max(0, out), t);
    }

    /** Отсвет на земле и ореол: рисуются под телом. eye — высота камеры: Floor отвечает высотой мира. */
    static void light(VertexConsumer vc, JutsuShapes.View v, Floor floor, double eye, Vector3f at, double r, double out, boolean near) {
        double gone = Math.max(0, out);
        shine(vc, v, floor, eye, at, r * (1 - gone));
        halo(vc, v, at, r * (1 + .25 * gone), (near ? .3 : .5) * (1 - gone));
    }

    /** Тело огня: самое дорогое, несколько миллисекунд. Сетка общая, поэтому звать только с одного потока. */
    static void flame(VertexConsumer vc, JutsuShapes.View v, Floor floor, double eye, Vector3f mouth, Vector3f at, double r, double chaos, double out, boolean near, double t) {
        double gone = Math.max(0, out), beat = beat(t);
        Vector3f dir = new Vector3f(at).sub(mouth);
        double far = dir.length();
        dir.normalize();
        body(vc, v, new Earth(floor, eye, v), new Body(mouth, dir, far, r, out < 0 ? 1 : Math.max(0, 1 - gone * 4), beat), chaos, gone, near ? .72 : 1, beat);
    }

    /** Рисунок сменяется 18 раз в секунду, как в аниме. */
    static double beat(double t) {
        return floor(t * 18) / 18.0;
    }

    /** Готовое тело: квадраты от рта, как их видели в миг расчёта. При рисовании поворачиваются за взглядом того, кто дует. */
    static final class Tape implements VertexConsumer {
        private final Vector3f mouth, dir;
        private float[] at = new float[1 << 14];
        private int[] color = new int[1 << 12];
        private int count;

        Tape(Vector3f mouth, Vector3f dir) {
            this.mouth = new Vector3f(mouth);
            this.dir = new Vector3f(dir);
        }

        /** То, что осталось в мире: только сдвиг на то, насколько с тех пор ушла камера. */
        void stay(VertexConsumer vc, Vector3f shift) {
            for (int i = 0; i < count; i++) vc.addVertex(at[i * 3] + shift.x, at[i * 3 + 1] + shift.y, at[i * 3 + 2] + shift.z).setColor(color[i]);
        }

        /**
         * Огонь на новом месте. turned — камера повернулась вместе с огнём (свой, от первого лица): поворачиваем как есть. Со стороны поворот раздвинул бы
         * пиксели разной глубины, и шар рассыпался на квадраты (хозяин 31.12), поэтому каждый сдвигается вбок по своему расстоянию от рта и чуть растёт.
         */
        void play(VertexConsumer vc, Vector3f mouth, Vector3f dir, boolean turned) {
            Vector3f p = new Vector3f();
            if (turned) {
                Quaternionf turn = new Quaternionf().rotationTo(this.dir, dir);
                for (int i = 0; i < count; i++) {
                    turn.transform(p.set(at[i * 3], at[i * 3 + 1], at[i * 3 + 2])).add(mouth);
                    vc.addVertex(p.x, p.y, p.z).setColor(color[i]);
                }
                return;
            }
            Vector3f way = new Vector3f(dir).sub(this.dir), c = new Vector3f(), to = new Vector3f();
            float grow = 1 + Math.min(1, way.length() * 3);
            for (int i = 0; i + 3 < count; i += 4) {
                int k = i * 3;
                c.set(at[k] + at[k + 6], at[k + 1] + at[k + 7], at[k + 2] + at[k + 8]).mul(.5f);
                to.set(c).fma(Math.max(0, c.dot(this.dir)), way).add(mouth);
                for (int j = 0; j < 12; j += 3) {
                    p.set(at[k + j], at[k + j + 1], at[k + j + 2]).sub(c).mul(grow).add(to);
                    vc.addVertex(p.x, p.y, p.z).setColor(color[i]);
                }
            }
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (count == color.length) {
                at = java.util.Arrays.copyOf(at, at.length * 2);
                color = java.util.Arrays.copyOf(color, color.length * 2);
            }
            if (count * 3 + 3 > at.length) at = java.util.Arrays.copyOf(at, at.length * 2);
            at[count * 3] = x - mouth.x;
            at[count * 3 + 1] = y - mouth.y;
            at[count * 3 + 2] = z - mouth.z;
            count++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int c) {
            color[count - 1] = c;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return setColor(a << 24 | r << 16 | g << 8 | b);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }

    /**
     * Струя и шар — одно тело вокруг оси ото рта к дальней точке: струя раструбом переходит в шар, стыка нет. s — путь вдоль оси, rho — от оси.
     * blow — сколько струи осталось 0…1.
     */
    private static final class Body {
        private static final int N = 96;
        final Vector3f mouth, dir;
        final double far, r;
        /** Толщина струи и добавка к глубине по пути 0…far: считаются раз за кадр, луч берёт готовое. */
        private final float[] neck = new float[N + 2], late = new float[N + 2];
        private final double cells;

        Body(Vector3f mouth, Vector3f dir, double far, double r, double blow, double t) {
            this.mouth = mouth;
            this.dir = dir;
            this.far = far;
            this.r = r;
            cells = N / far;
            for (int i = 0; i <= N + 1; i++) {
                double k = Math.min(1, i / (double) N), wave = .5 + .5 * Math.sin((k * far / r * 1.5 - t * PULSE) * TAU);
                // У рта узкая, к шару раскрывается; по ней вперёд бегут утолщения.
                neck[i] = (float) ((.07 + r * (.1 * Math.sqrt(k) + .74 * Math.pow(k, 2.9))) * (1 + .22 * (wave - .5) * (1 - k)) * blow);
                late[i] = (float) (.6 * Math.pow(k, 6));
            }
        }

        private double at(float[] a, double s) {
            double x = s <= 0 ? 0 : Math.min(N, s * cells);
            int i = (int) x;
            return a[i] + (a[i + 1] - a[i]) * (x - i);
        }

        double neck(double s) {
            return at(neck, s);
        }

        /** 0 в середине огня, 1 на краю. Меньшее из двух, но со сглаженным переходом; q — квадрат расстояния от оси. */
        double depth(double s, double q) {
            double ball = Math.sqrt((s - far) * (s - far) + q) / r;
            if (s < -.1 || s > far) return ball;
            double w = at(neck, s);
            if (w < .01) return ball;
            double tube = Math.sqrt(q / (w * w) + (s < 0 ? s * s * 100 : 0)) + at(late, s), h = Math.max(0, .4 - Math.abs(ball - tube)) * 2.5;
            return Math.min(ball, tube) - h * h * .1;
        }

        /** Сколько точно можно пройти по лучу, не задев огонь с языками. */
        double free(double s, double q) {
            double x = s - far, ball = Math.sqrt(x * x + q) - r * 1.4;
            if (x > 0) return ball;
            double w = at(neck, Math.min(far, s + r * .3));
            return Math.min(ball, (Math.sqrt(q) - w * 1.5) * .6);
        }

        /** Путь по поверхности в радиусах шара: по струе и до середины шара прямо, дальше по дуге к дальней точке. */
        double path(double s, double rho) {
            return s < far ? s / r : far / r + Math.atan2(s - far, Math.max(.001, rho));
        }

        double end() {
            return far / r + Math.PI / 2;
        }

        double width(double s) {
            double b = r * r - (s - far) * (s - far);
            return Math.max(b > 0 ? Math.sqrt(b) : 0, s < far ? neck(s) : 0);
        }
    }

    /** Весь огонь на одной сетке: в каждой клетке луч ищет поверхность, рисунок течёт по ней ото рта вперёд. */
    private static void body(VertexConsumer vc, JutsuShapes.View v, Earth earth, Body f, double chaos, double gone, double alpha, double t) {
        double r = f.r, far = f.far, look = Math.abs(f.dir.dot(v.back()));
        Vector3f o = new Vector3f(f.mouth).fma((float) lerp(look * look, (far + r) * .5, far), f.dir), q = new Vector3f(), a = new Vector3f(f.dir).cross(0, 1, 0);
        if (a.length() < .1f) a.set(1, 0, 0);
        a.normalize();
        Vector3f b = new Vector3f(f.dir).cross(a);
        double cell = Math.max(Math.max(PX, r / 23), (far + r) * .5 * (1 - look * look) / (JutsuSheet.N - 14)) * (o.length() > 40 ? 2 : 1);
        SHEET.begin(v, o, cell);
        // Какие клетки может задеть огонь.
        double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9;
        for (int i = 0; i <= 12; i++) {
            double s = (far + r * 1.5) * i / 12;
            q.set(f.mouth).fma((float) s, f.dir);
            double w = -q.dot(v.back());
            if (w < .4) continue;
            double k = SHEET.dist / w, m = (s < far - r * 1.4 ? f.neck(s) * 1.6 + .1 : r * 1.4) * k;
            q.mul((float) k).sub(o);
            double x = q.dot(v.right()), y = q.dot(v.up());
            x0 = Math.min(x0, x - m);
            x1 = Math.max(x1, x + m);
            y0 = Math.min(y0, y - m);
            y1 = Math.max(y1, y + m);
        }
        double md = f.mouth.dot(f.dir), mm = f.mouth.lengthSquared(), near = .7;
        double cc = mm + 2 * far * md + far * far, reach2 = Math.pow(1.45 + chaos * .25, 2);
        for (int j = Math.max(-JutsuSheet.N, floor(y0 / cell)); j <= Math.min(JutsuSheet.N - 1, floor(y1 / cell)); j++) for (int i = Math.max(-JutsuSheet.N, floor(x0 / cell)); i <= Math.min(JutsuSheet.N - 1, floor(x1 / cell)); i++) {
            q.set(o).fma((float) ((i + .5) * cell), v.right()).fma((float) ((j + .5) * cell), v.up()).normalize();
            // Вдоль луча: s = qd·l − md, квадрат расстояния до рта = l² − 2·l·qm + mm.
            double qd = q.dot(f.dir), qm = q.dot(f.mouth), mid = qm + far * qd, l0 = Math.max(near, mid - far - r * 1.5), l1 = mid + far + r * 1.5;
            // Мимо шара с языками — остаётся струя; мимо обоих — клетка пустая. Большинство лучей кончается здесь.
            double ql = q.dot(f.dir) * far + qm, miss = Math.max(0, cc - ql * ql), wide2 = r * r * reach2;
            double axis = 1 - qd * qd, sa = axis < 1e-4 ? far : Math.max(0, Math.min(far, (qd * qm - md) / axis)), la = Math.max(near, qm + sa * qd);
            double ls = qd * la - md, off = Math.sqrt(Math.max(0, la * la - 2 * la * qm + mm - ls * ls)), pipe = f.neck(Math.min(far, Math.max(sa, ls) + r * .35)) * 1.7 + .1;
            if (off > pipe) {
                if (miss >= wide2) continue;
                double half = Math.sqrt(wide2 - miss);
                l0 = Math.max(l0, ql - half);
                l1 = Math.min(l1, ql + half);
            }
            if (l1 <= l0) continue;
            double best = 9, at = 0, hit = -1, step = Math.min(r * .16, (l1 - l0) / 12);
            for (double l = l0; l <= l1; ) {
                double s = qd * l - md, w = Math.max(0, l * l - 2 * l * qm + mm - s * s), d = f.depth(s, w);
                if (d < best) {
                    best = d;
                    at = l;
                } else if (best < .55 && d > best + .1) break;
                if (hit < 0 && d < .97) hit = l;
                l += Math.max(step, f.free(s, w));
            }
            if (best > 1.6) continue;
            for (double h = step / 2; h > step / 5; h /= 2) for (int k = -1; k <= 1; k += 2) {
                double l = Math.max(near, at + h * k), s = qd * l - md, d = f.depth(s, Math.max(0, l * l - 2 * l * qm + mm - s * s));
                if (d < best) {
                    best = d;
                    at = l;
                }
            }
            if (hit < 0) hit = at;
            else for (int k = 0; k < 3; k++) {
                double l = Math.max(near, hit - step / (2 << k)), s = qd * l - md;
                if (f.depth(s, Math.max(0, l * l - 2 * l * qm + mm - s * s)) < .97) hit = l;
            }
            // Край: языки тянутся вперёд, у струи мелкие, у дальней стороны шара длинные.
            double s = qd * at - md, ea = q.dot(a) * at - f.mouth.dot(a), eb = q.dot(b) * at - f.mouth.dot(b), rho = Math.sqrt(ea * ea + eb * eb), ball = clamp((s - far + r * 1.3) / r), wide = Math.max(.12, lerp(ball, f.neck(s) * 1.3, r));
            double lee = clamp((s - far) / Math.max(.01, Math.sqrt((s - far) * (s - far) + rho * rho)) * .75 + .28);
            // Дальше края языкам не дотянуться.
            if (best > 1.45 + chaos * .25) continue;
            double tongue = noise(ea / wide * 4.2 + 9, eb / wide * 4.2, s / r * 1.5 - t * 3.4), small = noise(ea / wide * 5 + 3, eb / wide * 5, s / r * 4 - t * 6);
            double edge = .93 + (.08 + .34 * Math.pow(lee, 1.3)) * clamp((tongue - .3) * 1.9) * ball + lerp(ball, .5, .12) * (small - .5);
            edge += chaos * .5 * (noise(ea / r * 2.3 + 5, eb / r * 2.3 + t * 2.2, s / r * 2.3) - .55);
            double u = Math.max(0, best) / edge;
            if (u >= 1) continue;
            // Рисунок — в точке, где луч вошёл в огонь.
            s = qd * hit - md;
            ea = q.dot(a) * hit - f.mouth.dot(a);
            eb = q.dot(b) * hit - f.mouth.dot(b);
            rho = Math.max(.001, Math.sqrt(ea * ea + eb * eb));
            double way = f.path(s, rho), turn = way * .4, c = Math.cos(turn), z = Math.sin(turn), ex = (ea * c - eb * z) / rho, ez = (ea * z + eb * c) / rho;
            double warp = noise(ex * 1.7 + 4, way - t * 1.6, ez * 1.7), flow = noise(ex * 3 + warp, way * .85 - t * 2.9, ez * 3 + 7), fine = noise(ex * 6 + 11, way * 1.5 - t * 4.6, ez * 6);
            double heat = .71 + .28 * Math.exp(-way * 2.6) - .62 * u * u * (.8 + .2 * u) + (flow - .5) * (.95 - .3 * u) + (fine - .5) * .28;
            // Импульсы: раскалённые волны рождаются у рта и проходят всё тело до дальней точки.
            double wave = way * .55 - t * PULSE + (warp - .5) * .55;
            wave -= Math.floor(wave);
            heat += (.4 * wave * wave * wave * Math.sqrt(wave) - .09) * (1 - .45 * u);
            if (gone > 0) heat -= gone * 1.9 * noise(ea / r * 4, eb / r * 4, s / r * 4 - t * 2) + gone * .45;
            // У самой земли огонь рвётся языками, а не срезается по линейке; под землёй его нет: там он уже растёкся (wake).
            double px = q.x * hit, py = q.y * hit, pz = q.z * hit, high = earth.above(px, py, pz), band = r * .42;
            if (high < 0) continue;
            boolean torn = high < band;
            if (torn) heat -= Math.pow(1 - high / band, 1.4) * (.15 + 1.5 * noise((px + v.camX()) * 3 / r, (pz + v.camZ()) * 3 / r + (py - high) * .1, t * 2.4 - high * 3 / r));
            SHEET.put(i, j, Math.max(heat, u < .93 && gone == 0 && !torn ? .09 : 0), SHEET.dist + hit * q.dot(v.back()));
        }
        if (gone == 0) darts(f, a, b, v, t);
        SHEET.draw(vc, alpha);
    }

    // ------------------------------------------------------------------ земля и след

    /** Пятно, где огонь упёрся в землю: середина, радиус, сила 0…1 и куда дуло. */
    private record Spot(double x, double y, double z, double wide, double power, double dx, double dz, double r) {}

    private static Spot spot(Earth earth, Vector3f mouth, Vector3f at, double r, double spread, double power) {
        Vector3f dir = new Vector3f(at).sub(mouth), p = new Vector3f();
        double far = dir.length();
        dir.normalize();
        // Ось уходит в землю раньше середины шара: весь огонь растекается оттуда.
        for (int i = 1; i <= 32; i++) {
            double s = far * i / 32;
            p.set(mouth).fma((float) s, dir);
            double high = earth.above(p.x, p.y, p.z);
            if (high <= 0) return new Spot(p.x, p.y - high, p.z, r * (.35 + .6 * s / far), power, dir.x, dir.z, spread);
        }
        double high = earth.above(at.x, at.y, at.z) / r;
        if (high > 1.25) return null;
        return new Spot(at.x, at.y - high * r, at.z, r * Math.max(.3, Math.sqrt(Math.max(0, 1 - high * high))), power * clamp((1.25 - high) / .35), dir.x, dir.z, spread);
    }

    /**
     * То, что остаётся в мире и не поворачивается за головой: огонь, стелющийся по земле, и след в воздухе за повернувшимся шаром. Рисуется под телом.
     * past — где огонь был раньше, от свежего к старому.
     */
    static void wake(VertexConsumer vc, JutsuShapes.View v, Floor floor, double eye, Vector3f mouth, Vector3f at, double r, double spread, List<Pose> past, double out, boolean near, double t) {
        if (r < .05) return;
        Earth earth = new Earth(floor, eye, v);
        double beat = beat(t), left = 1 - Math.max(0, out), alpha = near ? .72 : 1;
        trail(vc, v, earth, mouth, at, r, past, left, alpha, beat);
        Spot[] spots = new Spot[8];
        int n = 0;
        Spot now = spot(earth, mouth, at, r, spread, left);
        if (now != null) spots[n++] = now;
        for (int i = 1; i < past.size() && n < spots.length; i += 2) {
            Pose p = past.get(i);
            Spot s = p.age >= SCORCH || p.r < .05 ? null : spot(earth, p.mouth, p.at, p.r * (1 - .3 * p.age / SCORCH), p.spread * (1 - .3 * p.age / SCORCH), left * .75 * (1 - p.age / SCORCH));
            if (s != null) spots[n++] = s;
        }
        if (n > 0) creep(vc, v, earth, spots, n, alpha, beat);
    }

    /** Насколько жарко на земле в точке: языки бегут от середины пятна наружу и дальше всего туда, куда дули. */
    private static double burn(Spot[] spots, int n, double x, double z, double t, double camX, double camZ) {
        double best = 0, fine = -1;
        for (int i = 0; i < n; i++) {
            Spot s = spots[i];
            double dx = x - s.x, dz = z - s.z, d = Math.sqrt(dx * dx + dz * dz), k = Math.max(.001, d), ox = dx / k, oz = dz / k;
            double a = 1 - (d - s.wide * .8) / (s.r * (.85 + .5 * (ox * s.dx + oz * s.dz)));
            // Дальше этого языкам не дотянуться, а более слабое пятно не перебьёт уже найденное.
            if (a <= .05 || (Math.min(1, a) * 1.15 + .52) * s.power <= best) continue;
            double lick = noise(ox * 4.5 + 30, oz * 4.5 + 30, d / s.r * 2 - t * 2.6);
            if (fine < 0) fine = noise((x + camX) * 5 / s.r, (z + camZ) * 5 / s.r, t * 3.2);
            best = Math.max(best, (Math.min(1, a) * 1.15 + (lick - .5) * 1.1 + (fine - .5) * .5 - .28) * s.power);
        }
        return best;
    }

    /** Стелющийся огонь: низкий слой языков на верхе блоков, той же сеткой пикселей, что и шар. */
    private static void creep(VertexConsumer vc, JutsuShapes.View v, Earth earth, Spot[] spots, int n, double alpha, double t) {
        double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9, y = 0, r = 0;
        for (int i = 0; i < n; i++) {
            Spot s = spots[i];
            double w = s.wide * .8 + s.r * 1.3;
            x0 = Math.min(x0, s.x - w);
            x1 = Math.max(x1, s.x + w);
            z0 = Math.min(z0, s.z - w);
            z1 = Math.max(z1, s.z + w);
            r = Math.max(r, s.r);
            y += s.y / n;
        }
        double tall = r * .4, wide = Math.hypot(x1 - x0, z1 - z0) / 2, px = 0, py = 0, qx = 0, qy = 0;
        Vector3f o = new Vector3f((float) (x0 + x1) / 2, (float) y, (float) (z0 + z1) / 2), q = new Vector3f(), c = new Vector3f(o);
        // Камера внутри пятна или пятно за спиной: плоскость сетки держим перед глазами.
        double deep = -o.dot(v.back());
        if (deep < wide * .5) o.fma((float) (deep - wide * .5), v.back());
        double cell = Math.max(PX, r / 23) * (o.length() > 40 ? 2 : 1);
        while (wide * 1.15 / cell > JutsuSheet.N * 1.6) cell *= 2;
        LOW.begin(v, o, cell);
        double cc = c.lengthSquared(), far = wide + 1;
        for (int j = -JutsuSheet.N; j < JutsuSheet.N; j++) for (int i = -JutsuSheet.N; i < JutsuSheet.N; i++) {
            q.set(o).fma((float) ((i + .5) * cell), v.right()).fma((float) ((j + .5) * cell), v.up()).normalize();
            // Луч сквозь плоский слой у земли, где может гореть.
            double ql = q.dot(c), miss = cc - ql * ql;
            if (miss >= far * far) continue;
            double half = Math.sqrt(far * far - Math.max(0, miss)), l0 = Math.max(.7, ql - half), l1 = ql + half, top = y + tall + 1.5, low = y - 2.5;
            if (Math.abs(q.y) > 1e-4) {
                double a = top / q.y, b = low / q.y;
                l0 = Math.max(l0, Math.min(a, b));
                l1 = Math.min(l1, Math.max(a, b));
            } else if (0 > top || 0 < low) continue;
            if (l1 <= l0) continue;
            double step = Math.max((l1 - l0) / 24, tall * .4), was = l0, best = 0, at = 0;
            for (double l = l0; l <= l1 + step; l += step) {
                double high = earth.above(q.x * l, q.y * l, q.z * l);
                boolean floor = high < 0;
                if (floor) { // нашли землю: точное место между двумя шагами
                    if (l == l0) break;
                    double a = was, b = l;
                    for (int k = 0; k < 6; k++) {
                        double m = (a + b) / 2;
                        if (earth.above(q.x * m, q.y * m, q.z * m) < 0) b = m;
                        else a = m;
                    }
                    l = a;
                    high = 0;
                }
                if (high < tall) {
                    double x = q.x * l, z = q.z * l, hot = burn(spots, n, x, z, t, v.camX(), v.camZ());
                    if (hot > .08) {
                        // Язык тем выше, чем жарче под ним; кончик холоднее.
                        double up = high / (tall * Math.min(1, hot * 1.3)), h = Math.min(.8, hot * .85) - up * up * .55;
                        if (alpha < 1) h -= clamp((2.4 - l) / 1.4) * .7; // своё пламя у самых глаз не заслоняет экран
                        if (up < 1 && h > best) {
                            best = h;
                            at = l;
                        }
                    }
                }
                if (floor) break;
                was = l;
            }
            // Клетка стоит лицом к глазу и нижней половиной уходила бы под землю: придвигаем её ровно настолько, чтобы не уходила.
            if (best > 0) LOW.put(i, j, best, LOW.dist + at * q.dot(v.back()) + .03 + Math.min(Math.min(1.2, at * .3), cell * at / LOW.dist * .6 / Math.max(.02, Math.abs(q.y))));
        }
        LOW.draw(vc, alpha);
    }

    private static final float[] NEAR = new float[JutsuSheet.W * JutsuSheet.W], DEEP = new float[JutsuSheet.W * JutsuSheet.W];
    private static final double[] PART = {1, .8, .6};

    /** След: где шар прошёл, ещё мгновение висят рвущиеся остывающие клочья. Без поворота его нет: сдвиг вдоль огня не считается. */
    private static void trail(VertexConsumer vc, JutsuShapes.View v, Earth earth, Vector3f mouth, Vector3f at, double r, List<Pose> past, double left, double alpha, double t) {
        if (past.isEmpty()) return;
        java.util.ArrayList<double[]> puffs = new java.util.ArrayList<>();
        Vector3f dir = new Vector3f(at).sub(mouth), p = new Vector3f(), b = new Vector3f(), side = new Vector3f();
        dir.normalize();
        double reach = 0, scale = Math.max(PX, r / 23) * (at.length() > 40 ? 2 : 1);
        TAIL.begin(v, at, scale);
        for (double part : PART) {
            Vector3f to = new Vector3f(mouth).lerp(at, (float) part);
            double size = part == 1 ? r : r * (.1 * Math.sqrt(part) + .74 * Math.pow(part, 2.9)), age = 0;
            for (Pose q : past) {
                p.set(q.mouth).lerp(q.at, (float) part);
                int n = Math.max(1, Math.min(10, (int) Math.ceil(p.distance(to) / Math.max(.1, size * .3))));
                for (int k = 1; k <= n; k++) {
                    double g = lerp(k / (double) n, age, q.age) / TRAIL;
                    if (g >= 1) break;
                    b.set(to).lerp(p, k / (float) n);
                    side.set(b).sub(mouth);
                    side.fma(-side.dot(dir), dir);
                    double moved = clamp((side.length() / Math.max(.1, size) - .12) / .4), rad = size * (.95 - .6 * g), deep = -b.dot(v.back());
                    if (moved <= 0 || deep < .7) continue;
                    double z = TAIL.dist / deep;
                    side.set(b).mul((float) z).sub(at);
                    double x = side.dot(v.right()), y = side.dot(v.up()) + g * r * .2 * z;
                    puffs.add(new double[] {x, y, rad * z, (1 - g) * moved, TAIL.dist - deep});
                    reach = Math.max(reach, Math.max(Math.abs(x), Math.abs(y)) + rad * z);
                }
                to.set(p);
                age = q.age;
                if (age >= TRAIL) break;
            }
        }
        if (puffs.isEmpty()) return;
        if (reach / scale > JutsuSheet.N) scale *= 2; // дальний край просто не рисуем: клетки ещё крупнее смотрятся чужими
        TAIL.begin(v, at, scale);
        int N = JutsuSheet.N, W = JutsuSheet.W, a0 = W, a1 = 0, b0 = W, b1 = 0;
        for (double[] f : puffs) {
            int i0 = Math.max(0, floor((f[0] - f[2]) / scale) + N), i1 = Math.min(W - 1, floor((f[0] + f[2]) / scale) + N), j0 = Math.max(0, floor((f[1] - f[2]) / scale) + N), j1 = Math.min(W - 1, floor((f[1] + f[2]) / scale) + N);
            for (int j = j0; j <= j1; j++) for (int i = i0; i <= i1; i++) {
                double dx = ((i - N + .5) * scale - f[0]) / f[2], dy = ((j - N + .5) * scale - f[1]) / f[2], d = dx * dx + dy * dy;
                if (d >= 1) continue;
                float h = (float) (Math.min(1, (1 - Math.sqrt(d)) * 2) * f[3]);
                int k = j * W + i;
                if (h <= NEAR[k]) continue;
                NEAR[k] = h;
                DEEP[k] = (float) f[4];
            }
            a0 = Math.min(a0, i0);
            a1 = Math.max(a1, i1);
            b0 = Math.min(b0, j0);
            b1 = Math.max(b1, j1);
        }
        double ball = at.lengthSquared(), hide = r * r * (alpha < 1 ? .7 : .45);
        for (int j = b0; j <= b1; j++) for (int i = a0; i <= a1; i++) {
            int k = j * W + i;
            double h = NEAR[k];
            if (h <= 0) continue;
            NEAR[k] = 0;
            p.set(at).fma((float) ((i - N + .5) * scale), v.right()).fma((float) ((j - N + .5) * scale), v.up());
            double c = p.dot(at);
            if (ball - c * c / p.lengthSquared() < hide) continue; // за самим шаром не видно
            p.mul((float) ((TAIL.dist - DEEP[k]) / TAIL.dist));
            double high = earth.above(p.x, p.y, p.z), x = (p.x + v.camX()) / r, z = (p.z + v.camZ()) / r, y = p.y / r;
            if (high < 0) continue;
            double heat = (h * 1.15 + (noise(x * 2.4, y * 2.4 - t * 1.5, z * 2.4) - .5) * 1.3 + (noise(x * 6, y * 6 - t * 3, z * 6) - .5) * .5 - .3) * left;
            if (high < r * .3) heat -= (1 - high / (r * .3)) * .3;
            TAIL.put(i - N, j - N, alpha < 1 ? Math.min(.62, heat * .72) : Math.min(.7, heat), DEEP[k]);
        }
        TAIL.draw(vc, alpha * .9);
    }

    /** Росчерки ото рта через весь шар к дальней точке: голова белая, хвост остывает. */
    private static void darts(Body f, Vector3f a, Vector3f b, JutsuShapes.View v, double t) {
        Vector3f p = new Vector3f(), out = new Vector3f();
        double end = f.end(), tail = 1.1;
        for (int h = 0; h < 17; h++) {
            double e = t * (.95 + .4 * hash(h, 1)) + hash(h, 2), id = h + 31 * Math.floor(e), head = (e - Math.floor(e)) * (end + tail), spin = hash(id, 3) * TAU, size = .72 + .24 * hash(id, 4);
            for (int i = 0; i <= 56; i++) {
                double k = i / 56.0, way = head - k * tail;
                if (way < .1 || way > end - .1) continue;
                double s = way * f.r < f.far ? way * f.r : f.far + f.r * Math.sin(way - f.far / f.r), g = spin + way * .4, w = f.width(s) * size;
                out.set(a).mul((float) Math.cos(g)).fma((float) -Math.sin(g), b);
                p.set(f.mouth).fma((float) s, f.dir).fma((float) w, out);
                double deep = -p.dot(v.back());
                if (deep < .7) continue;
                if (s > f.far - f.r) out.mul((float) w).fma((float) (s - f.far), f.dir);
                if (out.dot(p) > 0) continue;
                double z = SHEET.dist / deep, heat = 1 - k * .45;
                p.mul((float) z).sub(SHEET.o);
                int cx = floor(p.dot(v.right()) / SHEET.cell), cy = floor(p.dot(v.up()) / SHEET.cell);
                SHEET.put(cx, cy, heat, SHEET.dist - deep);
                if (k < .4) SHEET.put(cx, cy + 1, heat - .12, SHEET.dist - deep);
            }
        }
    }

    /** Свет вокруг шара ступенями. */
    private static void halo(VertexConsumer vc, JutsuShapes.View v, Vector3f at, double r, double al) {
        double s = r / 7, far = r * 2;
        Vector3f p = new Vector3f();
        for (int j = -14; j < 14; j++) for (int i = -14; i < 14; i++) {
            double x = (i + .5) * s, y = (j + .5) * s, k = Math.hypot(x, y) / far;
            if (k >= 1) continue;
            double a = floor(Math.pow(1 - k, 2) * 9 + .4) / 9.0 * al;
            if (a > .02) square(vc, p.set(at).fma((float) x, v.right()).fma((float) y, v.up()).fma((float) (-r * .3), v.back()), v.right(), v.up(), s / 2, argb(a, 0xFF5A14));
        }
    }

    /** Отсвет на земле под шаром: ложится на верх каждого блока. */
    private static void shine(VertexConsumer vc, JutsuShapes.View v, Floor floor, double eye, Vector3f at, double r) {
        if (r < .1) return;
        double far = r * 1.9, s = .25;
        int x0 = floor((at.x + v.camX()) / s), z0 = floor((at.z + v.camZ()) / s), n = (int) Math.ceil(far / s);
        Vector3f p = new Vector3f();
        for (int z = -n; z <= n; z++) for (int x = -n; x <= n; x++) {
            double k = Math.sqrt(x * x + z * z) * s / far;
            if (k >= 1) continue;
            double wx = (x0 + x + .5) * s, wz = (z0 + z + .5) * s, y = floor.at(wx, wz) - eye;
            if (Double.isNaN(y)) continue;
            double high = Math.max(0, at.y - y) / (r * 2);
            if (high >= 1) continue;
            double a = floor((1 - k) * 6 + .8 * hash(x0 + x, z0 + z)) / 6.0 * .55 * (1 - high);
            if (a > .02) square(vc, p.set((float) (wx - v.camX()), (float) (y + .02), (float) (wz - v.camZ())), EAST, SOUTH, s / 2, argb(a, k < .45 ? 0xFFA03A : 0xFF6A1C));
        }
    }

    /** Искры: срываются с языков, летят по ветру и гаснут. */
    static void embers(VertexConsumer vc, JutsuShapes.View v, Vector3f at, Vector3f dir, double r, double gone, double t) {
        Vector3f p = new Vector3f();
        for (int i = 0; i < 34; i++) {
            double f = t * (.8 + .7 * hash(i, 1)) + hash(i, 2), k = f - Math.floor(f), id = i + 71 * Math.floor(f);
            double h = hash(id, 3) * 2 - 1, a = hash(id, 4) * TAU, s = Math.sqrt(1 - h * h), o = r * (.95 + k * (.35 + 1.2 * gone));
            p.set(at).add((float) (Math.cos(a) * s * o), (float) (h * o), (float) (Math.sin(a) * s * o)).fma((float) (k * r * 1.3), dir);
            double size = PX * (r > 1.2 ? 1.5 : 1) * (hash(id, 5) > .7 ? 1.5 : 1) * (1 - k * .5);
            if (p.lengthSquared() < 6) continue;
            square(vc, p, v.right(), v.up(), size, argb((1 - k * k) * (1 - gone), k < .3 ? HEAT[1] : k < .65 ? HEAT[2] : HEAT[4]));
        }
    }
}
