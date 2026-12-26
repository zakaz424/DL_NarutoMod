package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.chakrajutsu.ChakraJutsuMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Чакра на теле в мире рисуется после облаков. Глубину она не пишет, а игра кладёт облака позже существ: из общего буфера чакра выходила раньше, и
 * облака ложились поверх покрова, хотя они за ним (автор 25.12). Что ближе чакры, закрывает её по-прежнему: и блоки, и сами облака глубину пишут.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class LateAura {
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 16));

    private LateAura() {}

    /**
     * Куда рисовать чакру на e. Между глазом и телом граница воды — в общий буфер, как раньше: вода глубину пишет, и после неё чакры под водой не было бы видно.
     * Своё тело от первого лица (FirstPersonBody) сюда не ходит: оно рисуется отдельно и сразу.
     */
    static VertexConsumer buffer(MultiBufferSource shared, Entity e) {
        boolean eye = Minecraft.getInstance().gameRenderer.getMainCamera().getFluidInCamera() == FogType.WATER;
        // «Потрясающая» графика складывает прозрачное по своим слоям: поздняя чакра там бледнеет и режет сама себя (кадры 25.12) — там как раньше.
        if (Minecraft.useShaderTransparency() || FirstPersonBody.drawing || e.isInWater() != eye || behindTranslucent(e)) return shared.getBuffer(ShieldAura.AURA);
        return BUFFERS.getBuffer(ShieldAura.AURA);
    }

    /** Кто за кадр уже проверен лучом: id существа → стоит ли за водой или полупрозрачным блоком. */
    private static final it.unimi.dsi.fastutil.ints.Int2BooleanOpenHashMap BEHIND = new it.unimi.dsi.fastutil.ints.Int2BooleanOpenHashMap();
    private static final net.minecraft.util.RandomSource RAND = net.minecraft.util.RandomSource.create();

    /**
     * Лёд, цветное стекло, слизь, мёд и вода пишут глубину и рисуются раньше нас: чакра за ними пропала бы. Луч от камеры до середины тела;
     * если по пути вода или блок со слоем translucent — общий буфер, как раньше (облака поверх такой чакры остаются возможны, это приемлемо).
     * Один луч на существо за кадр.
     */
    static boolean behindTranslucent(Entity e) {
        if (BEHIND.containsKey(e.getId())) return BEHIND.get(e.getId());
        boolean hit = behindTranslucent(e.getBoundingBox().getCenter());
        BEHIND.put(e.getId(), hit);
        return hit;
    }

    /** То же для точки мира, без памяти за кадр. */
    static boolean behindTranslucent(net.minecraft.world.phys.Vec3 to) {
        Minecraft mc = Minecraft.getInstance();
        boolean hit = false;
        if (mc.level != null) {
            net.minecraft.world.phys.Vec3 from = mc.gameRenderer.getMainCamera().getPosition();
            Boolean r = net.minecraft.world.level.BlockGetter.traverseBlocks(from, to, mc.level, (lv, pos) -> {
                var st = lv.getBlockState(pos);
                if (!st.getFluidState().isEmpty()) return Boolean.TRUE;
                if (st.isAir() || st.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) return null;
                var types = mc.getBlockRenderer().getBlockModel(st).getRenderTypes(st, RAND, net.neoforged.neoforge.client.model.data.ModelData.EMPTY);
                return types.contains(RenderType.translucent()) ? Boolean.TRUE : null;
            }, lv -> Boolean.FALSE);
            hit = r != null && r;
        }
        return hit;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) { BUFFERS.endBatch(); BEHIND.clear(); }
    }}
