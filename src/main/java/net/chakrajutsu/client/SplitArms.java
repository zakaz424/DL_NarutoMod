package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Рука с отдельной кистью (Дизайн: «кисть как отдельная кость, куб 3 пикселя в длину»).
 * Предплечье — верхние 9 пикселей руки скина, кисть — нижние 3, крепится к концу предплечья в запястье
 * и вращается независимо: так печати показываются точнее. Текстура — та же развёртка руки скина игрока
 * (и рукав второго слоя), широкая и тонкая (slim) модели.
 */
final class SplitArms {
    /** Предплечье с кистью и рукав с кистью рукава. */
    record Arm(ModelPart forearm, ModelPart hand, ModelPart sleeve, ModelPart sleeveHand) {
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
            sleeveHand.setRotation(x, y, z);
        }

        void render(PoseStack ps, MultiBufferSource buffers, ResourceLocation skin, int light, int overlay, boolean sleeves) {
            forearm.render(ps, buffers.getBuffer(RenderType.entitySolid(skin)), light, overlay);
            if (sleeves) sleeve.render(ps, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, overlay);
        }
    }

    private static final Arm[] ARMS = new Arm[4];

    static Arm get(boolean right, boolean slim) {
        int i = (right ? 0 : 2) + (slim ? 1 : 0);
        if (ARMS[i] == null) ARMS[i] = build(right, slim);
        return ARMS[i];
    }

    private static Arm build(boolean right, boolean slim) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        int w = slim ? 3 : 4;
        float x0 = right ? (slim ? -2f : -3f) : -1f;
        float cx = x0 + w / 2f;
        // Развёртка скина 64×64: правая рука (40,16), рукав (40,32); левая рука (32,48), рукав (48,48).
        int u = right ? 40 : 32, v = right ? 16 : 48, su = right ? 40 : 48, sv = right ? 32 : 48;
        part(root, "arm", "hand", u, v, x0, cx, w, CubeDeformation.NONE);
        part(root, "sleeve", "sleeve_hand", su, sv, x0, cx, w, new CubeDeformation(0.25f));
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        ModelPart arm = baked.getChild("arm"), sleeve = baked.getChild("sleeve");
        return new Arm(arm, arm.getChild("hand"), sleeve, sleeve.getChild("sleeve_hand"));
    }

    /** Предплечье 9 пикселей (y −2…7) и кисть 3 пикселя (y 7…10) с шарниром в центре запястья. */
    private static void part(PartDefinition root, String name, String handName, int u, int v, float x0, float cx, int w, CubeDeformation d) {
        PartDefinition arm = root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x0, -2f, -2f, w, 9f, 4f, d), PartPose.ZERO);
        arm.addOrReplaceChild(handName, CubeListBuilder.create().texOffs(u, v + 9).addBox(x0 - cx, 0f, -2f, w, 3f, 4f, d),
                PartPose.offset(cx, 7f, 0f));
    }

    private SplitArms() {}
}
