package net.chakrajutsu.client;

import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.Jutsu;

/**
 * То, что клиент знает о своём игроке (приходит с сервера). Без клиентских импортов,
 * поэтому класс безопасно грузится и на выделенном сервере.
 */
public final class ClientState {
    public static float spirit = 100f, spiritMax = 100f, body = 100f, bodyMax = 100f;
    /** Перегруз прошёл прочность (Overload): схема 12 точек дрожит. */
    public static boolean overload;
    /** Баран возвращает влитое в запас: от его точки к шару бегут искры. */
    public static boolean ramPumping;
    public static Jutsu prepared;
    public static boolean infusing;

    /** Чакра в ногах и туловище, контроль, напряжение от чужой чакры (0…1), ужас. */
    public static float legs, torso, control, tension;
    public static boolean horror;
    /** Чакра в глазах; чакра своих по клану рядом (0…1); с какой стороны давит чужая: курс в градусах, NaN — глаза не чуют. */
    public static float eyes, ally, from = Float.NaN;
    /** Чакра иссякла — слабость; телесная энергия почти кончилась — обморок. */
    public static boolean weak, faint;
    /** Сервер играет без индикатора чакры: состояние — только по ощущениям (звук, виньетки, частицы). */
    public static boolean hudOff;
    /** Чакра в ведущей руке (печать концентрации чакры в руке), ловкость, скорость и телесная сила 0…1, опыт печати руки (ранг в дневнике). */
    public static float hand, weapon, agility, speed, strength, handFocus, shuriken;
    /** Искусства шиноби по порядку Art (сервер шлёт вместе с запасом чакры). */
    public static float[] arts = new float[0];
    /** Раны частей тела из тайдзюцу (голова, тело, левая и правая рука, левая и правая нога), 0…1. */
    public static final float[] wounds = new float[6];

    public static float art(net.chakrajutsu.chakra.Art a) {
        return a.ordinal() < arts.length ? arts[a.ordinal()] : 0f;
    }
    /** Игрок держит печать концентрации чакры в руке (ЛКМ в меню печатей). */
    public static boolean handFocusing;
    /** Упёрся в максимум по контролю: чакра «вытекает» из индикатора. */
    public static boolean overflowing;
    /** Время (мс) последнего прохода порога техники — для виньетки. */
    public static long thresholdAt;

    public static void onInfuseMark(int kind) {
        switch (kind) {
            case net.chakrajutsu.network.InfuseMarkPayload.THRESHOLD -> thresholdAt = net.minecraft.Util.getMillis();
            case net.chakrajutsu.network.InfuseMarkPayload.MAX_ON -> overflowing = true;
            case net.chakrajutsu.network.InfuseMarkPayload.MAX_OFF -> overflowing = false;
            case net.chakrajutsu.network.InfuseMarkPayload.INTERRUPT -> ClientEvents.onInterrupted();
            case net.chakrajutsu.network.InfuseMarkPayload.DEV_SENSE_ON -> DevSense.on = true;
            case net.chakrajutsu.network.InfuseMarkPayload.DEV_SENSE_OFF -> DevSense.on = false;
            case net.chakrajutsu.network.InfuseMarkPayload.SEAL_BREAK -> SealWheel.breakChain();
            default -> { }
        }
    }
    /** Действует боевая техника, которую рассеивает ЛКМ (огненный шар). */
    public static boolean sustaining;
    /** Опыт печати концентрации (для ранга в дневнике). */
    public static float meditation;
    /** Игрок держит печать экономной концентрации (ПКМ в меню печатей). */
    public static boolean concentration;

    /** Техника, которую игрок сейчас учит по свитку (подсказки в меню печатей). */
    public static Jutsu training;
    public static int[] sealUses = new int[HandSeal.values().length];
    /** Природа чакры одним числом, как в chakra.Nature: выбранная и открытые стихии. */
    public static int nature;
    /** Выбранное слияние стихий (chakra.NatureFusion), "" — нет. Пока нигде не показывается. */
    public static String fusion = "";
    /** Геном (chakra.Genome): активные и отмеченные маски, выпал ли уже. */
    public static int genomeActive, genomePreferred;
    public static boolean genomeDrawn = true;
    /** Боевая стойка: печати по номерам (chakra.Stance). */
    public static java.util.List<Integer> stance = net.chakrajutsu.chakra.Stance.ids(net.chakrajutsu.chakra.Stance.DEFAULT);
    public static int[] jutsuCounts = new int[Jutsu.values().length];
    public static long unlockedMask;

    /** Позы рук других игроков: id сущности → (режим << 8) | (печать + 1). */
    private static final java.util.Map<Integer, Integer> POSES = new java.util.HashMap<>();

    public static void setPose(int entityId, int mode, int seal) {
        if (mode == 0) POSES.remove(entityId);
        else POSES.put(entityId, (mode << 8) | ((seal + 1) & 0xFF));
    }

