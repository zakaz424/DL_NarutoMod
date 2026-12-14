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

/** Ноги, согнутые в колене, для позы лотоса: бедро и голень по 6 пикселей, текстура — ноги и штанины скина. */
final class SplitLegs {
    private record Leg(ModelPart thigh, ModelPart shin) {
        void pose(boolean right) {
            SplitLegs.pose(thigh, shin, right);
        }
    }

    /** Бедро вперёд и в сторону, голень подвёрнута внутрь — ноги скрещены перед телом, правая голень поверх левой. */
    static void pose(ModelPart thigh, ModelPart shin, boolean right) {
        int side = right ? 1 : -1; // правая нога — при отрицательном X модели
        thigh.setPos(-1.9f * side, 12f, 0f);
        thigh.setRotation(right ? -1.57f : -1.45f, 0.95f * side, 0f);
        shin.setRotation(0f, 0f, -2.1f * side);
    }

    private static Leg[] legs, pants;

    private static void build() {
        legs = new Leg[]{leg(0, 16, CubeDeformation.NONE), leg(16, 48, CubeDeformation.NONE)};
        pants = new Leg[]{leg(0, 32, new CubeDeformation(0.25f)), leg(0, 48, new CubeDeformation(0.25f))};
    }

    private static Leg leg(int u, int v, CubeDeformation d) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition thigh = root.addOrReplaceChild("thigh", CubeListBuilder.create().texOffs(u, v).addBox(-2f, 0f, -2f, 4f, 7f, 4f, d), PartPose.ZERO);
        thigh.addOrReplaceChild("shin", CubeListBuilder.create().texOffs(u, v + 6).addBox(-2f, 0f, -2f, 4f, 6f, 4f, d), PartPose.offset(0f, 6f, 0f));
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("thigh");
        return new Leg(baked, baked.getChild("shin"));
    }

    static void render(PoseStack ps, MultiBufferSource buffers, ResourceLocation skin, int light, int overlay, boolean showPants) {
        if (legs == null) build();
        for (int i = 0; i < 2; i++) {
            legs[i].pose(i == 0);
            legs[i].thigh.render(ps, buffers.getBuffer(RenderType.entitySolid(skin)), light, overlay);
            if (!showPants) continue;
            pants[i].pose(i == 0);
            pants[i].thigh.render(ps, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, overlay);
        }
    }

    private SplitLegs() {}
}