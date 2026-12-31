package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.brain.Order;
import net.chakrajutsu.entity.CloneEntity;
import net.chakrajutsu.network.CloneOrderPayload;
import net.chakrajutsu.network.DispelPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Колесо приказов теневым клонам (0.9.1.6, автор подтвердил формации). На той же клавише, что рассеивание (H):
 * короткое нажатие (отпустил раньше HOLD_MS) — рассеять всех, как раньше; держишь — открывается колесо.
 * <ul>
 *   <li>Колесо не открывает экран: ходить можно. Мышь водит курсор колеса, камера стоит.</li>
 *   <li>Колесо мыши — кому приказ: всем или одному клону (силуэт в центре, сам клон в мире отмечен кольцом — видит только хозяин).</li>
 *   <li>Выбор — на отпускании H; ПКМ — отмена. Курсор в центре — ничего.</li>
 *   <li>Сектора (0.9.1.8): Охрана, Окружение, Приманка, Подброс, Клин, Цепь, Рассредоточиться, Засада; переключатель техник в пакете есть, сектора пока нет.</li>
 *   <li>Своих теневых клонов нет — колесо не открывается, подсказка над хотбаром.</li>
 *   <li>В медитации H как раньше — рассеивает (там позже будет окно клонов).</li>
 * </ul>
 */
public final class CloneWheel {
    /** Держал меньше — рассеять; дольше — колесо. */
    static final long HOLD_MS = 250;
    /** Доля радиуса: ближе к центру — ничего не выбрано. */
    static final double INNER = 0.42;
    /** Сектора по часовой стрелке, первый сверху (0.9.1.8: восемь приказов). */
    static final Order[] SECTORS = {Order.GUARD, Order.SURROUND, Order.DECOY, Order.TOSS, Order.WEDGE, Order.CHAIN, Order.SCATTER, Order.AMBUSH};
    static final String[] NAMES = {"wheel.chakrajutsu.clone_guard", "wheel.chakrajutsu.clone_surround", "wheel.chakrajutsu.clone_decoy",
            "wheel.chakrajutsu.clone_toss", "wheel.chakrajutsu.clone_wedge", "wheel.chakrajutsu.clone_chain", "wheel.chakrajutsu.clone_scatter",
            "wheel.chakrajutsu.clone_ambush"};
    /** Середина сектора k (радианы, экран: y вниз, первый — сверху). */
    static double mid(int k) {
        return -Math.PI / 2 + Math.PI * 2 * k / SECTORS.length;
    }

    /** cancelled — отменил ПКМ: до отпускания H колесо снова не откроется. */
    private static boolean held, open, hinted, cancelled;
    private static long downAt, openedAt;
    private static double originX, originY, vx, vy;
    /** Кому: 0 — всем, i — i-му своему клону (по id). */
    private static int who;
    private static int hovered = -1;

    public static boolean active() {
        return open;
    }

    /** Свои теневые клоны рядом (по порядку id). */
    static List<CloneEntity> mine(Minecraft mc) {
        List<CloneEntity> out = new ArrayList<>();
        if (mc.level == null || mc.player == null) return out;
        for (Entity e : mc.level.entitiesForRendering())
            if (e instanceof CloneEntity c && c.isAlive() && c.shadow() && c.ownerId().filter(mc.player.getUUID()::equals).isPresent()) out.add(c);
        out.sort(java.util.Comparator.comparingInt(Entity::getId));
        return out;
    }

    /** Раз в тик вместо прежнего «нажал H — рассеял». */
    static void tick(Minecraft mc) {
        var key = ClientSetup.DISPEL_CLONES;
        if (!ClientConfig.cloneWheel() || Lotus.active() || mc.player == null) {
            while (key.consumeClick()) PacketDistributor.sendToServer(new DispelPayload(true));
            if (open) close();
            held = false;
            return;
        }
        long now = Util.getMillis();
        while (key.consumeClick()) {
            if (!held) {
                held = true;
                hinted = cancelled = false;
                downAt = now;
            }
        }
        boolean down = key.isDown() && mc.screen == null;
        if (held && !open && !cancelled && down && now - downAt >= HOLD_MS) {
            if (!mine(mc).isEmpty()) openWheel(mc, now);
            else if (!hinted) {
                hinted = true;
                mc.player.displayClientMessage(Component.translatable("msg.chakrajutsu.no_shadow_clones"), true);
            }
        }
        if (open && mc.screen != null) close();
        if (held && !down) {
            held = false;
            if (open) finish(mc);
            else if (now - downAt < HOLD_MS && !cancelled) PacketDistributor.sendToServer(new DispelPayload(true));
            cancelled = false;
        }
    }

