package net.chakrajutsu.chakra;

import java.util.List;

import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.Jutsu;

/** Временное (не сохраняемое) состояние: сложенная техника, влитая чакра, чакра в конечностях, что отослано клиенту. */
public class CastState {
    public Jutsu prepared;
    /** Какими именно печатями сложена техника (для опыта печатей). */
    public List<HandSeal> preparedSeals = List.of();
    public long preparedAt;
    public boolean infusing;
    public float infused;
    /** Влито из телесной энергии (излишек), уже предупредили игрока. */
    public boolean overflowWarned;

    // Чакра в теле: ноги — движение, туловище — защита (гасит урон). Копится клавишей чакры движения.
    public float legs, torso;
    /** Чакра в груди бережёт воздух: накопленная доля следующего вдоха (Mobility.onBreathe). */
    public float breath;
    /** Быстрый заряд ног двойным нажатием: до скольких чакры наполняются (0 — не идёт). */
    public float quickLegs;
    /** Чакра копится в теле (куда — Mobility.fillsTorso); зажата ли клавиша чакры техник. */
    public boolean charging, techniqueKey;
    /** Когда нажата общая клавиша чакры (одна на тело и технику), что сейчас копит в теле: −1000 — не нажата (JutsuServer.onSeals). */
    public long anyAt = -1000;
    /** Порция чакры на движение, выбранная колесом: −1 … 1 (Access.portionAlong). */
    public float portion;
    /** Чакра в ведущей руке (печать концентрации чакры в руке) и складывается ли сейчас эта печать. */
    public float hand;
    public boolean handCharging;
    /** Горит покров на руке (Access.handShroud): точка руки почти полна и ранг позволяет; от него удар сильнее, а рука светится у всех. */
    public boolean handShroud;
    /** Чакра в оружии — отдельный запас: та же печать с оружием в руке наполняет его, а не ладонь. Убрал это оружие из рук — она пропала. */
    public float weapon, sentWeapon;
    public net.minecraft.world.item.ItemStack weaponStack = net.minecraft.world.item.ItemStack.EMPTY;
    /** Стихия, выбранная на Alt, когда оружие заряжали (ПКМ на Обезьяне): с ней оно и бьёт, и светится её цветом. */
    public net.chakrajutsu.chakra.Nature weaponNature = net.chakrajutsu.chakra.Nature.NONE;
    /** Стихия в каждой из 12 точек (BodyNature): какую выбрали на Alt, когда в неё лили чакру. */
    public final net.chakrajutsu.chakra.Nature[] pointNature = filledNone();
    /** Что последним ушло о покровах (ShroudPayload). */
    public int sentShroud, sentCharges;
    /** Заряд куная в руке, разосланный для свечения на модели (KunaiGlowPack). */
    public int sentGlow;

    private static net.chakrajutsu.chakra.Nature[] filledNone() {
        net.chakrajutsu.chakra.Nature[] a = new net.chakrajutsu.chakra.Nature[Stance.MAX];
        java.util.Arrays.fill(a, net.chakrajutsu.chakra.Nature.NONE);
        return a;
    }
    /** Перегруз (Overload): сколько чакры перелито сверх полной стойки; лили ли в этот тик; предупреждён ли. Не сохраняется. */
    public float overload;
    /** Высота падения в творческом режиме, пока в воздухе (для волны Быка: там нет события падения). Не сохраняется. */
    public float airFall;
    /** Баран (хозяин 23.12): сколько ещё вернётся в запас — вдвое больше влитого в его точку. Пробили точку или G — пропадает. Не сохраняется. */
    public float ramOwed;
    /** Клинок ветра из куная: длина в блоках (WindBlade). Не сохраняется. */
    public float windBlade;
    /** Заряд точек в конце прошлого тика стойки и накопленная работа точки (для уровня печати). Не сохраняется. */
    public final float[] lastCharge = new float[12], sealWork = new float[12];
    public boolean overloadPushed, overloadWarned;
    /** Чакра в глазах (левый Alt + клавиша чакры) и течёт ли она туда сейчас. */
    public float eyes;
    public boolean eyesCharging;
    /** Заряд двенадцати точек боевой стойки, номер точки = номер печати (chakra.Stance). Пока не наполняется: только данные. */
    public final float[] points = new float[Stance.MAX];
    /** Змея: тики с зарядом выше половины (копят уклонение) и готово ли одно уклонение. */
    public int snakeTicks;
    public boolean dodgeReady;
    /** ПКМ по печати стойки в колесе (0.9.1.5): пока держат, чакра идёт только в эту точку; -1 — нет. Не сохраняется. */
    public int focusPoint = -1;
    /** Пружина стойки: доля силы её эффектов после техники (Stance.springTick), 1 — полная. */
    public float spring = 1f;
    /** Раны 12 точек по порядку HandSeal (StancePoints): механика ран идёт по ним, wounds[6] — только вид (кровь, дрожь, краснота). */
    public final float[] pointWounds = new float[12];
    /** Что последним ушло игроку о точках (PointsPayload): заряды, раны, силы, флаги. */
    public byte[] sentPoints;
    /** Бык: сколько золотых сердец его (не яблока) сейчас. */
    public float oxHearts;

