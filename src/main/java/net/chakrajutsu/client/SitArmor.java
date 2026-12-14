package net.chakrajutsu.client;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.chakrajutsu.entity.CloneEntity;

/**
 * Поножи и ботинки в позе лотоса: ноги согнуты в колене так же, как у самого персонажа (SplitLegs), иначе прямые уходят под
 * землю. Подменяет только модель (ArmorLayerMixin): рисунок, цвет, отделку и блеск чар кладёт ваниль.
 */
public final class SitArmor extends HumanoidModel<LivingEntity> {
    private static final int HALF = 6;
    private static SitArmor inner, outer;

    private SitArmor(ModelPart root) {
        super(root);
    }

    /** Модель брони для сидящего; null — обычная. */
    public static HumanoidModel<?> of(LivingEntity e, EquipmentSlot slot) {
        if (slot != EquipmentSlot.LEGS && slot != EquipmentSlot.FEET) return null;
        float sit = e instanceof AbstractClientPlayer p ? BodyPose.sit(p) : e instanceof CloneEntity c ? c.sit(1f) : 0f;
        if (sit <= 0.5f) return null;
        if (inner == null) {
            inner = build(0.5f);
            outer = build(1f);
        }
        return slot == EquipmentSlot.LEGS ? inner : outer;
    }

    /** grow — на сколько броня шире тела, как в ванили; у ног чуть меньше. */
    private static SitArmor build(float grow) {
        ModelPart plain = LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(grow), 0f), 64, 32).bakeRoot();
        return new SitArmor(new ModelPart(List.of(), Map.of("head", plain.getChild("head"), "hat", plain.getChild("hat"), "body", plain.getChild("body"),
                "right_arm", plain.getChild("right_arm"), "left_arm", plain.getChild("left_arm"),
                "right_leg", leg(grow - 0.1f, false), "left_leg", leg(grow - 0.1f, true))));
    }

    private static ModelPart leg(float grow, boolean mirror) {
        EnumSet<Direction> sides = EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);
        EnumSet<Direction> top = EnumSet.copyOf(sides);
        top.add(Direction.DOWN); // у модели Y вниз
        ModelPart shin = new ModelPart(List.of(cube(16 + HALF, grow, mirror, sides), cube(16, grow, mirror, EnumSet.of(Direction.UP))), Map.of());
        shin.setPos(0f, HALF, 0f);
        return new ModelPart(List.of(cube(16, grow, mirror, top)), Map.of("shin", shin));
    }

    private static ModelPart.Cube cube(int v, float grow, boolean mirror, EnumSet<Direction> faces) {
        return new ModelPart.Cube(0, v, -2f, 0f, -2f, 4f, HALF, 4f, grow, grow, grow, mirror, 64f, 32f, faces);
    }

    @Override
    public void renderToBuffer(PoseStack ps, VertexConsumer buffer, int light, int overlay, int color) {
        SplitLegs.pose(rightLeg, rightLeg.getChild("shin"), true);
        SplitLegs.pose(leftLeg, leftLeg.getChild("shin"), false);
        super.renderToBuffer(ps, buffer, light, overlay, color);
    }
}
