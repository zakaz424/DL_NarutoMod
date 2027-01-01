package net.chakrajutsu.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.Jutsu;
import net.chakrajutsu.network.SealSequencePayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Радиальное колесо 12 печатей — слой интерфейса, а не экран: пока держишь клавишу колеса, игрок свободно
 * ходит, бегает, прыгает и вливает чакру. Курсор не освобождается: камера на время удержания замирает,
 * а движение мыши двигает «виртуальный курсор» от центра колеса. Наводишь на печать и держишь,
 * пока она не сложится (время зависит от привычки руки к этой печати). Или зажимаешь клавишу печати (1…=).
 * Отпустил клавишу колеса — последовательность уходит на сервер. ПКМ — закрыть колесо, сложив печать концентрации.
 * ЛКМ по печати — одиночная печать (SoloSeal, 0.9.1.5). ЛКМ (коротко) в пустом центре — печать Конфронтации: колесо остаётся открытым и переходит в режим стойки (chakra.Stance), набранные печати
 * сбрасываются; дальше печати стойки, не больше мест по контролю; отпустил клавишу колеса — стойка собрана. Повторная ЛКМ — обратно к технике.
 * Печать, которой владеешь на уровне Бога шиноби, рук не показывает: ни тебе, ни другим (поза рук остаётся от прошлой печати).
 * В режиме обучения следующая нужная печать подсвечивается, а неверная не складывается.
 */
public final class SealWheel {
    private static final int SEALS = HandSeal.values().length;
    /** Сектор печати: от внутреннего круга до внешнего края (в долях радиуса). Что нарисовано — то и нажимается. */
    private static final float INNER = 0.30f, OUTER = 1.22f, LABEL = 0.80f;
    /**
     * Кольцо печати Креста внутри колеса (0.9.1.3, хозяин 25.12: «внутри пусто… небольшое кольцо… по ней нужно нажать ПКМ»): между пустым
     * центром (до CENTER) и 12 печатями. Только ПКМ по кольцу складывает Крест; курсор мимо — ничего, без подсветки и звука.
     * Между центром и кольцом и между кольцом и печатями — зазор: ПКМ там не делает ничего.
     */
    static final float CENTER = 0.13f, RING_IN = 0.165f, RING_OUT = 0.265f;
    /** Картинка печати — не больше этой доли радиуса колеса по высоте. */
    private static final float ICON = 0.31f;
    /** Фон сектора плавно сходит на нет за краем колеса, чтобы не было резкого обода. */
    private static final float FADE = 1.45f;
    /** Курсор у самой границы не дёргает выбор: печать отпускается, только когда он зашёл в соседнюю на столько радиан. */
    private static final double STICKY = Math.toRadians(1);
    private static final long ERROR_FLASH_MS = 400;
    /** Насколько далеко за кольцо может уйти виртуальный курсор (в долях радиуса). */
    private static final double CURSOR_LIMIT = 1.15;

    private static boolean active;
    /** Режим стойки: после печати Конфронтации печати собирают боевую стойку, а не технику. */
    private static boolean stance;
    private static final List<HandSeal> sequence = new ArrayList<>();
    private static int hovered = -1, locked = -1, errorSeal = -1;
    private static long hoverStart, errorAt, lockedAt, lastFrame;
    /** Через сколько после наведения на печать показывать подсказку ЛКМ / ПКМ: быстрые проходы мышью её не мигают. */
    static final long HINT_DELAY_MS = 350;
    private static SpeedLines speedLines;
    /** Положение мыши (в пикселях окна) в момент, принятый за центр колеса. */
    private static double originX, originY;
    /** Виртуальный курсор в нормированных координатах эллипса (0,0 — центр, 1 — кольцо). */
    private static double vx, vy;

    public static boolean active() {
        return active;
    }

    /** Последняя сложенная печать (для позы рук) или -1. */
    public static int lastSeal() {
        for (int i = sequence.size() - 1; i >= 0; i--) if (!god(sequence.get(i))) return sequence.get(i).ordinal();
        return stance ? HandAnimation.CONFRONT : -1; // в режиме стойки до первой печати — поза Конфронтации
    }

    /** Печать уровня Бога шиноби складывается без рук: её не видно ни тебе, ни другим. */
    static boolean god(HandSeal seal) {
        return net.chakrajutsu.chakra.Rank.forSeal(uses(seal.ordinal())) == net.chakrajutsu.chakra.Rank.GOD;
    }

    /** Видны ли сложенные руки: колесо открыто и сложена хоть одна печать не уровня Бога (или ещё ни одной). */
    public static boolean handsShown() {
        if (!active) return false;
        if (sequence.isEmpty()) return true;
        for (HandSeal s : sequence) if (!god(s)) return true;
        return false;
    }

