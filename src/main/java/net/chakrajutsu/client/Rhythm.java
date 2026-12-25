package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.TempoFlight;
import org.joml.Matrix4f;

/**
 * Ритм. Разгон: прыжки и рывки на чакре подряд (Shift+прыжок, Ctrl+прыжок, R в воздухе) складываются. Скорость растёт в самом
 * полёте, от взлёта до земли: к концу первого прыжка 110%, второго 120% и дальше понемногу — с неё и начинается следующий;
 * падает персонаж во столько же раз быстрее. Темп включает не счёт, а
 * скорость при приземлении: разогнался рывками, бросился вниз рывком или просто быстро упал. В темпе перед приземлением
 * (или когда коснулся стены или потолка) открывается окно, и ЛКМ в нём ловит темп: персонаж долетает до опоры чуть медленнее (игрок
 * выбирает, куда дальше), касается её и в этот миг отскакивает без чакры с 95% прошлой скорости (от противника — с 80%). Опоры не
 * коснулся — отскока нет (TempoFlight).
 * Зажаты R, Ctrl, прыжок и движение — игрок хочет рывок на чакре: окна нет, разгон продолжается. Отпустил R в окне — обычный рывок
 * в воздухе, окно закрывается. Прыжок в окне (новое нажатие) — отскок на чакре ног, не слабее прошлого.
 */
public final class Rhythm {
    static final double KEEP = 0.95;
    /** От противника отскок гасит темп сильнее, чем от опоры: вокруг него нельзя скакать без конца. */
    private static final double KEEP_STRUCK = 0.8;
    /** Разгон: с какой скоростью начинается каждый следующий прыжок или рывок на чакре подряд; дальше последнего не растёт. */
    private static double stage(int n) {
        // Одиночная Лошадь (ЛКМ): сразу старшая ступень, как у Тигра, — не выше его предела.
        return net.chakrajutsu.chakra.HorsePace.stage(n, !StanceMove.horse() || SoloSeal.on(net.chakrajutsu.jutsu.HandSeal.HORSE));
    }

    /** Одна Лошадь: скорость прошлого прыжка подряд (0 — разгона нет); прибавка — от порции на ползунке (HorsePace.next). */
    private static double horsePace;

    private static float along() {
        return net.chakrajutsu.chakra.Access.portionAlong(Portion.set());
    }
    /** За сколько тиков полёт набирает следующую ступень, пока земля далеко; близко — успевает ровно к ней. */
    private static final int GROW_TICKS = 14;
    /** Предел длины рывка (блоки) и скорости (блоков в тик). Эти и пороги ниже — для метки Джонина в скорости, у других × ClientMovement.swift. */
    private static final double MAX_DISTANCE = 25, MAX_SPEED = 4.2;
    /** Темп: с такой скоростью (блоков в тик) летит рывок или ударился о землю. Отскок короче MIN_DISTANCE — разгон иссяк. */
    private static final double TEMPO_SPEED = 2.4;
    static final double TEMPO_IMPACT = 2.0;
    private static final double MIN_DISTANCE = 4.5;
    /** Набрал скорость падением или рывком вниз: за сколько тиков пролетит отскок, который из неё получится. */
    private static final int IMPACT_TICKS = 5;
    /** Окно (тики): за сколько до приземления открывается и сколько держится после него. */
    private static final int BEFORE = 5, AFTER = 3;
    /** До земли окно открыть не успели (цель, рывок вниз, стена) — на опоре оно держится столько же целиком. */
    private static final int AFTER_LATE = BEFORE + AFTER;
    /** До стены и потолка окно открывается только вплотную: отскакивают от опоры, а не от воздуха. */
    private static final int BEFORE_WALL = 2;
    /** Сошёл с края блока: ещё столько тиков это то же приземление. ЛКМ в них ловится, сколько даёт ловкость (ClientMovement.coyote). */
    private static final int COYOTE = 3;
    /** Ударил противника: столько тиков плывёт рядом с ним перед отскоком, выбирая направление. */
    private static final int FOCUS = 6;
    /** ЛКМ уже нажата, до опоры ещё летит: куда, за сколько тиков и с какой скоростью летел до этого. */
    private static boolean queued;
    private static int flyLeft;
    private static Vec3 flyTo = Vec3.ZERO, carried = Vec3.ZERO;
    /** Стена, о которую ударился: с какой скоростью; на скольжении по земле — держится и стоя на ней. */
    private static double slam;
    private static boolean crashed;
    /** Сколько тиков на земле разгон ещё не потерян. */
    private static final int GAP = 12;
    /** На сколько тиков вперёд считается приземление: стрелка сходится чуть раньше окна. */
    private static final int LEAD = 16;

