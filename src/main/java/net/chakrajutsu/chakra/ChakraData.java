package net.chakrajutsu.chakra;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Две энергии игрока, как на индикаторе инь-ян:
 * синяя 精 (духовная) — её тратят ниндзюцу; красная 身 (телесная) — восстанавливается от сытости.
 * Хранится в мире и переживает смерть. Игроку цифры не показываются.
 */
public class ChakraData {
    public static final float DEFAULT_MAX = 100f;
    /** Предел роста объёма, он же метка Бога шиноби (Санин начинается с 600). */
    public static final float SPIRIT_CAP = 800f;

    /** Поля "chakra"/"max" — из версии 0.1 (тогда шкала была одна, она стала синей). */
    public static final Codec<ChakraData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("chakra", DEFAULT_MAX).forGetter(d -> d.spirit),
            Codec.FLOAT.optionalFieldOf("max", DEFAULT_MAX).forGetter(d -> d.spiritMax),
            Codec.FLOAT.optionalFieldOf("body", DEFAULT_MAX).forGetter(d -> d.body),
            Codec.FLOAT.optionalFieldOf("body_max", DEFAULT_MAX).forGetter(d -> d.bodyMax),
            Codec.FLOAT.optionalFieldOf("control", 0f).forGetter(d -> d.control),
            Codec.BOOL.optionalFieldOf("exhausted", false).forGetter(d -> d.exhausted),
            Codec.LONG.optionalFieldOf("last_growth", Long.MIN_VALUE / 2).forGetter(d -> d.lastGrowth),
            Codec.FLOAT.optionalFieldOf("meditation", 0f).forGetter(d -> d.meditation),
            Codec.FLOAT.optionalFieldOf("agility", 0f).forGetter(d -> d.agility),
            Codec.FLOAT.optionalFieldOf("hand_focus", 0f).forGetter(d -> d.handFocus),
            Codec.FLOAT.optionalFieldOf("speed", -1f).forGetter(d -> d.speed),
            Codec.FLOAT.optionalFieldOf("strength", 0f).forGetter(d -> d.strength),
            Codec.FLOAT.optionalFieldOf("shuriken", 0f).forGetter(d -> d.shuriken),
            Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("arts", java.util.Map.of()).forGetter(ChakraData::artMap),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("scared", java.util.Map.of()).forGetter(d -> d.scared),
            Codec.INT.optionalFieldOf("flags", 0).forGetter(d -> d.flags)
    ).apply(i, ChakraData::new));

    /** Биты flags: телесная сила и ян слиты в один показатель (0.9.1.8) — старые данные пересчитываются один раз. */
    public static final int MERGED_YANG = 1;
    /** Истощение пришло от ян: чакру больше не собрать, потому что ян дошёл до резерва (0.9.1.8). Тогда для цикла восстановиться должны обе половины. */
    public static final int EXHAUST_YANG = 2;
    /**
     * Навыки уже пересчитаны по новой скорости прокачки (0.9.1.8, хозяин 27.12: «срежь… соответствие сделать»): ловкость и сила — как если бы
     * всё набранное шло вчетверо медленнее; контроль — при загрузке игрока (нужны счётчики техник), см. recountControl.
     */
    public static final int RECOUNTED = 4;
    private int flags = MERGED_YANG | RECOUNTED;
    /** Старые числа до пересчёта (ловкость, контроль, сила, ян) — для строки в логе и среза контроля при входе; null — пересчёта не было. */
    private transient float[] recountFrom;

    /** Рост x += a·(1 − x/2) копит A = −2·ln(1 − x/2); то же x при k·A. Значения от 0,999 (выставлены командой) не трогает. */
    public static float recut(float x, double k) {
        if (x <= 0f || x >= 0.999f) return x;
        double a = -2.0 * Math.log(1.0 - x / 2.0);
        return (float) Math.min(x, 2.0 * (1.0 - Math.exp(-k * a / 2.0)));
    }

    /** Сколько «шагов» роста (A) лежит в значении x. */
    public static double grown(float x) {
        return -2.0 * Math.log(1.0 - Math.min(0.9999f, Math.max(0f, x)) / 2.0);
    }

    public float[] recountFrom() { return recountFrom; }

    /**
     * Срез контроля при входе: часть от техник (fromJutsu, уже × геном) делится на 2, остальное (вода и стены) — на 10. Возвращает, что было.
     * Вызывается один раз, только если при загрузке был пересчёт (recountFrom не null).
     */
    public float recountControl(double fromJutsu) {
        float was = control;
        if (recountFrom == null || control <= 0f || control >= 0.999f) { recountFrom = null; return was; }
        double a = grown(control), t = Math.min(a, Math.max(0, fromJutsu));
        double next = t / 2.0 + (a - t) / 10.0;
        control = (float) Math.min(control, 2.0 * (1.0 - Math.exp(-next / 2.0)));
        recountFrom = null;
        return was;
    }

    /** Кто и когда (время мира в тиках) пугал этого игрока своей чакрой: один и тот же — не чаще раза в SCARE_COOLDOWN. */
    private final java.util.Map<String, Long> scared = new java.util.HashMap<>();
    public static final long SCARE_COOLDOWN = 12000; // 10 минут

    /** Может ли source снова напугать (прошло SCARE_COOLDOWN с прошлого раза). */
    public boolean canScare(java.util.UUID source, long now) {
        Long at = scared.get(source.toString());
        return at == null || now - at >= SCARE_COOLDOWN || now < at;
    }

    public void scaredBy(java.util.UUID source, long now) {
        scared.put(source.toString(), now);
        scared.values().removeIf(at -> now - at >= SCARE_COOLDOWN || now < at); // старое не копит
        scared.put(source.toString(), now);
    }

    private float spirit, spiritMax, body, bodyMax;
    /** Контроль чакры 0…1 (скрытый). Растёт от удачных техник, ходьбы по воде и стенам. */
    private float control;
    /** Чакра опускалась ниже 10% тратой (техники, мобильность) и ещё не восстановилась. */
    private boolean exhausted;
    /** Игровое время последнего роста объёма от цикла истощения. */
    private long lastGrowth = Long.MIN_VALUE / 2;
    /** Опыт печати концентрации: сколько чакры восстановлено под концентрацией. */
    private float meditation;
    /** Ловкость 0…1 (скрытая): растёт от мувмента, с ней медленнее падение и дольше зависание в верхней точке. */
    private float agility;
    /** Опыт печати концентрации чакры в руке: сколько чакры собрано в руке. */
    private float handFocus;
    /** Скорость 0…1 (скрытая): растёт от бега шиноби, серий отскоков и мерцания; от неё скорость и дальность движений на чакре. */
    private float speed;
    /** Телесная сила 0…1 (скрытая): растёт в ближнем бою, под ударами и на зацепе; от неё сильнее удар, больше сердец и дольше держат руки. */
    private float strength;
    /** Сюрикендзюцу 0…1 (скрытое): растёт от бросков, попаданий и отбитых снарядов; от него окно отбивания кунаем, точность и скорость броска. */
    private float shuriken;
    /** Остальные искусства шиноби 0…1 (Art; сюрикендзюцу — поле выше). */
    private final float[] arts = new float[Art.values().length];
    /** На ногах утяжелители: ловкость и скорость растут быстрее (Access.weightGain). Не сохраняется. */
    private boolean weighted;
    /** Доля здоровья 0…1: больше этой доли объёма тело не держит. Не сохраняется; меньше нуля — ещё не известна. */
    private float healthShare = -1f;

    /** Порог истощения и восстановления (доли максимума), рост объёма за цикл, перерыв между циклами (тиков). */
    public static final float EXHAUST_BELOW = 0.10f, RECOVERED_AT = 0.90f, CYCLE_GROWTH = 0.04f;
    public static final int CYCLE_COOLDOWN = 6000;

    public ChakraData(float spirit, float spiritMax, float body, float bodyMax, float control, boolean exhausted, long lastGrowth,
                      float meditation, float agility, float handFocus, float speed, float strength, float shuriken,
                      java.util.Map<String, Float> arts, java.util.Map<String, Long> scared, int flags) {
        this(spirit, spiritMax, body, bodyMax, control);
        this.flags = flags;
        this.scared.putAll(scared);
        this.exhausted = exhausted;
        this.lastGrowth = lastGrowth;
        this.meditation = meditation;
        this.agility = Math.max(0f, Math.min(1f, agility));
        this.handFocus = Math.max(0f, handFocus);
        // Миры до 0.7.3 скорости не знали: она начинается с нынешней ловкости, чтобы опытный не стал новичком.
        this.speed = speed < 0f ? this.agility : Math.min(1f, speed);
        this.strength = Math.max(0f, Math.min(1f, strength));
        // 0.9.1.8: один раз срезать набранное по новой (вчетверо медленнее) скорости — сперва силу, потом слияние с ян.
        if ((flags & RECOUNTED) == 0) {
            if (ServerConfig.recountSkills()) {
                recountFrom = new float[] {this.agility, this.control, this.strength, bodyMax};
                this.agility = recut(this.agility, 0.25);
                this.strength = recut(this.strength, 0.25);
            }
            this.flags |= RECOUNTED;
        }
        // 0.9.1.8 (хозяин 27.12: «соедини телесную силу и ян, это одно и то же»): один раз — сила не ниже той, что даёт прежний ян.
        if ((flags & MERGED_YANG) == 0) this.strength = Math.max(this.strength, strengthFor(bodyMax));
        this.flags |= MERGED_YANG;
        float share = bodyMax > 0f ? body / bodyMax : 1f;
        this.bodyMax = yangFor(this.strength);
        this.body = clamp(share * this.bodyMax, this.bodyMax);
        this.shuriken = Math.max(0f, Math.min(1f, shuriken));
        for (Art a : Art.values()) {
            Float v = arts.get(a.key);
            if (v != null && a != Art.SHURIKENJUTSU) this.arts[a.ordinal()] = Math.max(0f, Math.min(1f, v));
        }
    }

    private java.util.Map<String, Float> artMap() {
        java.util.Map<String, Float> m = new java.util.HashMap<>();
        for (Art a : Art.values()) if (a != Art.SHURIKENJUTSU && arts[a.ordinal()] > 0f) m.put(a.key, arts[a.ordinal()]);
        return m;
    }

    public float art(Art a) {
        return a == Art.SHURIKENJUTSU ? shuriken : arts[a.ordinal()];
    }

    public void setArt(Art a, float v) {
        if (a == Art.SHURIKENJUTSU) setShuriken(v);
        else arts[a.ordinal()] = Math.max(0f, Math.min(1f, v));
    }

    /** Прирост замедляется к пределу (как у ловкости). */
    public void trainArt(Art a, float amount) {
        amount *= genome.rate(a);
        if (a == Art.SHURIKENJUTSU) trainShuriken(amount);
        else arts[a.ordinal()] = Math.min(1f, arts[a.ordinal()] + amount * (1f - arts[a.ordinal()] * 0.5f));
    }

    /** Все искусства по порядку Art — для синхронизации с клиентом. */
    public float[] artValues() {
        float[] out = new float[arts.length];
        for (Art a : Art.values()) out[a.ordinal()] = art(a);
        return out;
    }

    public void setWeighted(boolean on) { weighted = on; }

    /** Геном игрока: множители скорости роста навыков. Не сохраняется здесь — кладётся при входе и возрождении (GenomeServer.sync). */
    private Genome genome = Genome.EMPTY;

    public void genome(Genome g) { genome = g == null ? Genome.EMPTY : g; }

    public Genome genome() { return genome; }

    private float gain(float skill) { return weighted ? Access.weightGain(skill) : 1f; }

    public float strength() { return strength; }

    /** Прирост телесной силы замедляется к пределу (как у ловкости). С ней растёт и ян (bodyMax) — это один показатель (0.9.1.8). */
    public void trainStrength(float amount) {
        amount *= genome.rate(Genome.STRENGTH_CH);
        setStrength(strength + amount * (1f - strength * 0.5f));
    }

    public void setStrength(float v) {
        strength = Math.max(0f, Math.min(1f, v));
        float before = bodyMax;
        bodyMax = yangFor(strength);
        // Доля запаса не прыгает: вырос максимум — запас растёт той же долей.
        if (before > 0f && bodyMax != before) body = clamp(body * bodyMax / before, bodyCap());
    }

    /** Объём ян по телесной силе: место силы на шкале контроля → то же место на шкале объёма (ранг силы = ранг ян). */
    public static float yangFor(float strength) {
        return (float) Math.min(yangCap(), Rank.atPlace(Rank.controlPlace(strength), DEFAULT_MAX, Rank.volumeMarks()));
    }

    /** Обратное: какая сила даёт такой объём ян. */
    public static float strengthFor(float bodyMax) {
        return (float) Math.min(1.0, Rank.controlAtPlace(Rank.placeOf(bodyMax, DEFAULT_MAX, Rank.volumeMarks())));
    }

    public float shuriken() { return shuriken; }

    /** Прирост сюрикендзюцу замедляется к пределу (как у ловкости). */
    public void trainShuriken(float amount) {
        // множитель генома уже учтён в trainArt
        shuriken = Math.min(1f, shuriken + amount * (1f - shuriken * 0.5f));
    }

    public void setShuriken(float v) { shuriken = Math.max(0f, Math.min(1f, v)); }

    public float speed() { return speed; }

    /** Прирост скорости замедляется к пределу (как у контроля и ловкости). */
    public void trainSpeed(float amount) {
        amount *= genome.rate(Genome.SPEED_CH) * ServerConfig.speedGrowth();
        speed = Math.min(1f, speed + amount * gain(speed) * (1f - speed * 0.5f));
    }

    public void setSpeed(float v) { speed = Math.max(0f, Math.min(1f, v)); }

    public float agility() { return agility; }

    /** Прирост ловкости замедляется к пределу (как у контроля). */
    public void trainAgility(float amount) {
        amount *= genome.rate(Genome.AGILITY_CH) * ServerConfig.agilityGrowth();
        agility = Math.min(1f, agility + amount * gain(agility) * (1f - agility * 0.5f));
    }

    public void setAgility(float v) { agility = Math.max(0f, Math.min(1f, v)); }

    public float handFocus() { return handFocus; }

    public void addHandFocus(float amount) { handFocus += Math.max(0f, amount); }

    public void setHandFocus(float v) { handFocus = Math.max(0f, v); }

    public ChakraData(float spirit, float spiritMax, float body, float bodyMax, float control) {
        this.spiritMax = spiritMax;
        this.bodyMax = bodyMax;
        this.spirit = clamp(spirit, spiritMax);
        this.body = clamp(body, bodyMax);
        this.control = Math.max(0f, Math.min(1f, control));
    }

    public static ChakraData fresh() {
        return new ChakraData(DEFAULT_MAX, DEFAULT_MAX, DEFAULT_MAX, DEFAULT_MAX, 0f);
    }

    public float control() { return control; }

    /** Глаза додзюцу (jutsu.Dojutsu), не сохраняется: сервер ставит каждый тик из ModAttachments.EYES, клиент — из EyesPayload. */
    private int dojutsu;
    public int dojutsu() { return dojutsu; }
    public void setDojutsu(int kind) { dojutsu = kind; }

    /** Контроль с учётом состояния тела: ранен, измотан (телесной меньше половины) — чакра слушается хуже. */
    public float controlNow() { return Math.min(1f, Limbs.conditioned(control, bodyShare()) + controlBonus); }

    /** Прибавка к действующему контролю от Дракона в стойке (ранг контроля и места она не меняет). Не сохраняется, ставится каждый тик. */
    private float controlBonus;

    public void controlBonus(float v) { controlBonus = Math.max(0f, v); }

    public float bodyShare() { return bodyMax <= 0f ? 0f : body / bodyMax; }

    /** Сколько телесной энергии тело держит сейчас: половина здоровья — половина объёма. */
    public float bodyCap() { return healthShare < 0f ? bodyMax : bodyMax * healthShare; }

    /** Сколько осталось от доступного сейчас: раненый не падает в обморок от одной раны, только истратив то, что есть. */
    public float bodyLeft() { return bodyCap() <= 0f ? 0f : body / bodyCap(); }

    /** Здоровье изменилось: упало — лишняя энергия пропадает, выросло — возвращается вместе с ним. */
    public void setHealthShare(float share) {
        float before = healthShare;
        healthShare = Math.max(0f, Math.min(1f, share));
        float healed = before < 0f ? 0f : Math.max(0f, healthShare - before);
        setBody(body + bodyMax * healed);
    }

    /** Новая жизнь: здоровье полное, но энергия от этого не прибавляется. */
    public void resetHealthShare() { healthShare = 1f; }

    /** Прирост контроля замедляется к максимуму. */
    /** Команды: задать опыт концентрации напрямую. */
    public void setMeditation(float v) {
        meditation = Math.max(0f, v);
    }

    public void trainControl(float amount) {
        amount *= genome.rate(Genome.CONTROL_CH) * ServerConfig.controlGrowth();
        control = Math.min(1f, control + amount * (1f - control * 0.5f));
    }

    public void setControl(float v) { control = Math.max(0f, Math.min(1f, v)); }

    /** Новый максимальный объём синей чакры (запас обрезается по нему). */
    public void setSpiritMax(float v) {
        volumeCarry = 0.0;
        spiritMax = Math.max(1f, v);
        spirit = clamp(spirit, spiritMax);
    }

    /** Забирает до amount красной (телесной) энергии, возвращает сколько реально забрано. */
    /** Предел объёма — метка Бога шиноби по кривой (прежние 800 × 10). */
    public static float spiritCap() {
        float[] m = Rank.volumeMarks();
        return m[m.length - 1];
    }

    /** Предел ян (телесной) — та же кривая, что у инь (хозяин 23.12: ян кончался в разы быстрее инь): у Бога шиноби столько же. */
    public static float yangCap() {
        return spiritCap();
    }

    /** Во сколько раз ян больше начальной. */
    public float yangBoost() { return Rank.volumeBoost(bodyMax); } // восстановление ян растёт, как у инь

    /** Объём ян задаётся через телесную силу (0.9.1.8: один показатель). */
    public void setBodyMax(float v) {
        setStrength(strengthFor(Math.max(1f, v)));
        body = clamp(body, bodyCap());
    }

    public float drainBody(float amount) {
        float taken = Math.max(0f, Math.min(amount, body));
        body -= taken;
        return taken;
    }

    /** Условная «мощь» для распознавания силы: объём × (1 + контроль). */
    public float might() {
        return spiritMax / DEFAULT_MAX / Rank.volumeBoost(spiritMax) * (1f + control);
    }

    private static float clamp(float v, float max) { return Math.max(0f, Math.min(max, v)); }

    public float spirit() { return spirit; }
    public float spiritMax() { return spiritMax; }
    public float body() { return body; }
    public float bodyMax() { return bodyMax; }

    public void setSpirit(float v) { spirit = clamp(v, spiritMax); }
    public void setBody(float v) { body = clamp(v, bodyCap()); }
    /** Восстанавливает синюю чакру, возвращает сколько реально прибавилось (не больше максимума). */
    public float regenSpirit(float amount) {
        float before = spirit;
        setSpirit(spirit + amount);
        return spirit - before;
    }

    public float meditation() { return meditation; }

    public void addMeditation(float amount) { meditation += Math.max(0f, amount); }
    public void regenBody(float amount) { setBody(body + amount); }

    /**
     * Объём инь растёт тем же шагом, что контроль (0.9.1.8, хозяин 27.12: «объём качается намного медленнее, чем контроль»):
     * место на шкале объёма переводится в такой же контроль, к нему прибавляется amount так же, как в trainControl, и обратно.
     * 0.9.1.9: шаг приходит от потраченной чакры (spend, tickSpend), замедления у Бога больше нет. Не уменьшается никогда.
     */
    public void practiceVolume(float amount) {
        double a = amount * genome.rate(Genome.VOLUME_CH) * ServerConfig.volumeGrowth();
        double v = practice(spiritMax + volumeCarry, a, spiritCap());
        float f = (float) v;
        volumeCarry = v - f; // мелкие шаги за тик у 8000 не теряются во float
        spiritMax = Math.max(spiritMax, f);
    }

    private transient double volumeCarry, yangCarry;

    /** Один шаг роста по шкале объёма (метки volumeMarks от DEFAULT_MAX; ян — те же метки в масштабе 100 к 800). */
    static double practice(double v, double a, double cap) {
        if (!(a > 0.0) || v >= cap) return v;
        float[] marks = Rank.volumeMarks();
        double s = Rank.placeOf(v, DEFAULT_MAX, marks);
        double c = Rank.controlAtPlace(s);
        c = Math.min(1.0, c + a * (1.0 - c * 0.5));
        return Math.min(cap, Math.max(v, Rank.atPlace(Rank.controlPlace(c), DEFAULT_MAX, marks)));
    }

    /** Рост духовного объёма (тренировка техник). */
    public void growSpiritMax(float amount) {
        amount *= genome.rate(Genome.VOLUME_CH);
        amount *= Rank.volumeBoost(spiritMax); // ветка ×10: шаг роста растёт вместе с запасом
        spiritMax = Math.min(spiritCap(), spiritMax + amount);
    }

    /** Забирает до amount синей чакры (тратой), возвращает сколько реально забрано. Отмечает истощение. */
    /**
     * Собирает чакру из инь (синяя, spirit) и ян (красная, body) в доле yin : (1 − yin) (YinYang) и тратит её. Не хватает одной половины —
     * уходит столько, на сколько хватает меньшей, и вторая не тратится зря. Возвращает собранную чакру.
     */
    /** Сколько чакры можно собрать сейчас из инь и ян в доле yin (не тратя). */
    public float drainable(float yin) {
        float yang = 1f - yin, yangFree = Math.max(0f, body - bodyCap() * YinYang.YANG_RESERVE), most = Float.MAX_VALUE;
        if (yin > 0f) most = Math.min(most, spirit / yin);
        if (yang > 0f) most = Math.min(most, yangFree / yang);
        return most;
    }

    /** Хватит ли сейчас собрать amount чакры (инь и ян в доле yin; ян — сверх резерва усталости), ничего не списывая. */
    public boolean canGather(float amount, float yin) {
        float yang = 1f - yin, yangFree = Math.max(0f, body - bodyCap() * YinYang.YANG_RESERVE);
        return (yin <= 0f || spirit >= amount * yin) && (yang <= 0f || yangFree >= amount * yang);
    }

    public float drainChakra(float amount, float yin) {
        if (amount <= 0f) return 0f;
        float yang = 1f - yin, k = 1f;
        if (yin > 0f) k = Math.min(k, spirit / (amount * yin));
        // Ян (телесная) не уходит в чакру ниже усталости: иначе вливание доводило бы до обморока. Ниже — чакру не собрать.
        float yangFree = Math.max(0f, body - bodyCap() * YinYang.YANG_RESERVE);
        float byYin = yin > 0f ? spirit / (amount * yin) : Float.MAX_VALUE;
        if (yang > 0f) k = Math.min(k, yangFree / (amount * yang));
        float got = amount * Math.max(0f, k);
        drainSpirit(got * yin);
        pendingSpent += drainBody(got * yang);
        // Трату остановил ян (инь ещё есть): это тоже истощение — чакру больше не собрать (0.9.1.8, иначе при равных инь и ян цикл не срабатывал).
        if (got < amount * 0.999f && byYin > k + 1e-6f && yang > 0f) {
            exhausted = true;
            flags |= EXHAUST_YANG;
        }
        return got;
    }

    public float drainSpirit(float amount) {
        float taken = Math.max(0f, Math.min(amount, spirit));
        spirit -= taken;
        pendingSpent += taken;
        if (taken > 0 && spirit < spiritMax * EXHAUST_BELOW) exhausted = true;
        return taken;
    }

    /** Множитель замедления роста у предела: 1 − max/800, но не меньше 1/16 — иначе до самого предела, метки Бога шиноби, объём не дошёл бы никогда. */
    public float growthFactor() {
        return Math.max(1f / 16f, 1f - spiritMax / spiritCap());
    }

    /**
     * Цикл «истощение → восстановление»: после истощения запас вернулся к 90% — объём растёт на 4% (медленнее у предела).
     * Не чаще раза в CYCLE_COOLDOWN тиков; раньше — цикл просто не засчитывается. Возвращает true, если объём вырос.
     */
    public boolean tryCycleGrowth(long now) {
        if (!exhausted || spirit < spiritMax * RECOVERED_AT) return false;
        if ((flags & EXHAUST_YANG) != 0 && body < bodyCap() * RECOVERED_AT) return false; // истощился ян — ждём и его
        // 0.9.1.8: цикл раньше перерыва не сгорает — флаг держится, рост засчитается, когда перерыв пройдёт и запас всё ещё полон.
        if (now - lastGrowth < CYCLE_COOLDOWN && now >= lastGrowth) return false;
        exhausted = false;
        flags &= ~EXHAUST_YANG;
        lastGrowth = now;
        growSpiritMax(spiritMax * CYCLE_GROWTH * growthFactor());
        return true;
    }

    // ---- 0.9.1.9: объём растёт от всей потраченной чакры (инь + ян), автор и балансер 27.12.
    /** Потрачено с прошлого шага (минус возвраты), сколько уже засчитано в этом окне и когда окно началось. */
    private transient float pendingSpent, windowCounted;
    private transient long windowStart = Long.MIN_VALUE;

    /** Ян потрачен на технику (не урон и не усталость): тоже растит объём. */
    public float spendBody(float amount) {
        float taken = drainBody(amount);
        pendingSpent += taken;
        return taken;
    }

    /** Возврат чакры (осечка, не та стихия): вычитается из потраченного. */
    public float refund(float amount) {
        float got = regenSpirit(amount);
        pendingSpent -= got;
        return got;
    }

    /** Раз в секунду: потраченное за неё переводится в рост объёма (volumePerSpent × потрачено / spiritMax), не больше одного spiritMax за окно. */
    public void tickSpend(long now) {
        long window = Math.max(20L, Math.round(ServerConfig.spendWindowSeconds() * 20.0));
        if (windowStart == Long.MIN_VALUE || now - windowStart >= window || now < windowStart) {
            windowStart = now;
            windowCounted = 0f;
        }
        if (pendingSpent <= 0f) return; // возврат больше траты — не в долг, просто ничего
        float counted = Math.min(pendingSpent, Math.max(0f, spiritMax - windowCounted));
        pendingSpent = 0f;
        if (counted <= 0f) return;
        windowCounted += counted;
        practiceVolume(ServerConfig.volumePerSpent() * counted / Math.max(1f, spiritMax));
    }

    /** Для проверок: сколько потрачено и ещё не переведено в объём. */
    public float pendingSpent() { return pendingSpent; }

    /** Команды не должны засчитывать истощение. */
    public void clearExhausted() {
        exhausted = false;
        flags &= ~EXHAUST_YANG;
    }

    public boolean exhaustedByYang() { return (flags & EXHAUST_YANG) != 0; }

    public boolean exhausted() {
        return exhausted;
    }
}