    /**
     * От первого лица руки видны всегда, пока колесо открыто, и печати уровня Бога тоже (хозяин 23.12, 0.9.0.6: «от первого лица должно быть видно,
     * что ты собираешь печати»). Другим игрокам печать Бога по-прежнему не видна (handsShown).
     */
    public static boolean handsShownSelf() {
        return active;
    }

    /** Последняя набранная печать, и уровня Бога тоже (для своего вида от первого лица). */
    public static int lastSealSelf() {
        if (!sequence.isEmpty()) return sequence.get(sequence.size() - 1).ordinal();
        return stance ? HandAnimation.CONFRONT : -1;
    }

    /** Набранная цепочка (только чтение). */
    static List<HandSeal> chain() {
        return java.util.Collections.unmodifiableList(sequence);
    }

    public static boolean stance() {
        return active && stance;
    }

    /** ЛКМ в колесе: печать Конфронтации — в режим стойки и обратно. Набранные печати сбрасываются. */
    static void toggleStance() {
        if (!active) return;
        stance = !stance;
        sequence.clear();
        hovered = locked = errorSeal = -1;
        lockedAt = Util.getMillis();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, stance ? 1.1f : 0.9f));
    }

    /** Сколько мест в стойке по нынешнему контролю. */
    static int places() {
        return net.chakrajutsu.chakra.Stance.places(ClientState.control);
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        active = true;
        stance = false;
        sequence.clear();
        hovered = locked = errorSeal = -1;
        lastFrame = 0;
        originX = mc.mouseHandler.xpos();
        originY = mc.mouseHandler.ypos();
        vx = vy = 0;
        speedLines = new SpeedLines(SEALS, Util.getMillis());
        openedAt = Util.getMillis();
    }

    /** Когда открылось колесо: от него мигают печати свитка (фаза BLINK). */
    private static long openedAt;
    /** Шаг мигания печатей свитка по порядку, мс. */
    private static final int BLINK_MS = 380;
    /** Свиток (0.9.1.9): 0 — ведёт печать за печатью, 1 — печати мигают по порядку при открытии, 2 — только сколько каких, 3 — ничего. */
    static final int LEAD = 0, BLINK = 1, COUNTS = 2, NONE = 3;

    static int scrollPhase(Jutsu j) {
        int c = ClientState.count(j), hint = net.chakrajutsu.chakra.ServerConfig.scrollHintUses();
        float roll = net.chakrajutsu.chakra.ServerConfig.scrollRollShare() * j.requiredUses();
        if (c < hint) return LEAD;
        if (c >= roll) return NONE;
        return c < hint + (roll - hint) / 2f ? BLINK : COUNTS;
    }

    /** Закрыть колесо и отправить сложенные печати. */
    public static void finish() {
        if (!active) return;
        active = false;
        if (stance) {
            // Пустая сборка старую стойку не меняет.
            if (!sequence.isEmpty()) PacketDistributor.sendToServer(new net.chakrajutsu.network.StancePayload(net.chakrajutsu.chakra.Stance.ids(sequence)));
        } else if (!sequence.isEmpty()) PacketDistributor.sendToServer(SealSequencePayload.of(sequence));
        stance = false;
        sequence.clear();
    }

    /** Закрыть без отправки (выход из мира). */
    /** Сюрикен оборвал складывание (ShurikenBreak): незаконченная цепочка рассыпается, колесо закрывается; стойку и точки не трогает. */
    public static void breakChain() {
        brokenAt = net.minecraft.Util.getMillis();
        cancel();
    }

    /** Когда сюрикен последний раз оборвал цепочку (мс). */
    public static long brokenAt;

    public static void cancel() {
        active = false;
        stance = false;
        sequence.clear();
    }

    /** Колесо почти круглое: шире высоты не больше чем в 1,45 раза, на любом экране. */
    private static int radiusX(int width, int height) {
        return (int) Math.min(width / 2.0 * 0.75, radiusY(height) * 1.45);
    }

    private static int radiusY(int height) {
        return (int) (height / 2.0 * 0.79);
    }

    /** Двигает виртуальный курсор по накопленному смещению мыши. */
    private static void updateCursor(Minecraft mc, int width, int height) {
        double scale = mc.getWindow().getGuiScale();
        double rx = radiusX(width, height), ry = radiusY(height);
        double nx = (mc.mouseHandler.xpos() - originX) / scale / rx;
        double ny = (mc.mouseHandler.ypos() - originY) / scale / ry;
        double r = Math.sqrt(nx * nx + ny * ny);
        if (r > CURSOR_LIMIT) {
            // Упёрся в край: центр «подтягивается», чтобы движение назад сразу работало.
            double k = CURSOR_LIMIT / r;
            nx *= k;
            ny *= k;
            originX = mc.mouseHandler.xpos() - nx * rx * scale;
            originY = mc.mouseHandler.ypos() - ny * ry * scale;
        }
        vx = nx;
        vy = ny;
    }

    private static int sealAtCursor() {
        double r = Math.sqrt(vx * vx + vy * vy);
        int current = hovered;
        if (r < (current >= 0 ? INNER - 0.04 : INNER)) return -1; // круг в центре — ничего не выбрано
        double step = Math.PI * 2 / SEALS;
        double angle = Math.atan2(vy, vx) + Math.PI / 2 + step / 2; // 0 = верх
        if (current >= 0) {
            double off = Math.abs(Math.IEEEremainder(angle - step / 2 - current * step, Math.PI * 2));
            if (off < step / 2 + STICKY) return current;
        }
        angle = (angle % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2);
        return (int) (angle / step) % SEALS;
    }

    private static final net.minecraft.resources.ResourceLocation CROSS_PIC = net.chakrajutsu.ChakraJutsuMod.id("textures/gui/seal/hands_clone.png"),
            CROSS_PIC_SMALL = net.chakrajutsu.ChakraJutsuMod.id("textures/gui/seal/hands_clone_32.png");
    /** Точек в картинках печати клонов: большая и малая (малая — когда большая не влезает в кольцо целым масштабом, напр. 1280×720). */
    private static final int CROSS_BIG = 48, CROSS_SMALL = 32;
    /** Когда ПКМ по кольцу не сработала (техника неизвестна, рука занята): кольцо вздрагивает. */
    private static long crossRefusedAt;

    /** Крест сложен — колесо уже закрыто, но кольцо с картинкой ещё FLASH_MS вспыхивает и гаснет: видно, что нажатие сработало. */
    private static void crossAfterglow(GuiGraphics g) {
        long now = Util.getMillis();
        float f = HudStyle.flash(crossAt, now);
        if (f <= 0f || Minecraft.getInstance().options.hideGui) return;
        int width = g.guiWidth(), height = g.guiHeight(), cx = width / 2, cy = height / 2, rx = radiusX(width, height), ry = radiusY(height);
        for (int i = 0; i < SEALS; i++) sector(g, cx, cy, rx, ry, -Math.PI / 2 + i * Math.PI * 2 / SEALS, RING_IN, RING_OUT, SpeedLines.argb(0.6f * f, 0xFFFFFF));
        crossIcon(g, cx, cy + ry * (RING_IN + RING_OUT) / 2f, ry * (RING_OUT - RING_IN) * 1.25f, true, true, f, now);
    }

    /** Картинка печати клонов: ровно по точкам экрана (целое число точек на точку рисунка), без дробного сжатия. */
    static void crossIcon(GuiGraphics g, float x, float y, float most, boolean known, boolean hover, float flash, long now) {
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        boolean small = most * gui < CROSS_BIG;
        int px = small ? CROSS_SMALL : CROSS_BIG;
        float side = (float) (Math.max(1, (int) (most * gui / px)) * px / gui);
        long rAge = now - crossRefusedAt;
        if (rAge >= 0 && rAge < HudStyle.REFUSE_MS) x += (float) Math.sin(rAge / 18.0) * 2f * (1f - rAge / (float) HudStyle.REFUSE_MS);
        if (hover && known) HudStyle.sprite(g, HudStyle.GLOW, x, y, side * 1.9f, side * 1.9f, 0f, HudStyle.rgb(HudStyle.CHAKRA), 0.5f);
        if (flash > 0f) HudStyle.sprite(g, HudStyle.GLOW, x, y, side * 2.2f, side * 2.2f, 0f, HudStyle.WHITE, 0.8f * flash);
        if (rAge >= 0 && rAge < HudStyle.REFUSE_MS && HudStyle.refusing(crossRefusedAt + HudStyle.REFUSE_MS, now)) HudStyle.sprite(g, HudStyle.GLOW, x, y, side * 1.8f, side * 1.8f, 0f, HudStyle.rgb(HudStyle.RED), 0.6f);
        g.flush();
        HudStyle.image(g, small ? CROSS_PIC_SMALL : CROSS_PIC, (float) (Math.round((x - side / 2) * gui) / gui), (float) (Math.round((y - side / 2) * gui) / gui), side, side, !known ? 0.3f : hover ? 1f : 0.75f, false);
        g.flush();
    }

    /** Где курсор: 0 — пустой центр, 1 — кольцо Креста, -1 — зазор, 2 — печати. */
    static int zone() {
        double r = Math.sqrt(vx * vx + vy * vy);
        if (r < CENTER) return 0;
        if (r >= RING_IN && r <= RING_OUT) return 1;
        if (r < INNER) return -1;
        return 2;
    }

    /** Когда сложен Крест: до ответа сервера (prepared) руки уже держат печать. */
    private static long crossAt;
    /** Подождать ответа сервера столько; не пришёл (отказ) — руки опускаются. */
    private static final long CROSS_WAIT_MS = 700;

    /**
     * Руки держат печать Креста: сложил её ПКМ по кольцу — и держит, пока теневой клон подготовлен и чакру ещё не впускают
     * (при впуске та же поза, HandAnimation), или до отмены. Видно себе от первого и третьего лица и другим (ClientEvents).
     */
    public static boolean crossHeld() {
        if (active || ClientEvents.infusing() || ClientState.faint) return false;
        return ClientState.prepared == Jutsu.SHADOW_CLONE || Util.getMillis() - crossAt < CROSS_WAIT_MS;
    }

    /** ПКМ по кольцу: печать Креста — теневой клон. Неизвестна — подсказка, колесо остаётся. */
    static void cross() {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null) return;
        if (!ClientState.isUnlocked(Jutsu.SHADOW_CLONE)) {
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.chakrajutsu.cross_unknown"), true);
            crossRefused(mc);
            return;
        }
        if (ClientMovement.grabSide() >= 0) {
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.chakrajutsu.cross_two_hands"), true);
            crossRefused(mc);
            return;
        }
        active = false;
        stance = false;
        sequence.clear();
        crossAt = Util.getMillis();
        PacketDistributor.sendToServer(SealSequencePayload.of(List.of(), true));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.3f));
    }

    private static void crossRefused(Minecraft mc) {
        crossRefusedAt = Util.getMillis();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.6f, 0.5f));
    }

    private static int keyboardSeal() {
        for (int i = 0; i < SEALS; i++) {
            if (ClientSetup.isHeld(ClientSetup.SEAL_KEYS[i])) return i;
        }
        return -1;
    }

    /** Печать под курсором или клавишей (-1 — нет). */
    static int hovered() {
        return hovered;
    }

    /** Фаза BLINK: сразу после открытия колеса печати техники мигают по одной, по порядку. */
    private static boolean blinking(HandSeal seal, long time) {
        Jutsu j = ClientState.training;
        if (j == null || ClientState.concentration || stance || scrollPhase(j) != BLINK || j.sequence().isEmpty()) return false;
        long k = (time - openedAt) / BLINK_MS;
        return k >= 0 && k < j.sequence().size() && (time - openedAt) % BLINK_MS < BLINK_MS * 3 / 4 && j.sequence().get((int) k).contains(seal);
    }

    /** Фаза COUNTS: сколько раз печать встречается в технике (0 — нет или не та фаза). */
    private static int sealCount(HandSeal seal) {
        Jutsu j = ClientState.training;
        if (j == null || ClientState.concentration || stance || scrollPhase(j) != COUNTS) return 0;
        int n = 0;
        for (Set<HandSeal> step : j.sequence()) if (step.contains(seal)) n++;
        return n;
    }

    private static Set<HandSeal> expected() {
        Jutsu training = ClientState.training;
        if (training == null || ClientState.concentration || stance || scrollPhase(training) != LEAD) return null;
        // Подсказка ведёт по полной цепочке, но проведённые в стойке печати можно пропустить — следующей годится и печать после них.
        return net.chakrajutsu.jutsu.SealSkip.next(training, sequence, inStance(), net.chakrajutsu.jutsu.SealSkip.skips(ClientState.control));
    }

    /** Проведённые в стойке печати (заряжены хотя бы на SealSkip.CONDUCTED): в колесе у них тусклая синяя метка. */
    /** Печати стойки: их можно пропускать в технике (кроме трёх последних), заряд не нужен. В колесе — голубая обводка. */
    public static Set<HandSeal> inStance() {
        Set<HandSeal> out = java.util.EnumSet.noneOf(HandSeal.class);
        for (int id : ClientState.stance) if (id >= 0 && id < 12) out.add(HandSeal.values()[id]);
        return out;
    }

    /** Печати развёрнутого свитка, которые сейчас можно пропустить: в стойке, на месте, до которого ввод ещё не дошёл, не из трёх последних. */
    private static Set<HandSeal> skipNow(Set<HandSeal> in) {
        Set<HandSeal> out = java.util.EnumSet.noneOf(HandSeal.class);
        Jutsu training = ClientState.training;
        if (training == null || in.isEmpty() || scrollPhase(training) != LEAD || net.chakrajutsu.jutsu.SealSkip.skips(ClientState.control) <= 0) return out;
        var seq = training.sequence();
        for (int k : net.chakrajutsu.jutsu.SealSkip.skippableNow(training, in, 99))
            if (k >= sequence.size()) for (HandSeal s : seq.get(k)) if (in.contains(s)) out.add(s);
        return out;
    }

    public static Set<HandSeal> conducted() {
        Set<HandSeal> out = java.util.EnumSet.noneOf(HandSeal.class);
        for (int id : ClientState.stance) if (id >= 0 && id < 12 && ClientState.pointFill[id] >= net.chakrajutsu.jutsu.SealSkip.CONDUCTED) out.add(HandSeal.values()[id]);
        return out;
    }

    private static void updateHover(Minecraft mc) {
        int key = keyboardSeal();
        // Пока руки сложены в печать концентрации (медитация), печати не складываются: колесо показывает владение ими.
        int now = ClientState.concentration ? -1 : key >= 0 ? key : sealAtCursor();
        long time = Util.getMillis();
        // Курсор виден раз в кадр: границу печати он пересёк где-то между кадрами (SealDwell).
        long gap = lastFrame > 0 ? time - lastFrame : 0L;
        long edge = net.chakrajutsu.jutsu.SealDwell.mid(lastFrame, time);
        lastFrame = time;
        if (now != hovered) {
            int left = hovered;
            boolean leftHeld = left >= 0 && left != locked
                    && net.chakrajutsu.jutsu.SealDwell.heldBeforeLeaving(hoverStart, edge, ClientState.holdMs(HandSeal.values()[left]), gap);
            hovered = now;
            hoverStart = edge;
            if (now != locked) locked = -1;
            // Простоял положенное и ушёл до следующего кадра (часто при 15–30 кадрах) — всё равно засчитываем.
            if (leftHeld) fold(mc, left, time);
            return;
        }
        if (hovered < 0 || hovered == locked) return;
        if (time - hoverStart < ClientState.holdMs(HandSeal.values()[hovered])) return;
        locked = hovered;
        fold(mc, hovered, time);
    }

    /** Печать простояла под курсором положенное: складываем или отказываем (не та печать, нет места в стойке). */
    private static void fold(Minecraft mc, int index, long time) {
        if (sequence.size() >= SealSequencePayload.MAX_SEALS) return;
        HandSeal seal = HandSeal.values()[index];
        Set<HandSeal> expected = expected();
        // В стойке не больше мест, чем даёт контроль: лишняя печать не складывается.
        if (stance && sequence.size() >= places() || expected != null && !expected.contains(seal)) {
            errorSeal = index;
            errorAt = time;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f, SEAL_VOLUME));
            return;
        }
        sequence.add(seal);
        lockedAt = time;
        // Отчётливый щелчок; каждая следующая печать чуть выше — слышно, что цепочка растёт.
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), sealPitch(sequence.size()), SEAL_VOLUME));
    }

    /** Громкость щелчка печати: forUI по умолчанию 0,25 — в бою его не слышно. */
    static final float SEAL_VOLUME = 0.6f;

    /** Тон щелчка n-й печати: от 1,2 и выше на 0,07 за печать, не выше 2. */
    static float sealPitch(int n) {
        return Math.min(2f, 1.2f + 0.07f * Math.max(0, n - 1));
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        if (!active) {
            crossAfterglow(g);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int width = g.guiWidth(), height = g.guiHeight();
        updateCursor(mc, width, height);
        updateHover(mc);

        Font font = mc.font;
        int cx = width / 2, cy = height / 2, rx = radiusX(width, height), ry = radiusY(height);
        long time = Util.getMillis();
        Set<HandSeal> expected = expected(), inStance = inStance(), skipNow = skipNow(inStance);
        float pulse = 0.5f + 0.5f * (float) Math.sin(time / 150.0);

        // Манга-штрихи — по краю экрана, в колесе остаются только разделители.
        TensionVignette.strokes(g, 0.4f * speedLines.appear(time), 0f);

        // Кольцо Креста: спокойно — тонкое и бледное; навёл — мягко светится; нажал — вспышка и звук; техника неизвестна — тусклое.
        // Внизу кольца — картинка печати клонов (hands_clone, 48×48, художник 25.12) вместо объёмных рук.
        long nowMs = Util.getMillis();
        boolean crossKnown = ClientState.isUnlocked(Jutsu.SHADOW_CLONE), crossHover = !ClientState.concentration && zone() == 1;
        float crossFlash = HudStyle.flash(crossAt, nowMs);
        int ringFill = crossHover && crossKnown ? 0x70206AC0 : 0x30080A10, ringEdge = crossHover && crossKnown ? 0x90BFEFFF : crossKnown ? 0x40FFFFFF : 0x22FFFFFF;
        for (int i = 0; i < SEALS; i++) sector(g, cx, cy, rx, ry, -Math.PI / 2 + i * Math.PI * 2 / SEALS, RING_IN, RING_OUT, ringFill);
        for (int i = 0; i < SEALS; i++) sector(g, cx, cy, rx, ry, -Math.PI / 2 + i * Math.PI * 2 / SEALS, RING_OUT - 0.008f, RING_OUT, ringEdge);
        if (crossFlash > 0f) for (int i = 0; i < SEALS; i++) sector(g, cx, cy, rx, ry, -Math.PI / 2 + i * Math.PI * 2 / SEALS, RING_IN, RING_OUT, SpeedLines.argb(0.6f * crossFlash, 0xFFFFFF));
        if (!ClientState.concentration) crossIcon(g, cx, cy + ry * (RING_IN + RING_OUT) / 2f, ry * (RING_OUT - RING_IN) * 1.25f, crossKnown, crossHover, crossFlash, nowMs);

        for (int i = 0; i < SEALS; i++) {
            HandSeal seal = HandSeal.values()[i];
            double angle = -Math.PI / 2 + i * Math.PI * 2 / SEALS;
            boolean isHover = i == hovered;
            boolean isHint = expected != null && expected.contains(seal) || blinking(seal, time);
            boolean isError = i == errorSeal && time - errorAt < ERROR_FLASH_MS;

            // Плотность — у внешнего края; к центру фон тает, взгляд собирается в середине.
            int bg = isError ? HudStyle.refusing(errorAt + ERROR_FLASH_MS, time) ? 0xB0E02828 : 0x70701010 : isHover ? 0x60000000 | HudStyle.AMBER_LOW : 0x58080A10;
            if (isHint && !isHover && !isError) bg = ((0x50 + (int) (0x40 * pulse)) << 24) | HudStyle.GREEN_LOW;
            focusSector(g, cx, cy, rx, ry, angle, OUTER, bg, true);
            if (ClientState.concentration) {
                // Медитация: сектор налит цветом ранга настолько, насколько печать уже своя.
                float own = Math.min(1f, net.chakrajutsu.chakra.Rank.sealScale(uses(i)) / net.chakrajutsu.chakra.Rank.SANNIN.ordinal());
                int color = rankColor(uses(i)), edge = 0xD0000000 | color;
                float end = INNER + (OUTER - INNER) * own;
                focusSector(g, cx, cy, rx, ry, angle, end, 0x80000000 | color, false);
                sector(g, cx, cy, rx, ry, angle, Math.max(INNER, end - 0.02f), end, edge);
            }
            if (isHover && i == hovered && i != locked) {
                // Печать складывается: сектор наливается от центра к краю.
                float p = Math.min(1f, (time - hoverStart) / (float) ClientState.holdMs(seal));
                focusSector(g, cx, cy, rx, ry, angle, INNER + (OUTER - INNER) * p, 0x90000000 | HudStyle.AMBER, false);
                float at = INNER + (OUTER - INNER) * p;
                sector(g, cx, cy, rx, ry, angle, Math.max(INNER, at - 0.02f), at, 0xC0FFE8C0);
            }
            // Сложилась — сектор вспыхивает белым.
            float flash = isHover && i == locked && !isError ? HudStyle.flash(lockedAt, time) : 0f;
            if (flash > 0f) focusSector(g, cx, cy, rx, ry, angle, OUTER, SpeedLines.argb(0.7f * flash, 0xFFFFFF), true);
            // Кромка, как у ячеек: тёмная кайма и светлая линия, у выбранной — её цветом.
            sector(g, cx, cy, rx, ry, angle, OUTER - 0.045f, OUTER + 0.02f, 0x70060708);
            sector(g, cx, cy, rx, ry, angle, OUTER - 0.028f, OUTER - 0.008f, isError ? 0xFF000000 | HudStyle.RED : isHover ? 0xE0000000 | HudStyle.AMBER : isHint ? 0xD0000000 | HudStyle.GREEN : 0x50E8F0FF);
        }
        speedLines.render(g, cx, cy, rx, ry, time);
        // Картинка печати, под ней — название, а в медитации ещё и ранг.
        int lines = ClientState.concentration ? 2 : 1;
        float most = ry * (ClientState.concentration ? ICON - 0.05f : ICON);
        for (int i = 0; i < SEALS; i++) {
            double angle = -Math.PI / 2 + i * Math.PI * 2 / SEALS;
            float x = cx + (float) Math.cos(angle) * rx * LABEL, y = cy + (float) Math.sin(angle) * ry * LABEL;
            boolean bad = i == errorSeal && time - errorAt < ERROR_FLASH_MS;
            if (bad) x += 2.5f * (1f - (time - errorAt) / (float) ERROR_FLASH_MS) * (float) Math.sin((time - errorAt) * 0.06); // неверная — трясётся
            if (i == hovered) {
                HudStyle.sprite(g, HudStyle.GLOW, x, y - lines * 5f, most * 1.9f, most * 1.9f, 0f, HudStyle.rgb(bad ? HudStyle.RED : HudStyle.AMBER), 0.55f);
                if (i != locked) HudStyle.approach(HudStyle.on(g), x, y - lines * 5f, most * 0.55f, HudStyle.rgb(HudStyle.AMBER),
                        0.45f * (1f - Math.min(1f, (time - hoverStart) / (float) ClientState.holdMs(HandSeal.values()[i]))), 0.9f);
                g.flush();
            }
            if (!stance && !ClientState.concentration && inStance.contains(HandSeal.values()[i])) {
                // Печать стойки — её можно пропускать: голубая обводка вокруг самой печати (31.12, хозяин: «точки видно слабенько»). С тёмной каймой —
                // читается на снегу и ночью; наведение — янтарное свечение, подсказка свитка — зелёная, не путаются. Пропустить прямо сейчас — двойная и пульсирует.
                boolean now = skipNow.contains(HandSeal.values()[i]);
                float ry0 = y - lines * 5f;
                HudStyle.Ink ink = HudStyle.on(g);
                HudStyle.ring(ink, x, ry0, most * 1.22f, HudStyle.rgb(now ? HudStyle.CHAKRA_LIGHT : HudStyle.CHAKRA), now ? 0.75f + 0.25f * pulse : 0.6f);
                if (now) HudStyle.ring(ink, x, ry0, most * 1.22f + 5f, HudStyle.rgb(HudStyle.CHAKRA_LIGHT), 0.35f + 0.3f * pulse);
                g.flush();
            }
            float side = SealIcons.draw(g, i, x, y - lines * 5f, most, SoloSeal.cooling(i) > 0f ? 0.5f : 1f); // на откате одиночной печати — притушена
            int many = sealCount(HandSeal.values()[i]);
            if (many > 0) { // свиток, фаза COUNTS: сколько раз эта печать есть в технике
                g.drawString(font, "\u00d7" + many, Math.round(x + most * 0.38f), Math.round(y - lines * 5f - most * 0.55f), 0xFF9FE8A0, true);
            }
            int text = Math.round(y - lines * 5f + side / 2) + 1;
            g.drawCenteredString(font, HandSeal.values()[i].displayName(), Math.round(x), text, 0xFFFFFFFF);
            if (lines > 1) g.drawCenteredString(font, net.chakrajutsu.chakra.Rank.forSeal(uses(i)).text(), Math.round(x), text + 10, 0xFF000000 | rankColor(uses(i)));
        }
        SealIcons.hints(g, !net.chakrajutsu.jutsu.HandStrike.weapon(mc.player).isEmpty());
        // Навёл на печать: под колесом две строки — что даёт ЛКМ (одиночная) и ПКМ (точка в стойке). 0.9.1.9, выключается в «Экране».
        if (hovered >= 0 && ClientConfig.Switch.SEAL_HINT.on() && time - hoverStart > HINT_DELAY_MS) {
            String id = HandSeal.values()[hovered].name().toLowerCase(java.util.Locale.ROOT);
            long age = time - hoverStart - HINT_DELAY_MS;
            // У верхнего края экрана: под колесом при масштабе 3 место занято подсказками клавиш, в центре — кольцо Креста и набранные печати.
            float by = 4;
            HudStyle.label(g, font, Component.translatable("hint.chakrajutsu.seal_lmb", Component.translatable("solo.chakrajutsu." + id)), cx, by, HudStyle.TEXT, 0.9f, age);
            HudStyle.label(g, font, Component.translatable("hint.chakrajutsu.seal_rmb", Component.translatable("guide.chakrajutsu." + id)), cx, by + HudStyle.LABEL_H + 2, HudStyle.TEXT_CHAKRA, 0.9f, age);
        }

        // Виртуальный курсор.
        if (!ClientState.concentration) {
            HudStyle.cursor(HudStyle.on(g), cx + (float) vx * rx, cy + (float) vy * ry, 4.5f, HudStyle.rgb(hovered >= 0 ? HudStyle.AMBER : HudStyle.CHAKRA), 1f);
            g.flush();
        }

        // От первого лица подписи в центре колеса; от третьего в центре лицо персонажа — они уходят в левый верхний угол.
        boolean first = mc.options.getCameraType().isFirstPerson();
        if (stance) {
            label(g, font, Component.translatable("hud.chakrajutsu.stance"), cx, cy - 11, first, 1, HudStyle.TEXT_CHAKRA, time - lockedAt);
            places(g, cx, cy + (first ? 31 : 0), first);
            if (sequence.isEmpty()) {
                // Ещё ничего не сложено — видно, какая стойка сейчас.
                MutableComponent now = Component.translatable("hud.chakrajutsu.stance_now");
                List<HandSeal> was = net.chakrajutsu.chakra.Stance.seals(ClientState.stance);
                for (int i = 0; i < was.size(); i++) now.append(i == 0 ? " " : " · ").append(was.get(i).displayName());
                label(g, font, now, cx, cy + 5, first, 2, HudStyle.TEXT, HudStyle.POP_MS);
            }
        } else if (ClientState.training != null && !ClientState.concentration) {
            label(g, font, Component.literal(ClientState.training.rankLetter() + " \u00b7 ").append(ClientState.training.displayName()), cx, cy - 11, first, 1, 0x9FE8A0, HudStyle.POP_MS);
        }
        if (first && !sequence.isEmpty()) {
            MutableComponent line = Component.empty();
            for (int i = 0; i < sequence.size(); i++) {
                if (i > 0) line.append(" · ");
                line.append(sequence.get(i).displayName());
            }
            label(g, font, line, cx, cy + 5, true, 0, HudStyle.TEXT_GOLD, time - lockedAt);
        } else {
            // Столбиком: длинная цепочка не дотягивается до колеса.
            for (int i = 0; i < sequence.size(); i++) label(g, font, sequence.get(i).displayName(), cx, 0, false, 2 + i, HudStyle.TEXT_GOLD, i == sequence.size() - 1 ? time - lockedAt : HudStyle.POP_MS);
        }
    }

    /** Места стойки кружками: занятые налиты чакрой, свободные — пустые кольца. Цифр нет. */
    private static void places(GuiGraphics g, int cx, int y, boolean first) {
        int n = places(), used = sequence.size();
        float step = 11f, x0 = first ? cx - (n - 1) * step / 2f : 12f, yy = first ? y : 8 + 16 * (3 + sequence.size());
        var ink = HudStyle.on(g);
        for (int i = 0; i < n; i++) {
            float x = x0 + i * step;
            if (i < used) HudStyle.point(ink, x, yy, 3.5f, HudStyle.rgb(HudStyle.CHAKRA), -1, 0f, 0.9f, false);
            else HudStyle.ring(ink, x, yy, 7f, HudStyle.rgb(HudStyle.CHAKRA), 0.85f);
        }
        g.flush();
    }

    private static int uses(int seal) {
        return seal < ClientState.sealUses.length ? ClientState.sealUses[seal] : 0;
    }

    private static int rankColor(int uses) {
        Integer color = net.chakrajutsu.chakra.Rank.forSeal(uses).color.getColor();
        return color == null ? 0xFFFFFF : color;
    }

    /** Подпись на плашке: по центру (cx, y) или строкой row в левом верхнем углу; age — сколько миллисекунд она видна. */
    private static void label(GuiGraphics g, Font font, Component text, int cx, int y, boolean centered, int row, int color, long age) {
        float x = centered ? cx : 8 + HudStyle.labelWidth(font, text) / 2f;
        HudStyle.label(g, font, text, x, centered ? y + 1 : 8 + row * 16, color, 1f, age);
    }

    /** Фон сектора до доли радиуса end: у центра прозрачный, к внешнему краю плотнее; fade — мягко погасить за краем. */
    private static void focusSector(GuiGraphics g, float cx, float cy, float rx, float ry, double angle, float end, int color, boolean fade) {
        var vc = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        var m = g.pose().last().pose();
        double half = Math.PI / SEALS;
        int n = 8, rings = 6;
        for (int k = 0; k < n; k++) {
            double a0 = angle - half + 2 * half * k / n, a1 = angle - half + 2 * half * (k + 1) / n;
            for (int r = 0; r < rings; r++) {
                float f0 = INNER + (end - INNER) * r / rings, f1 = INNER + (end - INNER) * (r + 1) / rings;
                band(vc, m, cx, cy, rx, ry, a0, a1, f0, f1, focusColor(color, f0), focusColor(color, f1));
            }
            if (fade) band(vc, m, cx, cy, rx, ry, a0, a1, end, FADE, color, color & 0xFFFFFF);
        }
        g.flush();
    }

    private static int focusColor(int color, float f) {
        float t = Math.max(0f, Math.min(1f, (f - INNER) / (OUTER - INNER)));
        return (int) ((color >>> 24) * Math.pow(t, 1.5)) << 24 | color & 0xFFFFFF;
    }

    /** Закрасить сектор печати (углы — в тех же координатах эллипса, что и выбор курсором). */
    private static void sector(GuiGraphics g, float cx, float cy, float rx, float ry, double angle, float f0, float f1, int color) {
        if (f1 <= f0) return;
        var vc = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        var m = g.pose().last().pose();
        double half = Math.PI / SEALS;
        int n = 8;
        for (int k = 0; k < n; k++) {
            band(vc, m, cx, cy, rx, ry, angle - half + 2 * half * k / n, angle - half + 2 * half * (k + 1) / n, f0, f1, color, color);
        }
        g.flush();
    }

    /** Кусок кольца эллипса между углами a0…a1 и долями радиуса f0…f1. */
    static void band(com.mojang.blaze3d.vertex.VertexConsumer vc, org.joml.Matrix4f m, float cx, float cy, float rx, float ry,
                     double a0, double a1, float f0, float f1, int inner, int outer) {
        float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
        // Обход вершин — как у GuiGraphics.fill (иначе квад отсечётся).
        vc.addVertex(m, cx + c0 * rx * f0, cy + s0 * ry * f0, 0).setColor(inner);
        vc.addVertex(m, cx + c1 * rx * f0, cy + s1 * ry * f0, 0).setColor(inner);
        vc.addVertex(m, cx + c1 * rx * f1, cy + s1 * ry * f1, 0).setColor(outer);
        vc.addVertex(m, cx + c0 * rx * f1, cy + s0 * ry * f1, 0).setColor(outer);
    }

    private SealWheel() {}
}
