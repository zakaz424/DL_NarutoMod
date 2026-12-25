package net.chakrajutsu.client;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.Dojutsu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Бьякуган от первого лица (0.9.0.17, Дизайн.md: «Птица в стойке включает его: мир черно-белый»; «черно-белый мир расходится кругом от центра
 * экрана за треть секунды»). Горит, пока в точке Птицы есть чакра (EyeGlow.eyesLit). У Шарингана мир без фильтра: он видит иначе только чужую чакру.
 * Выключается в настройках клиента (dojutsuView), сила — dojutsuViewStrength.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ByakuganView {
    private static final ResourceLocation POST = ResourceLocation.fromNamespaceAndPath(ChakraJutsuMod.MODID, "shaders/post/byakugan.json");
    /** Круг доходит до углов экрана за треть секунды; гаснет за полсекунды. */
    private static final float GROW = 1f / 0.33f, FADE = 2f;
    private static PostChain chain;
    private static boolean broken;
    private static int w, h;
    private static float spread, amount;
    private static long last;

    /** Сколько сейчас от мира чёрно-белого (0…1) и как далеко дошёл круг (0…1,1): для тестов и кадров. */
    public static float amount() { return amount; }
    public static float spread() { return spread; }
    /** Цена фильтра на процессоре, мс за кадр (сглажено). */
    private static double cost;
    public static double cost() { return cost; }

    /** Этот кадр будет обесцвечен: слои чакры надо метить (ByakuganMask). */
    static boolean wants() {
        return !broken && (amount > 0.005f || active());
    }

    /** Включён ли сейчас Бьякуган от первого лица. */
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && EyeGlow.selfKind() == Dojutsu.BYAKUGAN && EyeGlow.eyesLit(mc.player)
                && ClientConfig.dojutsuView() && mc.options.getCameraType().isFirstPerson();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || broken) return;
        Minecraft mc = Minecraft.getInstance();
        long now = net.minecraft.Util.getMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        if (active()) {
            spread = Math.min(1.1f, spread + dt * GROW);
            amount = (float) ClientConfig.dojutsuViewStrength();
        } else {
            amount = Math.max(0f, amount - dt * FADE);
            if (amount <= 0f) spread = 0f;
        }
        if (amount <= 0.005f) return;
        try {
            var main = mc.getMainRenderTarget();
            if (chain == null) {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, POST);
                w = h = -1;
            }
            if (main.width != w || main.height != h) {
                w = main.width;
                h = main.height;
                chain.resize(w, h);
            }
            chain.setUniform("Spread", spread);
            chain.setUniform("Amount", amount);
            long t0 = System.nanoTime();
            // Цепочка пишет только в свой кадр (swap): проход в главный кадр очищает его целиком, а очистку трафарет не останавливает —
            // и огонь с частицами под маской становился чёрным. Обратно в главный кадр переносим сами, с тестом трафарета.
            chain.process(event.getPartialTick().getGameTimeDeltaTicks());
            var swap = chain.getTempTarget("swap");
            boolean mask = ByakuganMask.ready();
            main.bindWrite(true);
            if (mask) ByakuganMask.filterOn();
            try {
                swap.blitToScreen(w, h);
            } finally {
                if (mask) ByakuganMask.filterOff();
            }
            cost = cost * 0.95 + (System.nanoTime() - t0) / 1.0e6 * 0.05;
            main.bindWrite(false);
        } catch (Exception e) {
            broken = true; // шейдерпак или драйвер не дал эффект — без него, игра идёт
            org.slf4j.LoggerFactory.getLogger(ChakraJutsuMod.MODID).warn("Byakugan view off: {}", e.toString());
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (chain != null) chain.close();
        chain = null;
        amount = spread = 0f;
    }

    private ByakuganView() {}
}