    private static void openWheel(Minecraft mc, long now) {
        open = true;
        openedAt = now;
        originX = mc.mouseHandler.xpos();
        originY = mc.mouseHandler.ypos();
        vx = vy = 0;
        hovered = -1;
        if (who > mine(mc).size()) who = 0;
    }

    static void close() {
        open = false;
        hovered = -1;
    }

    /** ПКМ в колесе — отмена; ЛКМ в колесе не бьёт. true — клик съеден. */
    static boolean click(int button, boolean press) {
        if (!open) return false;
        if (button == 1 && press) {
            close();
            cancelled = true;
        }
        return true;
    }

    /** Колесо мыши в колесе — кому приказ. true — прокрутка съедена. */
    static boolean scroll(double dy) {
        if (!open || dy == 0) return false;
        int n = mine(Minecraft.getInstance()).size();
        who = Math.floorMod(who + (dy < 0 ? 1 : -1), n + 1);
        return true;
    }

    private static void finish(Minecraft mc) {
        int sector = hovered;
        close();
        if (sector < 0) return;
        List<CloneEntity> clones = mine(mc);
        int clone = who > 0 && who <= clones.size() ? clones.get(who - 1).getId() : -1;
        PacketDistributor.sendToServer(new CloneOrderPayload(SECTORS[sector].ordinal(), clone, lookedAt(mc), -1));
    }

