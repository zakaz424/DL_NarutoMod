package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.chakrajutsu.jutsu.HandSeal;

/**
 * Одиночные печати у схемы тела (автор 25.12: «нужно сделать так, чтобы ты понимал, что нажал соло печать»): над схемой по значку на каждую
 * печать, что действует или остывает. Пока действует — значок яркий, чакровый ободок тает; потом значок тусклый и ободок тускло
 * наполняется откатом, а когда печать снова готова — белая вспышка, и значок уходит. Мгновенные (Тигр, Кабан, Собака) коротко вспыхивают.
 * Нельзя (откат, нет чакры, Обезьяна) — значок вздрагивает красным, глухой звук. Без цифр, стиль — HudStyle.
 */
public final class SoloHud {
    private static final int N = HandSeal.values().length;
    /** Когда сработала (вспышка), когда отказ (дрожь), когда снова готова (вспышка ухода). */
    private static final long[] doneAt = new long[N], refusedAt = new long[N], readyFlashAt = new long[N];
    private static final boolean[] wasCooling = new boolean[N];
    /** Порядок значков: кто раньше сработал — левее. */
    private static final java.util.List<Integer> ORDER = new java.util.ArrayList<>();
    /** Значок отказа виден столько, если печать сама по себе не показана. */
    private static final long REFUSE_SHOW_MS = 900;
    private static final float SIZE = 12f, NATURE = 20f;

    private SoloHud() {}

    /** Сервер подтвердил: печать сработала. */
    static void done(int s) {
        doneAt[s] = Util.getMillis();
        bring(s);
        var mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null) { // вспышка чакры на теле
            var p = mc.player;
            for (int i = 0; i < 24; i++) {
                double a = i * Mth.TWO_PI / 24, r = 0.45;
                mc.level.addParticle(net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX() + Math.cos(a) * r, p.getY() + 0.3 + (i % 6) * 0.25, p.getZ() + Math.sin(a) * r,
                        Math.cos(a) * 0.06, 0.03, Math.sin(a) * 0.06);
            }
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BREEZE_INHALE, 1.6f, 0.35f));
        }
    }

    /** Нельзя: значок вздрагивает; sound — глухой звук (у Обезьяны только подсказка). */
    static void refuse(int s, boolean sound) {
        refusedAt[s] = Util.getMillis();
        bring(s);
        if (sound) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.6f, 0.5f));
    }

    private static void bring(int s) {
        ORDER.remove((Integer) s);
        ORDER.add(s);
    }

    /** Для проверок: когда печать в последний раз сработала и когда отказала (мс). */
    public static long doneAt(int s) {
        return doneAt[s];
    }

    public static long refusedAt(int s) {
        return refusedAt[s];
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || ClientState.hudOff || mc.player == null || !ChakraHud.schemeOn) return;
        long now = Util.getMillis();
        java.util.List<Integer> shown = new java.util.ArrayList<>();
        for (int s : ORDER) {
            boolean cooling = SoloSeal.cooling(s) > 0f;
            if (wasCooling[s] && !cooling) readyFlashAt[s] = now;
            wasCooling[s] = cooling;
            if (cooling || SoloSeal.lasting(s) > 0f || boosted(s) || now - refusedAt[s] < REFUSE_SHOW_MS || now - readyFlashAt[s] < HudStyle.FLASH_MS) shown.add(s);
        }
        // Выбранная стихия (автор 30.12): шестиугольник над схемой, первым слева; обычная чакра — ничего. Значки печатей — правее него.
        float x0 = ChakraHud.schemeX;
        net.chakrajutsu.chakra.Nature nature = net.chakrajutsu.chakra.Nature.selected(ClientState.nature);
        if (nature != net.chakrajutsu.chakra.Nature.NONE && ClientConfig.Switch.NATURE_BADGE.on()) {
            float bx = x0 + NATURE / 2f, by = ChakraHud.schemeY - NATURE / 2f - 4f;
            HudStyle.on(g).put(HudStyle.GLOW, bx, by, NATURE * 1.9f, NatureWheel.tint(nature), 0.3f);
            HudStyle.image(g, NatureWheel.hex(nature), bx - NATURE / 2f, by - NATURE / 2f, NATURE, NATURE, 0.9f, false);
            g.flush();
            x0 += NATURE + 5f;
        }
        if (shown.isEmpty()) return;
        float x = x0 + SIZE / 2f, y = ChakraHud.schemeY - SIZE / 2f - 4f;
        for (int s : shown) {
            draw(g, s, x, y, SoloSeal.lasting(s), SoloSeal.cooling(s), boosted(s), doneAt[s], refusedAt[s], readyFlashAt[s], now);
            x += SIZE + 5f;
        }
        g.flush();
    }

    /** Тигр: следующий прыжок усилен — значок горит, пока не прыгнул. */
    private static boolean boosted(int s) {
        return s == HandSeal.TIGER.ordinal() && SoloSkills.tigerBoost();
    }

    /** Рисует один значок по числам (для кадров без игры). */
    static void draw(GuiGraphics g, int s, float cx, float cy, float lasting, float cooling, boolean boosted, long done, long refused, long readyFlash, long now) {
        float r = SIZE / 2f;
        long rAge = now - refused;
        boolean refusing = rAge >= 0 && rAge < HudStyle.REFUSE_MS;
        if (refusing) cx += (float) Math.sin(rAge / 18.0) * 2f * (1f - rAge / (float) HudStyle.REFUSE_MS); // вздрагивает
        boolean active = lasting > 0f || boosted;
        float pop = HudStyle.pop(now - Math.max(done, refused));
        r *= pop;
        var ink = HudStyle.on(g);
        float[] chakra = HudStyle.rgb(HudStyle.CHAKRA);
        // Дно.
        ink.put(HudStyle.FILL, cx, cy, r * 2.3f, new float[]{0.03f, 0.05f, 0.09f}, 0.6f);
        if (active) ink.put(HudStyle.GLOW, cx, cy, r * 3.4f, chakra, 0.3f);
        g.flush();
        // Ободок: пока действует — чакра тает по кругу; на откате — тусклая полоса наполняется.
        var vc = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        var m = g.pose().last().pose();
        int n = 32;
        float part = active ? (boosted && lasting <= 0f ? 1f : lasting) : 1f - cooling;
        int on = active ? SpeedLines.argb(0.9f, HudStyle.CHAKRA) : SpeedLines.argb(0.35f, HudStyle.CHAKRA_LIGHT), off = SpeedLines.argb(0.45f, 0x06070C);
        for (int i = 0; i < n; i++) {
            double a0 = -Math.PI / 2 + Mth.TWO_PI * i / n, a1 = -Math.PI / 2 + Mth.TWO_PI * (i + 1) / n;
            int c = (i + 0.5f) / n <= part ? on : off;
            SealWheel.band(vc, m, cx, cy, 1, 1, a0, a1, r + 0.5f, r + 2f, c, c);
        }
        g.flush();
        SealIcons.flat(g, s, cx, cy, r * 1.7f, active ? 1f : 0.4f);
        float flash = Math.max(HudStyle.flash(done, now), HudStyle.flash(readyFlash, now));
        if (flash > 0f) ink.put(HudStyle.GLOW, cx, cy, r * 3.2f, HudStyle.WHITE, 0.8f * flash);
        if (refusing && HudStyle.refusing(refused + HudStyle.REFUSE_MS, now)) ink.put(HudStyle.GLOW, cx, cy, r * 3f, HudStyle.rgb(HudStyle.RED), 0.7f);
    }
}
