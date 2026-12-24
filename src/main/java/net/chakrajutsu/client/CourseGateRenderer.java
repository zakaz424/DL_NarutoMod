package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;
import net.chakrajutsu.course.CourseBlock;
import net.chakrajutsu.course.CourseBlockEntity;
import net.chakrajutsu.course.CourseKeyItem;
import net.chakrajutsu.course.Gate;

/**
 * Зона ворот трассы — полупрозрачная рамка: видна в творческом или с ключом трассы в руке. Старт — зелёный, отметка — голубая, финиш — золотой.
 */
public final class CourseGateRenderer implements BlockEntityRenderer<CourseBlockEntity> {
    public CourseGateRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    /**
     * Полупрозрачная заливка без записи глубины (0.9.0.15). RenderType.debugFilledBox() пишет глубину: вода, лёд и стекло, что рисуются
     * после, за зоной отсекались и пропадали (хозяин 24.12). Глубину проверяем, поэтому сквозь стены зона по-прежнему не видна.
     */
    static final RenderType SEE_BOX = RenderType.create("chakrajutsu_see_box", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR,
            com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLE_STRIP, 1536, false, true,
            RenderType.CompositeState.builder().setShaderState(net.minecraft.client.renderer.RenderStateShard.POSITION_COLOR_SHADER)
                    .setLayeringState(net.minecraft.client.renderer.RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(net.minecraft.client.renderer.RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(net.minecraft.client.renderer.RenderStateShard.COLOR_WRITE).createCompositeState(false));

    static boolean shows() {
        var p = Minecraft.getInstance().player;
        return p != null && (p.isCreative() || p.getMainHandItem().getItem() instanceof CourseKeyItem || p.getOffhandItem().getItem() instanceof CourseKeyItem);
    }

    static float[] color(CourseBlock.Kind kind) {
        return switch (kind) {
            case START -> HudStyle.rgb(HudStyle.GREEN);
            case CHECKPOINT -> HudStyle.rgb(HudStyle.CHAKRA_LIGHT);
            case FINISH -> HudStyle.GOLD;
        };
    }

    private static AABB zone(CourseBlockEntity be) {
        var st = be.getBlockState();
        return Gate.zone(be.getBlockPos(), st.hasProperty(CourseBlock.FACING) ? st.getValue(CourseBlock.FACING) : net.minecraft.core.Direction.NORTH, be.width, be.height);
    }

    @Override
    public void render(CourseBlockEntity be, float partial, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        if (!shows() || !(be.getBlockState().getBlock() instanceof CourseBlock block)) return;
        var pos = be.getBlockPos();
        AABB box = zone(be).move(-pos.getX(), -pos.getY(), -pos.getZ());
        float[] c = color(block.kind);
        LevelRenderer.addChainedFilledBoxVertices(ps, buffers.getBuffer(SEE_BOX), box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ,
                c[0], c[1], c[2], 0.12f);
        LevelRenderer.renderLineBox(ps, buffers.getBuffer(RenderType.lines()), box, c[0], c[1], c[2], 0.8f);
    }

    @Override
    public boolean shouldRenderOffScreen(CourseBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(CourseBlockEntity be) {
        return zone(be);
    }
}