    // Маркеры наполнения: порог техники пройден (звук уже был), упёрся в максимум по контролю.
    public boolean thresholdMarked, atMax;
    /** Чакра техники уже удержала форму (Access.slip проверяется один раз за вливание). */
    public boolean formed;
    /** Мерцание без печатей: не дальше стольких блоков; 0 — без ограничения. */
    public float castReach;
    /** Ввод движения в момент отпускания R (вперёд, влево) — направление Телесного мерцания. */
    public float castForward, castStrafe;
    /** Мерцание вверх: двойное нажатие прыжка. */
    public boolean castUp;
    public long maxSince;

    // Что сообщает клиент о своём движении.
    public boolean concentration, waterWalking, lavaWalking, wallWalking;
    /** Медитирует в позе лотоса (печать концентрации держится сама). */
    public boolean lotus;

    // Поза рук, которую сообщил клиент (складывает печати / концентрация), и что разослано другим.
    public int handMode, handSeal = -1;
    public int sentPose = 0;
    /** Сторона стены (Direction.get2DDataValue() + 1, 0 — не на стене) и последнее разосланное состояние тела. */
    public int wallSide;
    public boolean wallRun;
    /** Зацеп за стену в воздухе: сторона + 1, 0 — нет. */
    public int grabSide;
    /** Движение на чакре, которое сейчас показывает тело (для других игроков). */
    public int move;
    public int sentBodyState;

    /** Синяя чакра кончилась — слабость (пока не восстановится часть запаса); телесной почти нет — обморок. */
    public boolean weak, faint;
    public int sentCondition = -1;

    // Усиленное движение: до какого тика смягчается падение и на сколько блоков.
    public long boostUntil;
    /** До какого тика падение не ранит совсем: рывок к кунаю (0.9.0.7). */
    public long safeFallUntil;
    /** Когда пришла заявка на удар насквозь с Кабаном (Pierce): ближайший удар с налёта идёт без чакры глаз, с силой Кабана. */
    public long pierceAt = -100;
    public float boostSoften;
    /** Подкат: до какого тика держится поза SLIDING, если клиент не сказал встать (0 — не лежит); когда последний раз оттолкнулся от противника. */
    public long slideUntil, springAt;
    /** Тайдзюцу: брошенный летит — до этого тика бой не кончается из-за расстояния (у обоих). */
    public long duelThrownUntil;
    /** Тайдзюцу: кого только что бросил и до какого тика догоняет его ударом с налёта без чакры в глазах (знает, куда кинул). */
    public int chaseId = -1;
    public long chaseUntil;

