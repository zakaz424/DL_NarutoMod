package net.chakrajutsu.client;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Рисует руки в печати по SealPose: от третьего лица у игроков и двойников, от первого лица и в колесе печатей.
 * Настройка «Руки в печатях»: силуэт из кубиков модели или объёмный рисунок печати вместо кистей.
 */
final class SealHands {
    /** Печати, которых это касается: всё, кроме чакры в руке и зацепа. */
    static boolean draws(int mode) {
        return mode != net.chakrajutsu.network.HandPosePayload.NONE && mode != net.chakrajutsu.network.HandPosePayload.GRAB && mode != net.chakrajutsu.network.HandPosePayload.HAND_FOCUS;
    }

    private static final class State {
        final SealPose pose;
        final SealPose.Hand[] placed = SealPose.pair();
        final Vector3f[] from = {new Vector3f(), new Vector3f()};
        /** Где у тела рисунок печати: присел, отклонился. */
        final Matrix4f card = new Matrix4f();
        long last;

        State(boolean eyes) {
            pose = new SealPose(eyes);
        }

        SealPose.Hand[] step(int to) {
            long now = Util.getMillis();
            float dt = last == 0 ? 0f : Math.min(.5f, (now - last) / 1000f);
            if (dt > .2f) pose.reset();
            last = now;
            pose.plate = ClientConfig.sealArms() == Look.PICTURE;
            return pose.step(dt, to);
        }
    }

    /** Чем показаны кисти в печати. */
    public enum Look implements net.neoforged.neoforge.common.TranslatableEnum {
        SILHOUETTE, PICTURE;

