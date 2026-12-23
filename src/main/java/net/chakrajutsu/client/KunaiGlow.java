package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.KunaiGlowPack;
import net.chakrajutsu.chakra.Nature;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Чакра стихии в кунае — своя графика на самой модели предмета (хозяин 23.12: «клинок из обычных частиц не нравится, лучше как у глаз»).
 * Модель куная обёрнута: если тот, у кого он в руке (или сам летящий кунай), несёт заряд, к модели добавляется второй проход — светящиеся
 * слои в режиме «глаз» (складываются со светом, светятся в темноте). Поэтому свечение жёстко держится на лезвии при взмахе, беге и повороте
 * камеры, от первого и третьего лица и у других игроков. Форма и цвет — свои у каждой стихии; сила — от заряда; клинок ветра — длина.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class KunaiGlow {
    static final net.minecraft.resources.ResourceLocation SPRITE = ChakraJutsuMod.id("item/chakra_glow");
    private static final RenderType GLOW = RenderType.eyes(InventoryMenu.BLOCK_ATLAS);

    /** Заряд летящего куная, пока KunaiRenderer его рисует (у предмета нет своей сущности-держателя). */
    static int thrown;

    /** Лезвие на рисунке 16×16: от гарды до острия (в долях модели), полуширина у гарды. */
    private static final Vector3f BASE = new Vector3f(6.0f / 16f, 1f - 9.3f / 16f, 0.5f), TIP = new Vector3f(15.0f / 16f, 1f - 0.4f / 16f, 0.5f);
    private static final float HALF = 1.6f / 16f;

    private KunaiGlow() {}

    @SubscribeEvent
    public static void onBake(ModelEvent.ModifyBakingResult event) {
        ModelResourceLocation id = ModelResourceLocation.inventory(ChakraJutsuMod.id("kunai"));
        BakedModel base = event.getModels().get(id);
        if (base != null) event.getModels().put(id, new Holder(base));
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
                    return glow == 0 ? plain : new Lit(plain, glow);
                }
            };
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    /** Кунай с зарядом: обычная модель плюс светящийся проход. В инвентаре, на земле и в рамке — без свечения. */
    private static final class Lit extends BakedModelWrapper<BakedModel> {
        private final int glow;
        private ItemDisplayContext ctx = ItemDisplayContext.NONE;

        Lit(BakedModel base, int glow) {
            super(base);
            this.glow = glow;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack ps, boolean left) {
            ctx = context;
            originalModel.applyTransform(context, ps, left);
            return this;
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            List<BakedModel> passes = new ArrayList<>(originalModel.getRenderPasses(stack, fabulous));
            if (ctx != ItemDisplayContext.GUI && ctx != ItemDisplayContext.GROUND && ctx != ItemDisplayContext.FIXED) passes.add(new Pass(glow));
            return passes;
        }
    }

    /** Сам светящийся проход: четырёхугольники строятся на каждый кадр (анимация), рисуются в режиме «глаз». */
    private static final class Pass extends BakedModelWrapper<BakedModel> {
        private final int glow;

        Pass(int glow) {
            super(Minecraft.getInstance().getModelManager().getMissingModel());
            this.glow = glow;
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return List.of(GLOW);
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
            return side == null ? quads(glow, Util.getMillis() / 1000f) : List.of();
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
                                        net.neoforged.neoforge.client.model.data.ModelData data, @Nullable RenderType type) {
            return getQuads(state, side, rand);
        }
    }

    // ------------------------------------------------------------------ формы

    static final int WIND = 0xBFE6FF, SPARK = 0xE6F4FF, FIRE = 0xFF6A1E, FIRE_CORE = 0xFFD25A, WATER = 0x2F74FF, EARTH = 0xC08A3E, PLAIN = 0x4AA8FF;

    /** Все четырёхугольники свечения в координатах модели (0…1), t — секунды. */
    static List<BakedQuad> quads(int glow, float t) {
        Nature n = Nature.byId(KunaiGlowPack.nature(glow));
        float s = Math.max(0.2f, KunaiGlowPack.strength(glow)), blade = KunaiGlowPack.blade(glow);
        TextureAtlasSprite sprite = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(SPRITE);
        Builder b = new Builder(sprite);
        Vector3f a = new Vector3f(TIP).sub(BASE);
        float len = a.length();
        a.normalize();
        Vector3f side = new Vector3f(-a.y, a.x, 0f), out = new Vector3f(0, 0, 1);
        switch (n) {
            case WIND -> {
                // Облегает клинок и чуть выходит за кромку и остриё: острое, бледно-голубое, по кромке мерцает.
                float flick = 0.75f + 0.25f * (float) Math.sin(t * 23f);
                b.blade(a, side, out, 0f, len + 0.07f, HALF + 0.035f, 0.01f, WIND, 0.55f * s * flick);
                b.blade(a, side, out, 0f, len + 0.04f, HALF + 0.012f, 0.004f, 0xFFFFFF, 0.35f * s);
                if (blade > 0.05f) {
                    // Клинок ветра: длинное полупрозрачное лезвие от острия, сужается к концу; кромки дрожат.
                    float l = blade / 0.8f, w = HALF * 0.9f;
                    b.blade(a, side, out, len - 0.02f, len + l, w + 0.03f, 0.008f, WIND, 0.5f * flick);
                    b.blade(a, side, out, len - 0.02f, len + l * 0.97f, w * 0.45f, 0.003f, 0xFFFFFF, 0.45f);
                }
            }
            case LIGHTNING -> {
                // Рваные разряды вокруг клинка, перескакивают 15 раз в секунду.
                Random r = new Random((long) (t * 15f) * 7919L);
                int bolts = 2 + Math.round(3 * s);
                for (int k = 0; k < bolts; k++) {
                    Vector3f prev = null;
                    float u0 = r.nextFloat() * len * 0.3f;
                    for (int i = 0; i <= 5; i++) {
                        float u = u0 + (len * 0.75f) * i / 5f, off = (HALF + 0.03f + r.nextFloat() * 0.07f) * (r.nextBoolean() ? 1 : -1);
                        Vector3f p = at(a, side, out, u, off, (r.nextFloat() - 0.5f) * 0.12f);
                        if (prev != null) b.line(prev, p, out, 0.018f, SPARK, 0.9f * s);
                        prev = p;
                    }
                }
                b.blade(a, side, out, 0f, len + 0.03f, HALF + 0.02f, 0.01f, 0x9FD8FF, 0.3f * s);
            }
            case FIRE -> {
                // Языки пламени тянутся от кромок назад и вверх, колышутся.
                b.blade(a, side, out, 0f, len, HALF + 0.03f, 0.01f, FIRE, 0.45f * s);
                int tongues = 4 + Math.round(3 * s);
                for (int i = 0; i < tongues; i++) {
                    float u = len * (0.1f + 0.85f * i / tongues), sway = (float) Math.sin(t * 9f + i * 1.7f) * 0.05f;
                    for (int sgn = -1; sgn <= 1; sgn += 2) {
                        Vector3f root = at(a, side, out, u, sgn * HALF * (1f - u / len), 0f);
                        Vector3f tipP = new Vector3f(root).add(new Vector3f(a).mul(-0.12f - 0.1f * s)).add(new Vector3f(side).mul(sgn * (0.08f + sway)))
                                .add(0f, 0.06f + 0.06f * s, 0f);
                        b.flame(root, tipP, out, 0.045f, FIRE, FIRE_CORE, 0.8f * s);
                    }
                }
            }
            case WATER -> {
                // Гладкая лента кольцом вокруг клинка, бежит к острию.
                b.blade(a, side, out, 0f, len, HALF + 0.02f, 0.01f, WATER, 0.35f * s);
                Vector3f prev = null;
                int steps = 18;
                for (int i = 0; i <= steps; i++) {
                    float u = len * i / steps, phi = u * 22f - t * 6f, r = HALF * (1f - 0.6f * u / len) + 0.05f;
                    Vector3f p = at(a, side, out, u, (float) Math.cos(phi) * r, (float) Math.sin(phi) * r);
                    if (prev != null) b.line(prev, p, out, 0.03f, WATER, 0.75f * s);
                    prev = p;
                }
            }
            case EARTH -> {
                // Угловатые каменные грани утолщают клинок: ромбы вдоль кромок, неподвижные.
                for (int i = 0; i < 5; i++) {
                    float u = len * (0.12f + 0.17f * i), w = (HALF * (1f - u / len) + 0.05f) * (0.8f + 0.2f * s);
                    for (int sgn = -1; sgn <= 1; sgn += 2) {
                        Vector3f c = at(a, side, out, u, sgn * w * 0.8f, 0f);
                        b.diamond(c, a, side, out, 0.07f, w * 0.6f, EARTH, 0.6f * s);
                    }
                }
                b.blade(a, side, out, 0f, len, HALF + 0.03f, 0.03f, EARTH, 0.3f * s);
            }
            default -> b.blade(a, side, out, 0f, len + 0.03f, HALF + 0.03f, 0.01f, PLAIN, 0.5f * s); // ровное голубое свечение по контуру
        }
        return b.quads;
    }

    private static Vector3f at(Vector3f a, Vector3f side, Vector3f out, float u, float w, float z) {
        return new Vector3f(BASE).add(new Vector3f(a).mul(u)).add(new Vector3f(side).mul(w)).add(new Vector3f(out).mul(z));
    }

    /** Строитель четырёхугольников: текстура — мягкая полоса (ярко в середине, к краям темно), режим «глаз» складывает свет. */
    private static final class Builder {
        final List<BakedQuad> quads = new ArrayList<>();
        private final TextureAtlasSprite sprite;

        Builder(TextureAtlasSprite sprite) {
            this.sprite = sprite;
        }

        /** Полоса вдоль клинка от u0 до u1, полуширина сужается от w0 к w1; две плоскости крест-накрест — видно с любой стороны. */
        void blade(Vector3f a, Vector3f side, Vector3f out, float u0, float u1, float w0, float w1, int rgb, float bright) {
            int seg = 6;
            for (int i = 0; i < seg; i++) {
                float ua = u0 + (u1 - u0) * i / seg, ub = u0 + (u1 - u0) * (i + 1) / seg;
                float wa = w0 + (w1 - w0) * i / seg, wb = w0 + (w1 - w0) * (i + 1) / seg;
                for (Vector3f across : new Vector3f[]{side, out}) {
                    Vector3f ca = at(a, side, out, ua, 0, 0), cb = at(a, side, out, ub, 0, 0);
                    quad(new Vector3f(ca).sub(new Vector3f(across).mul(wa)), new Vector3f(cb).sub(new Vector3f(across).mul(wb)),
                            new Vector3f(cb).add(new Vector3f(across).mul(wb)), new Vector3f(ca).add(new Vector3f(across).mul(wa)), rgb, bright * (across == out ? 0.6f : 1f));
                }
            }
        }

        /** Тонкая светящаяся линия между точками (разряд, лента). */
        void line(Vector3f p0, Vector3f p1, Vector3f out, float w, int rgb, float bright) {
            Vector3f d = new Vector3f(p1).sub(p0);
            Vector3f n1 = new Vector3f(d).cross(out);
            if (n1.lengthSquared() < 1.0E-8f) n1.set(1, 0, 0);
            n1.normalize().mul(w);
            Vector3f n2 = new Vector3f(d).cross(n1);
            if (n2.lengthSquared() > 1.0E-8f) n2.normalize().mul(w);
            for (Vector3f n : new Vector3f[]{n1, n2}) {
                quad(new Vector3f(p0).sub(n), new Vector3f(p1).sub(n), new Vector3f(p1).add(n), new Vector3f(p0).add(n), rgb, bright);
            }
        }

        /** Язык пламени: широкий у корня, острый на конце; середина светлее. */
        void flame(Vector3f root, Vector3f tip, Vector3f out, float w, int rgb, int core, float bright) {
            Vector3f d = new Vector3f(tip).sub(root), n = new Vector3f(d).cross(out);
            if (n.lengthSquared() < 1.0E-8f) n.set(1, 0, 0);
            n.normalize().mul(w);
            Vector3f mid = new Vector3f(root).lerp(tip, 0.45f);
            quad(new Vector3f(root).sub(n), new Vector3f(mid).sub(new Vector3f(n).mul(0.8f)), new Vector3f(mid).add(new Vector3f(n).mul(0.8f)), new Vector3f(root).add(n), rgb, bright);
            quad(new Vector3f(mid).sub(new Vector3f(n).mul(0.8f)), tip, tip, new Vector3f(mid).add(new Vector3f(n).mul(0.8f)), rgb, bright * 0.8f);
            line(root, mid, out, w * 0.35f, core, bright * 0.6f);
        }

        /** Каменная грань: ромб в плоскости клинка и поперёк. */
        void diamond(Vector3f c, Vector3f a, Vector3f side, Vector3f out, float l, float w, int rgb, float bright) {
            for (Vector3f across : new Vector3f[]{side, out}) {
                quad(new Vector3f(c).sub(new Vector3f(a).mul(l)), new Vector3f(c).sub(new Vector3f(across).mul(w)),
                        new Vector3f(c).add(new Vector3f(a).mul(l)), new Vector3f(c).add(new Vector3f(across).mul(w)), rgb, bright);
            }
        }

        void quad(Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3, int rgb, float bright) {
            bright = Math.max(0f, Math.min(1f, bright));
            int r = (int) ((rgb >> 16 & 255) * bright), g = (int) ((rgb >> 8 & 255) * bright), bl = (int) ((rgb & 255) * bright);
            QuadBakingVertexConsumer q = new QuadBakingVertexConsumer();
            q.setSprite(sprite);
            q.setDirection(Direction.UP);
            q.setShade(false);
            q.setHasAmbientOcclusion(false);
            Vector3f[] ps = {p0, p1, p2, p3};
            float[][] uv = {{0f, 0f}, {1f, 0f}, {1f, 1f}, {0f, 1f}};
            for (int i = 0; i < 4; i++) {
                q.addVertex(ps[i].x, ps[i].y, ps[i].z).setColor(r, g, bl, 255).setUv(sprite.getU(uv[i][0]), sprite.getV(uv[i][1]))
                        .setUv2(240, 240).setNormal(0f, 0f, 1f);
            }
            quads.add(q.bakeQuad());
        }
    }
}
