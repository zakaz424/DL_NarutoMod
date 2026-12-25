package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.chakrajutsu.entity.ThrownKunai;

/**
 * Летящий и воткнутый кунай — сам предмет остриём вперёд. Воткнутые торчат каждый по-своему: повёрнуты вокруг себя
 * как попало и чуть наклонены. Угол берётся из номера куная, поэтому у всех игроков и после перезахода он один и тот же.
 */
final class KunaiRenderer extends EntityRenderer<ThrownKunai> {
    private static final float SIZE = 0.75f;
    /** Остриё впереди точки удара на столько блоков: в блок уходит только оно. */
    private static final float AHEAD = -0.3f;
    /** Самый большой наклон воткнутого (градусы); положе STEEP к грани он от наклона не станет — остриё останется в блоке. */
    private static final float TILT = 20f, STEEP = 35f;

    private final ItemRenderer items;

    /** Как он повёрнут вокруг своей оси (градусы) — от броска и до конца одинаково. */
    static float roll(long bits) {
        return (bits >> 20 & 0x3FF) / 1024f * 360f;
    }

    KunaiRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
    }

    @Override
    public void render(ThrownKunai kunai, float yaw, float partial, PoseStack ps, MultiBufferSource buffers, int light) {
        // Вокруг себя в полёте не крутится: каждый летит и торчит повёрнутым по-своему.
        long bits = kunai.getUUID().getLeastSignificantBits();
        float turn = Mth.lerp(partial, kunai.yRotO, kunai.getYRot()), pitch = Mth.lerp(partial, kunai.xRotO, kunai.getXRot()), roll = roll(bits);
        if (kunai.stuck()) {
            float a = (bits & 0x3FF) / 1023f * Mth.TWO_PI, much = (bits >> 10 & 0x3FF) / 1023f;
            float tilt = TILT * Mth.sqrt(much) * room(kunai, turn, pitch, a);
            turn += tilt * Mth.cos(a) / Math.max(0.3f, Mth.cos(pitch * Mth.DEG_TO_RAD));
            pitch += tilt * Mth.sin(a);
        }
        ps.pushPose();
        if (kunai.shuriken()) { // сюрикен летит плашмя и крутится; воткнутый торчит ребром, повёрнутый как вошёл
            ps.mulPose(Axis.YP.rotationDegrees(turn - 90f));
            ps.mulPose(Axis.ZP.rotationDegrees(pitch));
            ps.mulPose(Axis.XP.rotationDegrees(kunai.stuck() ? 90f + roll * 0.1f : 90f));
            float spin = kunai.stuck() ? roll : (kunai.tickCount + partial) * 60f + roll;
            ps.mulPose(Axis.ZP.rotationDegrees(spin));
            if (kunai.stuck()) ps.translate(0.18f, 0f, 0f);
            ShieldAura.kunai(kunai, ps, buffers);
            ps.scale(0.55f, 0.55f, 0.55f);
            KunaiGlow.thrown = kunai.glow();
            KunaiGlow.flying = !kunai.stuck();
            items.renderStatic(kunai.shown(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, ps, buffers, kunai.level(), kunai.getId());
            KunaiGlow.thrown = 0;
            KunaiGlow.flying = false;
            ps.popPose();
            super.render(kunai, yaw, partial, ps, buffers, light);
            return;
        }
        ps.mulPose(Axis.YP.rotationDegrees(turn - 90f));
        ps.mulPose(Axis.ZP.rotationDegrees(pitch));
        float shake = kunai.shakeTime - partial;
        if (shake > 0f) ps.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(shake * 3f) * shake));
        ps.mulPose(Axis.XP.rotationDegrees(roll));
        ps.translate(AHEAD, 0f, 0f);
        ShieldAura.kunai(kunai, ps, buffers);
        ps.scale(SIZE, SIZE, SIZE);
        ps.mulPose(Axis.ZP.rotationDegrees(-45f)); // на рисунке остриё смотрит вправо вверх
        KunaiGlow.thrown = kunai.glow(); // чакра стихии на летящем и воткнутом кунае
        KunaiGlow.flying = !kunai.stuck();
        items.renderStatic(kunai.shown(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, ps, buffers, kunai.level(), kunai.getId());
        KunaiGlow.thrown = 0;
        KunaiGlow.flying = false;
        ps.popPose();
        super.render(kunai, yaw, partial, ps, buffers, light);
    }

    /** Какую долю наклона в сторону a можно дать: вошёл почти вдоль грани — наклон от блока вытащил бы остриё. */
    private static float room(ThrownKunai kunai, float turn, float pitch, float a) {
        if (kunai.face() == null) return 0.5f;
        float k = 1f;
        for (int i = 0; i < 4; i++, k -= 0.25f) {
            float y = turn + TILT * k * Mth.cos(a) / Math.max(0.3f, Mth.cos(pitch * Mth.DEG_TO_RAD)), x = pitch + TILT * k * Mth.sin(a);
            float rx = x * Mth.DEG_TO_RAD, ry = y * Mth.DEG_TO_RAD;
            var n = kunai.face().getNormal();
            // Углы стрелы: yaw от +Z к +X, pitch вверх.
            float into = -(n.getX() * Mth.sin(ry) * Mth.cos(rx) + n.getY() * Mth.sin(rx) + n.getZ() * Mth.cos(ry) * Mth.cos(rx));
            if (into >= Mth.sin(STEEP * Mth.DEG_TO_RAD)) return k;
        }
        return 0f;
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownKunai kunai) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}