    /** {режим, печать} другого игрока; режим 0 — руки свободны. */
    public static int[] pose(int entityId) {
        Integer p = POSES.get(entityId);
        return p == null ? new int[]{0, -1} : new int[]{p >> 8, (p & 0xFF) - 1};
    }

    private static final java.util.Map<Integer, Integer> BODY = new java.util.HashMap<>();

    private static final java.util.Map<Integer, Integer> SHROUD = new java.util.HashMap<>();

    /** Заряд каждой печати игрока (BodyNature.points): что видит Птица. */
    private static final java.util.Map<Integer, Integer> POINTS = new java.util.HashMap<>();

    /** Покровы игрока по областям (BodyNature.packed) и заряд его печатей (BodyNature.points). */
    public static void setShroud(int entityId, int packed, int points) {
        if (packed == 0) SHROUD.remove(entityId);
        else SHROUD.put(entityId, packed);
        if (points == 0) POINTS.remove(entityId);
        else POINTS.put(entityId, points);
    }

    public static int points(int entityId) {
        return POINTS.getOrDefault(entityId, 0);
    }

    private static final java.util.Map<Integer, Integer> GLOW = new java.util.HashMap<>();

    public static void setWeaponGlow(int entityId, int packed) {
        if (packed == 0) GLOW.remove(entityId);
        else GLOW.put(entityId, packed);
    }

    /** Заряд куная в руке у сущности для свечения на модели (KunaiGlowPack), 0 — нет. */
    public static int weaponGlow(int entityId) {
        return GLOW.getOrDefault(entityId, 0);
    }

    public static int shroud(int entityId) {
        return SHROUD.getOrDefault(entityId, 0);
    }

    public static void setBody(int entityId, int flags) {
        if (flags == 0) BODY.remove(entityId);
        else BODY.put(entityId, flags);
        // Сторона стены — для повёрнутого хитбокса и глаз другого игрока.
        int side = (flags & net.chakrajutsu.network.BodyStatePayload.SIDE_MASK) - 1;
        Integer old = side >= 0 ? net.chakrajutsu.chakra.WallState.CLIENT.put(entityId, side) : net.chakrajutsu.chakra.WallState.CLIENT.remove(entityId);
        if ((old == null ? -1 : old) != side && net.minecraft.client.Minecraft.getInstance().level != null) {
            var e = net.minecraft.client.Minecraft.getInstance().level.getEntity(entityId);
            if (e != null) e.setPos(e.position());
        }
    }

    /** Флаги BodyStatePayload другого игрока. */
    public static int body(int entityId) {
        return BODY.getOrDefault(entityId, 0);
    }

    public static void clearPoses() {
        POSES.clear();
        BODY.clear();
        TeethItem.reset();
        net.chakrajutsu.chakra.WallState.CLIENT.clear();
    }

    public static boolean isUnlocked(Jutsu j) {
        return (unlockedMask & (1L << j.ordinal())) != 0;
    }

    public static int count(Jutsu j) {
        return j.ordinal() < jutsuCounts.length ? jutsuCounts[j.ordinal()] : 0;
    }

    /** 12 точек стойки по порядку HandSeal (PointsPayload): заряд / вместимость, рана, сила печати. */
    public static final float[] pointFill = new float[12], pointWounds = new float[12], pointPower = new float[12];
    /** Старые клавиши заряда включены на сервере (Shift + R, Alt, ЛКМ в колесе); уклонение Змеи готово. */
    /** Печать руки держит ПКМ (ПКМ на Обезьяне в колесе с оружием в руке), а не ЛКМ: бросок тогда по ЛКМ. */
    public static boolean handByUse;
    /** Радиус своего чутья в блоках (сервер, Mobility.senseOf). */
    public static int sense = 16;
    public static boolean legacyKeys, dodgeReady;

    public static void points(net.chakrajutsu.network.PointsPayload m) {
        for (int i = 0; i < 12; i++) {
            pointFill[i] = net.chakrajutsu.network.PointsPayload.unpack(m.fill(), i);
            pointWounds[i] = net.chakrajutsu.network.PointsPayload.unpack(m.wounds(), i);
            pointPower[i] = net.chakrajutsu.network.PointsPayload.unpack(m.power(), i);
        }
        legacyKeys = (m.flags() & net.chakrajutsu.network.PointsPayload.LEGACY) != 0;
        dodgeReady = (m.flags() & net.chakrajutsu.network.PointsPayload.DODGE) != 0;
        sense = m.flags() >>> net.chakrajutsu.network.PointsPayload.SENSE_SHIFT;
    }

    /** Сколько держать курсор на печати, мс. */
    public static long holdMs(HandSeal seal) {
        int uses = seal.ordinal() < sealUses.length ? sealUses[seal.ordinal()] : 0;
        // Ранена Обезьяна (ладони) — печати складываются дольше.
        float arm = pointWounds[net.chakrajutsu.jutsu.HandSeal.MONKEY.ordinal()];
        return (long) (HandSeal.holdMs(uses, ClientMovement.clings()) * (1f + net.chakrajutsu.jutsu.Taijutsu.ARM_SEALS * arm));
    }

    private ClientState() {}
}
