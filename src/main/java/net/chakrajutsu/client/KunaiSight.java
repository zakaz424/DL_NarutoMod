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
 * 0.9.1.7: одиночный кунай и поток сюрикенов — только уголки разброса вокруг ванильного крестика (или метки F6), без точки попадания и подгонки под цель.
 * Пачка (зажатая ЛКМ, 0.9.1.7; автор 26.12: «в этом окне… показывало точно куда полетят твои кунаи»): рамка вокруг точек, где прилетит каждый кунай.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class KunaiSight {
    /** Только для снимков-сравнений: -1 — по игре, 0 — одиночный, 1 — пачка, 2 — сведение. */
    public static int forceMode = -1;
    /** 0.9.1.7: уголки рисуются вокруг обычного ванильного крестика; false — вместо него точка (только для снимка-сравнения). */
    public static boolean vanillaCross = true;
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
        if (event.getName().equals(VanillaGuiLayers.CROSSHAIR) && active() && !vanillaCross) event.setCanceled(true);
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!active()) { shiftSince = -1; lastFrame = 0; return; }
        long now = net.minecraft.Util.getMillis();
        float dt = lastFrame == 0 ? 1f : Math.min(1f, (now - lastFrame) / TRANSITION_MS);
        lastFrame = now;
        float pt = delta.getGameTimeDeltaPartialTick(false);
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        float shuriken = ClientState.shuriken;
        boolean isShuriken = p.getMainHandItem().getItem() instanceof ShurikenItem;
        float[] offs = isShuriken ? new float[0] : KunaiStance.packOffsets();
        boolean volley = offs.length >= 6; // пачка на зажатую ЛКМ (0.9.1.7)
        Vec3 eye = p.getEyePosition(pt), look = p.getViewVector(pt);
        Vec3 side = look.cross(new Vec3(0, 1, 0)); side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        // Из-за плеча рамка стоит вокруг метки вида (ShoulderAim рисует её сам), иначе — вокруг середины экрана.
        boolean shoulder = ShoulderAim.active();
        if (shoulder) {
            float[] m = HudStyle.screen(ShoulderAim.point(mc, p, pt), 0f);
            if (m != null) { cx = m[0]; cy = m[1]; }
        }
        // 0.9.1.7 (автор 26.12: «должен просто показывать разброс, а не указывать точно куда ты попадешь»): рамка — только угол разброса
        // вокруг центра. Не опускается на падение куная, не подгоняется под цель и дальность, без точки попадания.
        float perDeg = pxPerDegree(eye, look, side, 16);
        double single = singleDegrees(shuriken, isShuriken ? ShurikenItem.streamSpread(nextStreak(p)) : 0f);
        float wantW = (float) (single * perDeg), wantH = wantW, wantX = cx, wantY = cy;
        float[][] dots = new float[0][];
        if (volley) { // пачка: точки — куда правда прилетит каждый кунай (тот же полёт, что у сервера), рамка вокруг них
            dots = points(p, offs, pt);
            float x0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y0 = Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
            for (float[] d : dots) { x0 = Math.min(x0, d[0]); x1 = Math.max(x1, d[0]); y0 = Math.min(y0, d[1]); y1 = Math.max(y1, d[1]); }
            if (dots.length > 0) { wantX = (x0 + x1) / 2f; wantY = (y0 + y1) / 2f; wantW = (x1 - x0) / 2f + 5f; wantH = (y1 - y0) / 2f + 5f; }
        }
        shownW += (wantW - shownW) * dt; shownH += (wantH - shownH) * dt; shownX += (wantX - shownX) * dt; shownY += (wantY - shownY) * dt;
        if (Math.abs(shownX - cx) > g.guiWidth() || dt >= 1f) { shownX = wantX; shownY = wantY; }
        if (!volley) { shownX = cx; shownY = cy; } // одиночный — всегда ровно вокруг центра
        draw(g, cx, cy, shownX, shownY, Math.max(3f, shownW), Math.max(3f, shownH), dots, !vanillaCross && !shoulder, now);
        if (!vanillaCross && !shoulder) indicator(g, mc, p, cx, cy);
        g.flush();
    }
    private static long pointsTick = Long.MIN_VALUE;
    private static float pointsYaw, pointsPitch;
    private static Vec3[] pointsAt = new Vec3[0];

    /** Точки попадания кунаев пачки на экране. Полёт считается раз в тик (и при повороте взгляда), на экран ставится каждый кадр. */
    private static float[][] points(LocalPlayer p, float[] offs, float pt) {
        float yaw = p.getViewYRot(pt), pitch = p.getViewXRot(pt);
        long tick = p.level().getGameTime();
        if (tick != pointsTick || Math.abs(yaw - pointsYaw) > 0.3f || Math.abs(pitch - pointsPitch) > 0.3f || pointsAt.length != offs.length / 3) {
            pointsTick = tick; pointsYaw = yaw; pointsPitch = pitch;
            Vec3 eye = p.getEyePosition(pt), run = p.getKnownMovement();
            pointsAt = new Vec3[offs.length / 3];
            for (int i = 0; i < pointsAt.length; i++) {
                Vec3 dir = Vec3.directionFromRotation(pitch - offs[i * 3 + 1], yaw + offs[i * 3]);
                pointsAt[i] = KunaiVolley.predict(p.level(), p, eye, dir, KunaiStance.packSpeed() * offs[i * 3 + 2], run, net.chakrajutsu.entity.ThrownKunai.GRAVITY);
            }
        }
        java.util.List<float[]> out = new java.util.ArrayList<>();
        for (Vec3 at : pointsAt) { float[] s = HudStyle.screen(at, 0f); if (s != null) out.add(s); }
        return out.toArray(new float[0][]);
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
     * Рисует прицел: (cx, cy) — центр прицела, (x, y) — центр рамки (у одиночного тот же), w/h — полуоси рамки в точках интерфейса, dots — сколько бледных
     * кунаев в пачке (0 — одиночный), dot — своя точка в центре вместо ванильного крестика. Можно снять на картинку без игры.
     */
    static void draw(GuiGraphics g, float cx, float cy, float x, float y, float w, float h, float[][] dots, boolean dot, long now) {
        // Точка в центре — только в варианте без ванильного крестика (снимок для сравнения).
        if (dot) {
            g.fill((int) cx - 1, (int) cy - 1, (int) cx + 2, (int) cy + 2, argb(0.55f, 0x000000));
            g.fill((int) cx, (int) cy, (int) cx + 1, (int) cy + 1, argb(0.9f, 0xFFFFFF));
        }
        // Уголки рамки (автор выбрал этот вид из трёх, 25.12): у одиночного всегда симметрично вокруг центра прицела.
        float ghost = 0.42f, l = Math.max(2f, Math.min(5f, Math.min(w, h) * 0.6f));
        corner(g, x - w, y - h, l, 1, 1, ghost); corner(g, x + w, y - h, l, -1, 1, ghost);
        corner(g, x - w, y + h, l, 1, -1, ghost); corner(g, x + w, y + h, l, -1, -1, ghost);
        // Пачка (0.9.1.7): точка каждого куная там, куда он прилетит; светлая с тёмной каймой, соседние не сливаются (у каждой своя кайма).
        for (float[] d : dots) {
            int px = Math.round(d[0]), py = Math.round(d[1]);
            g.fill(px - 1, py - 1, px + 2, py + 2, argb(0.6f, 0x000000));
            g.fill(px, py, px + 1, py + 1, argb(0.95f, 0xA8D8FF));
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