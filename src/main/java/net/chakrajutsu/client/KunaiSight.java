package net.chakrajutsu.client;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.item.KunaiItem;
import net.chakrajutsu.item.KunaiVolley;
import net.chakrajutsu.item.ShurikenItem;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Прицел куная с разбросом (автор 25.12: «другой прицел для кунаев, который будет показывать разброс (типа призрачный)»), 0.9.1.6.
 * Кунай или сюрикен в главной руке, вид от первого лица: вместо крестика — точка и призрачная рамка, её размер — настоящий разброс следующего броска
 * (те же числа, что у сервера: KunaiItem.THROW_SPREAD × Access.throwSpread, эллипс KunaiVolley.scatter, прибавка потока ShurikenItem.streamSpread).
 * Угол переводится в точки экрана через ту же проекцию, что у меток на целях (HudStyle.screen): FOV, приближение и масштаб интерфейса учтены.
 * Пачка (быстрый Shift): рамка раскрывается до области, внутри бледные точки по числу кунаев. Сведение (Shift держится): рамка сжимается к метке цели.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class KunaiSight {
    /** Только для снимков-сравнений: -1 — по игре, 0 — одиночный, 1 — пачка, 2 — сведение. */
    public static int forceMode = -1;
    private static final float TRANSITION_MS = 120f;
    private static final ResourceLocation IND_BACK = ResourceLocation.withDefaultNamespace("hud/crosshair_attack_indicator_background"),
            IND_PROGRESS = ResourceLocation.withDefaultNamespace("hud/crosshair_attack_indicator_progress"),
            IND_FULL = ResourceLocation.withDefaultNamespace("hud/crosshair_attack_indicator_full");
    private static float shownW, shownH, shownX, shownY;
    private static long lastFrame, shiftSince = -1, lastShuriken = Long.MIN_VALUE / 2;
    private static int streak = -1;

    private KunaiSight() {}

    /** Свой прицел вместо ванильного: кунай или сюрикен в главной руке, первое лицо, никаких экранов. */
    static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        return p != null && mc.screen == null && !mc.options.hideGui && (mc.options.getCameraType().isFirstPerson() || ShoulderAim.active()) && !ClientState.hudOff
                && ClientConfig.Switch.KUNAI_SIGHT.on() && p.getMainHandItem().getItem() instanceof KunaiItem && !p.isSpectator();
    }

    /** Ушёл сюрикен потоком на ЛКМ: тот же счёт, что у сервера (KunaiThrow.streak). */
    static void shurikenThrown(LocalPlayer p) {
        long now = p.level().getGameTime();
        streak = now - lastShuriken <= ShurikenItem.STREAM_RESET ? streak + 1 : 0;
        lastShuriken = now;
    }

    /** Который сюрикен подряд полетит следующим. */
    private static int nextStreak(LocalPlayer p) {
        return p.level().getGameTime() - lastShuriken <= ShurikenItem.STREAM_RESET ? streak + 1 : 0;
    }

    /** Разброс одиночного броска, градусы (радиус рамки). */
    public static double singleDegrees(float shuriken, float extra) {
        return KunaiItem.spreadDegrees(shuriken, extra);
    }

    @SubscribeEvent
    public static void hideVanilla(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.CROSSHAIR) && active()) event.setCanceled(true);
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!active()) { shiftSince = -1; lastFrame = 0; return; }
        long now = net.minecraft.Util.getMillis();
        float dt = lastFrame == 0 ? 1f : Math.min(1f, (now - lastFrame) / TRANSITION_MS);
        lastFrame = now;
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        float shuriken = ClientState.shuriken;
        boolean isShuriken = p.getMainHandItem().getItem() instanceof ShurikenItem;
        boolean shift = mc.options.keyShift.isDown();
        if (shift && shiftSince < 0) shiftSince = p.level().getGameTime(); else if (!shift) shiftSince = -1;
        boolean volley = !isShuriken && shift && p.level().getGameTime() - shiftSince < net.chakrajutsu.chakra.ServerConfig.kunaiFanTicks() && ShurikenItem.fan(shuriken) > 1;
        boolean locking = !isShuriken && shift && AimMarks.any();
        if (forceMode >= 0) { volley = forceMode == 1; locking = forceMode == 2; }
        // Радиус одиночного броска в точках интерфейса: угол → точка в 10 блоках → проекция.
        Vec3 eye = p.getEyePosition(delta.getGameTimeDeltaPartialTick(false)), look = p.getViewVector(delta.getGameTimeDeltaPartialTick(false));
        Vec3 side = look.cross(new Vec3(0, 1, 0)); side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(look).normalize();
        // Из-за плеча (0.9.1.6) точка — метка взгляда в мире, а не середина экрана; рамка меряется на настоящей дали.
        boolean shoulder = ShoulderAim.active();
        double far = shoulder ? ShoulderAim.point(mc, p, delta.getGameTimeDeltaPartialTick(false)).distanceTo(eye) : aimDistance(mc, p, eye, look);
        if (shoulder) {
            float[] m = HudStyle.screen(eye.add(look.scale(far)), 0f);
            cx = m[0]; cy = m[1];
        }
        float perDeg = pxPerDegree(eye, look, side, Math.max(3, Math.min(64, far)));
        double single = singleDegrees(shuriken, isShuriken ? ShurikenItem.streamSpread(nextStreak(p)) : 0f);
        float wantW = (float) (single * perDeg), wantH = wantW, wantX = cx, wantY = cy;
        // Кунай падает по дуге: рамка опускается туда, куда он придёт на расстоянии того, что под прицелом (точка остаётся там, куда смотришь).
        if (far > 3) {
            double speed = (isShuriken ? KunaiItem.THROW_SPEED * ShurikenItem.SPEED : KunaiItem.THROW_SPEED) * net.chakrajutsu.chakra.Access.throwSpeed(shuriken);
            double gravity = net.chakrajutsu.entity.ThrownKunai.GRAVITY * (isShuriken ? ShurikenItem.GRAVITY_SCALE : 1);
            float[] land = HudStyle.screen(eye.add(look.scale(far)).subtract(0, KunaiItem.dropAt(look, speed, gravity, far), 0), 0f);
            if (land != null) { wantX = land[0]; wantY = land[1]; }
        }
        int dots = 0;
        if (volley) {
            dots = ShurikenItem.fan(shuriken);
            LivingEntity aim = KunaiVolley.aimedClient(p);
            if (aim != null) { // эллипс вокруг цели, в блоках (вдали уже)
                Vec3 at = aim.getPosition(delta.getGameTimeDeltaPartialTick(false)).add(0, aim.getBbHeight() * 0.55, 0);
                float[] c = HudStyle.screen(at, 0f), r = HudStyle.screen(at.add(side.scale(KunaiVolley.SCATTER_WIDE)), 0f), t = HudStyle.screen(at.add(0, KunaiVolley.SCATTER_TALL, 0), 0f);
                if (c != null && r != null && t != null) { wantX = c[0]; wantY = c[1]; wantW = Math.abs(r[0] - c[0]) + wantW; wantH = Math.abs(t[1] - c[1]) + wantH; }
            } else { wantW += KunaiVolley.SCATTER_YAW * perDeg; wantH += KunaiVolley.SCATTER_PITCH * perDeg; }
        }
        if (locking) { wantW = wantH = 1.5f; }
        shownW += (wantW - shownW) * dt; shownH += (wantH - shownH) * dt; shownX += (wantX - shownX) * dt; shownY += (wantY - shownY) * dt;
        if (Math.abs(shownX - cx) > g.guiWidth()) { shownX = wantX; shownY = wantY; }
        float alpha = locking ? 0.35f * Math.max(0f, Math.min(1f, shownW / 3f)) : 1f;
        draw(g, cx, cy, shownX, shownY, Math.max(1.5f, shownW), Math.max(1.5f, shownH), dots, alpha, now);
        indicator(g, mc, p, cx, cy);
        g.flush();
    }

    /** До чего под прицелом (блок или существо), не дальше 64 блоков; ничего — 64. */
    private static double aimDistance(Minecraft mc, LocalPlayer p, Vec3 eye, Vec3 look) {
        Vec3 end = eye.add(look.scale(64));
        var block = p.level().clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        double far = block.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 64 : block.getLocation().distanceTo(eye);
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(p, eye, eye.add(look.scale(far)), p.getBoundingBox().expandTowards(look.scale(far)).inflate(1), e -> !e.isSpectator() && e.isPickable(), far * far);
        return hit == null ? far : hit.getLocation().distanceTo(eye);
    }

    /** Сколько точек интерфейса в одном градусе у центра экрана (через ту же проекцию, что у меток в мире). */
    private static float pxPerDegree(Vec3 eye, Vec3 look, Vec3 side, double far) {
        Vec3 c = eye.add(look.scale(far)), r = eye.add(look.scale(far)).add(side.scale(far * Math.tan(Math.toRadians(5))));
        float[] a = HudStyle.screen(c, 0f), b = HudStyle.screen(r, 0f);
        if (a == null || b == null) return 4f;
        return Math.abs(b[0] - a[0]) / 5f;
    }

    /** Ванильная полоска отката удара под прицелом — как её рисует сам Minecraft (мы его прицел прячем). */
    static void indicator(GuiGraphics g, Minecraft mc, LocalPlayer p, float cx, float cy) {
        if (mc.options.attackIndicator().get() != AttackIndicatorStatus.CROSSHAIR) return;
        float s = p.getAttackStrengthScale(0f);
        boolean full = mc.crosshairPickEntity instanceof LivingEntity && s >= 1f && p.getCurrentItemAttackStrengthDelay() > 5f && mc.crosshairPickEntity.isAlive();
        int x = (int) cx - 8, y = (int) cy - 7 + 16;
        if (full) g.blitSprite(IND_FULL, x, y, 16, 16);
        else if (s < 1f) { int w = (int) (s * 17f); g.blitSprite(IND_BACK, x, y, 16, 4); g.blitSprite(IND_PROGRESS, 16, 4, 0, 0, x, y, w, 4); }
    }

    /**
     * Рисует прицел: (cx, cy) — центр экрана (точка), (x, y) — центр рамки, w/h — полуоси рамки в точках интерфейса, dots — сколько бледных
     * кунаев в пачке (0 — одиночный). Можно снять на картинку без игры.
     */
    static void draw(GuiGraphics g, float cx, float cy, float x, float y, float w, float h, int dots, float alpha, long now) {
        // Точка в центре: светлая с тёмной каймой — видна и на снегу, и ночью.
        g.fill((int) cx - 1, (int) cy - 1, (int) cx + 2, (int) cy + 2, argb(0.55f * alpha, 0x000000));
        g.fill((int) cx, (int) cy, (int) cx + 1, (int) cy + 1, argb(0.9f * alpha, 0xFFFFFF));
        // Уголки рамки (автор выбрал этот вид из трёх, 25.12).
        float ghost = 0.42f * alpha, l = Math.max(2f, Math.min(5f, Math.min(w, h) * 0.6f));
        corner(g, x - w, y - h, l, 1, 1, ghost); corner(g, x + w, y - h, l, -1, 1, ghost);
        corner(g, x - w, y + h, l, 1, -1, ghost); corner(g, x + w, y + h, l, -1, -1, ghost);
        // Пачка: бледные точки по числу кунаев медленно плавают внутри рамки — места не обещают, только «столько и примерно здесь».
        for (int i = 0; i < dots; i++) {
            double ph = now / 1400.0 + i * 2.399, rr = i == 0 ? 0 : 0.35 + 0.45 * ((i * 0.618) % 1.0);
            int px = Math.round(x + (float) (Math.cos(ph) * rr * w)), py = Math.round(y + (float) (Math.sin(ph * 1.3) * rr * h));
            g.fill(px - 1, py - 1, px + 1, py + 1, argb(0.5f * alpha, 0xA8D8FF));
        }
    }
    private static void corner(GuiGraphics g, float x, float y, float l, int sx, int sy, float a) {
        int ix = Math.round(x), iy = Math.round(y), il = Math.round(l);
        int dark = argb(a * 0.6f, 0x000000), light = argb(a, 0xFFFFFF);
        // тёмная подложка на точку шире — светлая линия читается на снегу
        g.fill(Math.min(ix, ix + sx * il) - 1, iy - 1, Math.max(ix, ix + sx * il) + 1, iy + 1 + 1, dark);
        g.fill(ix - 1, Math.min(iy, iy + sy * il) - 1, ix + 1 + 1, Math.max(iy, iy + sy * il) + 1, dark);
        g.fill(Math.min(ix, ix + sx * il), iy, Math.max(ix, ix + sx * il) + 1, iy + 1, light);
        g.fill(ix, Math.min(iy, iy + sy * il), ix + 1, Math.max(iy, iy + sy * il) + 1, light);
    }

    static int argb(float a, int rgb) {
        return ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | rgb;
    }
}