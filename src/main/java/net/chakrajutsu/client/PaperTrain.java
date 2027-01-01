package net.chakrajutsu.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.network.PaperPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/**
 * Тренировка стихии листом бумаги, клиент (0.9.1.10, сервер — jutsu.PaperTraining). Бумага в руке: на Alt можно выбрать и закрытую стихию (только
 * для тренировки, target), колесо, ПКМ на Обезьяне — лист крупно перед глазами в двух руках, как карта. Камера стоит, мышь водит чакрой по листу,
 * клавиша чакры — сама игра (своя на стихию, PaperGame), стойку при этом не заряжает. Лист рисуется пикселями кодом (DynamicTexture), без частиц.
 * Подсказка словами — только на первых листах (решает сервер). Выход: снова ПКМ на Обезьяне, удар, открытый экран; остальное решает сервер.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class PaperTrain {
    private PaperTrain() {}

    /** Стихия, выбранная на Alt для тренировки (может быть закрытой). */
    static Nature target = Nature.NONE;
    private static boolean active, hint, reported, heldSent;
    private static Nature nature = Nature.NONE;
    private static PaperGame game;
    private static float cu, cv;
    private static double lastX = Double.NaN, lastY;
    private static long lastHint;

    public static boolean active() {
        return active;
    }

    /** Бумага в главной руке — ПКМ на Обезьяне начинает (или кончает) тренировку. */
    public static boolean wants() {
        var p = Minecraft.getInstance().player;
        return p != null && p.getMainHandItem().is(Items.PAPER);
    }

    /** Выбор на Alt с бумагой в руке: закрытая стихия — цель тренировки. */
    static boolean choose(Nature n) {
        if (n == Nature.NONE || !wants()) return false;
        target = n;
        var p = Minecraft.getInstance().player;
        p.displayClientMessage(Component.translatable("msg.chakrajutsu.paper.target", n.displayName()), true);
        return true;
    }

    /** ПКМ на Обезьяне с бумагой: начать тренировку выбранной стихии или закончить идущую. */
    public static void toggle() {
        if (active) { exit(); return; }
        Nature n = target != Nature.NONE && !Nature.isOpen(Nature.open(ClientState.nature), target) ? target : Nature.NONE;
        if (n == Nature.NONE) {
            Minecraft.getInstance().player.displayClientMessage(Component.translatable("msg.chakrajutsu.paper.pick"), true);
            return;
        }
        PacketDistributor.sendToServer(PaperPayload.of(PaperPayload.START, n.ordinal()));
    }

    static void exit() {
        if (!active) return;
        PacketDistributor.sendToServer(PaperPayload.of(PaperPayload.EXIT, 0));
        end();
    }

    private static void end() {
        active = false;
        game = null;
        heldSent = false;
        lastX = Double.NaN;
    }

    /** Игроки, что держат лист перед глазами (для позы со стороны). */
    static final java.util.Set<Integer> HOLDING = new java.util.HashSet<>();

    public static boolean holding(net.minecraft.world.entity.Entity e) {
        return HOLDING.contains(e.getId());
    }

    public static void received(PaperPayload m) {
        if (m.op() == PaperPayload.POSE) { if (m.hint() != 0) HOLDING.add(m.value()); else HOLDING.remove(m.value()); return; }
        if (m.op() == PaperPayload.STOP) { end(); return; }
        if (m.op() != PaperPayload.SHEET) return;
        nature = Nature.byId(m.value());
        long now = Util.getMillis();
        game = switch (nature) {
            case WIND -> new WindGame(m.seed(), m.k(), now);
            case WATER -> new WaterGame(m.seed(), m.k(), now);
            case FIRE -> new FireGame(m.seed(), m.k(), now);
            case LIGHTNING -> new LightningGame(m.seed(), m.k(), now);
            case EARTH -> new EarthGame(m.seed(), m.k(), now);
            default -> null;
        };
        if (game == null) { exit(); return; }
        active = true;
        hint = m.hint() != 0;
        reported = false;
        cu = 0f;
        cv = -0.2f;
        lastHint = 0;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        end();
        HOLDING.clear();
        target = Nature.NONE;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null) return;
        if (mc.screen != null) { exit(); return; }
        boolean held = ClientSetup.CHAKRA_INFUSE.isDown();
        if (held != heldSent) {
            heldSent = held;
            PacketDistributor.sendToServer(PaperPayload.of(PaperPayload.HOLD, held ? 1 : 0));
        }
        if (game.state() != PaperGame.RUNNING && !reported) {
            reported = true;
            PacketDistributor.sendToServer(new PaperPayload(PaperPayload.DONE, game.state() == PaperGame.WON ? 1 : 0, game.hits(), 0f, 0));
        }
    }

    /** Подсказка словами на первых листах — над листом, подписью HudStyle (тёмная плашка), не поверх бумаги. */
    @SubscribeEvent
    public static void onGui(net.neoforged.neoforge.client.event.RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || !hint || game == null || game.state() != PaperGame.RUNNING || mc.options.hideGui) return;
        if (lastHint == 0) lastHint = Util.getMillis();
        var g = event.getGuiGraphics();
        HudStyle.label(g, mc.font, Component.translatable(game.hintKey(), ClientSetup.CHAKRA_INFUSE.getTranslatedKeyMessage()), g.guiWidth() / 2f, 4f, HudStyle.CHAKRA, 0.95f, Util.getMillis() - lastHint);
        g.flush();
    }

    /** Мышь водит чакрой по листу; камера стоит (ClientEvents.onTurn). */
    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active) return;
        double x = mc.mouseHandler.xpos(), y = mc.mouseHandler.ypos();
        if (!Double.isNaN(lastX) && !SealWheel.active() && mc.mouseHandler.isMouseGrabbed()) {
            double unit = mc.getWindow().getHeight() * 0.3;
            cu = Mth.clamp(cu + (float) ((x - lastX) / unit), -1f, 1f);
            cv = Mth.clamp(cv + (float) ((y - lastY) / unit), -1f, 1f);
        }
        lastX = x;
        lastY = y;
        float[] push = game.push(Util.getMillis());
        if (push != null) { cu = Mth.clamp(cu + push[0], -1f, 1f); cv = Mth.clamp(cv + push[1], -1f, 1f); }
        game.hold(Util.getMillis(), ClientSetup.CHAKRA_INFUSE.isDown() && mc.screen == null);
        game.frame(Util.getMillis(), cu, cv);
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (active && Minecraft.getInstance().screen == null && ClientSetup.CHAKRA_INFUSE.matches(event.getKey(), event.getScanCode())) { if (event.getAction() == 1) pressed(); else if (event.getAction() == 0) released(); }
    }

    @SubscribeEvent
    public static void onMouse(InputEvent.MouseButton.Pre event) {
        if (active && Minecraft.getInstance().screen == null && ClientSetup.CHAKRA_INFUSE.matchesMouse(event.getButton())) { if (event.getAction() == 1) pressed(); else if (event.getAction() == 0) released(); }
    }

    private static void released() {
        if (game == null || game.state() != PaperGame.RUNNING) return;
        if (game.release(Util.getMillis(), cu, cv)) PacketDistributor.sendToServer(PaperPayload.of(PaperPayload.PRESS, 0));
    }

    private static void pressed() {
        if (game == null || game.state() != PaperGame.RUNNING) return;
        game.press(Util.getMillis(), cu, cv);
        PacketDistributor.sendToServer(PaperPayload.of(PaperPayload.PRESS, 0));
    }

    /** Поза со стороны: обе руки вытянуты к лицу, лист между ними — готовая ванильная поза «держит арбалет» (свои позы в 1.21 — только через расширение enum). */
    static final net.minecraft.client.model.HumanoidModel.ArmPose HOLD_SHEET = net.minecraft.client.model.HumanoidModel.ArmPose.CROSSBOW_HOLD;

    static net.neoforged.neoforge.client.extensions.common.IClientItemExtensions paperPose() {
        return new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(net.minecraft.world.entity.LivingEntity e, InteractionHand hand, net.minecraft.world.item.ItemStack stack) {
                return hand == InteractionHand.MAIN_HAND && holding(e) ? HOLD_SHEET : null;
            }
        };
    }

    // ---- Звуки: шелест слева и справа сходится к середине.
    enum Cue { RUSTLE, HIT, MISS, SLOSH, SIZZLE, IGNITE, SMOKE, SPARK, THUMP, CRUMBLE }

    static void sound(Cue c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 eye = mc.player.getEyePosition(), look = mc.player.getLookAngle();
        Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
        switch (c) {
            case RUSTLE -> {
                play(SoundEvents.BOOK_PAGE_TURN, eye.add(right.scale(-1.5)), 0.35f, 0.7f);
                play(SoundEvents.BOOK_PAGE_TURN, eye.add(right.scale(1.5)), 0.35f, 0.75f);
            }
            case HIT -> play(SoundEvents.SHEEP_SHEAR, eye.add(look.scale(0.5)), 0.45f, 1.5f);
            case MISS -> play(SoundEvents.AZALEA_LEAVES_BREAK, eye.add(look.scale(0.5)), 0.5f, 0.7f);
            case SLOSH -> play(SoundEvents.BUCKET_EMPTY, eye.add(look.scale(0.5)), 0.25f, 1.6f);
            case SIZZLE -> play(SoundEvents.FIRE_AMBIENT, eye.add(look.scale(0.5)), 0.35f, 1.4f);
            case IGNITE -> play(SoundEvents.FIRECHARGE_USE, eye.add(look.scale(0.5)), 0.5f, 1.2f);
            case SMOKE -> play(SoundEvents.FIRE_EXTINGUISH, eye.add(look.scale(0.5)), 0.4f, 1.3f);
            case SPARK -> play(SoundEvents.REDSTONE_TORCH_BURNOUT, eye.add(look.scale(0.5)), 0.4f, 1.8f);
            case THUMP -> play(SoundEvents.ROOTED_DIRT_STEP, eye.add(look.scale(0.5)), 0.5f, 0.6f);
            case CRUMBLE -> play(SoundEvents.ROOTED_DIRT_BREAK, eye.add(look.scale(0.5)), 0.6f, 0.8f);
        }
    }

    private static void play(SoundEvent e, Vec3 at, float vol, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(e, SoundSource.PLAYERS, vol, pitch, RandomSource.create(), at.x, at.y, at.z));
    }

    // ---- Лист: 64×64 пикселя, бумага 44×58 посередине.
    static final int SIZE = 64, LEFT = 10, RIGHT = 53, TOP = 3, BOTTOM = 60;
    private static final ResourceLocation TEX = ChakraJutsuMod.id("dynamic/paper_training");
    private static DynamicTexture texture;
    private static final int[] PX = new int[SIZE * SIZE];

    static int x(float u) {
        return Math.round(31.5f + u * 21.5f);
    }

    static int y(float v) {
        return Math.round(31.5f + v * 28.5f);
    }

    static void put(int[] px, int x, int y, int argb) {
        if (x >= 0 && y >= 0 && x < SIZE && y < SIZE) px[y * SIZE + x] = argb;
    }

    /** Смешать цвет поверх бумаги (только там, где бумага есть). */
    static void blend(int[] px, float u, float v, int argb) {
        int x = x(u), y = y(v);
        if (x < 0 || y < 0 || x >= SIZE || y >= SIZE) return;
        int was = px[y * SIZE + x];
        if ((was >>> 24) == 0) return;
        float a = (argb >>> 24) / 255f;
        int r = Math.round(((was >> 16) & 255) * (1 - a) + ((argb >> 16) & 255) * a);
        int g = Math.round(((was >> 8) & 255) * (1 - a) + ((argb >> 8) & 255) * a);
        int b = Math.round((was & 255) * (1 - a) + (argb & 255) * a);
        px[y * SIZE + x] = 0xFF000000 | r << 16 | g << 8 | b;
    }

    static void ring(int[] px, float u, float v, float r, int argb) {
        int n = Math.max(12, (int) (r * 90));
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n;
            blend(px, u + Mth.cos(a) * r * 28.5f / 21.5f, v + Mth.sin(a) * r, argb);
        }
    }

    static void dot(int[] px, float u, float v, int argb) {
        int x = x(u), y = y(v);
        for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 2; dy++) put(px, x + dx, y + dy, argb);
        put(px, x - 1, y, 0x804FA8FF);
        put(px, x + 2, y + 1, 0x804FA8FF);
    }

    /** Чистый лист: бумага с лёгким зерном; gap — половины разошлись (разрезан), torn — верхний угол оторван (0…1). */
    static void sheet(int[] px, int gap, float torn) {
        java.util.Arrays.fill(px, 0);
        for (int y = TOP; y <= BOTTOM; y++) for (int x = LEFT; x <= RIGHT; x++) {
            int noise = ((x * 73 + y * 151) ^ (x * y * 7)) & 7;
            int c = 0xFFF1ECDC - (noise << 16) - (noise << 8) - (noise << 1);
            if (x == LEFT || x == RIGHT || y == TOP || y == BOTTOM) c = 0xFFCFC7B2;
            int xx = x < 32 ? x - gap : x + gap;
            if (torn > 0f && (x - LEFT) + (y - TOP) * 0.8f + ((y * 37 + x * 11) % 5) - 2 < torn * 40f) continue; // рваный край, не ровный срез
            put(px, xx, y, c);
        }
    }

    private static void upload() {
        if (texture == null) {
            texture = new DynamicTexture(SIZE, SIZE, false);
            Minecraft.getInstance().getTextureManager().register(TEX, texture);
        }
        NativeImage img = texture.getPixels();
        if (img == null) return;
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            int c = PX[y * SIZE + x];
            img.setPixelRGBA(x, y, (c & 0xFF00FF00) | (c & 0xFF) << 16 | (c >> 16) & 0xFF); // ARGB → ABGR
        }
        texture.upload();
    }

    /** Прицел посреди листа только мешает: пока лист перед глазами, его нет. */
    @SubscribeEvent
    public static void onCrosshair(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (active && event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR)) event.setCanceled(true);
    }

    private static java.lang.reflect.Method mapHand;
    private static boolean mapHandTried;

    /** Лист в двух руках перед глазами, как карта (ItemInHandRenderer.renderTwoHandedMap), но поднят: наклон как при взгляде вниз. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderHand(RenderHandEvent event) {
        if (!active || game == null) return;
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        game.paint(PX, now, cu, cv);
        upload();
        PoseStack ps = event.getPoseStack();
        MultiBufferSource buf = event.getMultiBufferSource();
        // Ночью лист не тонет во тьме: свет не ниже, чем от факела рядом (читаемость важнее; сам мир не светлеет).
        int light = net.minecraft.client.renderer.LightTexture.pack(Math.max(11, net.minecraft.client.renderer.LightTexture.block(event.getPackedLight())), net.minecraft.client.renderer.LightTexture.sky(event.getPackedLight()));
        ps.pushPose();
        ps.translate(0.0F, 0.04F, -0.72F);
        if (mc.player != null && !mc.player.isInvisible()) {
            if (!mapHandTried) {
                mapHandTried = true;
                try {
                    mapHand = net.minecraft.client.renderer.ItemInHandRenderer.class.getDeclaredMethod("renderMapHand", PoseStack.class, MultiBufferSource.class, int.class, HumanoidArm.class);
                    mapHand.setAccessible(true);
                } catch (ReflectiveOperationException e) {
                    mapHand = null;
                }
            }
            if (mapHand != null) {
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(90.0F));
                try {
                    var r = mc.getEntityRenderDispatcher().getItemInHandRenderer();
                    mapHand.invoke(r, ps, buf, light, HumanoidArm.RIGHT);
                    mapHand.invoke(r, ps, buf, light, HumanoidArm.LEFT);
                } catch (ReflectiveOperationException ignored) {
                }
                ps.popPose();
            }
        }
        ps.scale(2.0F, 2.0F, 2.0F);
        ps.mulPose(Axis.YP.rotationDegrees(180.0F));
        ps.mulPose(Axis.ZP.rotationDegrees(180.0F));
        ps.scale(0.38F, 0.38F, 0.38F);
        ps.translate(-0.5F, -0.5F, 0.0F);
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buf.getBuffer(RenderType.text(TEX));
        float lo = -0.06f, hi = 1.06f;
        vc.addVertex(m, lo, hi, 0).setColor(255, 255, 255, 255).setUv(0, 1).setLight(light);
        vc.addVertex(m, hi, hi, 0).setColor(255, 255, 255, 255).setUv(1, 1).setLight(light);
        vc.addVertex(m, hi, lo, 0).setColor(255, 255, 255, 255).setUv(1, 0).setLight(light);
        vc.addVertex(m, lo, lo, 0).setColor(255, 255, 255, 255).setUv(0, 0).setLight(light);
        ps.popPose();
    }
}
