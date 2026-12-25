package net.chakrajutsu.client;

import net.chakrajutsu.ChakraJutsuMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Прицел в виде из-за плеча (хозяин 25.12, 0.9.1.6): не крестик посреди экрана, а метка в мире там, куда правда приходит взгляд из глаз
 * персонажа — блок, существо или предел дальности. Камера стоит сбоку от глаз, поэтому середина экрана совпадает с этой точкой только
 * на одной дали; раньше прицел посередине косил вблизи (камера не смотрит ближе 4 блоков), при смене дали (она догоняется плавно)
 * и при взгляде почти отвесно (поправка рысканья там гаснет). Удар и постановка блока идут в mc.hitResult — метка ровно в нём;
 * броски, рывки и техники летят по тому же лучу из глаз. Тайдзюцу не трогаем: там свой прицел.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ShoulderAim {
    /** Дальше этого — точка на пределе (блоки). */
    static final double FAR = 128;
    /** Даль метки догоняет настоящую за ~50 мс: на краю блока точка не прыгает туда-сюда каждый кадр. */
    private static final double FOLLOW_MS = 50;
    private static double shownFar = Double.NaN;
    private static long lastFrame;
    /** Где метка на экране в этом кадре (пиксели интерфейса); NaN — нет. */
    static float screenX = Float.NaN, screenY = Float.NaN;
    /** Метку закрывает стена от камеры — приглушена. */
    static boolean hidden;

    private ShoulderAim() {}

    static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return ShoulderCam.active() && mc.screen == null && !mc.options.hideGui && !Duel.active() && mc.player != null && !mc.player.isSpectator();
    }

    /** Глаза и взгляд персонажа (тот же луч, что у удара и бросков). */
    static Vec3 eye(LocalPlayer p, float pt) { return p.getEyePosition(pt); }
    static Vec3 look(LocalPlayer p, float pt) { return p.getViewVector(pt); }

    /** Как далеко точка взгляда: то, что под ударом (mc.hitResult), иначе первый блок или существо по лучу, иначе FAR. */
    static double far(Minecraft mc, LocalPlayer p, Vec3 eye, Vec3 look) {
        if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) return mc.hitResult.getLocation().distanceTo(eye);
        Vec3 end = eye.add(look.scale(FAR));
        var block = p.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        double far = block.getType() == HitResult.Type.MISS ? FAR : block.getLocation().distanceTo(eye);
        var hit = ProjectileUtil.getEntityHitResult(p, eye, eye.add(look.scale(far)), p.getBoundingBox().expandTowards(look.scale(far)).inflate(1),
                e -> !e.isSpectator() && e.isPickable(), far * far);
        return hit == null ? far : hit.getLocation().distanceTo(eye);
    }

    /** Точка взгляда с плавной далью (для метки и для рамки куная). */
    static Vec3 point(Minecraft mc, LocalPlayer p, float pt) {
        Vec3 eye = eye(p, pt), look = look(p, pt);
        double want = far(mc, p, eye, look);
        long now = net.minecraft.Util.getMillis();
        double k = lastFrame == 0 || Double.isNaN(shownFar) ? 1 : Math.min(1, (now - lastFrame) / FOLLOW_MS);
        lastFrame = now;
        // Ближе — сразу (упёрся в стену — метка уже на ней), дальше — плавно.
        shownFar = Double.isNaN(shownFar) || want < shownFar ? want : shownFar + (want - shownFar) * k;
        return eye.add(look.scale(shownFar));
    }

    @SubscribeEvent(receiveCanceled = true) // прицел куная тоже гасит ванильный крестик
    public static void hideVanilla(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)) return;
        if (!active()) { screenX = screenY = Float.NaN; shownFar = Double.NaN; return; }
        event.setCanceled(true);
        if (KunaiSight.active()) return; // рамку куная в этой точке рисует KunaiSight
        render(event.getGuiGraphics(), event.getPartialTick());
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        float pt = delta.getGameTimeDeltaPartialTick(false);
        Vec3 at = point(mc, p, pt);
        float[] s = HudStyle.screen(at, 0f);
        screenX = s[0]; screenY = s[1];
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 toward = at.subtract(cam);
        double len = toward.length();
        hidden = len > 0.5 && p.level().clip(new ClipContext(cam, cam.add(toward.scale((len - 0.3) / len)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS;
        if (KunaiSight.active()) return; // с кунаем рисует свой прицел-рамку в этой же точке
        draw(g, screenX, screenY, hidden ? 0.4f : 1f);
        KunaiSight.indicator(g, mc, p, screenX, screenY);
        g.flush();
    }

    /** Метка: точка и четыре коротких штриха вокруг, с тёмной каймой. */
    static void draw(GuiGraphics g, float x, float y, float alpha) {
        int cx = Math.round(x), cy = Math.round(y);
        int dark = KunaiSight.argb(0.5f * alpha, 0x000000), light = KunaiSight.argb(0.9f * alpha, 0xFFFFFF);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, dark);
        g.fill(cx, cy, cx + 1, cy + 1, light);
        int gap = 3, len = 3;
        int[][] ticks = {{cx - gap - len, cy, cx - gap, cy + 1}, {cx + gap + 1, cy, cx + gap + 1 + len, cy + 1},
                {cx, cy - gap - len, cx + 1, cy - gap}, {cx, cy + gap + 1, cx + 1, cy + gap + 1 + len}};
        for (int[] t : ticks) g.fill(t[0] - 1, t[1] - 1, t[2] + 1, t[3] + 1, dark);
        for (int[] t : ticks) g.fill(t[0], t[1], t[2], t[3], light);
    }
}
