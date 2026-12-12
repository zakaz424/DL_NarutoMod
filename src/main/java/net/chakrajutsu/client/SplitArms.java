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

/**
 * Рука с отдельной кистью. Разрез — на 8-м пикселе от плеча:
 * предплечье — верхние 8 пикселей руки скина, кисть — нижние 4, крепится к концу предплечья в запястье
 * и вращается независимо: так печати показываются точнее. Текстура — та же развёртка руки скина игрока
 * широкая и тонкая (slim) модели. Второй слой скина (рукав) — только на предплечье: на повёрнутой кисти он выглядел сломанным.
 */
final class SplitArms {
    /** Предплечье с кистью и рукав предплечья. */
    record Arm(ModelPart forearm, ModelPart hand, ModelPart sleeve) {
        /** Плечо и поворот руки — как у части модели игрока (её ставит анимация). */
        void pose(ModelPart from) {
            forearm.copyFrom(from);
            sleeve.copyFrom(from);
        }

        /** Рука от первого лица: плечо в шарнире модели, без поворота (кадр задаёт HandAnimation.placeArm). */
        void reset(float px, float py) {
            forearm.setPos(px, py, 0f);
            forearm.setRotation(0f, 0f, 0f);
            sleeve.setPos(px, py, 0f);
            sleeve.setRotation(0f, 0f, 0f);
        }

        /** Поворот кисти в запястье (радианы). */
        void wrist(float x, float y, float z) {
            hand.setRotation(x, y, z);
        }

        void render(PoseStack ps, MultiBufferSource buffers, ResourceLocation skin, int light, int overlay, boolean sleeves) {
            forearm.render(ps, buffers.getBuffer(RenderType.entitySolid(skin)), light, overlay);
            if (sleeves) sleeve.render(ps, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, overlay);
        }
    }

    /** Длина верхней части руки и кисти, пиксели скина (вместе 12). */
    private static final int FOREARM = 8, HAND = 4;
    private static final Set<Direction> SIDES = EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);

    private static final Arm[] ARMS = new Arm[4];

    static Arm get(boolean right, boolean slim) {
        int i = (right ? 0 : 2) + (slim ? 1 : 0);
        if (ARMS[i] == null) ARMS[i] = build(right, slim);
        return ARMS[i];
    }

    private static Arm build(boolean right, boolean slim) {
        float w = slim ? 3 : 4;
        float x0 = right ? (slim ? -2f : -3f) : -1f;
        float cx = x0 + w / 2f;
        // Развёртка скина 64×64: правая рука (40,16), рукав (40,32); левая рука (32,48), рукав (48,48).
        int u = right ? 40 : 32, v = right ? 16 : 48, su = right ? 40 : 48, sv = right ? 32 : 48;
        // Кисть: бока — нижние 4 пикселя руки; торец пальцев и срез запястья — «ладонь» (низ руки на развёртке), не рукав.
        ModelPart hand = new ModelPart(List.of(
                cube(u, v + FOREARM, x0 - cx, 0f, w, HAND, 0f, 0f, SIDES),
                cube(u, v, x0 - cx, 0f, w, HAND, 0f, 0f, EnumSet.of(Direction.UP)),
                cube(u + (int) w, v, x0 - cx, 0f, w, HAND, 0f, 0f, EnumSet.of(Direction.DOWN))), Map.of());
        hand.setPos(cx, FOREARM - 2f, 0f);
        ModelPart arm = new ModelPart(List.of(cube(u, v, x0, -2f, w, FOREARM, 0f, 0f, EnumSet.allOf(Direction.class))), Map.of("hand", hand));
        // Рукав шире руки на 0,25, но снизу кончается на срезе: на кисть не заходит. Манжета закрыта тканью её же нижних
        // рядов (иначе сбоку видны щель и тонкая полоса) и чуть утоплена, чтобы не мерцать со срезом руки.
        EnumSet<Direction> cuff = EnumSet.copyOf(SIDES);
        cuff.add(Direction.DOWN);
        ModelPart sleeve = new ModelPart(List.of(
                cube(su, sv, x0, -2.135f, w, FOREARM, 0.25f, 0.115f, cuff),
                cube(su - (int) w, sv + FOREARM, x0, -2.135f, w, FOREARM, 0.25f, 0.115f, EnumSet.of(Direction.UP))), Map.of());
        return new Arm(arm, hand, sleeve);
    }

    private static ModelPart.Cube cube(int u, int v, float x, float y, float w, int h, float grow, float growY, Set<Direction> faces) {
        return new ModelPart.Cube(u, v, x, y, -2f, w, h, 4f, grow, growY, grow, false, 64f, 64f, faces);
    }
    private SplitArms() {}
}
