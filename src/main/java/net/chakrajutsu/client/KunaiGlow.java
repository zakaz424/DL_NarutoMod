package net.chakrajutsu.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.KunaiGlowPack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Чакра в кунае — малый покров вдоль лезвия (LimbAura, утверждён хозяином 23.12). Модель куная обёрнута: если тот, у кого он в руке (или сам летящий
 * кунай), несёт заряд, покров рисуется в том же месте и повороте, что и предмет. Поэтому чакра жёстко держится на лезвии при взмахе, беге и повороте
 * камеры, от первого и третьего лица и у других игроков.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class KunaiGlow {
    /** Заряд летящего куная, пока KunaiRenderer его рисует (у предмета нет своей сущности-держателя); летит ли он или торчит. */
    static int thrown;
    static boolean flying;

    private KunaiGlow() {}

    @SubscribeEvent
    public static void onBake(ModelEvent.ModifyBakingResult event) {
        // Кунай, а с 0.9.1.3 и катаны: покров идёт по их собственному клинку (маска металла с рисунка, увеличение — из json модели).
        for (String name : new String[]{"kunai", "kiriko_kunai", "katana", "netherite_katana"}) {
            ModelResourceLocation id = ModelResourceLocation.inventory(ChakraJutsuMod.id(name));
            BakedModel base = event.getModels().get(id);
            if (base != null) event.getModels().put(id, new Holder(base));
        }
    }

    /** Модель куная с подменой: смотрит, чей кунай и есть ли заряд. */
    private static final class Holder extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides;

        Holder(BakedModel base) {
            super(base);
            ItemOverrides inner = base.getOverrides();
            overrides = new ItemOverrides() {
                @Override
                public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
                    BakedModel plain = inner.resolve(originalModel, stack, level, entity, seed);
                    if (plain == null) plain = originalModel;
                    int glow = entity != null ? ClientState.weaponGlow(entity.getId()) : thrown;
                    return glow == 0 ? plain : new Lit(plain, glow, entity == null && flying, entity == null ? 0 : entity.getId());
                }
            };
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    /** Кунай с зарядом: обычная модель, а вокруг неё — покров. В инвентаре, на земле и в рамке его нет. */
    private static final class Lit extends BakedModelWrapper<BakedModel> {
        private final int glow, id;
        private final boolean flies;

        Lit(BakedModel base, int glow, boolean flies, int id) {
            super(base);
            this.glow = glow;
            this.flies = flies;
            this.id = id;
        }

        /** Здесь известно, где и как стоит предмет: покров уходит в свой буфер и рисуется после самого куная (ShieldAura.AURA). */
        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack ps, boolean left) {
            BakedModel plain = originalModel.applyTransform(context, ps, left);
            // Плоская проекция — экран инвентаря: там чакры нет.
            if (context != ItemDisplayContext.GUI && context != ItemDisplayContext.GROUND && context != ItemDisplayContext.FIXED
                    && RenderSystem.getProjectionMatrix().m33() == 0f) {
                Matrix4f m = new Matrix4f(ps.last().pose()).translate(-0.5f, -0.5f, -0.5f);
                float strength = KunaiGlowPack.strength(glow);
                com.mojang.blaze3d.vertex.VertexConsumer vc = Minecraft.getInstance().renderBuffers().bufferSource().getBuffer(ShieldAura.AURA);
                if (id == 0 && strength < THIN) vc = new Faint(vc, strength / THIN); // брошенный тает до конца, а не гаснет разом
                LimbAura.kunai(vc, m, KunaiGlowPack.nature(glow),
                        Math.max(THIN, strength), KunaiGlowPack.blade(glow), flies, steel(plain.getParticleIcon()) /* separate_transforms: маска с картинки в руке, не со значка */, ShieldAura.clock(id));
            }
            return plain;
        }
    }

    /** Тоньше этой доли кромка не становится: дальше она только бледнеет. */
    private static final float THIN = 0.2f;

    /** Те же вершины, но прозрачнее в k раз. */
    private record Faint(com.mojang.blaze3d.vertex.VertexConsumer to, float k) implements com.mojang.blaze3d.vertex.VertexConsumer {
        @Override public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) { to.addVertex(x, y, z); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) { to.setColor(r, g, b, Math.round(a * k)); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) { to.setUv(u, v); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) { to.setUv1(u, v); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) { to.setUv2(u, v); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) { to.setNormal(x, y, z); return this; }
    }

    private static TextureAtlasSprite read;
    private static boolean[] steel;

    /** Где на рисунке куная есть металл (16×16). */
    private static boolean[] steel(TextureAtlasSprite sprite) {
        if (sprite == read) return steel;
        boolean[] out = new boolean[256];
        int size = sprite.contents().width();
        for (int i = 0; i < 256; i++) out[i] = !sprite.contents().isTransparent(0, (i % 16) * size / 16, (i / 16) * size / 16);
        read = sprite;
        return steel = out;
    }
}
