package net.chakrajutsu.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.jutsu.TreeTraining;
import net.chakrajutsu.network.TreePayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/**
 * «Три звезды» у дерева, клиент (0.9.1.10, сервер — jutsu.TreeTraining). Пустая рука, ПКМ по стволу — начать. На коре у ствола рисуется
 * зарубка (снизу, сверху, снизу; угол каждый раз немного другой) и сжимающийся круг — сколько осталось. Камера стоит, мышь водит точкой по коре;
 * зажав атаку тайдзюцу (ПКМ, как черта в Duel), проводишь свою черту поперёк зарубки — крестик, удар. Три удара правой, три левой — серия; каждая
 * чистая серия чуть быстрее, до предела. Мимо или не успел — сухой шлепок, ритм заново. Всё пикселями на самой коре (DynamicTexture), без шкал и чисел.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class TreeTrain {
    private TreeTrain() {}

    /** Окно на удар в начале и предел ускорения, мс; ускорение за чистую серию. */
    static final float BEAT = 1000f, FASTEST = 600f, SPEEDUP = 0.93f;
    /** Пауза перед серией (взглянуть) и после неё, мс. */
    static final long LEAD = 900, REST = 800;

    private static boolean active, hint, drawing;
    private static BlockPos pos = BlockPos.ZERO;
    private static Direction face = Direction.NORTH;
    private static float beat = BEAT;
    private static long t0, flashAt = -1;
    private static boolean flashHit;
    private static int k; // сколько ударов серии уже есть
    private static float cu, cv, du0, dv0;
    private static float[] notch = new float[4]; // x0 y0 x1 y1 в пикселях коры
    private static final java.util.Random RND = new java.util.Random();
    private static double lastX = Double.NaN, lastY;
    private static long hintAt;

    public static boolean active() {
        return active;
    }

    /** ПКМ пустой рукой по стволу рядом: начать (ClientEvents.onInteract). */
    public static boolean wants() {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || active || PaperTrain.active() || p.isShiftKeyDown() || !p.getMainHandItem().isEmpty() || SealWheel.active()) return false;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return false;
        return TreeTraining.trunk(p.level(), hit.getBlockPos()) && p.getEyePosition().distanceTo(hit.getLocation()) <= 2.0;
    }

    public static void start() {
        if (Minecraft.getInstance().hitResult instanceof BlockHitResult hit)
            PacketDistributor.sendToServer(new TreePayload(TreePayload.START, hit.getBlockPos(), 0, 0));
    }

    static void exit() {
        if (!active) return;
        PacketDistributor.sendToServer(TreePayload.of(TreePayload.EXIT, 0, 0));
        active = false;
    }

    public static void received(TreePayload m) {
        if (m.op() == TreePayload.STOP) { active = false; drawing = false; return; }
        if (m.op() != TreePayload.BEGIN) return;
        Minecraft mc = Minecraft.getInstance();
        pos = m.pos();
        // зарубки — на грани ствола к игроку; низ картинки — на бревне, куда смотрел, если над ним есть ещё одно, иначе на бревне ниже
        Vec3 d = mc.player.position().subtract(Vec3.atCenterOf(pos));
        face = Direction.getNearest(d.x, 0, d.z);
        if (!mc.level.getBlockState(pos.above()).is(net.minecraft.tags.BlockTags.LOGS)) pos = pos.below();
        active = true;
        hint = m.side() != 0;
        hintAt = Util.getMillis();
        beat = BEAT;
        restart(Util.getMillis() + LEAD);
        cu = 0f;
        cv = 0f;
        lastX = Double.NaN;
    }

    private static void restart(long at) {
        t0 = at;
        k = 0;
        notch();
    }

    /** Зарубка k-го удара: 0 и 2 снизу, 1 сверху (и так же левой), угол от вертикали 25…50° в случайную сторону. */
    private static void notch() {
        float cy = (k % 3 == 1) ? 9f : 21f + (k % 3 == 2 ? 2f : 0f);
        float cx = 8f + (RND.nextFloat() - 0.5f) * 3f;
        float a = (float) Math.toRadians(25 + RND.nextFloat() * 25) * (RND.nextBoolean() ? 1 : -1);
        float len = 4.5f;
        notch = new float[]{cx - Mth.sin(a) * len, cy - Mth.cos(a) * len, cx + Mth.sin(a) * len, cy + Mth.cos(a) * len};
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        active = false;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null) return;
        if (mc.screen != null) { exit(); return; }
        long now = Util.getMillis();
        boolean down = ClientSetup.DUEL_ATTACK.isDown();
        if (down && !drawing) { drawing = true; du0 = cu; dv0 = cv; }
        else if (!down && drawing) { drawing = false; judge(now); }
        // не успел в окно — промах
        if (now > t0 + (long) ((k + 1) * beat) && now > t0) miss(now);
    }

    private static float px(float u) { return 8f + u * 8f; }
    private static float py(float v) { return 16f + v * 16f; }

    private static void judge(long now) {
        if (now < t0) return; // серия ещё не началась
        float ax = px(du0), ay = py(dv0), bx = px(cu), by = py(cv);
        float lx = bx - ax, ly = by - ay, len = Mth.sqrt(lx * lx + ly * ly);
        if (len < 4f) return; // не черта, а тычок: не в счёт и не промах
        float nx = notch[2] - notch[0], ny = notch[3] - notch[1];
        float cos = Math.abs(lx * nx + ly * ny) / (len * Mth.sqrt(nx * nx + ny * ny));
        boolean crosses = cross(ax, ay, bx, by, notch[0], notch[1], notch[2], notch[3]) && cos < 0.64f; // не круче 50° к зарубке
        if (!crosses) { miss(now); return; }
        flashAt = now;
        flashHit = true;
        PacketDistributor.sendToServer(new TreePayload(TreePayload.STRIKE, BlockPos.ZERO, 1, k < 3 ? 0 : 1));
        k++;
        if (k >= 6) {
            PacketDistributor.sendToServer(TreePayload.of(TreePayload.SERIES, 0, 0));
            beat = Math.max(FASTEST, beat * SPEEDUP);
            restart(now + REST);
            return;
        }
        // следующая зарубка — в свой такт, не раньше
        notch();
    }

    private static void miss(long now) {
        flashAt = now;
        flashHit = false;
        PacketDistributor.sendToServer(new TreePayload(TreePayload.STRIKE, BlockPos.ZERO, 0, 0));
        restart(now + REST);
    }

    static boolean cross(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy) {
        float d1 = side(cx, cy, dx, dy, ax, ay), d2 = side(cx, cy, dx, dy, bx, by), d3 = side(ax, ay, bx, by, cx, cy), d4 = side(ax, ay, bx, by, dx, dy);
        return d1 * d2 < 0 && d3 * d4 < 0;
    }

    private static float side(float x0, float y0, float x1, float y1, float x, float y) {
        return (x1 - x0) * (y - y0) - (y1 - y0) * (x - x0);
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active) return;
        double x = mc.mouseHandler.xpos(), y = mc.mouseHandler.ypos();
        if (!Double.isNaN(lastX) && mc.mouseHandler.isMouseGrabbed()) {
            double unit = mc.getWindow().getHeight() * 0.25;
            cu = Mth.clamp(cu + (float) ((x - lastX) / unit), -1f, 1f);
            cv = Mth.clamp(cv + (float) ((y - lastY) / unit), -1f, 1f);
        }
        lastX = x;
        lastY = y;
    }

    // ---- Кора: 16×32 пикселя на два бревна.
    static final int W = 16, H = 32;
    private static final ResourceLocation TEX = ChakraJutsuMod.id("dynamic/tree_training");
    private static DynamicTexture texture;
    private static final int[] PX = new int[W * H];

    private static void put(int x, int y, int argb) {
        if (x >= 0 && y >= 0 && x < W && y < H) PX[y * W + x] = argb;
    }

    private static void line(float x0, float y0, float x1, float y1, int argb) {
        int n = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) * 2) + 1;
        for (int i = 0; i <= n; i++) put((int) Mth.lerp(i / (float) n, x0, x1), (int) Mth.lerp(i / (float) n, y0, y1), argb);
    }

    private static void ring(float cx, float cy, float r, int argb) {
        int n = Math.max(12, (int) (r * 7));
        for (int i = 0; i < n; i++) put(Math.round(cx + Mth.cos(i * Mth.TWO_PI / n) * r), Math.round(cy + Mth.sin(i * Mth.TWO_PI / n) * r), argb);
    }

    private static void paint(long now) {
        java.util.Arrays.fill(PX, 0);
        if (now >= t0) {
            // зарубка: тёмная черта со светлой кромкой, как свежий срез
            line(notch[0] + 1, notch[1], notch[2] + 1, notch[3], 0xC0E8D8B0);
            line(notch[0], notch[1], notch[2], notch[3], 0xFF2E2012);
            // сколько осталось: круг сжимается к зарубке (метки тайдзюцу)
            float left = 1f - Mth.clamp((now - t0 - k * beat) / beat, 0f, 1f);
            float ncx = (notch[0] + notch[2]) / 2f, ncy = (notch[1] + notch[3]) / 2f;
            ring(ncx, ncy, 3f + 4f * left, left < 0.3f ? 0xC0DC3C3C : 0xA0FFB23C);
        }
        // своя черта: пока тянешь — голубая (чакра)
        if (drawing) line(px(du0), py(dv0), px(cu), py(cv), 0xE04FA8FF);
        if (flashAt >= 0 && now - flashAt < 300) {
            int c = flashHit ? 0xE0FFD24A : 0xE0DC3C3C;
            ring(px(cu), py(cv), 1.5f + (now - flashAt) / 120f, c);
        }
        // точка — куда ведёт мышь
        put(Math.round(px(cu)), Math.round(py(cv)), 0xFF4FA8FF);
        put(Math.round(px(cu)) + 1, Math.round(py(cv)), 0x904FA8FF);
    }

    private static void upload() {
        if (texture == null) {
            texture = new DynamicTexture(W, H, false);
            Minecraft.getInstance().getTextureManager().register(TEX, texture);
        }
        NativeImage img = texture.getPixels();
        if (img == null) return;
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int c = PX[y * W + x];
            img.setPixelRGBA(x, y, (c & 0xFF00FF00) | (c & 0xFF) << 16 | (c >> 16) & 0xFF);
        }
        texture.upload();
    }

    @SubscribeEvent
    public static void onLevel(RenderLevelStageEvent event) {
        if (!active || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        paint(Util.getMillis());
        upload();
        PoseStack ps = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        ps.pushPose();
        ps.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        int raw = LevelRenderer.getLightColor(mc.level, pos.relative(face));
        int light = LightTexture.pack(Math.max(11, LightTexture.block(raw)), LightTexture.sky(raw));
        VertexConsumer vc = buf.getBuffer(RenderType.text(TEX));
        Matrix4f m = ps.last().pose();
        // углы грани: смотрящему слева направо, снизу вверх на два блока
        float e = 0.003f;
        float[][] c = switch (face) {
            case NORTH -> new float[][]{{1, -e}, {0, -e}};
            case SOUTH -> new float[][]{{0, 1 + e}, {1, 1 + e}};
            case WEST -> new float[][]{{-e, 0}, {-e, 1}};
            default -> new float[][]{{1 + e, 1}, {1 + e, 0}};
        };
        vc.addVertex(m, c[0][0], 0, c[0][1]).setColor(255, 255, 255, 255).setUv(0, 1).setLight(light);
        vc.addVertex(m, c[1][0], 0, c[1][1]).setColor(255, 255, 255, 255).setUv(1, 1).setLight(light);
        vc.addVertex(m, c[1][0], 2, c[1][1]).setColor(255, 255, 255, 255).setUv(1, 0).setLight(light);
        vc.addVertex(m, c[0][0], 2, c[0][1]).setColor(255, 255, 255, 255).setUv(0, 0).setLight(light);
        buf.endBatch(RenderType.text(TEX));
        ps.popPose();
    }

    /** Подсказка словами на первых сериях — над прицелом, подписью HudStyle. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || !hint || mc.options.hideGui) return;
        var g = event.getGuiGraphics();
        HudStyle.label(g, mc.font, Component.translatable("hud.chakrajutsu.tree_hint", ClientSetup.DUEL_ATTACK.getTranslatedKeyMessage()), g.guiWidth() / 2f, 4f, HudStyle.CHAKRA, 0.95f, Util.getMillis() - hintAt);
        g.flush();
    }
}