        @Override
        public net.minecraft.network.chat.Component getTranslatedName() {
            return net.minecraft.network.chat.Component.translatable("config.chakrajutsu.seal_arms." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();
    private static final State EYES = new State(true);

    private static State state(LivingEntity who) {
        return STATES.computeIfAbsent(who, k -> new State(false));
    }

    // ---- от третьего лица

    /** Руки до печати стояли так (их только что поставила ходьба): отсюда начинается первая печать, сюда же вернутся. */
    static void live(PlayerModel<?> m, LivingEntity who) {
        State s = state(who);
        for (int i = 0; i < 2; i++) {
            ModelPart arm = i == SealPose.RIGHT ? m.rightArm : m.leftArm;
            Quaternionf q = new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot);
            Vector3f y = q.transform(new Vector3f(0f, 1f, 0f)), z = q.transform(new Vector3f(0f, 0f, -1f));
            float cx = (i == SealPose.RIGHT ? -1f : 1f), up = low(m, arm);
            Vector3f at = new Vector3f(y).mul(7f).add(q.transform(new Vector3f(cx, 0f, 0f))).add(arm.x, arm.y - up, arm.z);
            at.set(at.x, 24f - at.y, -at.z);
            y.set(y.x, -y.y, -y.z);
            z.set(z.x, -z.y, -z.z);
            s.pose.live(i, at, new Quaternionf().setFromNormalized(new org.joml.Matrix3f(new Vector3f(y).cross(z), y, z)));
        }
    }

    /** На сколько плечо ниже обычного (присел). */
    private static float low(PlayerModel<?> m, ModelPart arm) {
        return arm.y - arm.getInitialPose().y;
    }

    /** Поза вдоха и выдоха сама двигает плечи, поэтому присел ли он, по ним уже не видно. */
    private static float low(PlayerModel<?> m, ModelPart arm, BreathPose breath) {
        return breath == null ? low(m, arm) : m.crouching ? 3.2f : 0f;
    }

    /** Печать кончилась, руки ещё опускаются. */
    static boolean leaving(LivingEntity who) {
        State s = STATES.get(who);
        return s != null && s.pose.busy() && Util.getMillis() - s.last < 200;
    }

    /** Ставит руки печати pose (SealPose.DOWN — опускаются) и сами руки модели: по ним идут рукава брони. */
    static void place(PlayerModel<?> m, LivingEntity who, int pose, int only, boolean shakes) {
        State s = state(who);
        SealPose.Hand[] h = s.step(pose);
        float look = m.head.xRot;
        // Руки немного следуют за взглядом, вниз — меньше, чтобы не уйти в живот.
        float tilt = pose == SealPose.DOWN ? 0f : (look < 0f ? .3f : .12f) * look * s.pose.arrived();
        Quaternionf q = new Quaternionf().rotationX(tilt);
        BreathPose breath = BreathAnim.of(who);
        // Рука у рта держится за головой, куда бы та ни смотрела.
        float mouth = s.pose.mouth();
        Quaternionf gaze = new Quaternionf().rotationZYX(0f, m.head.yRot, breath == null ? look : look - breath.nod);
        gaze.set(gaze.x, -gaze.y, -gaze.z, gaze.w);
        Quaternionf nod = new Quaternionf().slerp(gaze, mouth);
        q.slerp(new Quaternionf(), mouth);
        if (pose == SealPose.MOUTH && only < 0) h = new SealPose.Hand[]{h[SealPose.RIGHT], SealPose.mirror(h[SealPose.RIGHT])};
        int blows = only < 0 ? SealPose.LEFT : SealPose.RIGHT;
        s.card.identity();
        if (breath != null) s.card.mul(breath.carry());
        s.card.translate(0f, -low(m, m.rightArm, breath), 0f);
        float t = Util.getMillis() / 1000f;
        for (int i = 0; i < 2; i++) {
            boolean right = i == SealPose.RIGHT;
            ModelPart arm = right ? m.rightArm : m.leftArm;
            float down = low(m, arm, breath);
            SealPose.Hand to = s.placed[i].set(h[i]);
            to.at.sub(0f, 22f, 0f).rotate(q).add(0f, 22f - down, 0f);
            to.turn.premul(q);
            to.elbow.rotate(q);
            if (i == blows && mouth > 0f) {
                to.at.sub(0f, 24f - down, 0f).rotate(nod).add(0f, 24f - down, 0f);
                to.turn.premul(nod);
                to.elbow.rotate(nod);
            }
            if (shakes) to.at.add(.07f * (float) Math.sin(t * 53f + i), .07f * (float) Math.sin(t * 61f), 0f);
            s.from[i].set(right ? -5f : 5f, 24f - arm.getInitialPose().y - down, 0f);
            if (breath != null) breath.arm(right, s.from[i], to, s.pose.plate ? 0f : 1f - mouth);
            if (only != 0 && right != only > 0) continue;
            Vector3f[] bones = SealPose.elbow(s.from[i], to.at, to.elbow);
            BijuGait.Part part = new BijuGait.Part();
            Vector3f end = new Vector3f(to.at).sub(bones[1]).normalize(6f).add(bones[1]);
            BijuGait.limb(part, new Quaternionf(), new Vector3f(bones[0]), end, to.elbow, true, 0f, 0f);
            arm.setPos(part.at.x, part.at.y, part.at.z);
            BijuPose.turn(arm, 1f, part.turn);
            ((BendPart) (Object) arm).chakrajutsu$cubes(part.bend, BijuGait.ELBOW, 1.2f, 0f, 0f);
        }
    }

    /** Руки, поставленные place, — в пространстве модели. */
    static void render(PoseStack ps, MultiBufferSource buffers, int light, int overlay, PlayerSkin look, boolean sleeves, LivingEntity who, int only) {
        State s = state(who);
        Matrix4f to = new Matrix4f().translation(0f, 1.5f, 0f).scale(1f / 16f).rotateX((float) Math.PI);
        draw(ps.last(), to, buffers, light, overlay, look, sleeves, s.pose, s.placed, s.from, s.card, only);
    }

    /** Пространство кисти для перчатки чакры, поверх пространства модели. */
    static void toGlove(PoseStack ps, LivingEntity who, int side, boolean slim) {
        Matrix4f to = new Matrix4f().translation(0f, 1.5f, 0f).scale(1f / 16f).rotateX((float) Math.PI);
        ps.last().pose().mul(to).mul(SealPose.glove(state(who).placed[side > 0 ? SealPose.RIGHT : SealPose.LEFT], side > 0, slim)).scale(16f);
    }

    // ---- от первого лица

    /** Глаз: где он в пространстве SealPose и насколько клонится вниз; поле зрения руки в игре — 70 градусов. */
    private static final Matrix4f VIEW = eye(1.79f, 1f / 16f, 0f, -.3f);
    /** Рисунок печати дальше от глаз и ниже: не закрывает прицел. */
    private static final Matrix4f VIEW_PICTURE = eye(1.79f, 1f / 16f, -.39f, -.5f);

    private static Matrix4f view() {
        return ClientConfig.sealArms() == Look.PICTURE ? VIEW_PICTURE : VIEW;
    }

    /** Картинка в колесе: те же руки, середина кистей в середине картинки. */
    private static final float ICON = .05f;

    private static Matrix4f eye(float closer, float size, float up, float away) {
        Vector3f f = new Vector3f(0f, -4f, 12f).normalize(), from = new Vector3f(0f, 23.6f, -7f).fma(closer, f), u = new Vector3f(0f, f.z, -f.y);
        // Строки: вправо, вверх, назад.
        Matrix4f m = new Matrix4f(-1f, 0f, 0f, 0f, 0f, u.y, -f.y, 0f, 0f, u.z, -f.z, 0f, from.x, -u.dot(from), f.dot(from), 1f);
        return new Matrix4f().translation(0f, up, away).scale(size).mul(m);
    }

    private static SealPose.Hand[] seen = SealPose.pair();

    /** Раз за кадр; true — руки печати ещё в кадре. */
    static boolean eyes(int pose, boolean shakes) {
        SealPose.Hand[] h = EYES.step(pose);
        float t = Util.getMillis() / 1000f;
        for (int i = 0; i < 2; i++) {
            seen[i].set(h[i]);
            if (shakes) seen[i].at.add(.05f * (float) Math.sin(t * 53f + i), .06f * (float) Math.sin(t * 61f), 0f);
        }
        return EYES.pose.busy();
    }

    /** only — одна рука (1 — правая, −1 — левая), 0 — обе. */
    static void renderEyes(PoseStack ps, MultiBufferSource buffers, int light, int overlay, PlayerSkin look, boolean sleeves, int only) {
        if (EYES.pose.pose() == SealPose.MOUTH) {
            if (only < 0) seen[SealPose.LEFT].set(SealPose.mirror(seen[SealPose.RIGHT]));
            else if (EYES.pose.arrived() >= 1f) only = 1; // левая ушла вниз из кадра
        }
        draw(ps.last(), view(), buffers, light, overlay, look, sleeves, EYES.pose, seen, null, null, only);
    }

    static void toGloveEyes(PoseStack ps, int side, boolean slim) {
        ps.last().pose().mul(view()).mul(SealPose.glove(seen[side > 0 ? SealPose.RIGHT : SealPose.LEFT], side > 0, slim)).scale(16f);
    }

    /** Печать картинкой в колесе: середина рук на высоте middle. */
    static void icon(PoseStack ps, MultiBufferSource buffers, int light, int overlay, PlayerSkin look, boolean sleeves, int seal, float middle) {
        SealPose.Hand[] h = SealPose.of(seal, true, false);
        Vector3f mid = new Vector3f(h[0].at).add(h[1].at).mul(.5f);
        Matrix4f to = eye(0f, ICON, 0f, 0f);
        Vector3f at = to.transformPosition(mid);
        draw(ps.last(), new Matrix4f().translation(-at.x, middle - at.y, -.5f - at.z).mul(to), buffers, light, overlay, look, sleeves, null, h, null, null, 0);
    }

    // ---- общее

    private static void draw(PoseStack.Pose ps, Matrix4f to, MultiBufferSource buffers, int light, int overlay, PlayerSkin look, boolean sleeves, SealPose pose,
                             SealPose.Hand[] h, Vector3f[] from, Matrix4f body, int only) {
        boolean slim = look.model() == PlayerSkin.Model.SLIM;
        int card = pose == null || only != 0 ? -1 : pose.card();
        for (int layer = 0; layer < (sleeves ? 2 : 1); layer++) {
            VertexConsumer out = buffers.getBuffer(layer == 0 ? RenderType.entityCutoutNoCull(look.texture()) : RenderType.entityTranslucent(look.texture()));
            SealPose.Quads quads = quads(out, ps, to, light, overlay, 64f);
            for (int i = 0; i < 2; i++) {
                if (only != 0 && (i == SealPose.RIGHT) != only > 0) continue;
                Vector3f start = null, joint;
                if (from == null) {
                    joint = SealPose.behind(h[i], i);
                    if (pose != null) joint.sub(h[i].at).mul(pose.plate ? 2.2f : 1.7f).add(h[i].at); // руки дальше от глаз: предплечье всё равно уходит за край кадра
                }
                else {
                    Vector3f[] bones = SealPose.elbow(from[i], h[i].at, h[i].elbow);
                    start = bones[0];
                    joint = bones[1];
                }
                SealPose.limb(quads, i == SealPose.RIGHT, slim, start, joint, h[i].at, h[i].turn, layer == 1, card < 0);
            }
        }
        if (card < 0) return;
        float hit = pose.since() >= 0f ? (float) Math.exp(-28f * pose.since()) : 0f;
        Matrix4f at = new Matrix4f(to);
        if (body != null) at.mul(body);
        at.translate(0f, SealPose.PLATE_UP - .7f * hit, SealPose.PLATE_AHEAD).scale(.235f * (1f + .14f * hit));
        Plate plate = plate(card);
        plate.draw(quads(buffers.getBuffer(RenderType.entityCutoutNoCull(SealIcons.picture(card))), ps, at, light, overlay, plate.size));
    }

    private static SealPose.Quads quads(VertexConsumer out, PoseStack.Pose ps, Matrix4f to, int light, int overlay, float size) {
        Vector3f p = new Vector3f(), n = new Vector3f();
        return (a, b, c, d, u0, v0, u1, v1, normal) -> {
            to.transformDirection(n.set(normal)).normalize();
            Vector3f[] q = {a, b, c, d};
            for (int i = 0; i < 4; i++) {
                to.transformPosition(p.set(q[i]));
                out.addVertex(ps, p.x, p.y, p.z).setColor(-1).setUv((i == 0 || i == 3 ? u0 : u1) / size, (i < 2 ? v0 : v1) / size).setOverlay(overlay).setLight(light)
                        .setNormal(ps, n.x, n.y, n.z);
            }
        };
    }

    /** Рисунок печати как предмет в руке: лицо, изнанка и бока крайних точек. */
    private record Plate(int size, List<float[]> sides) {
        private static final float THICK = 3.2f;

        void draw(SealPose.Quads out) {
            float h = size / 2f, k = 48f / size;
            for (int s = 1; s >= -1; s -= 2) {
                float z = s * THICK;
                out.quad(new Vector3f(-h * k, h * k, z), new Vector3f(h * k, h * k, z), new Vector3f(h * k, -h * k, z), new Vector3f(-h * k, -h * k, z), 0f, 0f, size, size, new Vector3f(0f, 0f, s));
            }
            for (float[] e : sides) {
                float x0 = (e[0] - h) * k, y0 = (h - e[1]) * k, x1 = (e[2] - h) * k, y1 = (h - e[3]) * k;
                out.quad(new Vector3f(x0, y0, -THICK), new Vector3f(x0, y0, THICK), new Vector3f(x1, y1, THICK), new Vector3f(x1, y1, -THICK), e[4] + .3f, e[5] + .3f, e[4] + .7f, e[5] + .7f,
                        new Vector3f(e[6], e[7], 0f));
            }
        }
    }

    private static final Plate[] PLATES = new Plate[12];

    private static Plate plate(int seal) {
        if (PLATES[seal] != null) return PLATES[seal];
        ResourceLocation at = SealIcons.picture(seal);
        List<float[]> sides = new ArrayList<>();
        int size = 48;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(at); NativeImage image = NativeImage.read(in)) {
            size = image.getWidth();
            for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
                if (!solid(image, x, y)) continue;
                if (!solid(image, x - 1, y)) sides.add(new float[]{x, y, x, y + 1, x, y, -1, 0});
                if (!solid(image, x + 1, y)) sides.add(new float[]{x + 1, y, x + 1, y + 1, x, y, 1, 0});
                if (!solid(image, x, y - 1)) sides.add(new float[]{x, y, x + 1, y, x, y, 0, 1});
                if (!solid(image, x, y + 1)) sides.add(new float[]{x, y + 1, x + 1, y + 1, x, y, 0, -1});
            }
        } catch (java.io.IOException e) {
            sides.clear(); // нет картинки — только плоский лист
        }
        return PLATES[seal] = new Plate(size, sides);
    }

    private static boolean solid(NativeImage image, int x, int y) {
        return x >= 0 && y >= 0 && x < image.getWidth() && y < image.getHeight() && (image.getPixelRGBA(x, y) >>> 24) > 40;
    }

    private SealHands() {}
}