    /** На кого смотрит хозяин (до 32 блоков, с небольшим запасом по рамке), не на своих клонов; -1 — ни на кого. */
    static int lookedAt(Minecraft mc) {
        var p = mc.player;
        if (mc.hitResult instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity e && !own(mc, e)) return e.getId();
        Vec3 eye = p.getEyePosition(1f), look = p.getViewVector(1f), end = eye.add(look.scale(net.chakrajutsu.jutsu.ShadowClones.ORDER_REACH));
        var clip = p.level().clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        end = clip.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p.level(), p, eye, end, new AABB(eye, end).inflate(1.0),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && !own(mc, e), 0.4f);
        return hit != null ? hit.getEntity().getId() : -1;
    }

    private static boolean own(Minecraft mc, Entity e) {
        return e instanceof CloneEntity c && c.ownerId().filter(mc.player.getUUID()::equals).isPresent();
    }

    static int radius(int height) {
        return Math.min(88, (int) (height * 0.27));
    }

    private static void updateCursor(Minecraft mc, int r) {
        double scale = mc.getWindow().getGuiScale();
        double nx = (mc.mouseHandler.xpos() - originX) / scale / r, ny = (mc.mouseHandler.ypos() - originY) / scale / r;
        double len = Math.sqrt(nx * nx + ny * ny);
        if (len > 1.0) { // упёрся в край — центр подтягивается
            nx /= len;
            ny /= len;
            originX = mc.mouseHandler.xpos() - nx * r * scale;
            originY = mc.mouseHandler.ypos() - ny * r * scale;
        }
        vx = nx;
        vy = ny;
        double l = Math.sqrt(vx * vx + vy * vy);
        hovered = l < (hovered >= 0 ? INNER - 0.05 : INNER) ? -1
                : Math.floorMod((int) Math.round((Math.atan2(vy, vx) + Math.PI / 2) / (Math.PI * 2 / SECTORS.length)), SECTORS.length);
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!open || mc.player == null || mc.options.hideGui) return;
        int r = radius(g.guiHeight());
        updateCursor(mc, r);
        List<CloneEntity> clones = mine(mc);
        if (clones.isEmpty()) {
            close();
            return;
        }
        if (who > clones.size()) who = 0;
        CloneEntity chosen = who > 0 ? clones.get(who - 1) : null;
        // Нижняя подпись не должна налезать на сердца и сытость (полоса HUD ~50 точек снизу): колесо поднимается, верх не уходит за экран.
        int cy = Math.max(r + 23, Math.min(g.guiHeight() / 2, g.guiHeight() - 52 - r - 21));
        draw(g, mc, g.guiWidth() / 2, cy, r, hovered, who, clones.size(), (float) vx, (float) vy, Util.getMillis() - openedAt);
        // Выбранный клон отмечен кольцом в мире (только у хозяина: это его экран).
        if (chosen != null) {
            float[] s = HudStyle.screen(chosen.position().add(0, chosen.getBbHeight() + 0.45, 0), 0f);
            if (s != null) HudStyle.ring(HudStyle.on(g), s[0], s[1], 7f, HudStyle.rgb(HudStyle.CHAKRA_LIGHT), 0.9f);
            g.flush();
        }
    }

    /** Только рисует (для превью без игры). */
    static void draw(GuiGraphics g, Minecraft mc, int cx, int cy, int r, int hovered, int who, int count, float cursorX, float cursorY, long age) {
        float pop = HudStyle.pop(age);
        var vc = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        var m = g.pose().last().pose();
        float in = (float) INNER, rr = r * (0.9f + 0.1f * pop);
        for (int s = 0; s < SECTORS.length; s++) {
            double mid = mid(s), half = Math.PI / SECTORS.length - Math.toRadians(1.5);
            boolean hov = s == hovered;
            int fill = SpeedLines.argb(hov ? 0.62f : 0.5f, 0x060708), edge = SpeedLines.argb(hov ? 0.95f : 0.45f, hov ? HudStyle.AMBER : 0xE8F0FF);
            int n = 4;
            for (int k = 0; k < n; k++) {
                double a0 = mid - half + 2 * half * k / n, a1 = mid - half + 2 * half * (k + 1) / n;
                SealWheel.band(vc, m, cx, cy, rr, rr, a0, a1, in, 1f, fill, fill);
                SealWheel.band(vc, m, cx, cy, rr, rr, a0, a1, 0.975f, 1f, edge, edge);
                SealWheel.band(vc, m, cx, cy, rr, rr, a0, a1, in, in + 0.02f, edge, edge);
            }
        }
        g.flush();
        // Значки строя в секторах; подписи — снаружи кольца, против своего сектора.
        float iconR = rr * (in + 1f) / 2f;
        for (int s = 0; s < SECTORS.length; s++) {
            double sm = mid(s);
            float ix = cx + (float) Math.cos(sm) * iconR, iy = cy + (float) Math.sin(sm) * iconR;
            boolean hov = s == hovered;
            icon(g, SECTORS[s], ix, iy, (hov ? 1f : 0.75f) * pop, age);
            Component name = Component.translatable(NAMES[s]);
            float w = mc.font.width(name) + 8, lr = rr + 9f;
            float lx = cx + (float) Math.cos(sm) * lr + (float) Math.signum(Math.round(Math.cos(sm) * 100)) * w / 2f;
            float ly = cy + (float) Math.sin(sm) * lr - 6 + (float) Math.signum(Math.round(Math.sin(sm) * 100)) * 6;
            HudStyle.label(g, mc.font, name, lx, ly, hov ? HudStyle.AMBER : HudStyle.CHAKRA, (hov ? 0.95f : 0.7f) * pop, age);
        }
        // Центр: кому приказ. Все — ряд силуэтов; один — крупный силуэт, под ним точки (какой по счёту), без цифр.
        if (who == 0) {
            int w = 4, gap = 3, total = count * w + (count - 1) * gap;
            for (int i = 0; i < count; i++) silhouette(g, cx - total / 2 + i * (w + gap), cy + 5, 1, 0.8f * pop);
        } else {
            silhouette(g, cx - 4, cy + 7, 2, 0.9f * pop);
            int total = count * 4 - 1;
            for (int i = 0; i < count; i++) dot(g, cx - total / 2f + i * 4 + 0.5f, cy + 11, 1, i == who - 1 ? HudStyle.CHAKRA_LIGHT : HudStyle.CHAKRA_LOW, i == who - 1 ? 0.95f : 0.5f);
        }
        // Курсор колеса.
        HudStyle.point(HudStyle.on(g), cx + cursorX * rr, cy + cursorY * rr, 3f, HudStyle.rgb(hovered >= 0 ? HudStyle.AMBER : HudStyle.CHAKRA), -1, 0f, 0.9f, false);
        g.flush();
    }

    /** Значок строя: зелёная точка — хозяин, красная — враг, голубые — клоны. */
    private static void icon(GuiGraphics g, Order o, float x, float y, float a, long age) {
        int me = HudStyle.GREEN, foe = HudStyle.RED, c = HudStyle.CHAKRA_LIGHT;
        switch (o) {
            case GUARD -> {
                dot(g, x, y, 2, me, a);
                for (int k = 0; k < 6; k++) dot(g, x + (float) Math.cos(Math.PI * k / 3) * 7f, y + (float) Math.sin(Math.PI * k / 3) * 7f, 1, c, a);
            }
            case SURROUND -> {
                dot(g, x, y, 2, foe, a);
                double turn = (age % 4000) / 4000.0 * Math.PI * 0.5;
                for (int k = 0; k < 6; k++) dot(g, x + (float) Math.cos(Math.PI * k / 3 + turn) * 7f, y + (float) Math.sin(Math.PI * k / 3 + turn) * 7f, 1, c, a);
            }
            case DECOY -> { // одна точка перед врагом, остальные за его спиной
                dot(g, x, y, 2, foe, a);
                dot(g, x, y + 6, 1, c, a);
                for (int k = -1; k <= 1; k++) dot(g, x + k * 4, y - 6, 1, c, a * 0.8f);
            }
            case TOSS -> { // клон снизу, хозяин взлетает
                dot(g, x, y + 6, 1, c, a);
                dot(g, x, y - 5, 2, me, a);
                for (int k = 0; k < 3; k++) dot(g, x, y + 2 - k * 2.5f, 1, me, a * 0.35f);
            }
            case WEDGE -> { // угол впереди хозяина, просвет по центру
                dot(g, x, y + 5, 2, me, a);
                for (int k = 1; k <= 2; k++) {
                    dot(g, x - 3.5f * k, y + 3 - 4f * k, 1, c, a);
                    dot(g, x + 3.5f * k, y + 3 - 4f * k, 1, c, a);
                }
            }
            case CHAIN -> {
                dot(g, x, y, 2, me, a);
                for (int k = 1; k <= 2; k++) {
                    dot(g, x - 4.5f * k, y, 1, c, a);
                    dot(g, x + 4.5f * k, y, 1, c, a);
                }
            }
            case SCATTER -> {
                dot(g, x, y, 2, me, a);
                for (int k = 0; k < 4; k++) dot(g, x + (float) Math.cos(Math.PI / 4 + Math.PI * k / 2) * 9f, y + (float) Math.sin(Math.PI / 4 + Math.PI * k / 2) * 9f, 1, c, a);
            }
            case AMBUSH -> { // враг идёт мимо, клоны притаились за укрытиями
                dot(g, x, y - 4, 2, foe, a);
                for (int k = -1; k <= 1; k += 2) {
                    g.fill(Math.round(x + k * 7) - 2, Math.round(y + 2), Math.round(x + k * 7) + 2, Math.round(y + 3), SpeedLines.argb(a * 0.7f, 0xE8F0FF));
                    dot(g, x + k * 7, y + 5, 1, c, a * 0.6f);
                }
            }
            default -> dot(g, x, y, 2, me, a);
        }
    }

    private static void dot(GuiGraphics g, float x, float y, int half, int color, float a) {
        int c = SpeedLines.argb(a, color);
        g.fill(Math.round(x) - half, Math.round(y) - half, Math.round(x) + half + (half == 1 ? 0 : 0), Math.round(y) + half, c);
        if (half == 1) g.fill(Math.round(x) - 1, Math.round(y) - 1, Math.round(x) + 1, Math.round(y) + 1, c);
    }

    /** Силуэт клона (как у счёта клонов при впуске), низ — bottom; k — масштаб. */
    private static void silhouette(GuiGraphics g, int x, int bottom, int k, float a) {
        int head = 3 * k, body = 7 * k, w = 4 * k;
        int top = bottom - body - head - k;
        HudStyle.fill(g, x + k, top, w - 2 * k, head, 1f, true, HudStyle.CHAKRA_LIGHT, HudStyle.CHAKRA_LOW, true, a);
        HudStyle.fill(g, x, top + head + k, w, body, 1f, true, HudStyle.CHAKRA_LIGHT, HudStyle.CHAKRA_LOW, true, a);
    }

    private CloneWheel() {}
}