    /** Который по счёту прыжок или рывок подряд (0 — разгона нет); длина последнего рывка (0 — были только прыжки) и за сколько тиков. */
    private static int combo;
    private static double distance;
    /** Во сколько раз полёт уже быстрее, чем начался; растёт ли он (движения на чакре — да, бесплатный отскок — нет). */
    private static double grown = 1;
    private static boolean grows;
    private static int ticks = IMPACT_TICKS;
    private static int groundTicks, focus, cling;
    private static boolean tempo, landed, window, sprinting, aimed, late, dive, lapsed;
    /** Сколько тиков назад сошёл с края (0 — не сходил). */
    private static int offEdge;
    /** Сколько тиков до опоры (прогноз), −1 — не скоро; её нормаль и скорость, с которой о неё ударится. */
    private static int landing = -1;
    private static Vec3 landingNormal = UP(), landingPoint = Vec3.ZERO;
    private static double landingSpeed;
    /** От чего отталкивается отскок: нормаль стены или потолка, null — земля. */
    private static Vec3 surface;
    /** Пролетает в темпе мимо стены: столько тиков (0,7 с) от неё ещё можно оттолкнуться; не нажал — летит дальше как летел. */
    private static final int PASS_TICKS = 14;
    private static int pass, passAway;
    private static Vec3 passNormal = UP(), passAt = Vec3.ZERO;
    /** От этой стены уже оттолкнулся или её пропустил: окно откроется снова, когда она останется позади. */
    private static boolean passed;
    /** Пробел, зажатый в окне, не прыгает, пока его не отпустят (окно могло уже закрыться). */
    private static boolean jumpLatch;
    /** Отскок начат прыжком, а не клавишей темпа: на чакре ног. Прыжок был зажат в прошлом тике. */
    private static boolean chakraHop, jumpWas;
    /** ЛКМ сделала отскок: пока её не отпустят, она не бьёт и не копает. */
    private static boolean swallow;
    private static long hopAt;
    private static float shownVignette, shownLead, shownSide;
    /** В воздухе, и скорости хватит на отскок при приземлении: стрелка стоит на месте с самого взлёта. */
    private static boolean enough;
    /** Как далеко от прицела неподвижная стрелка; ближе чем за ~8 тиков до опоры она идёт к прицелу. */
    private static final float STILL_GAP = 48f;
    /** Непрозрачность стрелки: неподвижной, сходящейся у земли и белой, когда можно жать. */
    private static final float ARROW_STILL = 0.28f, ARROW_CLOSING = 0.4f, ARROW_WINDOW = 0.6f;
    /** Во сколько раз бледнее стрелки направлений, которые не выбраны. */
    private static final float ARROW_OTHER = 0.4f;

    private static Vec3 UP() {
        return new Vec3(0, 1, 0);
    }

    /** Ещё один прыжок или рывок на чакре подряд. Возвращает, во сколько раз он быстрее обычного. */
    static double chain() {
        if (StanceMove.horseOnly()) horsePace = net.chakrajutsu.chakra.HorsePace.next(combo == 0 ? 0 : horsePace, along(), Portion.share());
        combo++;
        grown = 1;
        grows = true;
        groundTicks = focus = cling = pass = 0;
        queued = crashed = false;
        Momentum.stop();
        passed = false;
        landed = window = aimed = late = dive = lapsed = false;
        offEdge = 0;
        landing = -1;
        // Одна Лошадь: темп включает сам разгон, с horseTempoFrom (120%).
        if (StanceMove.horseOnly() && able() && net.chakrajutsu.chakra.HorsePace.tempo(pace())) tempo = true;
        return pace();
    }

    /** Разгон сейчас: во столько раз быстрее прыжок, рывок и падение. */
    static double pace() {
        if (StanceMove.horseOnly() && !SoloSeal.on(net.chakrajutsu.jutsu.HandSeal.HORSE)) return combo == 0 ? 1.0 : horsePace; // одна Лошадь: свой разгон от порции
        return stage(combo); // Тигр без Лошади — сразу наибольшая
    }

    /** Неопытный в полёте теряет скорость (ClientMovement.tickCruise): с меньшей начнётся и следующий прыжок. */
    static void lose(double keep) {
        grown *= keep;
    }

    /** Полёт на чакре разгоняется сам, понемногу, до следующей ступени; share — с какой силой. Возвращает, во сколько раз он ускорился за тик. */
    static double grow(double share) {
        if (!grows || combo == 0 || !StanceMove.horse() || StanceMove.horseOnly()) return 1;
        double full = stage(combo + 1) / pace(), was = grown;
        if (was >= full) return 1;
        grown = Math.min(full, was + share * (landing > 0 ? (full - was) / landing : (full - 1) / GROW_TICKS));
        return grown / was;
    }

    /** Отскок без чакры: летит с той скоростью, что есть. */
    static void level() {
        grows = false;
    }

    /** Отскок, который сохранит такую долю скорости, был бы уже слишком слабым: разгон иссяк. */
    private static boolean spentOut(double keep) {
        return distance * grown * keep < MIN_DISTANCE * ClientMovement.swift();
    }

    /**
     * С какой скоростью надо прилететь, чтобы включился темп. Полёт на чакре скорости не теряет, поэтому с него нужно больше,
     * чем с простого падения: темп дают несколько прыжков подряд, а не первый же. Без чакры — как у всех, от скрытой скорости не зависит.
     */
    private static double impact() {
        return ClientMovement.cruising() ? TEMPO_SPEED * ClientMovement.threshold() : ClientMovement.onChakra() ? TEMPO_IMPACT * ClientMovement.threshold() : TEMPO_IMPACT;
    }

    /** Длина рывка на чакре с учётом разгона: не короче прошлого, даже если чакры в ногах меньше. */
    static double ramp(double natural) {
        double last = distance, before = pace(), now = chain();
        double d = last > 0 ? Math.max(natural * now, last * now / before) : natural * now;
        return Math.min(Math.max(natural, MAX_DISTANCE * ClientMovement.swift()), d);
    }

    /** Во сколько раз следующий прыжок или рывок быстрее обычного, если сделать его сейчас; ничего не меняет (JumpGhost). */
    static double nextPace() {
        if (StanceMove.horseOnly() && !SoloSeal.on(net.chakrajutsu.jutsu.HandSeal.HORSE)) return net.chakrajutsu.chakra.HorsePace.next(combo == 0 ? 0 : horsePace, along(), Portion.share());
        return stage(combo + 1);
    }

