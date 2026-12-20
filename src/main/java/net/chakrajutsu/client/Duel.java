package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Art;
import net.chakrajutsu.item.KunaiItem;
import net.chakrajutsu.jutsu.Taijutsu;
import net.chakrajutsu.network.DuelPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/**
 * Тайдзюцу на клиенте (сервер — Taijutsu). Атака (по умолчанию ПКМ): точка, куда смотрит прицел на теле противника; долго держать — сильная;
 * зажать и провести прямую — линия. Защита (по умолчанию ЛКМ): метка атаки видна на теле нападающего — зеркально тому, куда бьют, —
 * навести на неё прицел и нажать, пока она не исчезла (сильную — держать). Линию отбивают такой же линией, с кунаем — перечеркнув её.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class Duel {
    /** Провести линию: сдвиг прицела по телу больше LINE_MIN блоков; на всё проведение LINE_TICKS тиков (треть секунды). */
    private static final float LINE_MIN = 0.25f;
    private static final int LINE_TICKS = 7;
    /** Метку засчитывает, если прицел прошёл от неё не дальше MARK_R блоков; линию — если концы совпали с точностью LINE_TOL. */
    private static final double MARK_R = 0.3, LINE_TOL = 0.35;
    /**
     * Поверхность тела — плоскость на столько блоков ближе к смотрящему, чем середина тела. Прицел ищет место на ней же, где рисуется
     * метка, поэтому метка ложится ровно под прицел при любом наклоне взгляда.
     */
    private static final double SURFACE = 0.3;

    private static int opponent = -1;
    private static float attackPts, linePts, defensePts;
    /** Готовность подброса (0…1, AirCombo). */
    private static float launchReady;
    /** Сколько очков можно накопить сейчас (растёт с тайдзюцу); сверх 3 ударов и 1 линии копятся всё дольше. */
    private static float attackMost = Taijutsu.MOST_ATTACK, lineMost = Taijutsu.MOST_LINE;
    /** Доля тика для отрисовки: метки идут за телом плавно. */
    private static float partial;

    private record Incoming(int kind, float u0, float v0, float u1, float v1, int hold, long until, long since, boolean kunai, boolean strong, boolean slash, boolean launch) {
        /** Разрез кунаем ещё только показан белой линией: отбивать рано. */
        boolean telling() {
            return slash && Util.getMillis() < since + SLASH_TELL_MS;
        }
    }

    private static final long SLASH_TELL_MS = Taijutsu.SLASH_TELL * 50L, LAND_MS = Taijutsu.LAND_DELAY * 50L;
    /** Пропущенные: красные, пока удар не дошёл (и ещё чуть-чуть). */
    private static final Map<Integer, Incoming> MISSED = new HashMap<>();
    private static final float[] BLOOD = {0.9f, 0.05f, 0.05f};
    /** Попала линия: лёгкий толчок камеры (градусов), гаснет за AIM_PUNCH_TICKS. */
    private static final float AIM_PUNCH = 3f;
    private static final int AIM_PUNCH_TICKS = 4;
    private static float punchYaw, punchPitch;
    private static int punchLeft;

    private static final Map<Integer, Incoming> INCOMING = new HashMap<>();
    /** Свои атаки, пока противник их не отбил и не пропустил: видны себе зелёными и полупрозрачными. */
    private static final Map<Integer, Incoming> OUTGOING = new HashMap<>();

    /** Цвета меток противника: обычная, с кунаем, сильная, сильная с кунаем (ярче и крупнее всех); своя атака; своя защита. */
    private static final float[] MARK = {1f, 0.35f, 0.2f}, MARK_KUNAI = {1f, 0.85f, 0.85f}, MARK_STRONG = {1f, 0.6f, 0.05f},
            MARK_STRONG_KUNAI = {1f, 0.95f, 0.25f}, MINE = {0.3f, 1f, 0.4f}, GUARD = {0.4f, 0.8f, 1f},
            /** Подброс: фиолетово-белый, крупнее, мерцает; при защите берётся с запасом LAUNCH_REACH и первым. */
            LAUNCH = {0.75f, 0.4f, 1f};
    private static final float LAUNCH_SIZE = 1.5f, LAUNCH_REACH = 1.8f;
    private static final float MINE_ALPHA = 0.45f, STRONG_KUNAI_SIZE = 1.5f;

    /** Своя атака: где на теле начал, где сейчас, сколько тиков держит; линия. */
    private static float[] from, now;
    private static int held;
    private static boolean line, attackLatch;
    /** Своя защита: какую метку держит, сколько тиков; начало линии защиты. */
    private static int guarding = -1, guardTicks;
    private static float[] guardFrom, guardNow;
    private static boolean defendDown;

    public static boolean active() {
        return opponent >= 0;
    }

    public static void onPayload(DuelPayload m) {
        switch (m.op()) {
            case DuelPayload.STATE -> {
                if (opponent >= 0 && m.id() < 0) {
                    INCOMING.clear();
                    OUTGOING.clear();
                    MISSED.clear();
                }
                opponent = m.id();
                attackPts = m.at(0);
                linePts = m.at(1);
                defensePts = m.at(2);
                if (m.f().length > 4) {
                    attackMost = m.at(3);
                    lineMost = m.at(4);
                }
                launchReady = m.f().length > 5 ? m.at(5) : 0f;
            }
            case DuelPayload.LIMBS -> LimbWounds.set(m.id(), m.f());
            case DuelPayload.STUN -> stunUntil = Util.getMillis() + m.a();
            case DuelPayload.AIR -> {
                if (m.a() == 3) chaseFrom((int) m.at(0), (long) m.at(1));
                else if (m.a() == 2) AirCam.cue(m.f().length > 1 ? (long) m.at(1) : 250L);
                else AirCam.onPayload(m.id(), m.a() == 1, m.f().length > 0 ? (int) m.at(0) : -1);
            }
            case DuelPayload.INCOMING -> {
                long t = Util.getMillis();
                // Зеркально: удар в левое плечо защитника виден ему слева — на правом плече нападающего, который стоит к нему лицом.
                INCOMING.put(m.id(), new Incoming(m.a(), -m.at(0), m.at(1), -m.at(2), m.at(3), (int) m.at(4), t + (long) (m.at(5) * 50f), t, m.at(6) > 0f, m.f().length > 7 && m.at(7) > 0f, m.f().length > 8 && m.at(8) > 0f, m.f().length > 9 && m.at(9) > 0f));
            }
            case DuelPayload.OUTGOING -> { // своя атака: как её видит сам нападающий, без зеркала
                long t = Util.getMillis();
                OUTGOING.put(m.id(), new Incoming(m.a(), m.at(0), m.at(1), m.at(2), m.at(3), (int) m.at(4), t + (long) (m.at(5) * 50f), t, m.at(6) > 0f, m.at(7) > 0f, m.f().length > 8 && m.at(8) > 0f, m.f().length > 9 && m.at(9) > 0f));
            }
            case DuelPayload.RESOLVED -> {
                Incoming was = INCOMING.remove(m.id());
                Incoming out = OUTGOING.remove(m.id());
                if (m.a() == 1 && HUD_MARKS) fx(FX_PARRY, was != null ? was : out); // отбили: осколки (у защитника — уже в win)
                if (m.id() == guarding) guarding = -1;
                if (m.a() == Taijutsu.MISSED) { // не отбил: краснеет, урон через полсекунды
                    if (was != null && was.slash()) SlashFx.play(opponent, was.u0(), was.v0(), was.u1(), was.v1(), true); // разрез дошёл — красная вспышка
                    if (was != null) MISSED.put(m.id(), new Incoming(was.kind(), was.u0(), was.v0(), was.u1(), was.v1(), 0, Util.getMillis() + LAND_MS + 150, Util.getMillis(), was.kunai(), was.strong(), was.slash(), was.launch()));
                } else {
                    Incoming hit = MISSED.remove(m.id());
                    if (m.a() == 0 && hit != null && hit.kind() == DuelPayload.LINE && ClientConfig.aimPunch()) punch(hit);
                }
            }
            case DuelPayload.ANIM -> {
                DuelAnim.start(m.id(), m.f());
                if ((int) m.at(0) == DuelPayload.ANIM_SLASH && m.f().length > 5) slashFlash(m.id(), (int) m.at(5), m.f());
            }
            case DuelPayload.WOUNDS -> System.arraycopy(m.f(), 0, ClientState.wounds, 0, Math.min(6, m.f().length));
            default -> { }
        }
    }

    /**
     * Разрез кунаем: вспышка клинка (SlashFx) у всех. Защитник видит её там же, где свои метки, — зеркально на нападающем;
     * остальные (и сам нападающий) — на теле того, кого режут.
     */
    private static void slashFlash(int attacker, int defender, float[] f) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me == null) return;
        if (me.getId() == defender) SlashFx.play(attacker, -f[1], f[2], -f[3], f[4], false);
        else SlashFx.play(defender, f[1], f[2], f[3], f[4], false);
    }

    private static Player other() {
        var level = Minecraft.getInstance().level;
        return opponent < 0 || level == null || !(level.getEntity(opponent) instanceof Player p) ? null : p;
    }

    // ------------------------------------------------------------------ тело как плоскость

    /** Вправо от тела, повёрнутого на yaw градусов. */
    private static Vec3 right(float yaw) {
        float r = (float) Math.toRadians(yaw);
        return new Vec3(-Mth.cos(r), 0, -Mth.sin(r));
    }

    /** Насколько ось «вбок» тела видна смотрящему поперёк взгляда (не меньше 0,25: тело боком — u не улетает). */
    private static double across(Vec3 right, Vec3 n) {
        double rs = right.z * n.x - right.x * n.z; // right · (n × вверх), n × вверх = (−n.z, 0, n.x)
        return Math.abs(rs) < 0.25 ? Math.copySign(0.25, rs == 0 ? 1 : rs) : rs;
    }

    /**
     * Куда на теле e смотрит прицел: {вбок от середины, высота от ступней} или null — мимо. Луч взгляда пересекается с поверхностью тела —
     * плоскостью SURFACE ближе к глазам, — той же, где рисуется метка (world). wide — шире силуэта: отсюда можно начать линию.
     */
    private static float[] onBody(LocalPlayer p, LivingEntity e, boolean wide) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), base = e.position();
        Vec3 n = new Vec3(eye.x - base.x, 0, eye.z - base.z);
        if (n.lengthSqr() < 1.0E-4) return null;
        n = n.normalize();
        double den = look.dot(n);
        if (Math.abs(den) < 1.0E-4) return null;
        double t = base.add(n.scale(SURFACE)).subtract(eye).dot(n) / den;
        if (t <= 0) return null;
        Vec3 at = eye.add(look.scale(t)).subtract(base);
        Vec3 side = new Vec3(-n.z, 0, n.x);
        float u = (float) (at.dot(side) / across(right(e.yBodyRot), n)), v = (float) at.y;
        if (wide) return Taijutsu.nearSilhouette(u, v) ? new float[]{u, v} : null;
        return Math.abs(u) > 0.75f || v < -0.2f || v > e.getBbHeight() + 0.3f ? null : new float[]{u, v};
    }

    private static float[] onBody(LocalPlayer p, LivingEntity e) {
        return onBody(p, e, false);
    }

    /** Точка (u, v) на поверхности тела e в мире — на плоскости SURFACE ближе к камере (плавно, с долей тика). */
    static Vec3 world(LivingEntity e, float u, float v) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 base = e.getPosition(partial);
        Vec3 n = new Vec3(cam.x - base.x, 0, cam.z - base.z);
        n = n.lengthSqr() < 1.0E-4 ? Vec3.ZERO : n.normalize();
        Vec3 r = right(Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot));
        if (n == Vec3.ZERO) return base.add(r.scale(u)).add(0, v, 0);
        Vec3 side = new Vec3(-n.z, 0, n.x);
        // вбок — поперёк взгляда (как в onBody), вглубь — на поверхность
        return base.add(side.scale(u * across(r, n))).add(0, v, 0).add(n.scale(SURFACE));
    }

    // ------------------------------------------------------------------ клавиши

    /** До ванильной обработки клавиш (ClientEvents): начало боя, атака и защита. */
    static void onClientTickPre(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p != null && punchLeft > 0) {
            punchLeft--;
            p.setYRot(p.getYRot() + punchYaw);
            p.setXRot(Mth.clamp(p.getXRot() + punchPitch, -90f, 90f));
        }
        if (p == null || mc.screen != null) return;
        if (!active()) {
            SPECIAL_KEYS.clear();
            tryStart(mc, p);
            return;
        }
        // Воздушная серия: меток нет. Нападающий жмёт атаку в ритм — каждое нажатие удар; у защитника клавиши боя молчат.
        if (AirCam.active(p)) {
            boolean press = false;
            while (ClientSetup.DUEL_ATTACK.consumeClick()) press = true;
            while (mc.options.keyAttack.consumeClick()) { }
            while (mc.options.keyUse.consumeClick()) { }
            while (ClientSetup.TEMPO.consumeClick()) { }
            mc.options.keyAttack.setDown(false);
            mc.options.keyUse.setDown(false);
            boolean guard = false;
            while (ClientSetup.DUEL_DEFEND.consumeClick()) guard = true;
            while (ClientSetup.DUEL_LAUNCH.consumeClick()) { }
            while (ClientSetup.DUEL_UPPERCUT.consumeClick()) { }
            if (press && AirCam.striking(p)) PacketDistributor.sendToServer(DuelPayload.of(DuelPayload.ATTACK, 0, DuelPayload.AIR_HIT));
            if (guard && !AirCam.striking(p)) PacketDistributor.sendToServer(DuelPayload.of(DuelPayload.DEFEND, DuelPayload.AIR_PARRY, 0));
            return;
        }
        // В воздухе (отскок, рывок, прыжок) бой клавиш не трогает: ЛКМ — снова отскок, как вне боя.
        if (!p.onGround() && !p.isInWater()) return;
        // В бою ванильные ЛКМ и ПКМ ничего не делают: всё на своих клавишах.
        while (mc.options.keyUse.consumeClick()) { }
        while (mc.options.keyAttack.consumeClick()) { }
        mc.options.keyUse.setDown(false);
        mc.options.keyAttack.setDown(false);
        INCOMING.values().removeIf(i -> Util.getMillis() > i.until() + 200);
        OUTGOING.values().removeIf(i -> Util.getMillis() > i.until() + 200);
        MISSED.values().removeIf(i -> Util.getMillis() > i.until());
        Player o = other();
        if (o == null) return;
        // Подброс ногой (D) и апперкот (A): короткое нажатие — удар; удержание — обычный шаг (обход по кругу).
        int special = SPECIAL_KEYS.tick();
        if (stunned()) { // оглушён апперкотом: ни атаки, ни защиты
            while (ClientSetup.DUEL_ATTACK.consumeClick()) { }
            while (ClientSetup.DUEL_DEFEND.consumeClick()) { }
            attack(p, o, false);
            defend(p, o, false);
            return;
        }
        if (special >= 0 && launchReady < 1f) refuse(); // откат: полоска мигает красным
        else if (special >= 0) PacketDistributor.sendToServer(DuelPayload.of(DuelPayload.ATTACK, 0, special));
        attack(p, o, ClientSetup.isHeld(ClientSetup.DUEL_ATTACK));
        defend(p, o, ClientSetup.isHeld(ClientSetup.DUEL_DEFEND));
    }

    /** Подброс сейчас нельзя: полоска отката краснеет до этого момента (мс), тихий щелчок. */
    private static long refusedUntil;
    private static final long REFUSE_MS = 450;

    private static void refuse() {
        refusedUntil = Util.getMillis() + REFUSE_MS;
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.DISPENSER_FAIL, 1.3f, 0.35f));
    }

    /** Противник подброшен моим ударом: кого и до какого момента (мс) можно догнать рывком (бег + прыжок). */
    private static int chaseId = -1;
    private static long chaseUntil;

    private static void chaseFrom(int id, long ms) {
        chaseId = id;
        chaseUntil = ms <= 0 ? 0 : Util.getMillis() + ms;
        chaseRefused = false;
        Minecraft mc = Minecraft.getInstance();
        if (ms > 0 && mc.player != null) mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.chakrajutsu.chase",
                mc.options.keySprint.getTranslatedKeyMessage(), mc.options.keyJump.getTranslatedKeyMessage()), true);
    }

    private static boolean chaseRefused;

    /** Бег + прыжок, пока подброшенный в воздухе, — рывок за ним. Обычный запрет прыжков в бою его не касается. */
    private static void tryChase(LocalPlayer p, net.minecraft.client.Options opts) {
        if (Util.getMillis() >= chaseUntil || !opts.keyJump.isDown() || !opts.keySprint.isDown() || TargetDash.active() || ClientState.faint
                || p.level() == null || !(p.level().getEntity(chaseId) instanceof LivingEntity e)) return;
        if (ClientMovement.legs() < net.chakrajutsu.chakra.Limbs.BOOST_MIN) {
            if (!chaseRefused) {
                chaseRefused = true;
                refuse();
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.chakrajutsu.chase_legs"), true);
            }
            return;
        }
        chaseUntil = 0;
        TargetDash.chase(p, e);
    }

    /** Короче этого (мс) — нажатие клавиши подброса/апперкота считается ударом, дольше — шагом. */
    private static final long TAP_MS = 200;

    /** Нажатия ловятся в самый миг события, а не раз в тик: короткое нажатие между тиками не теряется, длительность точная. */
    @SubscribeEvent
    public static void onKey(net.neoforged.neoforge.client.event.InputEvent.Key event) {
        SPECIAL_KEYS.event(k -> k.matches(event.getKey(), event.getScanCode()), event.getAction());
    }

    @SubscribeEvent
    public static void onMouse(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre event) {
        SPECIAL_KEYS.event(k -> k.matchesMouse(event.getButton()), event.getAction());
    }

    /** Клавиши особых ударов: нажатие короче TAP_MS — удар; пока не ясно, шаг вбок не идёт. */
    private static final class Specials {
        private final net.minecraft.client.KeyMapping[] keys = {ClientSetup.DUEL_LAUNCH, ClientSetup.DUEL_UPPERCUT};
        private final int[] kinds = {DuelPayload.LAUNCH, DuelPayload.UPPERCUT};
        private final long[] since = new long[2];
        private final boolean[] down = new boolean[2];

        /** Короткое нажатие уже было, тик его ещё не забрал; старше KEEP_MS — забыто (например, был в воздухе). */
        private int tapped = -1;
        private long tappedAt;
        private static final long KEEP_MS = 400;

        void event(java.util.function.Predicate<net.minecraft.client.KeyMapping> is, int action) {
            long now = Util.getMillis();
            for (int k = 0; k < 2; k++) {
                if (!is.test(keys[k])) continue;
                if (action == org.lwjgl.glfw.GLFW.GLFW_PRESS && active() && Minecraft.getInstance().screen == null) {
                    since[k] = now;
                    down[k] = true;
                } else if (action == org.lwjgl.glfw.GLFW.GLFW_RELEASE && down[k]) {
                    down[k] = false;
                    if (now - since[k] > TAP_MS) continue;
                    tapped = kinds[k];
                    tappedAt = now;
                }
            }
        }

        void clear() {
            tapped = -1;
            down[0] = down[1] = false;
        }

        /** Было короткое нажатие — какой удар (DuelPayload), иначе -1. */
        int tick() {
            for (var key : keys) while (key.consumeClick()) { }
            int out = Util.getMillis() - tappedAt <= KEEP_MS ? tapped : -1;
            tapped = -1;
            return out;
        }

        /** Клавиша этого шага вбок сейчас, может быть, удар — шаг ждёт. */
        boolean holds(net.minecraft.client.KeyMapping move) {
            long now = Util.getMillis();
            for (int k = 0; k < 2; k++)
                if (down[k] && now - since[k] < TAP_MS && keys[k].getKey().equals(move.getKey())) return true;
            return false;
        }
    }

    private static final Specials SPECIAL_KEYS = new Specials();

    /** Оглушение апперкотом: до этого момента (мс). */
    private static long stunUntil;

    static boolean stunned() {
        return Util.getMillis() < stunUntil;
    }

    /** Промах защиты (нажал — ничего не отбил): защита заперта до этого момента (мс). */
    private static long defendLock;
    private static final long DEFEND_LOCK_MS = 400;
    private static boolean pressWon;

    /** Контратака: допуск точного повтора линии (концы, блоки) у новичка и у Санина; направление — не больше COUNTER_ANGLE. */
    private static final float COUNTER_TOL = 0.1f, COUNTER_TOL_SANNIN = 0.16f, COUNTER_ANGLE = 0.26f;

    private static void tryStart(Minecraft mc, LocalPlayer p) {
        // С кунаем в руке ПКМ — только стойка, в бой не входит. Без стойки ЛКМ по подсвеченному врагу — обычный рывок с ударом (Rhythm).
        // В стойке (ПКМ или зарядка куная) рывков нет, кроме одного: ЛКМ по врагу в дальности рывка — бросок и рывок следом, и этот рывок
        // всегда начинает тайдзюцу. Защитнику придётся отбить и кунай, и удар с налёта. Врага нет — просто бросок (KunaiStance).
        if (p.getMainHandItem().getItem() instanceof KunaiItem kunai) {
            if (!KunaiStance.guards(p) || p.getCooldowns().isOnCooldown(kunai)) return;
            LivingEntity prey = TargetDash.preyInStance(p);
            if (prey instanceof Player target && mc.options.keyAttack.consumeClick()) {
                while (mc.options.keyAttack.consumeClick()) { }
                Rhythm.swallow(mc.options.keyAttack.isDown());
                KunaiStance.throwNow(p, kunai);
                PacketDistributor.sendToServer(DuelPayload.of(DuelPayload.START, target.getId(), DuelPayload.START_SURE));
                TargetDash.duelDash(p, target);
            }
            return;
        }
        // ПКМ вместо ЛКМ, когда доступен рывок к игроку: рывок, и первая атака — с налёта.
        LivingEntity enemy = Rhythm.prey() == null ? null : TargetDash.prey(p);
        if (enemy instanceof Player target && mc.options.keyUse.consumeClick()) {
            while (mc.options.keyUse.consumeClick()) { }
            mc.options.keyUse.setDown(false);
            TargetDash.duelDash(p, target); // долетает без удара: первый удар — меткой, её можно отбить
            PacketDistributor.sendToServer(DuelPayload.of(DuelPayload.START, target.getId(), 1));
            return;
        }
        // ПКМ по игроку вплотную.
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player target && p.distanceTo(target) <= Taijutsu.START
                && mc.options.keyUse.consumeClick()) {
            while (mc.options.keyUse.consumeClick()) { }
            mc.options.keyUse.setDown(false);
            PacketDistributor.sendToServer(DuelPayload.of(DuelPayload.START, target.getId(), 0));
        }
    }

    private static void attack(LocalPlayer p, Player o, boolean down) {
        if (!down) {
            if (from != null && !attackLatch) send(p, o);
            from = null;
            attackLatch = false;
            return;
        }
        if (attackLatch) return;
        float[] at = onBody(p, o, true);
        if (from == null) {
            // Точка — только по силуэту; линию можно начать и снаружи, рядом с телом, и вести к нужной части тела или насквозь.
            boolean body = at != null && Taijutsu.onSilhouette(at[0], at[1]);
            if (at == null || !(body && attackPts >= 1f || linePts >= 1f)) { // мимо — атаки нет
                attackLatch = true;
                return;
            }
            from = at;
            now = at;
            held = 0;
            entered = body ? 0 : -1;
            line = false;
            return;
        }
        held++;
        if (at != null) now = clampLine(from, at);
        if (!line && linePts >= 1f && Mth.length(now[0] - from[0], now[1] - from[1]) > LINE_MIN) line = true;
        if (entered < 0 && Taijutsu.trim(from[0], from[1], now[0], now[1]) != null) entered = held;
        // Начал снаружи и тела так и не коснулся — линия не идёт.
        if (entered < 0 && held > LINE_WAIT) {
            attackLatch = true;
            from = null;
            return;
        }
        if (line && entered >= 0 && held - entered >= LINE_TICKS) {
            send(p, o);
            attackLatch = true;
            from = null;
        }
    }

    /** Начатая снаружи линия ждёт касания тела не дольше стольких тиков; тик, когда коснулась (−1 — ещё нет). */
    private static final int LINE_WAIT = 30;
    private static int entered = -1;

    /** Линия не длиннее, чем позволяет тайдзюцу (считая от входа в тело): дальше прицела она не тянется. */
    private static float[] clampLine(float[] a, float[] b) {
        float most = Taijutsu.lineLength(ClientState.art(Art.TAIJUTSU)), du = b[0] - a[0], dv = b[1] - a[1], len = Mth.sqrt(du * du + dv * dv);
        float[] in = Taijutsu.trim(a[0], a[1], b[0], b[1]);
        float allowed = in == null ? most + Taijutsu.LINE_REACH * 1.5f : (float) Mth.length(in[0] - a[0], in[1] - a[1]) + most;
        return len <= allowed ? b : new float[]{a[0] + du * allowed / len, a[1] + dv * allowed / len};
    }

    private static void send(LocalPlayer p, Player o) {
        if (line ? linePts < 1f : attackPts < 1f) return;
        if (line ? Taijutsu.trim(from[0], from[1], now[0], now[1]) == null : !Taijutsu.onSilhouette(from[0], from[1])) return; // тела не задела
        float[] end = line ? now : from;
        PacketDistributor.sendToServer(DuelPayload.of(DuelPayload.ATTACK, 0, line ? DuelPayload.LINE : DuelPayload.POINT, from[0], from[1], end[0], end[1], held));
        if (line) linePts -= 1f;
        else attackPts -= 1f;
    }

    /**
     * Защита. Нажал на метку-точку — берёт её (точка ближе линии: линия противника не закрывает точки под собой). Повёл прицел, не отпуская, —
     * это линия защиты: на отпускании она отбивает линию противника, если совпала с ней, и все точки, через которые прошла.
     */
    private static void defend(LocalPlayer p, Player o, boolean down) {
        float[] at = onBody(p, o);
        if (down && !defendDown && Util.getMillis() < defendLock) return; // промахнулся недавно — защита заперта
        if (down && !defendDown) { // нажал: какую метку берёт
            pressWon = false;
            guarding = -1;
            guardTicks = 0;
            guardFrom = at;
            guardNow = at;
            if (at != null) {
                double best = MARK_R;
                for (var e : INCOMING.entrySet()) { // сперва подброс: его метка главная, берётся с запасом
                    Incoming i = e.getValue();
                    if (i.launch() && !i.telling() && dist(at, i.u0(), i.v0()) <= MARK_R * LAUNCH_REACH) {
                        guarding = e.getKey();
                        break;
                    }
                }
                if (guarding < 0) for (var e : INCOMING.entrySet()) { // потом ближайшая точка
                    Incoming i = e.getValue();
                    double d = dist(at, i.u0(), i.v0());
                    if (i.kind() == DuelPayload.POINT && !i.telling() && d <= best) {
                        best = d;
                        guarding = e.getKey();
                    }
                }
                if (guarding < 0) for (var e : INCOMING.entrySet()) { // точки нет — линия, которую начинают рядом с ней
                    Incoming i = e.getValue();
                    if (i.kind() == DuelPayload.LINE && !i.telling() && segment(at, i) <= 1.2) {
                        guarding = e.getKey();
                        break;
                    }
                }
            }
            if (guarding >= 0 && INCOMING.get(guarding).kind() == DuelPayload.POINT && INCOMING.get(guarding).hold() <= 0) win(guarding);
        } else if (down) {
            guardTicks++;
            if (at != null) guardNow = at;
            Incoming i = guarding < 0 ? null : INCOMING.get(guarding);
            if (i == null) guarding = -1;
            else if (i.kind() == DuelPayload.POINT && guardTicks >= i.hold()) win(guarding);
        } else if (defendDown) { // отпустил: линию защиты сверяет
            if (guarding >= 0) {
                Incoming i = INCOMING.get(guarding);
                if (i != null && i.kind() == DuelPayload.LINE && guardFrom != null && guardNow != null && lineBlocks(i, p)) win(guarding, exact(i));
            }
            if (stroke()) {
                java.util.List<Integer> swept = new java.util.ArrayList<>();
                for (var e : INCOMING.entrySet()) {
                    Incoming i = e.getValue();
                    if (i.telling()) continue;
                    if (i.kind() == DuelPayload.LINE) {
                        if (guardFrom != null && guardNow != null && lineBlocks(i, p)) swept.add(e.getKey());
                    } else if (guardTicks >= i.hold() && near(guardFrom, guardNow, i.u0(), i.v0()) <= MARK_R) swept.add(e.getKey());
                }
                for (int id : swept) win(id);
            }
            if (!pressWon) defendLock = Util.getMillis() + DEFEND_LOCK_MS; // ничего не отбил — наказание
            guarding = -1;
            guardFrom = guardNow = null;
        }
        defendDown = down;
    }

    /** Защитник ведёт прицел — это линия защиты, а не нажатие. */
    private static boolean stroke() {
        return guardFrom != null && guardNow != null && Mth.length(guardNow[0] - guardFrom[0], guardNow[1] - guardFrom[1]) > LINE_MIN;
    }

    /** Расстояние от точки (u, v) до отрезка a–b. */
    private static double near(float[] a, float[] b, float u, float v) {
        double du = b[0] - a[0], dv = b[1] - a[1], len = du * du + dv * dv;
        double t = len < 1.0E-6 ? 0 : Mth.clamp(((u - a[0]) * du + (v - a[1]) * dv) / len, 0, 1);
        return Math.hypot(u - (a[0] + du * t), v - (a[1] + dv * t));
    }

    private static boolean lineBlocks(Incoming i, LocalPlayer p) {
        boolean kunai = p.getMainHandItem().getItem() instanceof KunaiItem;
        if (kunai && crosses(guardFrom, guardNow, i)) return true;
        boolean same = dist(guardFrom, i.u0(), i.v0()) < LINE_TOL && dist(guardNow, i.u1(), i.v1()) < LINE_TOL;
        boolean back = dist(guardFrom, i.u1(), i.v1()) < LINE_TOL && dist(guardNow, i.u0(), i.v0()) < LINE_TOL;
        return same || back;
    }

    private static void win(int id) {
        win(id, false);
    }

    /** Отбил; counter — линия повторена точно: контратака. */
    private static void win(int id, boolean counter) {
        pressWon = true;
        if (HUD_MARKS) fx(counter ? FX_COUNTER : FX_PARRY, INCOMING.get(id));
        PacketDistributor.sendToServer(DuelPayload.of(DuelPayload.DEFEND, id, counter ? 1 : 0));
        INCOMING.remove(id);
        if (id == guarding) guarding = -1;
    }

    /** Линия защиты точно повторяет линию атаки (тот же ход, не обратный): узкий допуск по концам и направлению, чуть шире с тайдзюцу. */
    private static boolean exact(Incoming i) {
        if (guardFrom == null || guardNow == null || i.launch()) return false;
        float tai = Math.min(net.chakrajutsu.chakra.Rank.controlScale(ClientState.art(Art.TAIJUTSU)), net.chakrajutsu.chakra.Rank.SANNIN.ordinal())
                / net.chakrajutsu.chakra.Rank.SANNIN.ordinal();
        float tol = Mth.lerp(tai, COUNTER_TOL, COUNTER_TOL_SANNIN);
        if (dist(guardFrom, i.u0(), i.v0()) > tol || dist(guardNow, i.u1(), i.v1()) > tol) return false;
        double a = Math.atan2(guardNow[1] - guardFrom[1], guardNow[0] - guardFrom[0]), b = Math.atan2(i.v1() - i.v0(), i.u1() - i.u0());
        double d = Math.abs(Mth.wrapDegrees((a - b) * Mth.RAD_TO_DEG)) * Mth.DEG_TO_RAD;
        return d <= COUNTER_ANGLE;
    }

    private static double dist(float[] a, float u, float v) {
        return Math.hypot(a[0] - u, a[1] - v);
    }

    private static double segment(float[] a, Incoming i) {
        double du = i.u1() - i.u0(), dv = i.v1() - i.v0(), len = du * du + dv * dv;
        double t = len < 1.0E-6 ? 0 : Mth.clamp(((a[0] - i.u0()) * du + (a[1] - i.v0()) * dv) / len, 0, 1);
        return Math.hypot(a[0] - (i.u0() + du * t), a[1] - (i.v0() + dv * t));
    }

    /** Отрезки пересекаются. */
    private static boolean crosses(float[] a, float[] b, Incoming i) {
        double d1 = side(i.u0(), i.v0(), i.u1(), i.v1(), a[0], a[1]), d2 = side(i.u0(), i.v0(), i.u1(), i.v1(), b[0], b[1]);
        double d3 = side(a[0], a[1], b[0], b[1], i.u0(), i.v0()), d4 = side(a[0], a[1], b[0], b[1], i.u1(), i.v1());
        return d1 * d2 < 0 && d3 * d4 < 0;
    }

    private static double side(double ax, double ay, double bx, double by, double px, double py) {
        return (bx - ax) * (py - ay) - (by - ay) * (px - ax);
    }

    /**
     * В бою — вперёд и назад так же медленно, а вбок (A/D) — только по кругу вокруг противника: расстояние до него не меняется,
     * а камера не поворачивается сама — взгляд остаётся под управлением игрока (только в варианте .1, см. ORBIT).
     */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (!active()) return;
        var in = event.getInput();
        var opts = Minecraft.getInstance().options;
        if (stunned()) { // оглушён — стоит на месте
            in.forwardImpulse = 0f;
            in.leftImpulse = 0f;
            in.up = in.down = in.left = in.right = in.jumping = false;
            return;
        }
        if (event.getEntity() instanceof LocalPlayer me) {
            if (AirCam.active(me)) { // воздушная серия: оба висят, ходить и прыгать нечем
                in.forwardImpulse = in.leftImpulse = 0f;
                in.up = in.down = in.left = in.right = in.jumping = false;
                return;
            }
            tryChase(me, opts);
            if (TargetDash.active()) { // летит: шаг по кругу скорость рывка не перебивает
                in.forwardImpulse = in.leftImpulse = 0f;
                in.jumping = false;
                return;
            }
        }
        if (in.leftImpulse > 0f && SPECIAL_KEYS.holds(opts.keyLeft) || in.leftImpulse < 0f && SPECIAL_KEYS.holds(opts.keyRight)) in.leftImpulse = 0f; // может, это удар
        float strafe = in.leftImpulse;
        in.leftImpulse = 0f;
        in.left = in.right = false;
        in.forwardImpulse *= WALK;
        event.getEntity().setSprinting(false);
        // Обычный прыжок пробелом в бою запрещён; прыжки на чакре (пробел, пока копишь чакру) — как прежде.
        // Руки складывают печати — Ctrl+прыжок к противнику или ему за спину тоже разрешён.
        if (!ClientEvents.charging() && !(event.getEntity() instanceof LocalPlayer me && ClientMovement.sealDash(me, in.forwardImpulse < 0f))) in.jumping = false;
        if (ORBIT && strafe != 0f && event.getEntity() instanceof LocalPlayer p && other() instanceof Player o) orbit(p, o, Math.signum(strafe));
    }

    /** Шаг по кругу за тик (блоки) — как ходьба в бою, вдвое медленнее обычной. */
    private static final double ORBIT_STEP = 0.1;

    /** Шаг вбок по окружности с центром в противнике: side > 0 — влево. */
    private static void orbit(LocalPlayer p, Player o, float side) {
        if (!p.onGround() && !p.isInWater() && !ClientMovement.onWater()) return;
        double rx = p.getX() - o.getX(), rz = p.getZ() - o.getZ(), r = Math.sqrt(rx * rx + rz * rz);
        if (r < 0.3) return;
        float yaw = p.getYRot() * Mth.DEG_TO_RAD;
        double lx = Mth.cos(yaw), lz = Mth.sin(yaw); // «влево» у Minecraft
        double tx = -rz / r, tz = rx / r;
        double way = (tx * lx + tz * lz) * side >= 0 ? 1 : -1; // по касательной в сторону шага
        double a = way * ORBIT_STEP / r, cos = Math.cos(a), sin = Math.sin(a);
        double nx = rx * cos - rz * sin, nz = rx * sin + rz * cos; // тот же радиус, повернулся на угол a
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(o.getX() + nx - p.getX(), v.y, o.getZ() + nz - p.getZ());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        opponent = -1;
        INCOMING.clear();
        OUTGOING.clear();
        MISSED.clear();
        FX.clear();
        TRAIL.clear();
        SPR.clear();
        DuelAnim.clear();
        SlashFx.clear();
        java.util.Arrays.fill(ClientState.wounds, 0f);
    }

    // ------------------------------------------------------------------ рисунок

    private static final net.minecraft.resources.ResourceLocation DOT = ChakraJutsuMod.id("textures/misc/duel_dot.png"), RING = ChakraJutsuMod.id("textures/misc/duel_ring.png");
    /** Метка: точка и кольцо, которое сжимается к ней, пока уходит время (блоки). Линия — цепочка точек, крупных у начала и мелких к концу. */
    private static final float DOT_R = 0.06f, RING_MIN = 0.08f, RING_MAX = 0.3f, LINE_STEP = 0.07f, LINE_HEAD = 0.075f, LINE_TAIL = 0.03f;

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        SlashFx.render(ps, cam); // вспышки разрезов видны всем, и вне своего боя
        DashArrow.render(ps, cam, partial);
        ps.popPose();
        Player o = other();
        HUD.clear();
        SPR.clear();
        if (o == null || mc.options.hideGui) return;
        org.joml.Quaternionf turn = event.getCamera().rotation();
        if (HUD_MARKS) { // метки — интерфейсом: запоминает, как мир ложится на экран, а рисует потом поверх всего (render)
            toScreen.set(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
            hudCam = cam;
            hudUp = new Vec3(turn.transform(new org.joml.Vector3f(0, 1, 0)));
        }
        if (HUD_MARKS) { // метки интерфейсом: рамки, approach-круги, ленты, вспышки исходов (рисует render поверх экрана)
            hudMarks(o, Util.getMillis());
            return;
        }
        ringPass = false;
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer dots = buffers.getBuffer(RenderType.entityTranslucentEmissive(DOT));
        long t = Util.getMillis();
        java.util.List<Object[]> rings = new java.util.ArrayList<>();
        // Подброс рисуется последним — поверх остальных.
        java.util.List<java.util.Map.Entry<Integer, Incoming>> order = new java.util.ArrayList<>(INCOMING.entrySet());
        order.sort((x, y) -> Boolean.compare(x.getValue().launch(), y.getValue().launch()));
        for (var e : order) {
            Incoming i = e.getValue();
            float left = Mth.clamp((i.until() - t) / (float) Math.max(1, i.until() - i.since()), 0f, 1f);
            float[] col = e.getKey() == guarding ? GUARD : i.launch() ? LAUNCH : i.strong() ? i.kunai() ? MARK_STRONG_KUNAI : MARK_STRONG : i.kunai() ? MARK_KUNAI : MARK;
            float r = col[0], g = col[1], b = col[2], size = i.strong() && i.kunai() ? STRONG_KUNAI_SIZE : 1f;
            if (i.launch()) { // мерцает: то крупнее и белее, то фиолетовее
                float flick = 0.5f + 0.5f * Mth.sin(t * 0.025f);
                size = LAUNCH_SIZE * (0.9f + 0.25f * flick);
                r = Mth.lerp(flick, r, 1f);
                g = Mth.lerp(flick, g, 1f);
                b = Mth.lerp(flick, b, 1f);
            }
            if (i.telling()) continue; // разрез: сперва только вспышка клинка (SlashFx), метка — когда его можно отбить
            if (i.kind() == DuelPayload.LINE) {
                line(ps, dots, turn, world(o, i.u0(), i.v0()), world(o, i.u1(), i.v1()), r, g, b, 0.45f + 0.55f * left);
                rings.add(new Object[]{world(o, i.u0(), i.v0()), LINE_HEAD * 1.8f + (RING_MAX - RING_MIN) * left, new float[]{r, g, b, 0.5f + 0.5f * left}});
            } else {
                Vec3 c = world(o, i.u0(), i.v0());
                sprite(ps, dots, turn, c, DOT_R * size, r, g, b, 1f);
                rings.add(new Object[]{c, (RING_MIN + (RING_MAX - RING_MIN) * left) * size, new float[]{r, g, b, 0.4f + 0.6f * left}});
            }
        }
        // Пропущенные — красный след, пока удар не дошёл.
        for (Incoming i : MISSED.values()) {
            float fade = Mth.clamp((i.until() - t) / (float) Math.max(1, i.until() - i.since()), 0f, 1f);
            if (i.slash()) continue; // разрез дошёл — его красная вспышка уже в SlashFx
            if (i.kind() == DuelPayload.LINE) line(ps, dots, turn, world(o, i.u0(), i.v0()), world(o, i.u1(), i.v1()), BLOOD[0], BLOOD[1], BLOOD[2], 0.4f + 0.6f * fade);
            else sprite(ps, dots, turn, world(o, i.u0(), i.v0()), DOT_R * 1.2f, BLOOD[0], BLOOD[1], BLOOD[2], 0.4f + 0.6f * fade);
        }
        // Свои атаки — зелёные полупрозрачные: и уже отправленные (пока противник их не отбил), и та, что сейчас проводит.
        for (Incoming i : OUTGOING.values()) {
            if (i.kind() == DuelPayload.LINE) line(ps, dots, turn, world(o, i.u0(), i.v0()), world(o, i.u1(), i.v1()), MINE[0], MINE[1], MINE[2], MINE_ALPHA);
            else sprite(ps, dots, turn, world(o, i.u0(), i.v0()), DOT_R * (i.strong() ? 1.3f : 1f), MINE[0], MINE[1], MINE[2], MINE_ALPHA);
        }
        if (from != null && now != null) {
            if (line) line(ps, dots, turn, world(o, from[0], from[1]), world(o, now[0], now[1]), MINE[0], MINE[1], MINE[2], MINE_ALPHA + 0.2f);
            else sprite(ps, dots, turn, world(o, from[0], from[1]), DOT_R * (held >= Taijutsu.STRONG ? 1.3f : 1f), MINE[0], MINE[1], MINE[2], MINE_ALPHA + 0.2f);
        }
        // Своя линия защиты.
        if (defendDown && stroke())
            line(ps, dots, turn, world(o, guardFrom[0], guardFrom[1]), world(o, guardNow[0], guardNow[1]), 0.4f, 0.8f, 1f, 1f);
        buffers.endBatch(RenderType.entityTranslucentEmissive(DOT));
        VertexConsumer ring = buffers.getBuffer(RenderType.entityTranslucentEmissive(RING));
        ringPass = true;
        for (Object[] x : rings) {
            float[] c = (float[]) x[2];
            sprite(ps, ring, turn, (Vec3) x[0], (float) x[1], c[0], c[1], c[2], c[3]);
        }
        buffers.endBatch(RenderType.entityTranslucentEmissive(RING));
        ps.popPose();
    }

    /** Попала линия: камеру толкает по ходу удара (зеркально — как его видит защитник). */
    private static void punch(Incoming i) {
        float du = i.u1() - i.u0(), dv = i.v1() - i.v0(), len = Mth.sqrt(du * du + dv * dv);
        if (len < 1.0E-3f) return;
        punchYaw = -du / len * AIM_PUNCH / AIM_PUNCH_TICKS;
        punchPitch = -dv / len * AIM_PUNCH / AIM_PUNCH_TICKS;
        punchLeft = AIM_PUNCH_TICKS;
    }

    /** Линия — точки от начала (крупные, яркие) к концу (мелкие, бледнее): видно, откуда вести. */
    private static void line(PoseStack ps, VertexConsumer c, org.joml.Quaternionf turn, Vec3 a, Vec3 b, float r, float g, float bl, float alpha) {
        if (HUD_MARKS) { // на экране: концы прижаты к краю каждый сам, цепочка точек — между ними по экрану
            float[] pa = screen(a, LINE_HEAD), pb = screen(b, LINE_TAIL);
            int n = Math.max(2, (int) Math.ceil(Math.hypot(pb[0] - pa[0], pb[1] - pa[1]) / Math.max(2f, (pa[2] + pb[2]) * 0.9f)));
            for (int k = 0; k <= n; k++) {
                float f = k / (float) n;
                HUD.add(new float[]{Mth.lerp(f, pa[0], pb[0]), Mth.lerp(f, pa[1], pb[1]), Mth.lerp(f, pa[2], pb[2]), r, g, bl, alpha * Mth.lerp(f, 1f, 0.55f), 0f});
            }
            return;
        }
        int n = Math.max(2, (int) Math.ceil(a.distanceTo(b) / LINE_STEP));
        for (int k = 0; k <= n; k++) {
            float f = k / (float) n;
            sprite(ps, c, turn, a.lerp(b, f), Mth.lerp(f, LINE_HEAD, LINE_TAIL), r, g, bl, alpha * Mth.lerp(f, 1f, 0.55f));
        }
    }

    // ------------------------------------------------------------------ метки интерфейсом (0.8.4.1, опыт)

    /**
     * Метки тайдзюцу рисуются не в мире, а интерфейсом: место на теле проецируется на экран, а если оно за краем (или за спиной) —
     * метка прижимается к краю экрана, поэтому всегда видна. Водят всё так же центром экрана.
     */
    static final boolean HUD_MARKS = true;
    /** Вариант .1: шаг вбок (A/D) в бою — по кругу вокруг противника; иначе вбок не ходят. */
    static final boolean ORBIT = HUD_MARKS;
    /** Что рисовать поверх экрана в этот кадр: {x, y, радиус (пиксели интерфейса), r, g, b, alpha, 1 — кольцо}. */
    private static final java.util.List<float[]> HUD = new java.util.ArrayList<>();
    private static final Matrix4f toScreen = new Matrix4f();
    private static Vec3 hudCam = Vec3.ZERO, hudUp = new Vec3(0, 1, 0);
    private static boolean ringPass;
    /** Отступ от края экрана для прижатых меток; радиус метки на экране — в этих пределах. */
    private static final float EDGE = 12f, MIN_R = 1.5f, MAX_R = 48f;

    /** Точка мира на экране (пиксели интерфейса), прижатая к краю, и радиус кружка size блоков там: {x, y, r}. */
    private static float[] screen(Vec3 at, float size) {
        Minecraft mc = Minecraft.getInstance();
        float gw = mc.getWindow().getGuiScaledWidth(), gh = mc.getWindow().getGuiScaledHeight(), cx = gw / 2f, cy = gh / 2f;
        float[] p = project(at, gw, gh), q = project(at.add(hudUp.scale(size)), gw, gh);
        float r = p[2] > 0f && q[2] > 0f ? Mth.clamp((float) Math.hypot(q[0] - p[0], q[1] - p[1]), MIN_R, MAX_R) : 3f;
        float dx = p[0] - cx, dy = p[1] - cy;
        boolean behind = p[2] <= 0f;
        if (behind && Math.abs(dx) + Math.abs(dy) < 1f) dy = 1f; // ровно за спиной — вниз
        float sx = Math.abs(dx) < 1.0E-3f ? Float.MAX_VALUE : (cx - EDGE) / Math.abs(dx), sy = Math.abs(dy) < 1.0E-3f ? Float.MAX_VALUE : (cy - EDGE) / Math.abs(dy);
        float s = Math.min(sx, sy);
        if (behind || s < 1f) { // за краем или за спиной — на краю, в ту же сторону
            p[0] = cx + dx * s;
            p[1] = cy + dy * s;
        }
        return new float[]{p[0], p[1], r};
    }

    /** {x, y, 1 — перед камерой или −1 — за спиной}. */
    private static float[] project(Vec3 at, float gw, float gh) {
        org.joml.Vector4f v = new org.joml.Vector4f((float) (at.x - hudCam.x), (float) (at.y - hudCam.y), (float) (at.z - hudCam.z), 1f);
        toScreen.transform(v);
        float w = Math.abs(v.w) < 1.0E-4f ? 1.0E-4f : Math.abs(v.w);
        float nx = v.x / w, ny = v.y / w; // делит на |w|: за спиной сторона (лево/право, верх/низ) остаётся верной
        return new float[]{(nx * 0.5f + 0.5f) * gw, (0.5f - ny * 0.5f) * gh, v.w > 0f ? 1f : -1f};
    }

    // ------------------------------------------------------------------ оформление меток (0.8.6)

    private static final net.minecraft.resources.ResourceLocation[] TEX = {
            ChakraJutsuMod.id("textures/misc/duel_fill.png"), ChakraJutsuMod.id("textures/misc/duel_frame.png"), ChakraJutsuMod.id("textures/misc/duel_glow.png"),
            ChakraJutsuMod.id("textures/misc/duel_approach.png"), ChakraJutsuMod.id("textures/misc/duel_ribbon.png"), ChakraJutsuMod.id("textures/misc/duel_arrow.png"),
            ChakraJutsuMod.id("textures/misc/duel_shard.png"), ChakraJutsuMod.id("textures/misc/duel_crack.png"), ChakraJutsuMod.id("textures/misc/duel_icon_fist.png"),
            ChakraJutsuMod.id("textures/misc/duel_icon_kunai.png"), ChakraJutsuMod.id("textures/misc/duel_icon_up.png"), ChakraJutsuMod.id("textures/misc/duel_icon_star.png")};
    private static final int FILL = 0, FRAME = 1, GLOW = 2, APPROACH = 3, RIBBON = 4, ARROW = 5, SHARD = 6, CRACK = 7, FIST = 8, KUNAI = 9, UP = 10, STAR = 11;

    /** Картинка поверх экрана: текстура, центр, ширина и высота (пиксели интерфейса), поворот, цвет. */
    private record Spr(int tex, float x, float y, float w, float h, float rot, float r, float g, float b, float a) {}

    private static final java.util.List<Spr> SPR = new java.util.ArrayList<>();

    /** Исход метки: отбил (белые осколки), контратака (золото). Место — на теле противника (u, v), как у метки. */
    private record Fx(int type, float u0, float v0, float u1, float v1, boolean line, long start) {}

    private static final int FX_PARRY = 0, FX_COUNTER = 1;
    private static final long FX_MS = 420, POP_MS = 120, SHAKE_MS = 260, TRAIL_MS = 260;
    private static final java.util.List<Fx> FX = new java.util.ArrayList<>();
    /** След прицела при защите: {u, v, когда}. */
    private static final java.util.ArrayDeque<float[]> TRAIL = new java.util.ArrayDeque<>();
    private static long trailLast;
    private static final float[] GOLD = {1f, 0.82f, 0.25f}, WHITE = {1f, 1f, 1f};

    private static void fx(int type, Incoming i) {
        if (i == null) return;
        FX.add(new Fx(type, i.u0(), i.v0(), i.u1(), i.v1(), i.kind() == DuelPayload.LINE, Util.getMillis()));
        var sounds = Minecraft.getInstance().getSoundManager();
        if (type == FX_COUNTER) sounds.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 1f));
        else sounds.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.8f, 0.35f));
    }

    private static void spr(int tex, float x, float y, float w, float h, float rot, float[] c, float a) {
        if (a > 0.01f) SPR.add(new Spr(tex, x, y, w, h, rot, c[0], c[1], c[2], Mth.clamp(a, 0f, 1f)));
    }

    private static void spr(int tex, float x, float y, float size, float[] c, float a) {
        spr(tex, x, y, size, size, 0f, c, a);
    }

    private static float[] mix(float[] c, float[] d, float f) {
        return new float[]{Mth.lerp(f, c[0], d[0]), Mth.lerp(f, c[1], d[1]), Mth.lerp(f, c[2], d[2])};
    }

    private static float[] dark(float[] c) {
        return new float[]{c[0] * 0.22f, c[1] * 0.22f, c[2] * 0.22f};
    }

    /** Появление: 0,6 → 1,05 → 1 за POP_MS. */
    private static float pop(long age) {
        if (age >= POP_MS) return 1f;
        float f = age / (float) POP_MS;
        return f < 0.7f ? Mth.lerp(f / 0.7f, 0.6f, 1.05f) : Mth.lerp((f - 0.7f) / 0.3f, 1.05f, 1f);
    }

    /** Лента от a до b шириной w; frame — с тёмной рамкой и свечением. */
    private static void ribbon(float[] a, float[] b, float w, float[] c, float alpha, boolean glow) {
        float dx = b[0] - a[0], dy = b[1] - a[1], len = (float) Math.hypot(dx, dy), rot = (float) Math.atan2(dy, dx);
        if (len < 0.5f) return;
        float mx = (a[0] + b[0]) / 2f, my = (a[1] + b[1]) / 2f;
        if (glow) spr(RIBBON, mx, my, len + w, w * 2.4f, rot, c, alpha * 0.22f);
        spr(RIBBON, mx, my, len, w, rot, c, alpha);
    }

    /** Точка-метка: свечение, заливка, рамка, иконка, сжимающийся approach-круг (left — доля оставшегося времени). */
    private static void point(float x, float y, float rad, float[] c, int icon, float left, float alpha, boolean approach) {
        spr(GLOW, x, y, rad * 3.2f, c, alpha * (0.25f + 0.25f * (1f - left)));
        spr(FILL, x, y, rad * 2f, c, alpha * 0.82f);
        spr(FRAME, x, y, rad * 2f, mix(c, WHITE, 0.55f), alpha);
        if (icon >= 0) spr(icon, x, y, rad * 1.15f, dark(c), alpha * 0.9f);
        if (approach) spr(APPROACH, x, y, rad * 2f * (1f + 2.2f * left), mix(c, WHITE, 1f - left), alpha * (0.35f + 0.65f * (1f - left)));
    }

    /** Линия-метка: лента с рамкой и свечением, бегущий блик от начала к концу, кольцо со стрелкой в начале, стрелка в конце. */
    private static void stroke(float[] a, float[] b, float[] c, float left, float alpha, long t, boolean approach, boolean shine) {
        float w = Mth.clamp(a[2] * 0.9f, 3f, 14f), rot = (float) Math.atan2(b[1] - a[1], b[0] - a[0]);
        ribbon(a, b, w, c, alpha * 0.85f, true);
        if (shine) { // блик бежит от начала к концу
            float f = (t % 650) / 650f, x = Mth.lerp(f, a[0], b[0]), y = Mth.lerp(f, a[1], b[1]);
            spr(GLOW, x, y, w * 2.4f, WHITE, alpha * 0.7f * Mth.sin(f * Mth.PI));
        }
        float head = w * 1.25f;
        point(a[0], a[1], head, c, -1, left, alpha, approach);
        spr(ARROW, a[0], a[1], head * 1.3f, head * 1.3f, rot, dark(c), alpha * 0.9f);
        spr(ARROW, b[0], b[1], w * 2.2f, w * 2.2f, rot, mix(c, WHITE, 0.3f), alpha);
    }

    private static float[] at(Player o, float u, float v, float size) {
        return screen(world(o, u, v), size);
    }

    /** Все метки боя кадра — картинками поверх экрана. */
    private static void hudMarks(Player o, long t) {
        SPR.clear();
        java.util.List<java.util.Map.Entry<Integer, Incoming>> order = new java.util.ArrayList<>(INCOMING.entrySet());
        order.sort((x, y) -> Boolean.compare(x.getValue().launch(), y.getValue().launch())); // подброс — поверх
        for (var e : order) {
            Incoming i = e.getValue();
            if (i.telling()) continue; // разрез: сперва вспышка клинка (SlashFx), метка — когда можно отбить
            float left = Mth.clamp((i.until() - t) / (float) Math.max(1, i.until() - i.since()), 0f, 1f), p = pop(t - i.since());
            float[] c = e.getKey() == guarding ? GUARD : i.launch() ? LAUNCH : i.strong() ? i.kunai() ? MARK_STRONG_KUNAI : MARK_STRONG : i.kunai() ? MARK_KUNAI : MARK;
            float size = i.strong() && i.kunai() ? STRONG_KUNAI_SIZE : 1f;
            if (i.launch()) { // мерцает: то крупнее и белее, то фиолетовее
                float flick = 0.5f + 0.5f * Mth.sin(t * 0.025f);
                size = LAUNCH_SIZE * (0.9f + 0.25f * flick);
                c = mix(c, WHITE, flick * 0.7f);
            }
            if (i.kind() == DuelPayload.LINE) {
                float[] a = at(o, i.u0(), i.v0(), LINE_HEAD * p), b = at(o, i.u1(), i.v1(), LINE_TAIL);
                stroke(a, b, c, left, 0.55f + 0.45f * left, t, true, true);
            } else {
                float[] a = at(o, i.u0(), i.v0(), DOT_R * 1.7f * size * p);
                int icon = i.launch() ? UP : i.kunai() ? KUNAI : i.strong() ? STAR : FIST;
                point(a[0], a[1], a[2], c, icon, left, 1f, true);
            }
        }
        // Пропущенные: краснеют, трескаются, коротко трясутся, пока удар не дошёл.
        for (Incoming i : MISSED.values()) {
            if (i.slash()) continue; // разрез дошёл — его красная вспышка уже в SlashFx
            float fade = Mth.clamp((i.until() - t) / (float) Math.max(1, i.until() - i.since()), 0f, 1f), alpha = 0.4f + 0.6f * fade;
            long age = t - i.since();
            float shake = age < SHAKE_MS ? 2.5f * (1f - age / (float) SHAKE_MS) : 0f, sx = shake * Mth.sin(age * 0.35f), sy = shake * Mth.cos(age * 0.47f);
            if (i.kind() == DuelPayload.LINE) {
                float[] a = at(o, i.u0(), i.v0(), LINE_HEAD), b = at(o, i.u1(), i.v1(), LINE_TAIL);
                a[0] += sx; a[1] += sy; b[0] += sx; b[1] += sy;
                stroke(a, b, BLOOD, 0f, alpha, t, false, false);
                spr(CRACK, (a[0] + b[0]) / 2f, (a[1] + b[1]) / 2f, a[2] * 3f, WHITE, alpha * 0.8f);
            } else {
                float[] a = at(o, i.u0(), i.v0(), DOT_R * 2f);
                point(a[0] + sx, a[1] + sy, a[2], BLOOD, -1, 0f, alpha, false);
                spr(CRACK, a[0] + sx, a[1] + sy, a[2] * 2f, mix(BLOOD, WHITE, 0.6f), alpha);
            }
        }
        // Свои атаки — зелёные полупрозрачные.
        for (Incoming i : OUTGOING.values()) {
            if (i.kind() == DuelPayload.LINE) stroke(at(o, i.u0(), i.v0(), LINE_HEAD), at(o, i.u1(), i.v1(), LINE_TAIL), MINE, 0f, MINE_ALPHA, t, false, false);
            else {
                float[] a = at(o, i.u0(), i.v0(), DOT_R * 1.5f * (i.strong() ? 1.3f : 1f) * pop(t - i.since()));
                point(a[0], a[1], a[2], MINE, i.strong() ? STAR : FIST, 0f, MINE_ALPHA, false);
            }
        }
        if (from != null && now != null) { // та, что сейчас проводит
            if (line) stroke(at(o, from[0], from[1], LINE_HEAD), at(o, now[0], now[1], LINE_TAIL), MINE, 0f, MINE_ALPHA + 0.25f, t, false, false);
            else {
                float[] a = at(o, from[0], from[1], DOT_R * 1.5f * (held >= Taijutsu.STRONG ? 1.3f : 1f));
                point(a[0], a[1], a[2], MINE, held >= Taijutsu.STRONG ? STAR : FIST, 0f, MINE_ALPHA + 0.25f, false);
            }
        }
        // Защита — синяя: след за прицелом гаснет, своя линия защиты — лентой.
        if (defendDown && guardNow != null && t - trailLast >= 16) {
            TRAIL.addLast(new float[]{guardNow[0], guardNow[1], t});
            trailLast = t;
        }
        while (!TRAIL.isEmpty() && t - (long) TRAIL.peekFirst()[2] > TRAIL_MS) TRAIL.pollFirst();
        float[] prev = null;
        for (float[] q : TRAIL) {
            float[] s = at(o, q[0], q[1], LINE_TAIL);
            if (prev != null) ribbon(prev, s, 3.5f, GUARD, 0.8f * (1f - (t - q[2]) / TRAIL_MS), true);
            prev = s;
        }
        if (defendDown && stroke() && guardFrom != null && guardNow != null) {
            float[] a = at(o, guardFrom[0], guardFrom[1], LINE_HEAD), b = at(o, guardNow[0], guardNow[1], LINE_TAIL);
            ribbon(a, b, Mth.clamp(a[2] * 0.7f, 3f, 10f), GUARD, 0.9f, true);
            spr(FRAME, a[0], a[1], a[2] * 1.6f, GUARD, 0.9f);
        }
        // Исходы: отбил — белое кольцо и осколки; контратака — золото.
        FX.removeIf(f -> t - f.start() > FX_MS);
        for (Fx f : FX) {
            float k = (t - f.start()) / (float) FX_MS, fade = 1f - k;
            float[] c = f.type() == FX_COUNTER ? GOLD : WHITE;
            float[] a = at(o, f.u0(), f.v0(), DOT_R * 2f), b = f.line() ? at(o, f.u1(), f.v1(), DOT_R * 2f) : a;
            float x = (a[0] + b[0]) / 2f, y = (a[1] + b[1]) / 2f, r = Math.max(a[2], 4f) * (f.type() == FX_COUNTER ? 1.4f : 1f);
            if (f.line()) ribbon(a, b, r * 0.8f, c, fade * 0.8f, true);
            spr(GLOW, x, y, r * (3f + 3f * k), c, fade * 0.6f);
            spr(APPROACH, x, y, r * (2f + 4f * k), c, fade);
            for (int n = 0; n < 7; n++) { // осколки разлетаются
                float ang = n * Mth.TWO_PI / 7f + f.start() % 100 * 0.01f, dist = r * (0.8f + 3.2f * k);
                spr(SHARD, x + Mth.cos(ang) * dist, y + Mth.sin(ang) * dist, r * 0.9f, r * 0.55f, ang, c, fade);
            }
        }
    }

    /** Картинки меток (hudMarks) поверх экрана. */
    private static void renderSprites(GuiGraphics g) {
        if (SPR.isEmpty()) return;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        for (Spr s : SPR) {
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(s.r(), s.g(), s.b(), s.a());
            g.pose().pushPose();
            g.pose().translate(s.x(), s.y(), 0f);
            if (s.rot() != 0f) g.pose().mulPose(com.mojang.math.Axis.ZP.rotation(s.rot()));
            g.pose().scale(s.w() / 16f, s.h() / 16f, 1f);
            g.blit(TEX[s.tex()], -8, -8, 0f, 0f, 16, 16, 16, 16);
            g.pose().popPose();
        }
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    /** Метки поверх экрана (вызывается из render вместе с очками). */
    private static void renderHud(GuiGraphics g) {
        renderSprites(g);
        if (HUD.isEmpty()) return;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        for (float[] h : HUD) {
            float r = h[2];
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(h[3], h[4], h[5], Mth.clamp(h[6], 0f, 1f));
            g.pose().pushPose();
            g.pose().translate(h[0] - r, h[1] - r, 0f);
            g.pose().scale(2f * r / 16f, 2f * r / 16f, 1f);
            g.blit(h[7] > 0f ? RING : DOT, 0, 0, 0f, 0f, 16, 16, 16, 16);
            g.pose().popPose();
        }
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    /** Плоский кружок лицом к камере. */
    private static void sprite(PoseStack ps, VertexConsumer c, org.joml.Quaternionf turn, Vec3 at, float size, float r, float g, float b, float alpha) {
        if (HUD_MARKS) {
            float[] s = screen(at, size);
            HUD.add(new float[]{s[0], s[1], s[2], r, g, b, alpha, ringPass ? 1f : 0f});
            return;
        }
        Matrix4f m = ps.last().pose();
        float[][] corner = {{-1, -1, 0, 1}, {-1, 1, 0, 0}, {1, 1, 1, 0}, {1, -1, 1, 1}};
        for (float[] k : corner) {
            org.joml.Vector3f v = new org.joml.Vector3f(k[0] * size, k[1] * size, 0).rotate(turn);
            c.addVertex(m, (float) at.x + v.x, (float) at.y + v.y, (float) at.z + v.z).setColor(r, g, b, alpha).setUv(k[2], k[3])
                    .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(net.minecraft.client.renderer.LightTexture.FULL_BRIGHT)
                    .setNormal(ps.last(), 0f, 1f, 0f);
        }
    }

    /** Шаг вперёд и назад в бою — эта доля обычной ходьбы, без бега. */
    private static final float WALK = 0.5f;

    /** Поле зрения в бою немного уже (ваниль сама плавно к нему подводит). */
    private static final float FOV = 0.88f;

    @SubscribeEvent
    public static void onFov(net.neoforged.neoforge.client.event.ComputeFovModifierEvent event) {
        if (active()) event.setNewFovModifier(event.getNewFovModifier() * FOV);
    }

    /**
     * Вверху экрана по центру — очки (без цифр): квадратики ударов и под ними отрезки линий. Первые 3 удара и 1 линия — крупные;
     * запасные сверх них — мельче (копятся всё дольше), столько, сколько позволяет тайдзюцу; недоступная часть последнего — тёмная.
     */
    /** Очки, как их сейчас показывает индикатор (плавно догоняют настоящие), и когда вспыхнуть. */
    private static float shownAttack, shownLine;
    private static int lastAttack, lastLine;
    private static long flashAttack, flashLine, flashLaunch;
    private static boolean launchWasReady;
    private static final long CELL_FLASH_MS = 300;

    /**
     * Ячейка индикатора: тёмная рамка со светлой кромкой, тёмное дно; заливка снизу вверх (vertical) или слева направо — градиентом,
     * полная — ярче, с бликом сверху; недоступная часть — затемнена; вспышка белым после набора.
     */
    private static void cell(GuiGraphics g, int x, int y, int w, int h, float part, float cap, boolean full, int color, int shade, long flash, long now, boolean vertical) {
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, SpeedLines.argb(0.55f, 0x0A0404)); // рамка
        g.fill(x - 1, y - 1, x + w + 1, y - 1 + 1, SpeedLines.argb(0.45f, 0xFFE0D0)); // светлая кромка сверху
        g.fill(x - 1, y + h, x + w + 1, y + h + 1, SpeedLines.argb(0.35f, 0x000000));
        g.fill(x, y, x + w, y + h, SpeedLines.argb(0.6f, 0x1A0808)); // дно
        float a = full ? 0.95f : 0.6f;
        if (vertical) {
            int top = y + h - Math.round(h * part);
            if (top < y + h) g.fillGradient(x, top, x + w, y + h, SpeedLines.argb(a, color), SpeedLines.argb(a, shade));
            if (cap < 1f) g.fill(x, y, x + w, y + h - Math.round(h * cap), SpeedLines.argb(0.75f, 0x050202)); // дальше потолка не копится
        } else {
            int right = x + Math.round(w * part);
            if (right > x) g.fillGradient(x, y, right, y + h, SpeedLines.argb(a, color), SpeedLines.argb(a, shade));
            if (cap < 1f) g.fill(x + Math.round(w * cap), y, x + w, y + h, SpeedLines.argb(0.75f, 0x050202));
        }
        if (full) g.fill(x, y, x + w, y + 1, SpeedLines.argb(0.5f, 0xFFFFFF)); // блик
        if (flash > 0 && now - flash < CELL_FLASH_MS) {
            float f = 1f - (now - flash) / (float) CELL_FLASH_MS;
            g.fill(x - 2, y - 2, x + w + 2, y + h + 2, SpeedLines.argb(0.7f * f, 0xFFFFFF));
        }
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (!active() || Minecraft.getInstance().options.hideGui) return;
        if (HUD_MARKS) renderHud(g);
        long tNow = Util.getMillis();
        // Заполнение идёт плавно за настоящим значением; набралось целое очко — ячейка вспыхивает.
        shownAttack += (attackPts - shownAttack) * 0.3f;
        shownLine += (linePts - shownLine) * 0.3f;
        int wholeA = (int) Math.floor(attackPts + 1.0E-3f), wholeL = (int) Math.floor(linePts + 1.0E-3f);
        if (wholeA > lastAttack) flashAttack = tNow;
        if (wholeL > lastLine) flashLine = tNow;
        lastAttack = wholeA;
        lastLine = wholeL;
        int cx = g.guiWidth() / 2, y = 6, size = 9, small = 7, gap = 4;
        int slots = Math.max(3, (int) Math.ceil(attackMost - 1.0E-3f));
        int w = 3 * size + (slots - 3) * small + (slots - 1) * gap;
        int x = cx - w / 2;
        for (int i = 0; i < slots; i++) {
            int s = i < 3 ? size : small, top = y + (size - s);
            float part = Mth.clamp(shownAttack - i, 0f, 1f), cap = Mth.clamp(attackMost - i, 0f, 1f);
            boolean full = attackPts - i >= 1f - 1.0E-3f;
            cell(g, x, top, s, s, part, cap, full, i < 3 ? 0xFF4040 : 0xFF7050, i < 3 ? 0x8A1818 : 0x8A3020, i == wholeA - 1 ? flashAttack : 0L, tNow, true);
            x += s + gap;
        }
        int ly = y + size + 4, lines = Math.max(1, (int) Math.ceil(lineMost - 1.0E-3f)), lw = 3 * size + 2 * gap;
        int fullW = lines == 1 ? lw : lw * 2 / (lines + 1), extra = lines == 1 ? 0 : (lw - fullW - (lines - 1) * 3) / (lines - 1);
        int lx = cx - w / 2 + (w - lw) / 2;
        for (int i = 0; i < lines; i++) {
            int len = i == 0 ? fullW : extra, h = i == 0 ? 4 : 3;
            float part = Mth.clamp(shownLine - i, 0f, 1f), cap = Mth.clamp(lineMost - i, 0f, 1f);
            boolean full = linePts - i >= 1f - 1.0E-3f;
            cell(g, lx, ly, len, h, part, cap, full, i == 0 ? 0xFF4040 : 0xFF7050, 0x8A1818, i == wholeL - 1 ? flashLine : 0L, tNow, false);
            lx += len + 3;
        }
        // Подброс: фиолетовая полоска под линиями — заполняется, пока идёт откат; полная — можно (клавиши подброса и апперкота).
        int py = ly + 7, pw = lw, px = cx - pw / 2;
        boolean ready = launchReady >= 1f;
        if (ready && !launchWasReady) flashLaunch = tNow;
        launchWasReady = ready;
        cell(g, px, py, pw, 3, Mth.clamp(launchReady, 0f, 1f), 1f, ready, 0xC070FF, 0x6A3A90, flashLaunch, tNow, false);
        if (tNow < refusedUntil && (refusedUntil - tNow) / 90 % 2 == 0) g.fill(px - 1, py - 1, px + pw + 1, py + 4, SpeedLines.argb(0.85f, 0xFF3030));
        AirCam.renderCue(g);
        long now = Util.getMillis();
        if (now < stunUntil) { // оглушён: экран темнеет и «плывёт» по краям
            float left = Mth.clamp((stunUntil - now) / 1000f, 0f, 1f);
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), SpeedLines.argb(0.35f * left, 0x000000));
            int edge = 18 + Math.round(6 * Mth.sin(now * 0.02f));
            g.fill(0, 0, g.guiWidth(), edge, SpeedLines.argb(0.3f * left, 0x101018));
            g.fill(0, g.guiHeight() - edge, g.guiWidth(), g.guiHeight(), SpeedLines.argb(0.3f * left, 0x101018));
        }
        if (now < defendLock) { // промах защиты: прицел краснеет
            int mx = g.guiWidth() / 2, my = g.guiHeight() / 2;
            int col = SpeedLines.argb(0.85f * (defendLock - now) / (float) DEFEND_LOCK_MS, 0xFF3030);
            g.fill(mx - 6, my - 1, mx + 7, my + 1, col);
            g.fill(mx - 1, my - 6, mx + 1, my + 7, col);
        }
    }
    private Duel() {}
}