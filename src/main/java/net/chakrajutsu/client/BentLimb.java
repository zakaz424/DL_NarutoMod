package net.chakrajutsu.client;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Рука или нога, согнутая посередине (локоть, колено): верхняя и нижняя половины по 6 пикселей с текстурой скина игрока и
 * его верхним слоем. Верх ставит анимация, низ сгибается относительно него.
 */
final class BentLimb {
    private static final Set<Direction> SIDES = EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);
    private static final int HALF = 6;
    /** Верхняя половина заходит за сустав, чтобы на сгибе не было щели; на столько верхний слой скина шире тела. */
    private static final float OVER = 1.2f, WEAR = 0.25f;

    final ModelPart top, low;
    private final ModelPart wearTop, wearLow;
    /** Середина кисти или стопы относительно сустава (пиксели). */
    private final float endX;

    /** u, v и wu, wv — где на скине начинаются конечность и её верхний слой; x0, y0 — угол коробки относительно плеча или бедра; w — ширина. */
    private BentLimb(int u, int v, int wu, int wv, float x0, float y0, float w) {
        endX = x0 + w / 2f;
        low = new ModelPart(half(u, v, x0, 0f, w, 0f, true), Map.of());
        wearLow = new ModelPart(half(wu, wv, x0, 0f, w, WEAR, true), Map.of());
        top = new ModelPart(half(u, v, x0, y0, w, 0f, false), Map.of("low", low));
        wearTop = new ModelPart(half(wu, wv, x0, y0, w, WEAR, false), Map.of("low", wearLow));
        low.setPos(0f, y0 + HALF, 0f);
        wearLow.setPos(0f, y0 + HALF, 0f);
    }

    private static List<ModelPart.Cube> half(int u, int v, float x, float y, float w, float grow, boolean lower) {
        if (!lower) return List.of(cube(u, v, x, y, w, HALF + OVER, grow, EnumSet.allOf(Direction.class)));
        EnumSet<Direction> open = EnumSet.copyOf(SIDES);
        open.add(Direction.DOWN); // верх половины: у модели Y вниз
        return List.of(cube(u, v + HALF, x, y, w, HALF, grow, open), cube(u, v, x, y, w, HALF, grow, EnumSet.of(Direction.UP)));
    }

    private static ModelPart.Cube cube(int u, int v, float x, float y, float w, float h, float grow, Set<Direction> faces) {
        return new ModelPart.Cube(u, v, x, y, -2f, w, h, 4f, grow, grow, grow, false, 64f, 64f, faces);
    }

    private static final BentLimb[] ARMS = new BentLimb[4], LEGS = new BentLimb[2];

    static BentLimb arm(boolean right, boolean slim) {
        int i = (right ? 0 : 2) + (slim ? 1 : 0);
        if (ARMS[i] == null) {
            float w = slim ? 3 : 4, x0 = right ? (slim ? -2f : -3f) : -1f;
            ARMS[i] = right ? new BentLimb(40, 16, 40, 32, x0, -2f, w) : new BentLimb(32, 48, 48, 48, x0, -2f, w);
        }
        return ARMS[i];
    }

    static BentLimb leg(boolean right) {
        int i = right ? 0 : 1;
        if (LEGS[i] == null) LEGS[i] = right ? new BentLimb(0, 16, 0, 32, -2f, 0f, 4f) : new BentLimb(16, 48, 0, 48, -2f, 0f, 4f);
        return LEGS[i];
    }

    /** Плечо (бедро) — как у части модели from, дальше сгиб сустава (радианы). */
    void pose(ModelPart from, float x, float y, float z) {
        top.copyFrom(from);
        wearTop.copyFrom(from);
        low.setRotation(x, y, z);
        wearLow.setRotation(x, y, z);
    }

    /** Наклон верхней половины вперёд-назад — отдельно от части модели (по ней равняется броня). */
    void lean(float x) {
        top.xRot = wearTop.xRot = x;
    }

    /** Где сейчас середина кулака (в блоках, в пространстве модели). */
    Vector3f end() {
        Matrix4f m = new Matrix4f().translate(top.x / 16f, top.y / 16f, top.z / 16f).rotateZYX(top.zRot, top.yRot, top.xRot)
                .translate(low.x / 16f, low.y / 16f, low.z / 16f).rotateZYX(low.zRot, low.yRot, low.xRot);
        return m.transformPosition(new Vector3f(endX / 16f, (HALF - 2f) / 16f, 0f));
    }

    void render(PoseStack ps, MultiBufferSource buffers, ResourceLocation skin, int light, int overlay, boolean wear) {
        top.render(ps, buffers.getBuffer(RenderType.entitySolid(skin)), light, overlay);
        if (wear) wearTop.render(ps, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, overlay);
    }
}