    /** Длина, которую дала бы ramp; ничего не меняет. */
    static double nextRamp(double natural) {
        double d = distance > 0 ? Math.max(natural * nextPace(), distance * nextPace() / pace()) : natural * nextPace();
        return Math.min(Math.max(natural, MAX_DISTANCE * ClientMovement.swift()), d);
    }

    /** Время, которое дала бы rampTicks после ramp; ничего не меняет. */
    static int nextRampTicks(double d, int natural) {
        return rampTicks(d, natural, combo > 0);
    }

    /** Будет ли темп, если сделать такой рывок сейчас; ничего не меняет. */
    static boolean nextTempo(double dist, int dashTicks) {
        return able() && (tempo || dist / dashTicks >= TEMPO_SPEED * ClientMovement.swift());
    }

    /** Во сколько раз разгонится сам собой полёт следующего прыжка или рывка (grow). */
    static double nextGrow() {
        if (!StanceMove.horse()) return 1;
        if (StanceMove.horseOnly()) return 1;
        return stage(combo + 2) / nextPace();
    }

    /** За сколько тиков пролетает рывок длины d из ramp: скорость не ниже прошлой, но не выше предела. */
    static int rampTicks(double d, int natural) {
        return rampTicks(d, natural, combo > 1);
    }

    private static int rampTicks(double d, int natural, boolean chained) {
        int t = natural;
        if (chained && distance > 0) t = Math.min(t, (int) Math.floor(d / (distance / ticks) + 1.0E-6));
        return Math.max(Math.max(3, t), (int) Math.ceil(d / (MAX_SPEED * ClientMovement.swift()) - 1.0E-6));
    }

    /** Быстрее не летает ни один рывок (блоков в тик). */
    static double fastest() {
        return MAX_SPEED * ClientMovement.swift();
    }

    static boolean chained() {
        return combo > 1;
    }

    /** Рывок или отскок начался: с этой длины и длительности считается следующий. */
    static void start(double dist, int dashTicks) {
        distance = dist;
        ticks = dashTicks;
        grown = 1;
        if (combo == 0) combo = 1;
        if (dist / dashTicks >= TEMPO_SPEED * ClientMovement.swift()) tempo = true;
        passed = surface != null;
        struck = null;
        groundTicks = focus = cling = pass = passAway = 0;
        queued = crashed = false;
        Momentum.stop();
        landed = window = aimed = late = dive = lapsed = false;
        offEdge = 0;
        landing = -1;
        surface = null;
    }

    /** То же для полёта точно на цель: скорость разгона сохраняется, путь задаёт AimJump. */
    static void startAimed(double dist, int dashTicks) {
        start(dist, dashTicks);
        aimed = true;
    }

    /** Рывок вниз: набранное раньше не теряется, а темп даст скорость удара о землю. Клавиши движения не нужны. */
    static void startDive() {
        dive = true;
    }

    /** Длина и скорость следующего бесплатного отскока — для подсветки цели. */
    static double nextDistance() {
        return distance * grown * keep();
    }

    static double nextSpeed() {
        return ticks > 0 ? nextDistance() / ticks : 0;
    }

    /** Какую долю скорости сохранит следующий отскок. */
    private static double keep() {
        return struck != null ? KEEP_STRUCK : KEEP;
    }

    private static int after() {
        return late ? AFTER_LATE : AFTER;
    }

    static void stop() {
        distance = 0;
        horsePace = 0;
        grown = 1;
        grows = false;
        combo = focus = cling = pass = 0;
        queued = crashed = false;
        tempo = landed = window = late = dive = lapsed = false;
        offEdge = 0;
        landing = -1;
        surface = null;
        struck = null;
    }

    static void reset() {
        stop();
        prey = unseen = volley = null;
        enough = false;
        jumpLatch = swallow = false;
    }

    /** Стена или потолок, от которых оттолкнёт ЛКМ (нормаль): коснулся их в полёте или упирается в стену, стоя на земле. Иначе null. */
    static Vec3 surface(LocalPlayer p) {
        return surface != null ? surface : ClientMovement.against(p);
    }

    /** Скорость прошлого рывка или отскока (блоков в тик), 0 — разгона нет. */
    static double speed() {
        return distance > 0 && ticks > 0 ? distance * grown / ticks : 0;
    }

    /** Кого сейчас ударит с налёта ЛКМ (пересчитывается каждый тик, для значка) и кого ударил последним. */
    private static LivingEntity prey, struck;
    /** До кого достал бы удар с налёта, но в глазах нет чакры. */
    private static LivingEntity unseen;
    /** С какой скоростью налетел на того, кого ударил: убил — летит с ней дальше, сквозь него. */
    private static Vec3 flight = Vec3.ZERO;
    /** От противника отскакивает чуть вверх, как от наклонной стены. */
    private static final double STRIKE_LIFT = 0.3;

    /** Противник, к которому ЛКМ сейчас бросит с ударом, — его видно по контуру (EnemyGlow). */
    static LivingEntity prey() {
        return prey;
    }

    static LivingEntity unseen() {
        return unseen;
    }

    private static LivingEntity volley;

    /** В стойке с кунаем: ЛКМ сейчас — бросок и рывок следом к этому противнику (Duel.tryStart). null — просто бросок. */
    static LivingEntity volley() {
        return volley;
    }

