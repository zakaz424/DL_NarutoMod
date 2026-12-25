package net.chakrajutsu.client;

import java.util.Locale;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.HandSeal;
import net.neoforged.neoforge.common.TranslatableEnum;

/** Картинка печати: животное или свои же руки в своём скине (настройка «Вид печатей»), и подсказки о кнопках мыши в колесе. */
final class SealIcons {
    /** Вид печатей в колесе. */
    public enum Style implements TranslatableEnum {
        ANIMALS, HANDS_3D, PIXEL_HANDS;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("config.chakrajutsu.seal_style." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final int SEALS = HandSeal.values().length, PIXELS = 48;
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[SEALS], PIXEL_HANDS = new ResourceLocation[SEALS];

    static {
        for (HandSeal s : HandSeal.values()) {
            String name = s.name().toLowerCase(Locale.ROOT);
            TEXTURES[s.ordinal()] = ChakraJutsuMod.id("textures/gui/seal/animal_" + name + ".png");
            // Пиксельные руки 48×48, цветные (утверждены хозяином 25.12): тот же размер, что у животных, — рисуются так же, без сглаживания.
            PIXEL_HANDS[s.ordinal()] = ChakraJutsuMod.id("textures/gui/seal/hands_" + name + ".png");
        }
    }

    /**
     * Сторона рисунка на экране (в единицах интерфейса), не больше most: точка рисунка — всегда целое число точек экрана, иначе
     * он выходит рваным.
     */
    static float side(float most, double guiScale) {
        return (float) (Math.max(1, (int) (most * guiScale / PIXELS)) * PIXELS / guiScale);
    }

    /** Печать с серединой в (cx, cy), не больше most. Возвращает её высоту. */
    static float draw(GuiGraphics g, int seal, float cx, float cy, float most) {
        return draw(g, seal, cx, cy, most, 1f);
    }

    /** То же с прозрачностью alpha (печать на откате в колесе притушена). */
    static float draw(GuiGraphics g, int seal, float cx, float cy, float most, float alpha) {
        Style style = ClientConfig.sealStyle();
        AbstractClientPlayer p = Minecraft.getInstance().player;
        if ((style == Style.HANDS_3D || seal >= SEALS) && p != null) { // у Креста нет ни животного, ни пиксельной картинки — всегда руки
            hands(g, p, seal, cx, cy, most);
            if (alpha < 1f) g.fill(Math.round(cx - most / 2), Math.round(cy - most / 2), Math.round(cx + most / 2), Math.round(cy + most / 2), SpeedLines.argb(0.7f * (1f - alpha), 0x05070C));
            return most;
        }
        return flat(g, seal, cx, cy, most, alpha);
    }

    /** Плоская картинка печати (животное или пиксельные руки; вместо объёмных рук — животное): для мелких значков HUD. */
    static float flat(GuiGraphics g, int seal, float cx, float cy, float most, float alpha) {
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        float side = side(most, gui);
        HudStyle.image(g, ClientConfig.sealStyle() == Style.PIXEL_HANDS ? PIXEL_HANDS[seal] : TEXTURES[seal], (float) (Math.round((cx - side / 2) * gui) / gui), (float) (Math.round((cy - side / 2) * gui) / gui), side, side, alpha, false);
        return side;
    }

    /** Сколько блоков высоты вида от первого лица попадает в картинку и где её середина. */
    private static final float VIEW = 0.78f, MIDDLE = -0.43f;

    private static void hands(GuiGraphics g, AbstractClientPlayer p, int seal, float cx, float cy, float size) {
        g.flush();
        // Предплечья обрезаны по рамке картинки.
        g.enableScissor((int) Math.floor(cx - size / 2), (int) Math.floor(cy - size / 2), (int) Math.ceil(cx + size / 2), (int) Math.ceil(cy + size / 2));
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(cx, cy, 100f);
        float k = size / VIEW;
        ps.scale(k, -k, k);
        ps.translate(0f, -MIDDLE, 0f);
        Lighting.setupForEntityInInventory();
        pose(ps, g.bufferSource(), p.getSkin(), p.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE), seal);
        g.flush();
        Lighting.setupFor3DItems();
        ps.popPose();
        g.disableScissor();
    }

    /** Обе руки в позе печати — те же позы, что у персонажа от первого лица. */
    static void pose(PoseStack ps, MultiBufferSource buffers, PlayerSkin skin, boolean sleeves, int seal) {
        boolean slim = skin.model() == PlayerSkin.Model.SLIM;
        float[] p = HandAnimation.POSES[seal], w = HandAnimation.WRIST[seal];
        float rad = (float) (Math.PI / 180);
        for (int side = 1; side >= -1; side -= 2) {
            ps.pushPose();
            HandAnimation.placeArm(ps, side, p, 0f, slim);
            SplitArms.Arm arm = SplitArms.get(side > 0, slim);
            arm.reset(side > 0 ? -5f : 5f, slim ? 2.5f : 2f);
            arm.wrist(w[0] * rad, side * w[1] * rad, side * w[2] * rad);
            arm.render(ps, buffers, skin.texture(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, sleeves);
            ps.popPose();
        }
    }

    /** Что сделают кнопки мыши в колесе — в правом нижнем углу, клавишами, которые назначены сейчас. */
    static void hints(GuiGraphics g, boolean armed) {
        if (ClientState.concentration) return; // руки уже заняты печатью концентрации
        var o = Minecraft.getInstance().options;
        int y = g.guiHeight() - 8 - KeyIcon.HEIGHT;
        // ПКМ на Обезьяне с оружием в руке — заряд оружия, иначе печать концентрации; ЛКМ — печать Конфронтации (стойка).
        boolean monkey = armed && SealWheel.hovered() == net.chakrajutsu.jutsu.HandSeal.MONKEY.ordinal();
        hint(g, o.keyUse, Component.translatable(monkey ? "hint.chakrajutsu.wheel_use_weapon" : "hint.chakrajutsu.wheel_use"), y);
        hint(g, o.keyAttack, Component.translatable("hint.chakrajutsu.wheel_attack_stance"), y - KeyIcon.HEIGHT - 10);
    }

    private static void hint(GuiGraphics g, KeyMapping key, Component text, int y) {
        var font = Minecraft.getInstance().font;
        int tw = font.width(text), kw = KeyIcon.width(key), x = g.guiWidth() - 8 - tw - 5 - kw;
        HudStyle.panel(g, x - 4, y - 2, kw + tw + 13, KeyIcon.HEIGHT + 4, HudStyle.CHAKRA, 1f);
        KeyIcon.draw(g, key, x, y, 1f);
        g.drawString(font, text, x + kw + 5, y + 2, 0xFF000000 | HudStyle.TEXT);
    }

    private SealIcons() {}
}