    /** Когда нажал ПКМ с кунаем и до какого игрового времени тот отбивает снаряды спереди (Access.parryTicks). */
    public long parryFrom, parryUntil;
    /** Вышел из стойки: до этого тика новая стойка не отбивает (но бросать из неё можно сразу). */
    public long parryRest;
    /** Тренировка на стене: когда соскользнул (−1000 — давно) и отмечена ли прошлая попытка кунаем (следующая учит сильнее). */
    public long slipAt = -1000;
    public boolean wallMarked;
    /** На ком сводится прицел кунаев (KunaiVolley): номер существа — насколько (0…1); сколько отослали клиенту в прошлый раз. */
    public final java.util.Map<Integer, Float> locks = new java.util.HashMap<>();
    public int locksSent;
    /** Бросок начат в воздухе: Санин выпустит веер, даже если к броску уже приземлился. */
    public boolean throwAir;
    /** Сколько раз бросил в этом прыжке (сбрасывается на земле). */
    public int airThrows;
    /** Тайдзюцу (Taijutsu): с кем бой (номер существа, −1 — ни с кем), очки атаки, линии и защиты; кого ждёт рывок и до какого тика. */
    public int duelWith = -1, duelPending = -1;
    public long duelPendingUntil;
    /** До какого тика бой от броска из стойки с рывком следом не кончается из-за расстояния: рывок ещё летит (Taijutsu.SURE). */
    public long duelSureUntil;
    public boolean duelPendingKunai;
    public float duelAttack, duelLine, duelDefense;
    /** Подброс тайдзюцу (AirCombo) снова доступен с этого тика. */
    public long launchReadyAt;
    /** Земля в руке: в каком тике уже заплачено за копание (EarthHands). */
    public long earthDigPaid = Long.MIN_VALUE;
    /** Оглушён апперкотом до этого тика. */
    public long stunUntil;
    /** Сытость на начало боя: в бою голод не тратится. */
    public int duelFood;
    public float duelSaturation, duelExhaustion;
    /** Раны частей тела 0…1 (Taijutsu.HEAD…RIGHT_LEG); сколько отослали клиенту. */
    public final float[] wounds = new float[6];
    /** Подмена взведена до этого тика игры (0 — нет) и с такой силой (0…1). */
    public long substituteUntil;
    public float substitutePower;
    public float woundsSent = -1f;
    /** Замахнулся кунаем: в этот тик он вылетит из руки (0 — не бросает). */
    public long throwAt;
    /** Следующий бросок нажат раньше, чем кончился этот: его движение (−1 — нет) и до какого тика ждёт. */
    public int throwNext = -1;
    public long throwNextUntil;
    /** Бросает из-под печати заряда: чакра куная уходит с ним, а не гаснет. */
    public boolean throwCharged;
    public net.minecraft.world.InteractionHand throwHand = net.minecraft.world.InteractionHand.MAIN_HAND;

    /** Тик последней проверки «сбили ли каст» (удар и отбрасывание — одна проверка). */
    public long interruptRoll = -1;

    // Распознавание силы.
    public float tension;
    /** Чакра своих по клану рядом; курс, с которого давит чужая (градусы; NaN — в глазах нет чакры или давить некому). */
    public float ally, from = Float.NaN;
    /** Отскок в ритме: до этого игрового времени бег не тратит чакру ног. */
    public long hopUntil;
    /** Высота, с которой начался последний отскок в ритме (NaN — последним был не он). */
    public double hopY = Double.NaN;
    public long horrorUntil;
    /** Сколько отскоков в темпе подряд и когда был последний: длинная серия лучше развивает скорость. */
    public int hopStreak;
    public long hopLast = -1000;

    // Для медитации: положение в прошлом тике.
    public double lastX = Double.NaN, lastY, lastZ = Double.NaN;
    /** Наибольшая скорость за последние мгновения (блоков в тик, быстро забывается) — для удара с налёта. */
    public float recentSpeed;
    /** Удар с налёта: множитель урона, пока он наносится (0 — не наносится), попал ли, когда был последний. */
    public float strikeMult;
    public boolean strikeLanded;
    public long struckAt = -100;
    public int stillTicks;

    // Последнее отправленное клиенту состояние (NaN — ещё не отправляли).
    public float sentSpirit = Float.NaN, sentSpiritMax, sentBody, sentBodyMax;
    public int sentPrepared = -2;
    public boolean sentInfusing;
    /** Когда в последний раз тяжело приземлился (пыль видят другие). */
    public long landedAt;
    public float sentLegs = Float.NaN, sentShuriken, sentTorso, sentTension, sentControl, sentHand, sentAgility, sentSpeed, sentStrength, sentEyes, sentAlly, sentFrom;
    public boolean sentHorror, sentSustaining;
    public boolean skillDirty = true;

    public void reset() {
        prepared = null;
        preparedSeals = List.of();
        infusing = false;
        infused = 0f;
        overflowWarned = false;
        thresholdMarked = false;
        formed = false;
    }
}