    /**
     * Ударил с налёта: замирает, как перед отскоком от стены, и отталкивается от противника; темп идёт дальше, но слабеет
     * (KEEP_STRUCK). Сам удар скорости не прибавляет: way — с какой летел до броска. Разгон иссяк — false, отскока нет.
     */
    static boolean struck(LocalPlayer p, LivingEntity e, Vec3 out, Vec3 way) {
        if (way.length() >= impact()) gain(way.length()); // налетел в быстром падении — темп от него, как от приземления
        if (spentOut(KEEP_STRUCK)) {
            stop();
            return false;
        }
        flight = way;
        if (combo == 0) combo = 1;
        tempo = true;
        struck = e;
        queued = crashed = false;
        surface = new Vec3(out.x, STRIKE_LIFT, out.z).normalize();
        landed = window = late = dive = lapsed = false;
        pass = cling = offEdge = 0;
        landing = -1;
        focus = FOCUS;
        sprinting = p.isSprinting() || ClientMovement.inputForward() > 0 && Minecraft.getInstance().options.keySprint.isDown();
        ClientMovement.hover(p);
        return true;
    }

    /** Отталкивается от противника и всё ещё смотрит на него: уступ за ним отскок не притягивает. */
    static boolean atStruck(LocalPlayer p) {
        return struck != null && surface != null && surface.y > 0 && net.chakrajutsu.jutsu.Targeting.aimed(p, 8) == struck;
    }

    /** Враг под прицелом для удара с налёта: ЛКМ сейчас у тайдзюцу (сюрикен её не забирает). */
    static boolean striking() {
        var p = Minecraft.getInstance().player;
        return p != null && prey != null && TargetDash.prey(p) != null;
    }

    /** Разгон ещё не потерян. */
    static boolean running() {
        return combo > 0;
    }

    /** Идёт темп: скорость набрана. */
    /** С этой метки Скорости темп вообще возможен. */
    private static final float TEMPO_FROM = 1f;

    static boolean able() {
        // Темп (окна отскока, разгон по цепочке) — только с Лошадью в стойке.
        return net.chakrajutsu.chakra.Rank.controlScale(ClientState.speed) >= TEMPO_FROM && StanceMove.horse();
    }

    static boolean tempo() {
        return tempo;
    }

    /** Опоры (или противника) уже коснулся, вот-вот отскочит. */
    static boolean focusing() {
        return focus > 0;
    }

    /** Нажал отскок и долетает до опоры. */
    static boolean queued() {
        return queued;
    }

    /** Долетает до опоры: ровно и чуть медленнее, чем летел. */
    static Vec3 steer(LocalPlayer p) {
        return TempoFlight.steer(p.position(), flyTo, flyLeft);
    }

    /** Темп пойман в воздухе: летит к опоре, отскок — когда её коснётся. */
    private static void flyTo(LocalPlayer p, Vec3 to, int time) {
        carried = p.getDeltaMovement();
        queued = true;
        crashed = false;
        struck = null;
        flyTo = to;
        flyLeft = time;
        ClientMovement.catches(p);
        p.setDeltaMovement(steer(p));
    }

    /** Опоры уже коснулся: скользит по ней time тиков и отскакивает. */
    private static void hang(LocalPlayer p, int time) {
        queued = crashed = false;
        struck = null;
        focus = time;
        ClientMovement.hover(p);
    }

    private static void hopNow(LocalPlayer p) {
        focus = 0;
        queued = false;
        if (sprinting) p.setSprinting(true);
        hopAt = Util.getMillis();
        ClientMovement.hop(p, nextDistance(), ticks, struck != null ? nextDistance() : distance * grown, surface(p), chakraHop);
        chakraHop = false;
    }

    /** Нормаль того, у чего плывёт перед отскоком; null — земля. */
    static Vec3 normal() {
        return surface;
    }

    /** Несло по земле и ударило о стену: окно отскока от неё. Не оттолкнулся — урон. */
    static void crash(LocalPlayer p, Vec3 normal, double speed) {
        gain(speed);
        late = true;
        // Окно есть всегда, даже когда разгон на исходе: урона без возможности оттолкнуться не бывает.
        openNow(p);
        surface = normal;
        cling = AFTER_LATE;
        slam = speed;
        crashed = true;
    }

    /** Коснулся в темпе стены или потолка и держится на них, пока открыто окно. */
    static boolean clinging() {
        return cling > 0;
    }

    /** Окно открыто или персонаж ловит концентрацию. */
    static boolean holding() {
        return window || focus > 0 || queued;
    }

    /** Отскок уже выбран и вот-вот будет: отпущенная R его не сбивает. Само окно темпа рывку в воздухе не мешает. */
    static boolean committed() {
        return focus > 0 || queued;
    }

    /** Зажато всё для рывка на чакре (R, Ctrl, прыжок, движение), и чакры в ногах хватает — он важнее темпа. */
    private static boolean wantsDash() {
        var o = Minecraft.getInstance().options;
        if (StanceMove.horseOnly()) return net.chakrajutsu.chakra.HorsePace.rushes(o.keyJump.isDown(), o.keySprint.isDown() || o.keyShift.isDown(),
                ClientEvents.charging(), moving(), StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.HORSE)); // платит сердце, а не ноги
        return o.keyJump.isDown() && o.keySprint.isDown() && ClientEvents.charging() && moving() && ClientMovement.legs() >= Limbs.BOOST_MIN;
    }

    static boolean blocksJump() {
        return holding() || jumpLatch;
    }

    /** speed — с какой скоростью летел перед этим тиком; touch — нормаль стены или потолка, которых коснулся, или null. */
    static void tick(LocalPlayer p, boolean grounded, boolean held, boolean dashing, double speed, Vec3 touch) {
        step(p, grounded, held, dashing, speed, touch);
        // Новичок по Скорости (до метки Генина) слишком медленный: в темп не входит вовсе.
        if (!able()) tempo = window = lapsed = false;
        passBy(p, grounded, held || TargetDash.active());
        prey = TargetDash.prey(p);
        unseen = TargetDash.unseen(p);
        volley = !Duel.active() && Duel.throwsAndDashes(p) ? TargetDash.preyInStance(p) : null;
        if (!Duel.canFight(volley)) volley = null;
        enough = !grounded && !held && !p.isInWater() && !p.isInLava() && !p.isFallFlying() && focus == 0
                && (tempo ? !spentOut(KEEP) : (!dashing || dive) && ClientMovement.fallsFast(p, impact()));
    }

    /** Окно отскока от стены, мимо которой пролетает: ничего не тормозит и само проходит. */
    private static void passBy(LocalPlayer p, boolean grounded, boolean held) {
        if (grounded || held || !tempo || window || focus > 0 || queued || cling > 0 || spentOut(KEEP)) {
            pass = 0;
            if (grounded || held) passed = false;
            return;
        }
        Vec3 wall = ClientMovement.passing(p);
        if (pass > 0) {
            pass--;
            if (passNormal.equals(wall)) passAt = p.position();
            if (TempoFlight.wall(p, p.getDeltaMovement(), passNormal, passAt) == null) pass = 0; // уже не дотянуться
            return;
        }
        if (wall == null) {
            if (++passAway > 2) passed = false;
            return;
        }
        passAway = 0;
        if (passed) return;
        if (TempoFlight.wall(p, p.getDeltaMovement(), wall, p.position()) == null) return;
        passed = true;
        pass = PASS_TICKS;
        passNormal = wall;
        passAt = p.position();
        p.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.25f, 1.2f);
    }

    private static void step(LocalPlayer p, boolean grounded, boolean held, boolean dashing, double speed, Vec3 touch) {
        var options = Minecraft.getInstance().options;
        if (!options.keyAttack.isDown()) swallow = false;
        if (!holding() && !options.keyJump.isDown()) jumpLatch = false;
        // Встал на воду с лёту: для игры он в этом тике ещё «в воде».
        boolean swims = (p.isInWater() || p.isInLava()) && !ClientMovement.onWater();
        if (held || swims || p.isFallFlying() || ClientState.horror) {
            stop();
            return;
        }
        if (focus > 0) {
            if (struck != null && (struck.isDeadOrDying() || struck.isRemoved())) {
                // Удар убил: отталкиваться не от кого — летит дальше, куда летел, темп прежний.
                focus = 0;
                surface = null;
                struck = null;
                if (sprinting) p.setSprinting(true);
                ClientMovement.flyOn(p, flight);
                return;
            }
            if (--focus == 0) hopNow(p);
            return;
        }
        if (queued) {
            Vec3 bump = grounded ? null : ClientMovement.bumped(p, flyTo.subtract(p.position()));
            if (grounded || bump != null) { // коснулся — в этот миг и отскок
                surface = bump;
                if (grounded) AirDash.restore(); // земля возвращает рывки в воздухе
                hopNow(p);
            } else if (--flyLeft < -TempoFlight.LATE) { // опоры не оказалось — отскока нет
                queued = landed = false;
                chakraHop = false;
                surface = null;
                p.setDeltaMovement(carried);
            }
            return;
        }
        if (grounded && !crashed) cling = 0;
        if (cling > 0) {
            if (--cling == 0) {
                // Не оттолкнулся — падает; на большой скорости удар о стену ранит.
                double hit = slam;
                boolean hurts = crashed || hit >= Momentum.FROM;
                stop();
                if (hurts) ClientMovement.slam(p, hit);
            }
            return;
        }
        if (!grounded && touch != null && tempo && (dashing || !landed)) {
            open(p);
            if (window) {
                surface = touch;
                cling = AFTER_LATE;
                slam = touch.y == 0 ? Math.max(speed, speed()) : 0;
                return;
            }
        }
        // Только что сошёл с края: задел его боком — темп ещё жив.
        boolean slipped = landed && !grounded && offEdge < ClientMovement.coyote();
        if (combo > 0 && !slipped && !grounded && p.horizontalCollision && !p.minorHorizontalCollision && !ClientMovement.skimming()) {
            stop();
            return;
        }
        if (dashing) return;
        boolean dash = wantsDash();
        if (dash) window = jumpLatch = false;
        if (!grounded) {
            if (landed) {
                offEdge++;
                int coyote = ClientMovement.coyote();
                if (coyote > 0 && p.getDeltaMovement().y <= 0) {
                    if (offEdge == 1 && lapsed && !dash) {
                        tempo = true;
                        open(p);
                    } else if (offEdge > coyote && lapsed) {
                        window = tempo = lapsed = false;
                    }
                }
                if (offEdge > COYOTE) landed = late = false; // летит дальше: приземление будет новым
            }
            landing = p.getDeltaMovement().lengthSqr() > 0.01 && (p.getDeltaMovement().y < 0.15 || tempo) ? predict(p) : -1;
            if (landing > 0 && landing <= BEFORE && landingNormal.y > 0.5 && landingSpeed >= impact() && (moving() || dive)) gain(landingSpeed);
            boolean ground = landingNormal.y > 0.5;
            if (tempo && !dash && landing > 0 && landing <= (ground ? BEFORE : BEFORE_WALL)) {
                open(p);
                if (window) surface = ground ? null : landingNormal;
            }
            return;
        }
        landing = -1;
        if (!landed) {
            landed = true;
            groundTicks = offEdge = 0;
            surface = null;
            if (speed >= impact() && (moving() || dive)) gain(speed);
            if (combo == 0) return;
            if (!moving() && !dive) tempo = window = false; // остановился: темпа нет, но прыжки на месте ещё складываются
            late = !window;
            if (tempo && !dash) open(p);
        }
        if (combo == 0) return;
        offEdge = 0;
        groundTicks++;
        if (groundTicks > after() + (ClientMovement.edgeHeld() ? ClientMovement.coyote() : 0)) {
            lapsed |= tempo;
            window = tempo = false; // опоздал; разгон ещё можно подхватить рывком
        }
        if (groundTicks > (aimed ? GAP + AimJump.REST : GAP)) { // пауза после прыжка на цель разгон не сбивает
            stop();
            landed = true;
        }
    }

    /** Скорости при приземлении хватает для темпа, как бы её ни набрали. */
    private static void gain(double speed) {
        if (combo == 0) combo = 1;
        tempo = true;
        if (speed * IMPACT_TICKS > distance * grown && (distance <= 0 || speed > speed())) {
            double swift = ClientMovement.swift();
            ticks = IMPACT_TICKS;
            distance = Math.min(MAX_DISTANCE * swift, Math.min(MAX_SPEED * swift, speed) * IMPACT_TICKS);
            grown = 1;
        }
    }

    private static void open(LocalPlayer p) {
        if (window) return;
        if (spentOut(KEEP)) {
            tempo = false; // разгон иссяк
            return;
        }
        openNow(p);
    }

    private static void openNow(LocalPlayer p) {
        window = jumpLatch = true;
        p.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.35f, 1.5f);
    }

    private static boolean moving() {
        return ClientMovement.inputForward() != 0 || ClientMovement.inputStrafe() != 0;
    }

    /** Прогноз: через сколько тиков персонаж коснётся опоры (земли, воды, по которой можно идти, стены или потолка). */
    private static int predict(LocalPlayer p) {
        Vec3 pos = p.position(), v = p.getDeltaMovement();
        for (int i = 1; i <= LEAD; i++) {
            Vec3 next = pos.add(v);
            BlockHitResult hit = p.level().clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER,
                    p.isInWater() ? ClipContext.Fluid.NONE : ClipContext.Fluid.ANY, p));
            if (hit.getType() != HitResult.Type.MISS) {
                landingNormal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                landingPoint = hit.getLocation();
                landingSpeed = v.length();
                return i;
            }
            pos = next;
            v = new Vec3(v.x, (v.y - p.getGravity() * 0.6 * pace()) * Limbs.DRAG, v.z);
        }
        return -1;
    }
    /** Окно открыто и ЛКМ сейчас — отскок, а не удар. */
    static boolean ready() {
        return (window && (moving() || dive || cling > 0) || pass > 0) && focus == 0 && !queued && handsFree();
    }

    /** ЛКМ сейчас свободна: экран и колесо закрыты, печать руки не сложена, техника не действует. */
    static boolean handsFree() {
        return Minecraft.getInstance().screen == null && !SealWheel.active() && !ClientState.handFocusing
                && !ClientState.sustaining && !ClientState.faint && !Lotus.active();
    }

    /** Нажатие ЛКМ: враг под прицелом — удар с налёта, иначе в окне — отскок. Вызывается до ванильной обработки клавиш. */
    static void onClientTickPre(Minecraft mc) {
        if (mc.player == null) return;
        boolean jump = mc.options.keyJump.isDown(), jumpPressed = jump && !jumpWas;
        jumpWas = jump;
        LivingEntity enemy = prey == null ? null : TargetDash.prey(mc.player);
        if (enemy != null && !KunaiStance.guards(mc.player) && mc.options.keyAttack.consumeClick()) {
            while (mc.options.keyAttack.consumeClick()) { }
            swallow = mc.options.keyAttack.isDown();
            window = false;
            pass = cling = 0;
            TargetDash.strike(mc.player, enemy);
            return;
        }
        // Клавиша темпа — отскок без чакры; прыжок (новое нажатие) в окне — отскок на чакре ног. Чакры в ногах нет — тот же бесплатный.
        KeyMapping tempoKey = ClientSetup.TEMPO, attack = mc.options.keyAttack;
        boolean sameAsAttack = tempoKey.getKey().equals(attack.getKey());
        if (!ready()) {
            while (tempoKey.consumeClick()) { } // нажатия вне окна не копятся до него
            return;
        }
        boolean tempoPressed = tempoKey.consumeClick();
        while (tempoKey.consumeClick()) { }
        if (!tempoPressed && !jumpPressed) return;
        // Опора: уже под ногами, впереди по полёту или стена сбоку.
        boolean touching = window && (cling > 0 || landed);
        LocalPlayer p = mc.player;
        Vec3 to = null;
        int fly = TempoFlight.WALL_TIME;
        if (!touching && window) {
            int in = predict(p);
            if (in > 0) {
                to = TempoFlight.aim(landingPoint, landingNormal);
                fly = TempoFlight.time(in);
            }
        } else if (!touching) to = TempoFlight.wall(p, p.getDeltaMovement(), passNormal, passAt);
        chakraHop = !tempoPressed && ClientMovement.legs() >= Limbs.BOOST_MIN;
        if (tempoPressed && sameAsAttack) { // на ЛКМ: ванильный удар не бьёт
            while (attack.consumeClick()) { }
            swallow = attack.isDown();
        }
        if (!window) surface = passNormal; // окна у земли нет — отталкивается от стены, мимо которой летит
        // Сошёл с края — отскакивает сразу, без паузы над обрывом.
        int time = offEdge > 0 ? 1 : TempoFlight.TOUCHED;
        window = false;
        pass = 0;
        cling = 0;
        if (!touching && to == null) { // опоры впереди уже нет
            chakraHop = false;
            return;
        }
        sprinting = p.isSprinting() || ClientMovement.edgeHeld() && ClientMovement.inputForward() > 0;
        if (touching) hang(p, time);
        else flyTo(p, to, fly);
        p.playSound(SoundEvents.BREEZE_INHALE, 0.25f, 1.6f);
    }

    /** ЛКМ уже сделала своё дело: пока её не отпустят, она не бьёт и не копает. */
    static void swallow(boolean down) {
        swallow = down;
    }

    static boolean swallowing() {
        return swallow;
    }

    /** Не оттолкнётся от этой стены — будет больно: уже бьётся о неё или подлетает быстрее Momentum.FROM. */
    private static boolean threatens(LocalPlayer p) {
        if (cling > 0) return crashed || slam >= Momentum.FROM;
        return !landed && landing > 0 && Math.abs(landingNormal.y) < 0.5 && Math.max(p.getDeltaMovement().length(), speed()) >= Momentum.FROM;
    }

    private static final int CALM = HudStyle.CHAKRA, DANGER = HudStyle.RED;
    /** Цвет виньетки: красная, если без отскока ждёт урон; пока тает, цвет прежний. */
    private static int tint = CALM;

    /** Виньетка, пока можно нажать и пока персонаж висит; стрелка подходит к прицелу к моменту приземления. */
    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        boolean can = ready(), open = can && window, side = can && !window, hang = focus > 0 || queued;
        float part = delta.getGameTimeDeltaPartialTick(false);
        // Окно: виньетка вспыхивает сразу и сжимается к краю, пока время уходит. Концентрация: густеет до вылета.
        float ahead = landed || cling > 0 ? 0f : Math.max(0f, Math.min(BEFORE, landing < 0 ? BEFORE : landing - part));
        float left = open ? cling > 0 ? (cling - part) / AFTER_LATE : Math.max(0f, (ahead + after() - (landed ? groundTicks + part : 0f)) / (BEFORE + AFTER)) : 0f;
        float want = hang ? focus > 0 ? 0.6f + 0.4f * (1f - (focus - part) / FOCUS) : 0.6f : open ? 0.3f + 0.6f * left : 0f;
        shownVignette += (want - shownVignette) * (want > shownVignette ? 0.5f : 0.25f);
        if (hang) tint = CALM;
        else if (open) tint = threatens(mc.player) ? DANGER : CALM;
        int w = g.guiWidth(), h = g.guiHeight();
        Matrix4f m = g.pose().last().pose();
        if (shownVignette > 0.02f) {
            HudStyle.vignette(g, 0.10f + 0.20f * shownVignette, tint, 0.20f + 0.45f * shownVignette);
        }
        // Пролетает мимо стены: светится только край экрана с её стороны, пока ещё можно оттолкнуться.
        double yaw = Math.toRadians(mc.player.getYRot());
        boolean right = passNormal.x * Math.cos(yaw) + passNormal.z * Math.sin(yaw) > 0;
        shownSide += ((side ? 0.35f + 0.5f * (pass - part) / PASS_TICKS : 0f) - shownSide) * (side ? 0.5f : 0.3f);
        if (shownSide > 0.02f) {
            int band = (int) (w * (0.06f + 0.12f * shownSide)), edge = SpeedLines.argb(0.15f + 0.45f * shownSide, 0x58B4FF), clear = SpeedLines.argb(0f, 0x58B4FF);
            VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
            if (right) InfuseMarkers.quad(vc, m, w - band, 0, w, 0, w, h, w - band, h, clear, edge, edge, clear);
            else InfuseMarkers.quad(vc, m, 0, 0, band, 0, band, h, 0, h, edge, clear, clear, edge);
            g.flush();
        }
        if (volley != null && !hang) {
            volleyMark(g, w / 2f, h / 2f);
            return;
        }
        if (prey != null && !hang) {
            // Рывок к врагу доступен (и в темпе, и без него): вместо стрелок — красный значок удара, сходится к прицелу, когда враг рядом.
            shownLead = ARROW_WINDOW;
            strikeMark(g, m, w / 2f, h / 2f, 5f + Math.min(12f, 1.2f * mc.player.distanceTo(prey)), STRIKE_COLOR, 0.5f);
            return;
        }
        // Рывок приведёт к воткнутому кунаю: тот же значок, но бледно-серый, а если в кунае есть чакра — синий.
        var kunai = hang ? null : AimJump.kunai();
        if (kunai != null) {
            strikeMark(g, m, w / 2f, h / 2f, 5f + Math.min(12f, 1.2f * mc.player.distanceTo(kunai)), kunai.residue() > 0f ? KUNAI_CHAKRA : KUNAI_PLAIN, 0.4f);
            if (!open && !side) return;
        }
        // Стрелка: голубая неподвижная — скорости хватит на отскок, у земли подходит к прицелу; белая — можно жать.
        boolean lead = enough && !open && !hang && mc.screen == null && !SealWheel.active();
        float hop = (Util.getMillis() - hopAt) / 220f;
        float target = open || hang || side ? ARROW_WINDOW : lead ? landing > 0 && still(part, 1f) < STILL_GAP ? ARROW_CLOSING : ARROW_STILL : 0f;
        shownLead += (target - shownLead) * 0.35f;
        if (shownLead > 0.03f || hop < 1f) {
            float gap = hang ? 7f : open ? 9f + 24f * ahead / BEFORE : lead ? still(part, hop)
                    : 7f + 22f * Math.min(1f, hop);
            float a = hop < 1f && !open && !lead && !hang ? (1f - hop) * ARROW_WINDOW : shownLead;
            if (hop < 1f && !hang) HudStyle.ring(HudStyle.on(g), w / 2f, h / 2f, 26f + 46f * hop, HudStyle.WHITE, 0.3f * (1f - hop)); // отскочил: кольцо разлетается
            else if (open) HudStyle.ring(HudStyle.on(g), w / 2f, h / 2f, 2f * (gap + 13f), HudStyle.mix(HudStyle.rgb(tint), HudStyle.WHITE, 1f - ahead / BEFORE), 0.4f * a);
            arrows(g, m, mc.player, w / 2f, h / 2f, side ? 14f + 20f * (pass - part) / PASS_TICKS : gap, a, open || hang || side, side);
        }
    }

    /**
     * Стрелки вокруг прицела (вверх — вперёд по взгляду, вниз — назад): яркая — куда сейчас полетит отскок, с учётом
     * стены и зажатых клавиш. Пока можно жать, рядом тусклые — куда ещё можно отскочить, нажав W, A, S или D.
     */
    private static void arrows(GuiGraphics g, Matrix4f m, LocalPlayer p, float cx, float cy, float gap, float a, boolean can, boolean side) {
        Vec3 from = side ? passNormal : surface == null && !landed && landing > 0 && landingNormal.y < 0.5 ? landingNormal : surface(p);
        float forward = ClientMovement.inputForward(), strafe = ClientMovement.inputStrafe();
        float r = 10f + (gap - 7f) * 0.5f;
        double main = angle(p, forward, strafe, from);
        if (can) {
            double[] others = {angle(p, 1, 0, from), angle(p, 0, 1, from), angle(p, 0, -1, from), angle(p, -1, 0, from)};
            for (int i = 0; i < others.length; i++) {
                boolean same = apart(others[i], main) < 0.5;
                for (int k = 0; k < i; k++) same |= apart(others[i], others[k]) < 0.5;
                if (!same) arrow(g, m, cx, cy, r, others[i], 0.8f, a * ARROW_OTHER, back(others[i]) ? ARROW_BACK : 0xFFFFFF);
            }
        }
        arrow(g, m, cx, cy, r, main, 1f, a, back(main) ? ARROW_BACK : can ? 0xFFFFFF : 0x9FD8FF);
    }

    static final int STRIKE_COLOR = 0xE05050, KUNAI_PLAIN = 0xC8D0DA, KUNAI_CHAKRA = 0x6FBEFF;

    /** Значок цели рывка: четыре тонких клина по диагонали остриём к прицелу, полупрозрачные, без каймы и свечения. Враг — красные. */
    static void strikeMark(GuiGraphics g, Matrix4f m, float cx, float cy, float r, int color, float alpha) {
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        float wide = 1.5f, tall = 6f;
        int c = SpeedLines.argb(alpha, color), tip = SpeedLines.argb(alpha * 0.5f, color);
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            float sin = (float) Math.sin(a), cos = (float) Math.cos(a), mid = r + tall * 0.75f, out = r + tall;
            // Остриё к прицелу, самое широкое место у дальнего конца.
            InfuseMarkers.quad(vc, m, cx + r * sin, cy - r * cos, cx + mid * sin - wide * cos, cy - mid * cos - wide * sin,
                    cx + out * sin, cy - out * cos, cx + mid * sin + wide * cos, cy - mid * cos + wide * sin, tip, c, c, c);
        }
        g.flush();
    }

    /** Под прицелом в стойке с кунаем: бросок, а за ним и рывок к подсвеченному противнику — маленький кунай и два уголка следом. */
    static void volleyMark(GuiGraphics g, float cx, float cy) {
        HudStyle.Ink ink = HudStyle.on(g);
        float[] c = HudStyle.mix(HudStyle.rgb(STRIKE_COLOR), HudStyle.WHITE, 0.35f);
        ink.put(HudStyle.KUNAI, cx - 5f, cy + 15f, 10f, c, 0.6f);
        for (int i = 0; i < 2; i++) HudStyle.arrow(ink, cx + 4f + i * 5f, cy + 15f, 7f, 0f, c, 0.6f - 0.15f * i, false);
        g.flush();
    }

    /** Отскок назад, против взгляда: стрелка красная. */
    private static boolean back(double angle) {
        return Math.cos(angle) < -0.5;
    }

    private static final int ARROW_BACK = HudStyle.RED;

    /** Направление отскока на экране: 0 — вперёд (вверх), по часовой стрелке. */
    private static double angle(LocalPlayer p, float forward, float strafe, Vec3 from) {
        Vec3 d = ClientMovement.hopDir(p, forward, strafe, from);
        if (d.horizontalDistance() < 0.05) return 0;
        double yaw = Math.toRadians(p.getYRot());
        double ahead = -d.x * Math.sin(yaw) + d.z * Math.cos(yaw), right = -d.x * Math.cos(yaw) - d.z * Math.sin(yaw);
        return Math.atan2(right, ahead);
    }

    private static double apart(double a, double b) {
        double d = Math.abs(a - b) % (2 * Math.PI);
        return Math.min(d, 2 * Math.PI - d);
    }

    /** Одна стрелка остриём наружу. */
    private static void arrow(GuiGraphics g, Matrix4f m, float cx, float cy, float r, double angle, float size, float a, int color) {
        float d = r + 1.5f;
        HudStyle.arrow(HudStyle.on(g), cx + (float) Math.sin(angle) * d, cy - (float) Math.cos(angle) * d, 13f * size, (float) (angle - Math.PI / 2),
                HudStyle.rgb(color), a * 0.75f, false);
        g.flush();
    }

    /** Где стрелка до окна: после отскока отходит от прицела, стоит и у самой опоры идёт обратно. */
    private static float still(float part, float hop) {
        float gap = landing > 0 ? Math.min(STILL_GAP, 9f + 24f * Math.max(0f, landing - part) / BEFORE) : STILL_GAP;
        return 7f + (gap - 7f) * Math.min(1f, hop);
    }

    private Rhythm() {}
}