package net.chakrajutsu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.JumpPath;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.WallState;
import net.chakrajutsu.chakra.WallStep;
import net.chakrajutsu.network.MoveBoostPayload;
import net.chakrajutsu.network.MovementStatePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Движения на чакре ног — на стороне клиента (движение игрока в Minecraft считает клиент, сервер списывает чакру):
 * усиленный прыжок (только с зажатым шифтом; с направлением — под 45°), рывок в воздухе при отпускании R,
 * зацеп за стену в воздухе (Shift, смотришь на стену; пробел — рывок, отпустил Shift — падает), хождение по воде и по стенам,
 * ловкость в полёте (дольше зависание в верхней точке, медленнее падение). Ужас: ввод движения обнуляется.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ClientMovement {
    /** Идёт по воде или лаве; lava — под ступнями лава. */
    private static boolean lava;
    private static boolean water, wall, wasJump, sentAny;
    /** Сторона стены, на которой стоит игрок (Direction 2D), −1 — не на стене. */
    private static int wallSide = -1;
    private static int wallCooldown;
    /** Shift зажат ещё с прыжка — первые тики полёта не цепляется (нажатый в воздухе цепляет сразу). */
    private static int grabDelay;
    private static final int GRAB_AFTER_JUMP = 7, GRAB_AFTER_HOP = 3;
    /** Тише этой скорости (блоков в тик) полёт — прыжок на месте, а не пролёт мимо стены. */
    private static final double PASS_SPEED = 0.15;
    /** Сколько тиков подряд игрок шагом упирается в стену (на стену встают не от случайного касания). */
    private static int pushTicks;
    /** На Академии ступни соскальзывают со стены: сколько тиков уже на ней, с какой высоты начал; сколько ещё можно ударить кунаем. */
    private static int wallTicks, slipTicks;
    private static double wallStartY;
    private static boolean slipPress;
    private static final int SLIP_MARK = 12, SLIP_COOLDOWN = 10;
    /** Зацеп за стену в воздухе: сторона стены (Direction 2D), −1 — нет; сколько тиков висит. Тело вертикально. */
    private static int grabSide = -1, grabTicks;
    /** Без заряженной Обезьяны висит на Shift (стена, потолок) столько тиков (1,5 с, автор 26.12), потом соскальзывает. */
    static final int GRAB_SLIP = 30;
    /** Зацеп за уступ (верхний край стены, сверху можно встать): верх стены; взбирание — откуда, куда, сколько тиков. */
    private static boolean ledge;
    private static double ledgeTop;
    private static Vec3 climbFrom, climbTo;
    private static int climbTicks = -1;
    private static final int CLIMB_TIME = 8;
    /** Shift до того, как его сняли на зацепе (иначе ваниль присаживает персонажа в воздухе). */
    private static boolean inShift;
    /** После отрыва от земли был прыжок/рывок/отскок (тогда рывок в воздухе разрешён); «магнит к земле» на бегу. */
    private static boolean jumped, magnet;

    /**
     * Перекат: Shift зажат в последние ROLL_LEAD тиков (0,3 с) перед касанием земли — сервер гасит падение, а персонаж катится вперёд,
     * не теряя скорости (Momentum.roll). Выше над землёй Shift, как и раньше, цепляет за стену; пока перекат ждёт земли, зацепа нет.
     */
    static final int ROLL_LEAD = 6, ROLL_TIME = 9;
    /** Медленнее этого вбок (блоков в тик) — приземлился почти на месте: не кувырок, а присед. */
    static final double ROLL_STILL = 0.1;
    /** Перекат только если есть что гасить: падал дольше ROLL_FALL блоков или летел быстрее ROLL_SPEED (блоков в тик). */
    private static final double ROLL_FALL = 2.5, ROLL_SPEED = 0.42;
    private static boolean rollPending, shiftWas;
    private static int rollLeft;

    /**
     * Подкат: Shift, нажатый на бегу (спринт), — проскальзывает ногами вперёд, лёжа (поза SLIDING, хитбокс 0,6): проходит под блоком
     * на высоте одного. Скорость гаснет плавно; под низким потолком скользит, пока не выйдет, а дальше — ползком, как в ванили.
     */
    static final int SLIDE_TIME = 14;
    private static final double SLIDE_MIN = 0.2, SLIDE_BOOST = 1.25, SLIDE_MOST = 1.0, SLIDE_KEEP = 0.95, SLIDE_ROOF_KEEP = 0.98, SLIDE_END = 0.12;
    private static int slideLeft;
    /** Сколько тиков ещё прыжок считается прыжком из подката (SlideJump). */
    private static int slideJumpLeft;
    private static double slideSpeed;
    private static Vec3 slideDir = Vec3.ZERO;

    /**
     * Отскок от противника в воздухе: прыжок рядом с ним (ближе SPRING_REACH к телу) — толчок, как от стены, ещё один прыжок.
     * От одного и того же — раз за полёт; от другого — снова.
     */
    private static final double SPRING_REACH = 0.7, SPRING_UP = 0.72, SPRING_AHEAD = 0.35, SPRING_AWAY = 0.2;
    private static int springFrom = -1;

    /** Катится после приземления. */
    static boolean rolling() {
        return rollLeft > 0;
    }

    /** Последние столько тиков переката глаза уже поднимаются обратно, чтобы встать вместе с телом. */
    private static final int ROLL_EYE_UP = 3;

    /**
     * Перекат от первого лица (автор 26.12, для 0.9.1.8): камера опускается до высоты глаз подката (Mobility.SLIDE_EYE), чтобы было видно,
     * что кувыркнулся. Только камера (CameraRollEyeMixin, тем же ванильным сглаживанием, что у смены позы): хитбокс, скорость и длительность
     * переката прежние, камера не вращается. В подкате глаза и так внизу; оторвался от земли — глаза плавно поднимаются.
     */
    public static boolean rollEyesDown(net.minecraft.world.entity.Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e == mc.player && rollLeft > ROLL_EYE_UP && slideLeft == 0 && e.onGround() && mc.options.getCameraType().isFirstPerson();
    }

    /** Лежит в подкате. */
    static boolean sliding() {
        return slideLeft > 0;
    }
    /**
     * Ловкость помогает только движениям на чакре, без неё физика ванильная: этот полёт начат прыжком, рывком на чакре
     * или отскоком после них; разгон, который сейчас идёт, набран на чакре.
     */
    private static boolean chakraAir, chakraChain;

    /** Действует ли сейчас ловкость: полёт на чакре или бег с чакрой в ногах. */
    private static boolean agile(LocalPlayer p) {
        return chakraAir || chakraRunning(p);
    }
    private static final net.minecraft.resources.ResourceLocation STEP_ID = ChakraJutsuMod.id("chakra_step");
    /** Притягивание к стене (Shift в воздухе, стена дальше блока): точка зацепа (ступни), сторона, рывок на чакре или «тянется». */
    private static Vec3 reachTarget;
    private static int reachSide = -1, reachTicks;
    private static boolean reachFast;
    /** Дальность притягивания: без чакры, с минимумом чакры в ногах, с полными ногами. */
    private static final double REACH_PLAIN = 3, REACH_CHAKRA = 6, REACH_FULL = 8;

    /** Ввод движения игрока (до обнуления на стене/зацепе): вперёд, влево. */
    static float inputForward() {
        return inForward;
    }

    static float inputStrafe() {
        return inStrafe;
    }

    static int grabSide() {
        return grabSide;
    }

    /** Стоит на стене или потолке либо держится за край: для печатей свободна одна рука. */
    /** Висит на зацепе: печати одной рукой и вдвое дольше. Идёт по стене или потолку — обеими, как на земле (хозяин 25.12). */
    static boolean clings() {
        return grabSide >= 0;
    }

    /** Идёт по стене или потолку с зажатым Shift: присед, камера ближе к поверхности (хозяин 25.12). */
    static boolean wallCrouch() {
        return wallSide >= 0 && grabSide < 0 && inShift;
    }

    /** Доля взбирания на уступ 0…1, −1 — не взбирается. */
    static float climb() {
        return climbTicks < 0 ? -1f : Math.min(1f, climbTicks / (float) CLIMB_TIME);
    }
    /** Сколько тиков подряд зажат шифт (на воде ныряем не сразу — шифт+прыжок прыгает с воды). */
    private static int shiftTicks;
    /** Ввод движения, снятый до того, как его обнулили на стене (ваниль не должна двигать игрока по своему yaw). */
    private static float inForward, inStrafe;

    /** Доля скорости и дальности движений на чакре, которую даёт скрытая «Скорость» (Limbs.swift); с утяжелителями меньше. */
    static float swift() {
        var p = Minecraft.getInstance().player;
        return Limbs.swift(ClientState.speed) * (p == null ? 1f : net.chakrajutsu.item.LegWeights.pace(p));
    }

    /** Предел скорости полёта на чакре; новичка он не тормозит ниже обычного прыжка на бегу. */
    private static double cruiseMax() {
        return Math.max(CRUISE_LEAST, CRUISE_MAX * swift());
    }

    /** Для порогов темпа и удара по скорости: ниже этого скорость бывает и без чакры, от обычного прыжка. */
    static float threshold() {
        return Math.max(0.5f, swift());
    }

    /** Этот полёт или разгон набран на чакре. */
    static boolean onChakra() {
        return chakraAir || chakraChain;
    }

    /** Летит на чакре и держит горизонтальную скорость: воздух её не съедает. */
    static boolean cruising() {
        return cruise > 0;
    }

    /** Горизонтальная скорость полёта на чакре (0 — летит как обычно), её предел; сколько прошёл по горизонтали за прошлый тик. */
    private static double cruise, strode;
    /** Ниже этой скорости прыжок на чакре вперёд не падает даже у новичка (Limbs.JUMP_AIR); 0 — границы нет (рывок, прыжок на месте). */
    private static double cruiseLeast;
    private static final double CRUISE_MAX = 2.0, CRUISE_LEAST = Limbs.JUMP_TAKEOFF;
    /** Такую скорость в воздухе держит и обычный прыжок на бегу. */
    private static final double PLAIN_AIR = 0.3;

    /** Во сколько раз полёт ускорился за тик: у неопытного сам не разгоняется (Access.airGrow). */
    private static double grow() {
        return Rhythm.grow(net.chakrajutsu.chakra.Access.airGrow(ClientState.speed));
    }

    /**
     * Полёт на чакре с зажатыми клавишами у опытного не тормозит: от взлёта до земли скорость понемногу растёт до следующей ступени
     * разгона (Rhythm.grow), с неё и начнётся следующий прыжок. Новичок теряет её весь прыжок (но не ниже cruiseLeast), около метки Генина — только в падении,
     * к метке Чунина — уже нет (Access.airKeep). Отпустил клавиши, тянешь назад, задел стену — обычный полёт.
     */
    private static void tickCruise(LocalPlayer p, boolean aimed) {
        if (aimed || AimJump.active() || TargetDash.active() || held() || p.onGround() || water || p.isInWater() || p.isInLava() || p.isFallFlying()
                || p.onClimbable() || p.horizontalCollision || magnet || Rhythm.holding() || Rhythm.clinging()) {
            cruise = 0;
            return;
        }
        if (dashLeft > 0 || cruise <= 0) return;
        Vec3 v = p.getDeltaMovement();
        double h = v.horizontalDistance();
        Vec3 want = want(p);
        if (h < 1.0E-3 || want.lengthSqr() < 1.0E-4 || want.normalize().dot(v) / h < -0.3) {
            cruise = 0;
            return;
        }
        double keep = net.chakrajutsu.chakra.Access.airKeep(ClientState.speed, v.y > 0);
        cruise = Limbs.airCruise(cruise * grow(), keep, cruiseLeast, cruiseMax(), PLAIN_AIR);
        Rhythm.lose(keep);
        if (cruise <= 0) return; // растерял всё: дальше обычный полёт
        p.setDeltaMovement(v.x * cruise / h, v.y, v.z * cruise / h);
    }

    /** Куда ведут зажатые клавиши движения (по горизонтали, не единичной длины). */
    private static Vec3 want(LocalPlayer p) {
        double yaw = Math.toRadians(p.getYRot());
        return new Vec3(inStrafe * Math.cos(yaw) - inForward * Math.sin(yaw), 0, inForward * Math.cos(yaw) + inStrafe * Math.sin(yaw));
    }

    static boolean onWater() {
        return water;
    }

    static boolean onLava() {
        return water && lava;
    }

    static int wallSide() {
        return wallSide;
    }

    /** Бежит по стене: Ctrl зажат и есть ввод движения (ванильный спринт на стене сбрасывается). */
    static boolean wallRunning() {
        return wallSide >= 0 && Minecraft.getInstance().options.keySprint.isDown() && (inForward != 0 || inStrafe != 0)
                && !Minecraft.getInstance().player.input.shiftKeyDown;
    }
    private static int sentFlags = -1;
    /** Потрачено локально, пока сервер не прислал новое значение (чтобы не потратить дважды). */
    private static float spent;
    private static float lastSyncedLegs = -1f;
    /** Когда последний раз списали чакру ног на клиенте; через столько тиков без подтверждения сервера списанное забывается. */
    private static long spentAt;
    private static final int SPENT_TRUST = 40;

    /** Списать на клиенте: столько же, сколько возьмёт сервер (Тигр без Лошади дороже — StanceEffects.tigerCost). */
    private static void spend(float used) {
        spent += used * (net.chakrajutsu.chakra.Stance.tigerAlone(net.chakrajutsu.chakra.Stance.seals(ClientState.stance)) ? net.chakrajutsu.jutsu.StanceEffects.TIGER_COST : 1f);
        var mc = Minecraft.getInstance();
        if (mc.level != null) spentAt = mc.level.getGameTime();
    }
    private static long lastHintTick;

    /** Стены, потолок, вода, рыхлый снег: держит ТОЛЬКО заряженная Змея (хозяин 23.12), не Тигр и не Лошадь; платит она. Старые клавиши — ноги. */
    static float surfaceLegs() {
        if (ClientState.legacyKeys) return legs();
        return StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.SNAKE) ? Limbs.WALL_MIN + 0.01f : 0f;
    }

    static float legs() {
        // Пришло новое значение ног: списанное сервером — то, на сколько оно упало. Раньше любое изменение (утечка, влив) обнуляло
        // ожидаемый расход, и пустой Тигр на клиенте снова казался полным — отсюда сильный рывок без чакры (хозяин 25.12). Не подтверждённое
        // сервером за SPENT_TRUST тиков забывается (сервер отказал или пакет потерялся).
        if (ClientState.legs != lastSyncedLegs) {
            if (lastSyncedLegs >= 0f) spent = Math.max(0f, spent - Math.max(0f, lastSyncedLegs - ClientState.legs));
            lastSyncedLegs = ClientState.legs;
        }
        var mc = Minecraft.getInstance();
        if (spent > 0f && mc.level != null && mc.level.getGameTime() - spentAt > SPENT_TRUST) spent = 0f;
        return Math.max(0f, ClientState.legs - spent);
    }

    /** Сколько чакры ног возьмёт следующее движение: порция, а не всё, что есть (Limbs.legPart). */
    static float part() {
        // От Санина к Богу верх ползунка растёт до всего заряда; у Бога верхний щелчок — всё разом.
        return net.chakrajutsu.chakra.Access.take(legs(), ClientState.control, Portion.set(), Portion.share());
    }

    /** Хватает ли контроля стоять на стене и потолке (Access.walksWalls); старые клавиши — как раньше (там соскальзывание по wallHold). */
    static boolean wallControl() {
        return ClientState.legacyKeys || net.chakrajutsu.chakra.Access.walksWalls(ClientState.control, ClientState.concentration);
    }

    /** Хотел встать на стену, а контроля не хватает: та же подсказка без цифр, что у воды. */
    private static void hintWall(LocalPlayer p) {
        if (p.tickCount - lastHintTick < 60) return;
        lastHintTick = p.tickCount;
        p.displayClientMessage(Component.translatable("msg.chakrajutsu.need_concentration"), true);
    }

    /** Ступни держат на воде: с печатью концентрации или от метки Генина в контроле. */
    private static boolean canSurf() {
        return net.chakrajutsu.chakra.Access.walksSurfaces(ClientState.control, ClientState.concentration);
    }

    /** Контроль слаб: на воде и стене чакра уходит из ног заметно быстрее (Access.surfaceDrain). */
    private static boolean leaksFast() {
        float share = ClientState.bodyMax > 0 ? ClientState.body / ClientState.bodyMax : 1f;
        return net.chakrajutsu.chakra.Access.surfaceDrain(Limbs.conditioned(ClientState.control, share), ClientState.concentration) > 2f;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof LocalPlayer p) || p != Minecraft.getInstance().player) return;
        // NaN в скорости или месте (ход по стене в тесных углах) вешал игру: кадр не строится. Откатываемся на прошлый тик.
        if (!Double.isFinite(p.getX() + p.getY() + p.getZ()) || !Double.isFinite(p.getDeltaMovement().lengthSqr())) {
            org.slf4j.LoggerFactory.getLogger(net.chakrajutsu.ChakraJutsuMod.MODID).warn("Player motion got NaN (wall side {}): reset", wallSide);
            p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            if (Double.isFinite(p.xo + p.yo + p.zo)) p.setPos(p.xo, p.yo, p.zo);
        }
        if (p.isSpectator() || p.getAbilities().flying || p.isPassenger()) {
            AirDash.restore();
            water = wall = false;
            grabSide = -1;
            reachTarget = null;
            AimJump.stop();
            TargetDash.reset();
            MoveAnim.stop();
            AimJump.preview(p, false, AimJump.Kind.JUMP, 0f, 0, 0);
            Rhythm.reset();
            Momentum.stop();
            dry = 0;
            if (wallSide >= 0) detach(p, p.getDeltaMovement());
            sendState();
            return;
        }
        if (ClientState.faint) {
            // Обморок: руки и ноги не держат — падает с воды, стены и зацепа.
            water = wall = false;
            reachTarget = null;
            if (grabSide >= 0) endGrab(p, p.getDeltaMovement());
            if (wallSide >= 0) detach(p, p.getDeltaMovement());
            dashLeft = 0;
            glide = false;
            AimJump.stop();
            TargetDash.reset();
            MoveAnim.stop();
            AimJump.preview(p, false, AimJump.Kind.JUMP, 0f, 0, 0);
            Rhythm.reset();
            Momentum.stop();
            dry = 0;
            sendState();
            return;
        }
        boolean jump = p.input.jumping;
        strode = Math.hypot(p.getX() - p.xo, p.getZ() - p.zo);
        if (airDashDelay > 0) airDashDelay--;
        if (kickDelay > 0) kickDelay--;
        boolean shiftPress = inShift && !shiftWas;
        shiftWas = inShift;
        tickRoll(p);
        tickSlide(p, shiftPress);
        // Нырок — Shift, зажатый на самой воде: в полёте им цепляются, а с подсвеченной целью и пока копят чакру — готовят прыжок.
        if (!p.input.shiftKeyDown) shiftTicks = 0;
        else if (shiftTicks > 6 || p.isInWater() || water && !AimJump.lit() && !ClientEvents.charging()) shiftTicks++;
        if (ClientState.horror) AimJump.stop();
        // Летит на цель или к противнику: путь уже рассчитан, зацеп по Shift, вода и ловкость в него не вмешиваются.
        boolean aimed = AimJump.active(), chasing = TargetDash.active();
        aimed |= chasing;
        if (!aimed) {
            tickWater(p);
            tickSlipMark(p);
        tickWall(p, jump);
        }
        // До того как земля всё сбросит: летел на чакре, с какой скоростью шёл темп.
        boolean flew = chakraAir || chakraChain;
        double pace = Rhythm.tempo() ? Rhythm.speed() : 0;
        tickRun(p);
        tickDash(p);
        // До ритма: приземлился на цель — окно отскока открывается в тот же тик, раньше зажатого прыжка.
        if (chasing) TargetDash.tick(p);
        else if (aimed) AimJump.tick(p);
        boolean grip = gripEdge(p);
        Vec3 touch = aimed || skim || slid ? null : touched(p);
        Rhythm.tick(p, p.onGround() || water || grip, held(), dashLeft > 0 || AimJump.active() || TargetDash.active(),
                planned.length(), touch);
        boolean on = p.onGround() || water;
        // Тяжёлое приземление на чакре; обычные прыжки и падение без чакры — как в ванили.
        if (p.onGround() && !water && !p.isInWater() && rollLeft < ROLL_TIME && (flew || diving || legs() >= Limbs.BOOST_MIN)) LandingFx.land(p, (float) -planned.y);
        if (dashLeft > 0) Momentum.flying();
        else if (aimed || AimJump.active() || TargetDash.active() || held() || Rhythm.focusing() || Rhythm.clinging() || Rhythm.queued()
                || !water && (p.isInWater() || p.isInLava()) || p.isFallFlying() || p.onClimbable() || ClientState.horror) Momentum.busy(on);
        else if (slideLeft <= 0) Momentum.tick(p, planned, pace, flew && !diving && !AimJump.resting() && StanceMove.horse(), on, legs()); // инерция — часть темпа: с Лошадью
        tickDry(p, on);
        if (on) diving = false;
        MoveAnim.tick(p, p.onGround() || water, wallSide >= 0 || grabSide >= 0 || p.isInWater() && !water || p.isFallFlying() || Lotus.active(),
                planned.length(), -planned.y, p.input.getMoveVector().lengthSquared() > 0.01f, TargetDash.striking());
        tickCruise(p, aimed);
        if (!aimed && !TargetDash.active()) {
            agilityAir(p);
            fallFaster(p);
        }
        if (Rhythm.focusing() || Rhythm.clinging()) floats(p); // у стены, потолка, противника — вот-вот оттолкнётся
        else {
            drift = null;
            if (Rhythm.queued()) {
                p.setDeltaMovement(Rhythm.steer(p));
                p.resetFallDistance();
                stepAhead(p);
            } else if (!aimed && !AimJump.active() && !TargetDash.active()) clearPath(p);
        }
        // Ctrl + прыжок на лету: на земле это рывок, а здесь — только к кунаю под прицелом. Прыжок рядом с противником — отскок от него.
        if (jump && !wasJump && !p.input.shiftKeyDown && Minecraft.getInstance().options.keySprint.isDown()) airToKunai(p);
        else if (jump && !wasJump && !Rhythm.ready() && !spring(p)) wallKick(p);
        wallTouch(p);
        grabHint = hints(p) ? grabSideHint(p) : -1;
        previewAim(p);
        planned = p.getDeltaMovement();
        wasJump = jump;
        sendState();
    }

    /** Держится за стену, идёт по ней или притягивается к ней. */
    static boolean held() {
        return wallSide >= 0 || grabSide >= 0 || reachTarget != null;
    }

    /** В воздухе на чакре: прыжок, рывок, отскоки после них, мерцание вверх. Ванильный прыжок и падение — нет. */
    static boolean chakraFlight(LocalPlayer p) {
        return chakraAir && !p.onGround() && !water && !held() && !p.isInWater() && !p.isFallFlying();
    }

    /** Мерцание переносит мгновенно: начатый рывок или полёт на цель обрывается. */
    static void flickered(boolean up) {
        // Вверх — полёт на чакре: ловкость в нём действует, как после прыжка на чакре.
        if (up) chakraAir = true;
        dashLeft = 0;
        glide = diving = false;
        dry = 0;
        Momentum.stop();
        AimJump.stop();
        TargetDash.stop();
    }

    /** Стена или потолок, в которые влетел на скорости (нормаль наружу), или null. */
    private static Vec3 touched(LocalPlayer p) {
        if (p.onGround() || water || planned.length() < TOUCH_SPEED) return null;
        if (p.verticalCollision && !p.verticalCollisionBelow && planned.y > 0.2) return new Vec3(0, -1, 0);
        return p.horizontalCollision ? wallHit(p, planned) : null;
    }

    /** Стена, в которую упёрся, двигаясь со скоростью v (нормаль наружу), или null. */
    static Vec3 wallHit(LocalPlayer p, Vec3 v) {
        Direction best = null;
        double most = 0.1;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            double into = v.x * d.getStepX() + v.z * d.getStepZ();
            if (into > most && !p.level().noCollision(p, p.getBoundingBox().move(d.getStepX() * 0.06, 0, d.getStepZ() * 0.06))) {
                best = d;
                most = into;
            }
        }
        return best == null ? null : new Vec3(-best.getStepX(), 0, -best.getStepZ());
    }

    private static final double TOUCH_SPEED = 0.4;

    /** Высокая стена вплотную, в которую смотрит персонаж (нормаль наружу), или null. Через низкую он перелетает сам. */
    static Vec3 against(LocalPlayer p) {
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        Direction best = null;
        double most = 0.35;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            double into = look.x * d.getStepX() + look.z * d.getStepZ();
            if (into <= most) continue;
            var box = p.getBoundingBox().deflate(0.01).move(d.getStepX() * AGAINST, 0.1, d.getStepZ() * AGAINST);
            if (p.level().noCollision(p, box) || p.level().noCollision(p, box.move(0, net.chakrajutsu.chakra.Ledge.LIFT_HEIGHT - 0.1, 0))) continue;
            best = d;
            most = into;
        }
        return best == null ? null : new Vec3(-best.getStepX(), 0, -best.getStepZ());
    }

    private static final double AGAINST = 0.6;

    /** Стена сбоку не дальше блока, вдоль которой персонаж пролетает (нормаль наружу), или null. Впереди и позади не считаются. */
    static Vec3 passing(LocalPlayer p) {
        Vec3 v = new Vec3(planned.x, 0, planned.z);
        if (v.length() < TOUCH_SPEED || AimJump.active() || TargetDash.active()) return null;
        v = v.normalize();
        var body = p.getBoundingBox().deflate(0.01);
        body = body.setMinY(body.minY + 0.7); // ступеньки и кочки под ногами — не стена
        Direction best = null;
        double nearest = 2;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (Math.abs(v.x * d.getStepX() + v.z * d.getStepZ()) > 0.6) continue;
            for (double far = 0.25; far <= 1.0 && far < nearest; far += 0.25) {
                if (p.level().noCollision(p, body.move(d.getStepX() * far, 0, d.getStepZ() * far))) continue;
                best = d;
                nearest = far;
            }
        }
        return best == null ? null : new Vec3(-best.getStepX(), 0, -best.getStepZ());
    }

    /** Разгон ускоряет и падение: гравитация в полёте растёт во столько же раз. */
    private static void fallFaster(LocalPlayer p) {
        double more = Rhythm.pace() - 1;
        if (more <= 0 || dashLeft > 0 || p.onGround() || water || wallSide >= 0 || grabSide >= 0 || reachTarget != null || p.isInWater()
                || p.isInLava() || p.isFallFlying() || p.onClimbable() || p.isNoGravity()) return;
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(v.x, Math.max(-3.9, v.y - p.getGravity() * more * Limbs.DRAG * (glide ? 0.55 : 1)), v.z);
    }

    /** Скорость, с которой упадёт с такой высоты, хватит для темпа? Считает полёт до земли с разгоном и ловкостью. */
    static boolean fallsFast(LocalPlayer p, double enough) {
        Vec3 pos = p.position(), v = p.getDeltaMovement();
        double g = p.getGravity(), a = agile(p) ? ClientState.agility : 0;
        for (int i = 0; i < 100; i++) {
            Vec3 next = pos.add(v);
            if (p.level().clip(new net.minecraft.world.level.ClipContext(pos, next, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.ANY, p)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
                return v.length() >= enough;
            }
            pos = next;
            double relief = magnet || glide ? 0 : Math.abs(v.y) < 0.15 ? 0.5 * a : v.y < 0 ? 0.2 * a : 0;
            double air = cruise > 0 ? net.chakrajutsu.chakra.Access.airKeep(ClientState.speed, v.y > 0) : 0.91;
            v = new Vec3(v.x * air, Math.max(-3.9, (v.y - g * (Rhythm.pace() - relief)) * Limbs.DRAG), v.z * air);
        }
        return false;
    }

    /** Подсказка без цифр: без печати концентрации ступни ещё не держат — или держат, но чакра быстро утекает. */
    private static void hintConcentration(LocalPlayer p) {
        if (canSurf() && !leaksFast() || p.tickCount - lastHintTick < 60) return;
        lastHintTick = p.tickCount;
        p.displayClientMessage(Component.translatable(canSurf() ? "msg.chakrajutsu.chakra_slips" : "msg.chakrajutsu.need_concentration"), true);
    }

    /** Жидкость, по которой ходят на чакре: вода и лава. */
    private static boolean liquid(FluidState f) {
        return f.is(FluidTags.WATER) || f.is(FluidTags.LAVA);
    }

    /** Под ступнями, стоящими на высоте y, лава. */
    private static boolean lavaAt(LocalPlayer p, double y) {
        return p.level().getFluidState(BlockPos.containing(p.getX(), y - 0.05, p.getZ())).is(FluidTags.LAVA);
    }

    /** Рыхлый снег держит ступни на тех же условиях, что и вода (PowderSnowMixin); шифт — провалиться. */
    private static void tickSnow(LocalPlayer p) {
        boolean enough = surfaceLegs() >= Limbs.WATER_MIN;
        WallState.clientOnSnow = enough && canSurf();
        if (!enough) return;
        BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.05, p.getZ());
        if (!p.level().getBlockState(under).is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)) return;
        hintConcentration(p);
        if (WallState.clientOnSnow && p.onGround()) chakraFeet(p, 0.15);
    }

    /**
     * Хождение по воде и лаве: в ногах не меньше WATER_MIN; шифт — нырнуть. Под водой с зажатой R — всплываешь. Лава держит
     * так же, но поджигает, а чакра уходит быстрее (Mobility).
     */
    private static void tickWater(LocalPlayer p) {
        tickSnow(p);
        if (wallSide >= 0 || grabSide >= 0 || reachTarget != null) {
            water = false; // держится за стену: ступни не на воде
            return;
        }
        float legs = surfaceLegs();
        boolean enough = legs >= Limbs.WATER_MIN;
        // Шифт — нырнуть, но не в первые тики: шифт+прыжок — усиленный прыжок с воды.
        boolean dive = shiftTicks > 6 && !p.input.jumping;
        boolean able = enough && canSurf() && !dive;
        BlockPos feet = BlockPos.containing(p.getX(), p.getY() + 0.05, p.getZ());
        double surface = Double.NaN;
        boolean deep = false;
        FluidState f = p.level().getFluidState(feet);
        if (liquid(f)) {
            BlockPos top = feet;
            // Поверхность — верх самого верхнего блока воды над ногами (до 2 блоков).
            for (int i = 0; i < 2 && liquid(p.level().getFluidState(top.above())); i++) {
                top = top.above();
                deep = true;
            }
            if (liquid(p.level().getFluidState(top.above()))) {
                deep = true;
                surface = Double.NaN; // слишком глубоко — только всплывать
            } else {
                surface = top.getY() + p.level().getFluidState(top).getHeight(p.level(), top);
            }
        } else {
            BlockPos below = feet.below();
            FluidState fb = p.level().getFluidState(below);
            if (liquid(fb) && p.level().getBlockState(feet).getCollisionShape(p.level(), feet).isEmpty()) {
                surface = below.getY() + fb.getHeight(p.level(), below);
            }
        }

        Vec3 fell = able && !water ? fellInto(p) : null;
        if (fell != null) {
            // Быстрое падение: за тик пролетел поверхность насквозь — встаёт там, где её пересёк.
            p.setPos(fell);
            surface = fell.y;
            deep = false;
        }
        boolean nearWater = deep || !Double.isNaN(surface);
        if (nearWater && enough && !canSurf()) hintConcentration(p);

        // Под водой: зажатая R (копишь чакру в ногах) выталкивает к поверхности.
        if (deep && able && ClientEvents.charging()) {
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, Math.max(v.y, 0.25), v.z);
        }
        if (Double.isNaN(surface) || !able) {
            if (water) sink(p);
            water = false;
            return;
        }
        double gap = p.getY() - surface;
        double vy = p.getDeltaMovement().y;
        // На уровне воды телу мешает блок: стоит на берегу у самой кромки, на затопленной ступеньке или под низким сводом.
        if (gap > -1.2 && gap < 0.15 && !p.level().noCollision(p, p.getBoundingBox().move(0, -gap, 0).deflate(0.001))) {
            water = false;
            return;
        }
        if (!water && gap < RISE_FROM && gap > -1.2) {
            // Поднимается на поверхность плавно. Плывёт под самой водой — не мешает.
            Vec3 v = p.getDeltaMovement();
            if (!p.isSwimming()) p.setDeltaMovement(v.x, Math.max(v.y, 0.3), v.z);
            return;
        }
        // Стоим, опускаемся на воду или поднялись из-под неё к поверхности.
        boolean snap = gap > -1.2 && gap < 0.15 && (water || vy <= 0.05 || gap < 0);
        if (snap && vy <= 0.3) {
            Vec3 v = p.getDeltaMovement();
            p.setPos(p.getX(), surface, p.getZ());
            p.setDeltaMovement(v.x, 0, v.z);
            p.setOnGround(true);
            p.resetFallDistance();
            p.setSwimming(false);
            lava = lavaAt(p, surface);
            if (!water) {
                hintConcentration(p);
                splash(p, 10);
                p.playSound(lava ? SoundEvents.LAVA_POP : SoundEvents.PLAYER_SPLASH, 0.35f, lava ? 0.8f : 1.6f);
            }
            water = true;
            chakraFeet(p, 0.15);
            if (p.tickCount % 5 == 0 && p.getDeltaMovement().horizontalDistanceSqr() > 0.003) splash(p, 3);
            if (p.tickCount % 14 == 0 && p.getDeltaMovement().horizontalDistanceSqr() > 0.003) {
                p.playSound(lava ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.GENERIC_SPLASH, 0.15f, 1.8f);
            }
        } else if (gap >= 0.15 || vy > 0.3) {
            water = false; // прыгнул с воды
        }
    }

    /** Ниже этого под поверхностью персонаж всплывает, а не переносится на неё. */
    private static final double RISE_FROM = -0.35;

    /** Где за этот тик пересёк сверху поверхность воды, или null. */
    private static Vec3 fellInto(LocalPlayer p) {
        Vec3 from = new Vec3(p.xo, p.yo, p.zo), to = p.position();
        if (from.y - to.y < 0.3) return null;
        var hit = p.level().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.ANY, p));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        BlockPos at = hit.getBlockPos();
        FluidState f = p.level().getFluidState(at);
        if (!liquid(f)) return null;
        double top = at.getY() + f.getHeight(p.level(), at);
        if (from.y < top || Math.abs(hit.getLocation().y - top) > 0.05) return null;
        Vec3 feet = new Vec3(hit.getLocation().x, top, hit.getLocation().z);
        return p.level().noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(feet).deflate(0.001)) ? feet : null;
    }

    private static void sink(LocalPlayer p) {
        splash(p, 6);
        p.playSound(lava ? SoundEvents.LAVA_POP : SoundEvents.PLAYER_SPLASH, 0.3f, 0.8f);
    }

    /**
     * Хождение по стене: упрись в стену (иди в неё) — персонаж встаёт на стену ногами, горизонтально
     * (поворот модели и камеры — BodyPose). На стене W/S/A/D двигают по стене относительно взгляда,
     * шифт — висеть, прыжок — оттолкнуться от стены. Кончилась чакра — падаешь; дошёл до края грани —
     * идёшь дальше по соседней: стена → верх блока → противоположная стена, стена → низ блока, за угол (turnEdge).
     */
    private static void tickWall(LocalPlayer p, boolean jump) {
        float legs = part();
        if (wallCooldown > 0) wallCooldown--;
        grabDelay = inShift ? Math.max(0, grabDelay - 1) : 0;
        boolean air = !p.onGround() && !water && !p.isInWater();
        if (!inShift || !air) airPress = 0;
        else if (!airShift) airPress = AIR_PRESS;
        airShift = inShift;
        if (wallSide < 0 && tickCrest(p, jump, legs)) return;
        if (wallSide < 0) {
            wall = false;
            // На стену встают только шагом: подбежал спринтом — просто упёрся. На стене бежать можно.
            boolean into = grabSide < 0 && p.horizontalCollision && p.input.forwardImpulse > 0 && !p.isInWater() && wallCooldown == 0 && !p.isSprinting()
                    && !Minecraft.getInstance().options.keySprint.isDown();
            pushTicks = into ? pushTicks + 1 : 0;
            if (into && pushTicks >= 4 && surfaceLegs() >= Limbs.WALL_MIN && tallWallAt(p, p.getDirection()) && roomOnWall(p, p.getDirection())) {
                // Встаёт, только если хватает контроля (до Генина — с печатью концентрации), автор 27.12.
                if (wallControl()) {
                    attach(p, p.getDirection().get2DDataValue());
                    p.playSound(SoundEvents.STONE_STEP, 0.4f, 1.2f);
                } else hintWall(p);
            }
            // Зацеп в воздухе (отдельно от хождения по стене): летишь возле стены с зажатым Shift — нажатым сейчас или заранее.
            if (grabSide >= 0) {
                tickGrab(p);
            } else if (reachTarget != null) {
                tickReach(p);
            } else if (!p.onGround() && inShift && !water && wallCooldown == 0 && grabDelay == 0 && !p.isInWater() && !rollPending) {
                // Смотришь вверх — сперва за низ блока над головой, иначе — за стену.
                boolean up = p.getXRot() < -35f, fresh = airPress > 0 && legs >= Limbs.WALL_MIN;
                // Копит чакру: дальний рывок к блоку ждёт, пока отпустит R (onChargeRelease), вплотную хватается сразу.
                boolean charging = ClientEvents.charging();
                if (!(fresh && !charging && startDashTo(p, reachRange())) && !(up && startHang(p)) && !startGrab(p)
                        && !(charging ? aimsAtBlock(p) : startReach(p))) startPassing(p);
                if (fresh && !charging && grabSide < 0 && reachTarget == null && p.getDeltaMovement().y <= FALLING) startStand(p, reachRange());
                if (airPress > 0 && !charging) airPress--;
            }
            if (wallSide < 0) return;
        }

        boolean ceiling = wallSide == WallState.CEILING;
        Direction side = WallState.into(wallSide);
        Vec3 out = WallState.out(wallSide);
        if (surfaceLegs() < Limbs.WALL_MIN || water) {
            detach(p, p.getDeltaMovement().add(out.scale(0.15)));
            return;
        }
        if (!wallControl()) { // отпустил печать концентрации, а контроля без неё не хватает — ступни соскальзывают
            slip(p, out);
            return;
        }
        if (net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys() && !net.chakrajutsu.chakra.Access.wallSteady(ClientState.control)
                && ++wallTicks > net.chakrajutsu.chakra.Access.wallHold(ClientState.control, ClientState.concentration)) {
            slip(p, out);
            return;
        }
        if (wallDash > 0) {
            dashUp(p, side, out);
            return;
        }
        if (jump && !wasJump && !ceiling && legs >= Limbs.BOOST_MIN && Minecraft.getInstance().options.keySprint.isDown() && inForward > 0
                && !p.input.shiftKeyDown && p.getLookAngle().y > WALL_DASH_LOOK) {
            // Бежит вверх по стене: рывок дальше вверх, не отрываясь от неё.
            float eff = Limbs.dashLegs(legs, p.getArmorValue());
            wallDash = Limbs.dashTicks(eff);
            wallDashSpeed = dashDistance(eff) / wallDash;
            boost(p, MoveBoostPayload.WALL_JUMP, legs);
            dashUp(p, side, out);
            return;
        }
        if (jump && !wasJump) {
            // Отскок от стены — по взгляду, с энергией рывка; взгляд в стену отражается наружу. К противнику или кунаю под прицелом — к ним,
            // с зажатым Ctrl — на уступ под прицелом, как с земли (призрачный прицел показывает куда, wallAim).
            if (legs >= Limbs.BOOST_MIN) {
                Vec3 dir = WallState.kickDir(wallSide, p.getLookAngle());
                boolean aim = Minecraft.getInstance().options.keySprint.isDown() && !p.input.shiftKeyDown;
                // Взгляд в мире, куда смотрел прицел на стене: detach возвращает камере пол, и взгляд игрока становится другим (BodyPose.settle).
                float yaw = p.getYRot(), pitch = p.getXRot();
                detach(p, Vec3.ZERO);
                boost(p, MoveBoostPayload.WALL_JUMP, kickOff(p, dir, legs, aim, yaw, pitch));
            } else {
                detach(p, out.scale(0.3));
                if (!ceiling && headroom(p, 1) > 0.5) p.setDeltaMovement(out.scale(0.3).add(0, 0.2, 0));
            }
            wallCooldown = 10;
            return;
        }

        float f = inForward, s = inStrafe;
        // Shift на стене (хозяин 23.12, 0.9.0.3): ходить можно, но на другую грань не переходит — как ванильный Shift у края.
        boolean keep = p.input.shiftKeyDown;
        Vec3 move = BodyPose.wallMove(p, wallSide, f, s);
        move = WallStep.upToEdge(p, wallSide, move.scale(WallState.pace(p, Minecraft.getInstance().options.keySprint.isDown())));

        if (ceiling) {
            move = WallStep.keepOn(p, move); // у края кроны или карниза — упирается, а не сходит в пустоту
            if (!ceilingAt(p)) {
                if (!keep && turnEdge(p, wallSide, way(p, move))) return;
                if (keep || !WallStep.gap(p, wallSide)) {
                    // Потолок кончился, а перейти некуда: стоит у края (уходят только по пробелу, хозяин 23.12).
                    if (standAtEdge(p, new Vec3(0, 0.02, 0), move)) return;
                    p.resetFallDistance();
                    wall = true;
                    return;
                }
            }
            if (!keep && p.horizontalCollision && move.lengthSqr() > 1.0E-4) {
                // Упёрся в стену, идя по потолку, — переходит на неё и спускается.
                Direction d = Direction.getNearest(move.x, 0, move.z);
                int next = d.get2DDataValue();
                Vec3 to = WallState.transition(p, p.position(), WallState.CEILING, next);
                if (solidToward(p, d, p.getY() - 0.4)
                        && p.level().noCollision(p, WallState.box(to, next).move(WallState.out(next).scale(0.01)).deflate(0.01))) {
                    attach(p, next);
                    p.playSound(SoundEvents.STONE_STEP, 0.4f, 1.2f);
                    return;
                }
            }
            p.setDeltaMovement(move.add(0, 0.02, 0));
            p.resetFallDistance();
            wall = true;
            wallFeedback(p, side, move.length() > 0.01);
            return;
        }
        if (!keep && move.y > 0.01 && WallStep.climbsUp(move) && p.verticalCollision && !p.verticalCollisionBelow) {
            // Дошёл по стене до потолка — переходит на него, вниз головой.
            Vec3 to = WallState.transition(p, p.position(), wallSide, WallState.CEILING);
            if (solidAbove(p, to) && p.level().noCollision(p, WallState.box(to, WallState.CEILING).deflate(0.01))) {
                BodyPose.innerCeiling = true;
                attach(p, WallState.CEILING);
                p.playSound(SoundEvents.STONE_STEP, 0.4f, 1.2f);
                return;
            }
        }
        if (!net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) move = WallStep.keepOn(p, wallSide, move); // у края — упирается, а не сходит
        if (keep) move = WallStep.keepOn(p, wallSide, move); // с Shift у края упирается и по старым ключам
        if (!keep && turnInner(p, move)) return;
        if (!wallAt(p, side)) {
            if (!keep && turnEdge(p, wallSide, way(p, move))) return;
            if (keep || !WallStep.gap(p, wallSide)) { // ямку в блок шириной перешагивает
                // Дальше идти некуда (на новой грани не хватает места). Со Змеёй — стоит у края, уходят только по пробелу (хозяин 23.12);
                // по старым ключам — наверху запрыгнуть на край, иначе падение.
                if (keep || !net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) {
                    if (standAtEdge(p, out.scale(-0.02), move)) return;
                    p.resetFallDistance();
                    wall = true;
                    return;
                }
                detach(p, move.y > 0.01 ? out.scale(-0.25).add(0, 0.45, 0) : p.getDeltaMovement());
                wallCooldown = 10;
                return;
            }
        }
        // Встаёт на землю только спускаясь (хозяин 23.12): ветки и листва сбоку от ствола, пока лезешь вверх или вбок, не снимают со стены.
        if (!keep && move.y < -0.01 && (p.onGround() || waterUnder(p, out) || !p.level().noCollision(p, WallState.below(p.position(), wallSide)))) {
            // Спустился низко (до земли меньше 1,4 от линии тела): встаёт на землю вертикально, камера плавно возвращается.
            detach(p, new Vec3(0, -0.1, 0));
            wallCooldown = 10;
            return;
        }
        // Лёгкий прижим к стене (хитбокс и так упирается в неё); гравитацию гасит то, что скорость задаётся каждый тик.
        p.setDeltaMovement(WallStep.gap(p, wallSide) ? move : move.add(out.scale(-0.02))); // над ямкой не прижимается: затянуло бы в неё
        p.resetFallDistance();
        wall = true;
        wallFeedback(p, side, move.length() > 0.01);
    }

    /**
     * Стоит у края грани: касается её — прижимается (press), перешагнул кромку — шагает обратно на неё, грани рядом нет — сходит (true).
     * 0.9.0.10: у угла плиты прижим вверх к потолку, которого уже нет над головой, уносил в небо (хозяин 24.12).
     */
    private static boolean standAtEdge(LocalPlayer p, Vec3 press, Vec3 move) {
        Vec3 back = WallStep.backOnto(p, wallSide);
        if (back == null) {
            // Ещё касается грани: ходить можно, пока касается (0.9.0.12). Раньше скорость заменялась одним прижимом, и стоящий на краю
            // маленькой грани (угол блока высотой в блок у стены, хозяин 24.12) не мог сойти ни одной клавишей — только пробелом.
            p.setDeltaMovement(WallStep.whileTouching(p, wallSide, move).add(press));
            return false;
        }
        if (back.lengthSqr() > 0) {
            p.setDeltaMovement(back);
            return false;
        }
        detach(p, new Vec3(0, -0.1, 0));
        wallCooldown = 10;
        return true;
    }

    /** Рывок вверх по стене: сколько тиков осталось и скорость; насколько вверх надо смотреть (доля взгляда). */
    private static int wallDash;
    private static double wallDashSpeed;
    private static final double WALL_DASH_LOOK = 0.6;

    /** Пока длится рывок по стене, он от неё не отрывается и на другую грань не переходит: у края замирает. */
    private static void dashUp(LocalPlayer p, Direction side, Vec3 out) {
        wallDash--;
        double step = wallDashSpeed;
        while (step > 0 && !wallAt(p, side, step)) step -= 0.1;
        p.setDeltaMovement(out.scale(-0.02).add(0, Math.max(0, step), 0));
        p.resetFallDistance();
        wall = true;
        wallFeedback(p, side, true);
    }

    /** Упёрся на стене в соседний блок сбоку: переходит на его стену. */
    private static boolean turnInner(LocalPlayer p, Vec3 move) {
        WallStep.To to = WallStep.inner(p, wallSide, move);
        if (to == null) return false;
        stepOver(p, to);
        p.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    /** Переход на соседнюю грань: ступни — в feet, взгляд относительно тела прежний. */
    private static void stepOver(LocalPlayer p, WallStep.To to) {
        int side = to.side();
        Vec3 feet = to.feet(), moved = p.position().subtract(feet);
        edge = true;
        inner = to.inner();
        wallSide = side;
        wall = side >= 0;
        crest = side < 0;
        dashLeft = wallDash = 0;
        glide = jumped = false;
        if (side < 0) WallState.CLIENT.remove(p.getId());
        else WallState.CLIENT.put(p.getId(), side);
        p.setPose(net.minecraft.world.entity.Pose.STANDING);
        shiftTo(p, feet);
        p.resetFallDistance();
        BodyPose.settle(p, moved);
        p.playSound(SoundEvents.STONE_STEP, 0.3f, 1.2f);
    }

    /** Спустился по стене к воде: линия тела в GROUND_CLEAR над ней — пора вставать на воду. */
    private static boolean waterUnder(LocalPlayer p, Vec3 out) {
        Vec3 at = p.position().add(out.scale(WallState.HALF)).add(0, -WallState.GROUND_CLEAR, 0);
        BlockPos pos = BlockPos.containing(at);
        FluidState f = p.level().getFluidState(pos);
        return liquid(f) && at.y <= pos.getY() + f.getHeight(p.level(), pos) && p.level().getFluidState(pos.above()).isEmpty();
    }

    /** Последняя смена опоры — переход через край (сервер повторит его так же). */
    private static boolean edge;
    /** Последний такой переход — в соседний блок, в который упёрся. */
    private static boolean inner;
    /** Вышел со стены на верх блока и идёт по нему шагом: у другого края не упадёт, а пойдёт вниз по стене. */
    private static boolean crest;

    /** Куда идёт; клавиши уже отпущены — куда его пронесло за прошлый тик. */
    private static Vec3 way(LocalPlayer p, Vec3 move) {
        return move.lengthSqr() > 1.0E-4 ? move : new Vec3(p.getX() - p.xo, p.getY() - p.yo, p.getZ() - p.zo);
    }

    /** Идёт по верху блока после стены. true — перешёл через край на другую стену. */
    private static boolean tickCrest(LocalPlayer p, boolean jump, float legs) {
        if (!crest) return false;
        if (jump || inShift || held() || dashLeft > 0 || water || p.isInWater() || p.isInLava() || legs < Limbs.WALL_MIN
                || p.isSprinting() && ServerConfig_legacy()) {
            crest = false;
            return false;
        }
        if (p.onGround()) {
            // Сошёл со стены на уступ и упёрся в следующую стену, не отпуская движение: сразу на неё, и на бегу (хозяин 23.12).
            Vec3 way = new Vec3(p.getX() - p.xo, 0, p.getZ() - p.zo);
            if (p.horizontalCollision && (inForward != 0 || inStrafe != 0) && surfaceLegs() >= Limbs.WALL_MIN && wallControl()) {
                Direction d = way.lengthSqr() > 1.0E-5 ? Direction.getNearest(way.x, 0, way.z) : p.getDirection();
                if (tallWallAt(p, d) && roomOnWall(p, d)) {
                    attach(p, d.get2DDataValue());
                    p.playSound(SoundEvents.STONE_STEP, 0.4f, 1.2f);
                    return true;
                }
            }
            return false;
        }
        crest = false;
        return p.getDeltaMovement().y > -0.3 && turnEdge(p, -1, new Vec3(p.getX() - p.xo, 0, p.getZ() - p.zo));
    }

    /**
     * Грань кончилась, а персонаж идёт дальше: переходит на соседнюю грань и продолжает движение по ней.
     * Взгляд относительно тела не меняется, поэтому «вперёд» остаётся «вперёд».
     */
    private static boolean turnEdge(LocalPlayer p, int from, Vec3 way) {
        WallStep.To to = WallStep.edge(p, from, way);
        if (to == null) return false;
        Direction in = from < 0 ? Direction.DOWN : WallState.into(from);
        stepOver(p, to);
        // На верху блока — обычный шаг дальше от края, на стене скорость задаёт следующий тик.
        p.setDeltaMovement(to.side() < 0 ? new Vec3(in.getStepX() * 0.1, -0.08, in.getStepZ() * 0.1) : Vec3.ZERO);
        if (to.side() < 0) {
            p.setOnGround(true);
            wallCooldown = 10;
        }
        return true;
    }

    /** Встал на стену: «низ» — в стену, ступни на её поверхности, хитбокс повёрнут (WallState). */
    private static void attach(LocalPlayer p, int side) {
        if (wallSide < 0) {
            // Новая попытка: часы соскальзывания и высота, с которой начал.
            wallTicks = 0;
            wallStartY = p.getY();
        }
        edge = crest = false;
        Vec3 to = WallState.transition(p, p.position(), wallSide, side);
        wallSide = side;
        water = false;
        dashLeft = wallDash = 0;
        glide = false;
        WallState.CLIENT.put(p.getId(), side);
        p.setPose(net.minecraft.world.entity.Pose.STANDING);
        shiftTo(p, to);
        p.setDeltaMovement(Vec3.ZERO);
        BodyPose.settle(p);
    }

    /** Мгновенный перенос ступней без «проезда» камеры между старой и новой точкой. */
    private static void shiftTo(LocalPlayer p, Vec3 to) {
        Vec3 d = to.subtract(p.position());
        p.setPos(to);
        p.xo += d.x;
        p.yo += d.y;
        p.zo += d.z;
        p.xOld += d.x;
        p.yOld += d.y;
        p.zOld += d.z;
    }

    /** Насколько ступни ниже блока, за низ которого держатся руки; до какой высоты над ступнями они достают. */
    private static final double HANG = 1.95, HANG_REACH = 2.6;

    /** Ухватиться руками за низ блока над головой и повиснуть. Чакра не нужна; Ctrl потом переведёт в ходьбу по потолку. */
    private static boolean startHang(LocalPlayer p) {
        Grip g = hangOn(p);
        if (g == null) return false;
        ledge = false;
        grabbed(p, WallState.CEILING, g.delta, g.at);
        return true;
    }

    private static Grip hangOn(LocalPlayer p) {
        Vec3 from = p.position().add(0, 1.0, 0);
        var hit = p.level().clip(new net.minecraft.world.level.ClipContext(from, p.position().add(0, HANG_REACH, 0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || hit.getDirection() != Direction.DOWN) return null;
        Vec3 delta = new Vec3(0, hit.getLocation().y - HANG - p.getY(), 0);
        return p.level().noCollision(p, p.getBoundingBox().move(delta).deflate(0.01)) ? new Grip(delta, false, 0, hit.getBlockPos()) : null;
    }
    /** Твёрдый ли блок прямо над точкой (ступнями на потолке). */
    private static boolean solidAbove(LocalPlayer p, Vec3 feet) {
        return WallStep.solidAbove(p, feet);
    }

    /** Есть ли потолок под ступнями (центр или любой край — как у обычного пола). */
    private static boolean ceilingAt(LocalPlayer p) {
        return WallStep.ceilingAt(p, Vec3.ZERO);
    }

    private static boolean solidToward(LocalPlayer p, Direction d, double y) {
        BlockPos pos = BlockPos.containing(p.getX() + d.getStepX() * 0.5, y, p.getZ() + d.getStepZ() * 0.5);
        return !p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty();
    }

    // ------------------------------------------------------------------ рывок

    /** Рывок: сколько тиков осталось, скорость (постоянная), «полёт по пологой дуге» после него. */
    private static int dashLeft, glideTicks;
    private static Vec3 dashVelocity = Vec3.ZERO;
    private static boolean glide, dashFresh;
    /** Откат рывка в воздухе по отпусканию R (тики): после рывка или отскока и после прыжка. */
    private static final int AFTER_DASH = 8, AFTER_JUMP = 6;
    private static int airDashDelay;

    /**
     * Рывок сродни телепорту: с первого тика полная скорость, без разгона и торможения; в конце — резкая остановка,
     * если клавиши движения отпущены, или полёт по пологой дуге, если зажаты. power — множитель длины (на бегу 1,3).
     * sameTick — вызван после движения этого тика (отскок от стены), первый шаг будет в следующем. Под прицелом
     * противник — рывок к нему. Возвращает, сколько чакры ног ушло.
     */
    private static float startDash(LocalPlayer p, Vec3 dir, float legs, double power, boolean sameTick) {
        float eff = Limbs.dashLegs(legs, p.getArmorValue());
        float target = dashToTarget(p, legs, power);
        if (target >= 0) return target;
        double distance = Rhythm.ramp(dashDistance(eff) * power);
        launch(p, dir, distance, Rhythm.rampTicks(distance, Limbs.dashTicks(eff)), sameTick);
        return legs;
    }

    /** Длина рывка с такой чакрой в ногах и нынешней скоростью. */
    private static double dashDistance(float eff) {
        return Limbs.dashDistance(eff) * swift();
    }

    /**
     * Рывок в воздухе, глядя ниже горизонта: ещё на PUSH быстрее, сверх ступеней разгона, и этот прирост остаётся следующему
     * прыжку. Стоит PUSH_COST порций — самый быстрый и самый дорогой способ разогнаться.
     */
    private static final double PUSH = 1.1;
    private static final float PUSH_COST = 2f, PUSH_PITCH = 3f;

    private static float pushDash(LocalPlayer p, Vec3 dir, float legs) {
        float target = dashToTarget(p, legs, 1.0);
        if (target >= 0) return target;
        float eff = Limbs.dashLegs(legs, p.getArmorValue());
        double distance = Rhythm.ramp(dashDistance(eff));
        int ticks = Rhythm.rampTicks(distance, Limbs.dashTicks(eff));
        launch(p, dir, Math.min(distance * PUSH, Rhythm.fastest() * ticks), ticks, false);
        return legs * PUSH_COST;
    }

    /** Рывок в воздухе: под прицелом противник — к нему, воткнутый кунай — к кунаю. −1 — ни того ни другого. */
    private static float dashToTarget(LocalPlayer p, float legs, double power) {
        float enemy = dashToEnemy(p, legs, power);
        if (enemy >= 0) return enemy;
        return dashToKunai(p, legs, power);
    }

    /** Рывок в воздухе к воткнутому кунаю под прицелом; −1 — его там нет или не достать. */
    private static float dashToKunai(LocalPlayer p, float legs, double power) {
        double distance = dashDistance(Limbs.dashLegs(legs, p.getArmorValue())) * power;
        int ticks = Limbs.dashTicks(Limbs.dashLegs(legs, p.getArmorValue()));
        float used = AimJump.start(p, AimJump.Kind.KUNAI, legs, distance * fallReach(p), distance / ticks);
        if (used < 0) return -1f;
        dashLeft = 0;
        glide = diving = magnet = false;
        Rhythm.startAimed(distance, ticks);
        airDashDelay = AFTER_DASH;
        return used;
    }

    /** Какую долю дальности рывка к кунаю оставляет падение (Access.fallReach); на опоре — всю. */
    private static double fallReach(LocalPlayer p) {
        return p.onGround() || water ? 1 : net.chakrajutsu.chakra.Access.fallReach(ClientState.agility, -p.getDeltaMovement().y);
    }

    /** На лету и может рвануть к кунаю: падает, прыгнул или сбежал с края — всё равно. Тратит рывок в воздухе. */
    private static boolean kunaiFree(LocalPlayer p) {
        return airDashDelay <= 0 && !p.onGround() && !water && !held() && !p.isInWater() && !p.isInLava() && !p.isFallFlying() && (!AimJump.active() || AimJump.interruptible())
                && !TargetDash.active() && !Rhythm.committed() && !Rhythm.holding() && !ClientEvents.claimed() && !KunaiStance.guards(p) && !AirCam.active(p)
                && !Duel.active() && !ClientState.horror && !ClientState.faint && AirDash.left() > 0 && part() >= Limbs.BOOST_MIN && StanceMove.tiger();
    }

    private static boolean airToKunai(LocalPlayer p) {
        if (!kunaiFree(p)) return false;
        boolean wasAimed = AimJump.interruptible();
        if (wasAimed) AimJump.stop(); // AimJump.start ниже не начнёт новый путь, пока висит старый
        float used = dashToKunai(p, part(), 1.0);
        if (used < 0) return false;
        AirDash.spend();
        AirDash.puff(p, p.getLookAngle());
        boost(p, MoveBoostPayload.AIR_DASH, used);
        MoveAnim.instead(MoveAnim.PUSH + AirDash.number() - 1);
        return true;
    }

    /**
     * Противник под прицелом в дальности рывка: рывок ставит персонажа прямо перед ним, с зажатой S — за спиной, лицом
     * к нему. Чакры уходит по расстоянию, разгон и темп те же. Возвращает потраченное или −1, если рваться не к кому.
     */
    private static float dashToEnemy(LocalPlayer p, float legs, double power) {
        float eff = Limbs.dashLegs(legs, p.getArmorValue());
        double natural = dashDistance(eff) * power;
        if (!TargetDash.find(p, natural, inForward < 0)) return -1f;
        double distance = Rhythm.ramp(natural);
        int ticks = Rhythm.rampTicks(distance, Limbs.dashTicks(eff));
        dashLeft = 0;
        glide = diving = false;
        double length = TargetDash.start(p, distance / ticks);
        Rhythm.startAimed(distance, ticks);
        airDashDelay = AFTER_DASH;
        return (float) Math.max(Limbs.BOOST_MIN, Math.min(legs, legs * length / distance));
    }

    /** ЛКМ по подсвеченному противнику: рывок с ударом на чакре ног, она уходит по расстоянию length. Возвращает скорость. */
    static double strikeDash(LocalPlayer p, double length) {
        float legs = part(), eff = Limbs.dashLegs(legs, p.getArmorValue());
        double reach = dashReach(p, legs), distance = Rhythm.ramp(reach);
        int ticks = Rhythm.rampTicks(distance, Limbs.dashTicks(eff));
        dashLeft = 0;
        glide = diving = false;
        Rhythm.startAimed(distance, ticks);
        airDashDelay = AFTER_DASH;
        boost(p, MoveBoostPayload.DASH, (float) Math.max(Limbs.BOOST_MIN, Math.min(legs, legs * length / reach)));
        return distance / ticks;
    }

    /** Рывок вниз: скорость растёт от влитой в ноги чакры; ею же, ударом о землю, набирают темп. */
    private static void startDive(LocalPlayer p, Vec3 dir, float legs, boolean sameTick, double push) {
        float eff = Limbs.dashLegs(legs, p.getArmorValue());
        int ticks = Limbs.dashTicks(eff);
        double speed = (Limbs.dashDistance(eff) / ticks * Rhythm.chain() + DIVE_PER_LEGS * (eff - Limbs.BOOST_MIN)) * push;
        dashVelocity = dir.scale(Math.min(DIVE_MAX, speed) * swift());
        dashLeft = ticks;
        dashFresh = sameTick;
        glide = false;
        diving = true;
        dry = 0;
        airDashDelay = AFTER_DASH;
        p.setDeltaMovement(dashVelocity);
        Rhythm.startDive();
        MoveAnim.play(MoveAnim.DIVE);
    }

    /** Прибавка скорости рывка вниз за единицу чакры в ногах (блоков в тик) и его предел. */
    private static final double DIVE_PER_LEGS = 0.03, DIVE_MAX = 3.9;
    private static boolean diving;
    /** Рывок вниз без чакры: скорость, которую погасит земля ценой урона (0 — не летит), и как быстро летит он сам. */
    private static double dry;
    private static final double DRY_DIVE = 2.0;
    private static final int DRY_TICKS = 6;

    /** Остановиться о землю без чакры в ногах: падает отвесно, разгон теряет, удар ранит. */
    private static void dryDive(LocalPlayer p) {
        double lost = Math.max(planned.length(), Rhythm.speed());
        Rhythm.stop();
        Momentum.stop();
        dashVelocity = new Vec3(0, -DRY_DIVE, 0);
        dashLeft = DRY_TICKS;
        dashFresh = glide = false;
        diving = true;
        dry = lost;
        airDashDelay = AFTER_DASH;
        p.setDeltaMovement(dashVelocity);
        MoveAnim.play(MoveAnim.DIVE);
    }

    private static void tickDry(LocalPlayer p, boolean on) {
        if (dry <= 0 || !on && !held() && !p.isInWater()) return;
        if (p.onGround() && !water) PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.STOMP, (float) dry));
        dry = 0;
    }

    /** Врезался на скорости в стену и не оттолкнулся. */
    static void slam(LocalPlayer p, double speed) {
        PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.SLAM, (float) speed));
    }

    /** Тормозит ногами: немного чакры уходит сразу. */
    static void brake(LocalPlayer p, float cost) {
        spent += cost;
        var mc = Minecraft.getInstance();
        if (mc.level != null) spentAt = mc.level.getGameTime();
        PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.BRAKE, cost));
        p.playSound(SoundEvents.BREEZE_SLIDE, 0.5f, 1.1f);
    }

    /** Вверх рывок слабее: это не полёт. */
    private static final double UPWARD = 0.65;

    /** Сам полёт рывка: длина в блоках, за сколько тиков. Отсюда же считается следующий отскок в ритме. */
    private static void launch(LocalPlayer p, Vec3 dir, double distance, int ticks, boolean sameTick) {
        Vec3 d = dir.normalize();
        if (d.y > 0) d = new Vec3(d.x, d.y * UPWARD, d.z);
        fly(p, d, distance, ticks, sameTick);
        // Оттолкнулся от стены, потолка или зацепа — толчок ногами, иначе просто рывок.
        MoveAnim.play(sameTick ? MoveAnim.KICK : MoveAnim.DASH);
    }

    /** Рывок вверх, начатый вплотную к стене: летит вдоль неё, а не бьётся. С какого подъёма (доля длины) рывок — вверх. */
    private static boolean skim;

    static boolean skimming() {
        return skim && dashLeft > 0 || slid;
    }

    /** Стены вплотную, в которые направлен рывок вверх: скорость в них уходит в подъём. Над краем стены он снова летит вперёд. */
    private static Vec3 alongWall(LocalPlayer p, Vec3 d) {
        Vec3 along = net.chakrajutsu.chakra.Ledge.alongWall(p, p.getBoundingBox(), d);
        skim = along != d;
        return along;
    }

    /** Рывок вверх задел стену или потолок по пути: вдоль стены летит дальше вверх, под потолком — с той же скоростью вперёд. */
    private static boolean skims(LocalPlayer p) {
        Vec3 on = net.chakrajutsu.chakra.Ledge.skims(dashVelocity, p.horizontalCollision, p.verticalCollision && !p.verticalCollisionBelow, Rhythm.tempo() && !skim);
        if (on != null) dashVelocity = on;
        return on != null;
    }

    /** Сколько свободно над головой, но не больше most. */
    private static double headroom(LocalPlayer p, double most) {
        return net.chakrajutsu.chakra.Ledge.headroom(p, p.getBoundingBox(), most);
    }

    /** Прыгает вверх, а над краем макушки угол блока: чуть отступает из-под него. */
    private static void clearCorner(LocalPlayer p) {
        Vec3 by = net.chakrajutsu.chakra.Ledge.corner(p, p.getBoundingBox());
        if (by != Vec3.ZERO) p.setPos(p.position().add(by));
    }

    /** По пути над головой блок: летит под ним — ниже, зато на ту же длину и с той же скоростью. */
    private static Vec3 underRoof(LocalPlayer p, Vec3 d, double distance, int ticks) {
        return net.chakrajutsu.chakra.Ledge.underRoof(p, p.getBoundingBox(), d, distance, ticks);
    }

    private static void fly(LocalPlayer p, Vec3 d, double distance, int ticks, boolean sameTick) {
        distance *= SoloSkills.takeTigerBoost(); // после рывка Тигра первый рывок на чакре дальше и быстрее
        if (d.y >= net.chakrajutsu.chakra.Ledge.RISING) clearCorner(p);
        cruiseLeast = 0;
        d = alongWall(p, underRoof(p, d, distance, ticks));
        dashVelocity = d.scale(distance / ticks);
        diving = false;
        dry = 0;
        dashLeft = ticks;
        dashFresh = sameTick;
        glide = false;
        p.setDeltaMovement(dashVelocity);
        Rhythm.start(distance, ticks);
        liftLeft = LIFT_BUDGET;
        airDashDelay = AFTER_DASH;
        // Рывок от прыжка летит уже в этом тике — препятствие вплотную обходится сразу.
        if (!sameTick) clearPath(p);
    }

    /** Самая пологая дуга отскока, градусы. */
    private static final double HOP_MIN_ANGLE = 13;

    /** Куда полетит отскок, если нажать сейчас: взгляд с поправкой на клавиши, от стены и потолка — наружу. */
    static Vec3 hopDir(LocalPlayer p, float forward, float strafe, Vec3 surface) {
        double yaw = Math.toRadians(p.getYRot());
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), left = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        Vec3 flat = fwd.scale(forward).add(left.scale(strafe));
        if (flat.lengthSqr() < 1.0E-4) flat = fwd;
        flat = flat.normalize();
        double rise = Math.toRadians(surface == null ? Math.max(HOP_MIN_ANGLE, -p.getXRot()) : -p.getXRot());
        Vec3 dir = new Vec3(flat.x * Math.cos(rise), Math.sin(rise), flat.z * Math.cos(rise));
        if (surface != null) {
            // От стены и потолка: взгляд в них отражается, вдоль — летит вдоль, чуть наружу.
            double away = dir.dot(surface);
            if (away < 0) dir = dir.add(surface.scale(-2 * away));
            away = dir.dot(surface);
            if (away < 0.2) dir = dir.add(surface.scale(0.2 - away));
            // От противника (наклонная «стена») — всегда чуть вверх, а не волоком по земле.
            if (surface.y > 0) dir = new Vec3(dir.x, Math.max(dir.y, 0.25), dir.z);
            dir = dir.normalize();
        }
        return dir;
    }

    /** Наводиться на уступ можно только вперёд: клавиша вбок или назад — отскок туда. */
    static boolean hopAims() {
        return inForward > 0 || inForward == 0 && inStrafe == 0;
    }

    /**
     * Отскок в ритме (после ЛКМ в окне и паузы): без чакры, 95% прошлой скорости. Зажата R и чакры в ногах хватает —
     * отскок на чакре, не слабее прошлого. Направление — куда смотрит камера, хоть прямо вверх, с поправкой на WASD; скорость
     * от него не зависит. Ниже пологой дуги не летит: под ногами земля. Следующий отскок — только с опоры и на 5% слабее.
     */
    static void hop(LocalPlayer p, double free, int ticks, double last, Vec3 surface) {
        hop(p, free, ticks, last, surface, false);
    }

    /** chakra — прыжок в окне темпа: отскок на чакре ног и без зажатой R. */
    static void hop(LocalPlayer p, double free, int ticks, double last, Vec3 surface, boolean chakra) {
        Vec3 dir = hopDir(p, inForward, inStrafe, surface), flat = new Vec3(dir.x, 0, dir.z);
        float legs = part();
        jumped = true;
        chakraAir = chakraChain;
        water = false;
        grabDelay = GRAB_AFTER_HOP;
        boolean aims = hopAims() && !Rhythm.atStruck(p);
        Rhythm.level();
        cruise = 0;
        MoveAnim.playHop(dir, p.getYRot(), surface);
        if ((ClientEvents.charging() || chakra) && legs >= Limbs.BOOST_MIN) {
            float eff = Limbs.dashLegs(legs, p.getArmorValue());
            double strong = dashDistance(eff) * 1.3;
            double far = Math.max(last, strong);
            int time = strong > last ? Math.max(Limbs.dashTicks(eff), (int) Math.ceil(far / Rhythm.fastest())) : ticks;
            float need = aims ? AimJump.start(p, AimJump.Kind.HOP, legs, far, far / time) : -1f;
            if (need >= 0) {
                Rhythm.startAimed(far, time);
                airDashDelay = AFTER_DASH;
                boost(p, MoveBoostPayload.DASH, need);
                return;
            }
            fly(p, dir, far, time, false);
            boost(p, MoveBoostPayload.DASH, legs);
            return;
        }
        if (aims && AimJump.start(p, AimJump.Kind.HOP, legs, free, free / ticks) >= 0) {
            // Смотрит на стену, уступ или перекладину — летит точно на верх; скорость и темп те же.
            Rhythm.startAimed(free, ticks);
            airDashDelay = AFTER_DASH;
        } else {
            fly(p, dir, free, ticks, false);
        }
        PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.HOP, 0f));
        p.playSound(SoundEvents.BREEZE_JUMP, 0.35f, 1.5f);
        BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
        BlockState ground = p.level().getBlockState(under);
        if (!ground.isAir()) {
            for (int i = 0; i < 10; i++) {
                net.chakrajutsu.effect.Fx.add(p.level(), new BlockParticleOption(ParticleTypes.BLOCK, ground), p.getX() + (p.getRandom().nextDouble() - 0.5) * 0.5,
                        p.getY() + 0.1, p.getZ() + (p.getRandom().nextDouble() - 0.5) * 0.5, -flat.x * 0.15, 0.1, -flat.z * 0.15);
            }
        }
    }

    /** Оттолкнулся от стены или потолка: к противнику, к кунаю, на уступ под прицелом (aim) или просто рывок по dir. Возвращает потраченное. */
    private static float kickOff(LocalPlayer p, Vec3 dir, float legs, boolean aim, float yaw, float pitch) {
        // Цель и уступ ищутся по тому взгляду, что был на стене, — как их показал призрачный прицел (wallAim); потом взгляд — как после спуска.
        float ry = p.getYRot(), rx = p.getXRot();
        p.setYRot(yaw);
        p.setXRot(pitch);
        try {
            return kickOffAimed(p, dir, legs, aim);
        } finally {
            p.setYRot(ry);
            p.setXRot(rx);
        }
    }

    private static float kickOffAimed(LocalPlayer p, Vec3 dir, float legs, boolean aim) {
        float target = dashToTarget(p, legs, 1.0);
        if (target >= 0) return target;
        float eff = Limbs.dashLegs(legs, p.getArmorValue());
        double distance = Rhythm.ramp(dashDistance(eff));
        int ticks = Rhythm.rampTicks(distance, Limbs.dashTicks(eff));
        if (aim) {
            float aimed = AimJump.start(p, AimJump.Kind.DASH, legs, distance, distance / ticks);
            if (aimed >= 0) {
                Rhythm.startAimed(distance, ticks);
                MoveAnim.play(MoveAnim.KICK);
                airDashDelay = AFTER_DASH;
                return aimed;
            }
        }
        launch(p, dir, distance, ticks, true);
        return legs;
    }

    /** Рывок вверх вдоль стены (Ctrl + W + прыжок, глядя вверх) — его призрачный прицел не показывает. */
    private static boolean upWall(LocalPlayer p) {
        return wallSide != WallState.CEILING && inForward > 0 && p.getLookAngle().y > WALL_DASH_LOOK;
    }

    /**
     * На стене и потолке — то же, что на земле с зажатым Ctrl: куда унесёт прыжок (рывок по взгляду от стены), противник и кунай под прицелом,
     * уступ, на который встанет. Считается оттуда, где окажется, оттолкнувшись (WallState.transition), полёт — обычный, с земной тяжестью.
     */
    private static void wallAim(LocalPlayer p, float legs) {
        var o = Minecraft.getInstance().options;
        boolean able = legs >= Limbs.BOOST_MIN && wallDash == 0 && !SealWheel.active() && !KunaiStance.guards(p);
        boolean ready = able && o.keySprint.isDown() && !o.keyShift.isDown() && !upWall(p);
        float eff = Limbs.dashLegs(legs, p.getArmorValue());
        double reach = dashDistance(eff), far = Rhythm.nextRamp(reach);
        int natural = Limbs.dashTicks(eff), ticks = Rhythm.nextRampTicks(far, natural);
        Vec3 at = p.position(), from = WallState.transition(p, at, wallSide, -1);
        net.minecraft.world.phys.AABB box = p.getBoundingBox();
        p.setPos(from.x, from.y, from.z);
        try {
            boolean enemy = ready && !TargetDash.active() && TargetDash.find(p, reach, inForward < 0);
            if (enemy) TargetDash.mark(p);
            AimJump.look(p, able && !ready, legs, reach, reach / natural);
            AimJump.preview(p, ready && !enemy && aimOn(), AimJump.Kind.DASH, legs, far, far / ticks);
            if (!ready || !ghostShown()) return;
            Vec3 goal = enemy ? TargetDash.goal() : AimJump.goal();
            ghost = goal != null ? new JumpPath.End(goal, true) : enemy ? null : wallLanding(p, from, far, ticks);
        } finally {
            p.setPos(at.x, at.y, at.z);
            p.setBoundingBox(box);
        }
    }

    /** Куда унесёт прыжок со стены без цели: тот же полёт, что после kickOff (launch). */
    private static JumpPath.End wallLanding(LocalPlayer p, Vec3 from, double distance, int ticks) {
        Vec3 dir = WallState.kickDir(wallSide, p.getLookAngle()).normalize();
        if (dir.y > 0) dir = new Vec3(dir.x, dir.y * UPWARD, dir.z);
        Vec3 want = want(p);
        if (want.lengthSqr() > 1) want = want.normalize();
        return JumpPath.dash(p.level(), p, from, dir, distance, ticks, new JumpPath.Rules(want, 0, cruiseMax(), PLAIN_AIR, ClientState.speed,
                ClientState.agility, Rhythm.nextPace(), Rhythm.nextGrow(), Rhythm.nextTempo(distance, ticks), inShift, false, false, LIFT_BUDGET));
    }

    /** Подсветка уступа или перекладины, на которую сейчас прыгнет: Shift — усиленный прыжок, Ctrl — рывок. */
    private static void previewAim(LocalPlayer p) {
        var o = Minecraft.getInstance().options;
        float legs = part();
        ghost = null;
        TargetDash.sealTarget(p, false);
        if (Rhythm.holding()) {
            AimJump.look(p, false, legs, 0, 0);
            AimJump.preview(p, !SealWheel.active() && hopAims() && !Rhythm.atStruck(p), AimJump.Kind.HOP, legs, Rhythm.nextDistance(), Rhythm.nextSpeed());
            return;
        }
        if (wallSide >= 0) {
            wallAim(p, legs);
            return;
        }
        boolean up = o.keyShift.isDown(), stands = (p.onGround() || water) && wallSide < 0 && legs >= Limbs.BOOST_MIN;
        boolean ready = (up || o.keySprint.isDown()) && stands && !SealWheel.active();
        boolean airs = !p.onGround() && !water && !held() && legs >= Limbs.BOOST_MIN && AirDash.left() > 0 && StanceMove.tiger();
        double reach = airs ? dashDistance(Limbs.dashLegs(legs, p.getArmorValue())) : dashReach(p, legs); // на лету бег рывок не удлиняет
        boolean rush = ready && !up || ClientEvents.charging() && !p.onGround() && !water && !held() && legs >= Limbs.BOOST_MIN && AirDash.left() > 0 && StanceMove.tiger();
        // Рывок придётся к противнику: место, где встанет, искрит; уступ при этом не светится.
        // Руки складывают печати — рывок к противнику всё равно доступен: он светится, а с зажатым Ctrl искрит и место.
        boolean seals = SealWheel.active() && stands && !up && !KunaiStance.guards(p);
        boolean enemy = (rush || seals) && !TargetDash.active() && TargetDash.find(p, reach, inForward < 0);
        if (seals) TargetDash.sealTarget(p, enemy);
        if (enemy && (rush || o.keySprint.isDown())) TargetDash.mark(p);
        // На лету с зажатым Ctrl: прыжок сейчас унёс бы к кунаю.
        boolean hook = !rush && !up && o.keySprint.isDown() && !SealWheel.active() && kunaiFree(p);
        double speed = reach / Limbs.dashTicks(Limbs.dashLegs(legs, p.getArmorValue()));
        if (airs) reach *= fallReach(p);
        AimJump.look(p, (stands && !up || airs) && !ready && !rush && !hook && !SealWheel.active() && !KunaiStance.guards(p), legs, reach, speed);
        // Рывок с земли летит с разгоном — на цель под прицелом он считается так же, как в onJump.
        double far = ready && !up ? Rhythm.nextRamp(reach) : reach;
        int natural = Limbs.dashTicks(Limbs.dashLegs(legs, p.getArmorValue())), ticks = ready && !up ? Rhythm.nextRampTicks(far, natural) : natural;
        if (up && !ClientState.legacyKeys && StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.SNAKE) && (p.onGround() || water) && wallSide < 0 && !SealWheel.active()) {
            float snake = snakeLegs(); // прыжок к прицелу от Змеи: призрак — по её заряду и дали рывка
            double jr = dashReach(p, Limbs.capacity(ClientState.control));
            AimJump.preview(p, snake >= Limbs.BOOST_MIN && aimOn(), AimJump.Kind.JUMP, snake, jr, jr / Limbs.dashTicks(Limbs.dashLegs(snake, p.getArmorValue())));
            ready = snake >= Limbs.BOOST_MIN;
        } else AimJump.preview(p, (ready || rush || hook) && !enemy && aimOn(), !ready ? AimJump.Kind.KUNAI : up ? AimJump.Kind.JUMP : AimJump.Kind.DASH, legs, far, ready ? far / ticks : speed);
        if ((rush || hook) && !ready && !enemy && !AimJump.active() && AimJump.goal() != null) ghost = new JumpPath.End(AimJump.goal(), true); // на лету — на кунае
        // Стоит с зажатым Shift или Ctrl: где окажется, если прыгнуть сейчас.
        // Призрак рисуется только с Птицей и включённым прицелом (JumpGhost): без них его полёт не считают (0.9.0.12, это была самая тяжёлая часть).
        if (ready && ghostShown() && (up || !KunaiStance.guards(p)) && !Duel.active() && !Lotus.active()) {
            Vec3 goal = enemy ? TargetDash.goal() : AimJump.goal();
            if (goal != null || enemy) ghost = goal != null ? new JumpPath.End(goal, true) : null;
            else if (lastLanding != null && ++landingAge < (p.position().distanceToSqr(landingFrom) < 0.01
                    && Math.abs(p.getYRot() - landingYaw) < 2 && Math.abs(p.getXRot() - landingPitch) < 2 ? LANDING_EVERY : 2)) ghost = lastLanding;
            else {
                // Полёт без цели просчитывается по тикам — не каждый тик, а через тик, а пока стоишь и почти не водишь взглядом — раз в LANDING_EVERY (0.9.0.12).
                ghost = lastLanding = landing(p, up, legs);
                landingAge = 0;
                landingFrom = p.position();
                landingYaw = p.getYRot();
                landingPitch = p.getXRot();
            }
        }
    }

    /** Прицел прыжка и рывка включён в меню («Призрачный прицел»): выключен — подсветку и призрак не считают вовсе (0.9.0.12, хозяин 24.12). */
    private static boolean aimOn() {
        return ClientConfig.Switch.JUMP_GHOST.on();
    }

    private static boolean ghostShown() {
        return aimOn() && StanceMove.bird();
    }

    private static JumpPath.End lastLanding;
    private static int landingAge;
    private static Vec3 landingFrom = Vec3.ZERO;
    private static float landingYaw, landingPitch;
    private static final int LANDING_EVERY = 4;

    /** Куда сейчас унесёт прыжок с зажатым Shift или Ctrl (ступни); null — такого прыжка не будет (JumpGhost). */
    private static JumpPath.End ghost;

    static JumpPath.End ghost() {
        return ghost;
    }

    /** Где приземлится прыжок (up) или рывок без цели: тот же расчёт, что в onJump, но без самого прыжка. */
    private static JumpPath.End landing(LocalPlayer p, boolean up, float legs) {
        Vec3 want = want(p), from = p.position();
        if (want.lengthSqr() > 1) want = want.normalize();
        boolean runs = p.isSprinting() && inForward > 0 && legs() - legs > 1f, tempo = Rhythm.tempo();
        double pace = Rhythm.nextPace(), full = Rhythm.nextGrow();
        if (!up) {
            boolean run = p.isSprinting();
            float eff = Limbs.dashLegs(legs, p.getArmorValue());
            double distance = Rhythm.nextRamp(dashDistance(eff) * (run ? 1.3 : 1.0));
            int ticks = Rhythm.nextRampTicks(distance, Limbs.dashTicks(eff));
            tempo = Rhythm.nextTempo(distance, ticks);
            Vec3 dir = groundDash(p, run, Rhythm.running());
            if (!asJump(p, run, dir, distance, ticks, legs)) {
                Vec3 d = dir.y > 0 ? new Vec3(dir.x, dir.y * UPWARD, dir.z) : dir;
                return JumpPath.dash(p.level(), p, from, d, distance, ticks, new JumpPath.Rules(want, 0, cruiseMax(), PLAIN_AIR, ClientState.speed,
                        ClientState.agility, pace, full, tempo, inShift, runs, run, LIFT_BUDGET));
            }
        }
        // Перед самим прыжком игра толкает бегущего вперёд (LivingEntity.jumpFromGround) — от этой скорости он и считается.
        Vec3 v = p.getDeltaMovement();
        if (p.isSprinting()) v = v.add(Vec3.directionFromRotation(0, p.getYRot()).scale(0.2));
        Leap l = leapOf(p, v, legs, pace);
        return JumpPath.leap(p.level(), p, from.add(net.chakrajutsu.chakra.Ledge.corner(p, p.getBoundingBox())), l.v, l.cruise, new JumpPath.Rules(want, l.least,
                cruiseMax(), PLAIN_AIR, ClientState.speed, ClientState.agility, pace, full, tempo, inShift, runs, p.isSprinting(), liftLeft));
    }

    /** Направление рывка с земли: на бегу — с подбросом вверх, не в землю. Единичное. */
    private static Vec3 groundDash(LocalPlayer p, boolean run, boolean chained) {
        Vec3 look = p.getLookAngle();
        double y = Math.max(run ? 0.3 : 0.12, look.y + (run ? 0.2 : 0));
        return new Vec3(look.x, chained ? Math.min(0.5, y) : y, look.z).normalize();
    }

    /**
     * Вместо рывка — прыжок: слабый рывок с бега короче прыжка с той же чакрой (новичок, малая порция) или вплотную уступ в блок, а рывок слишком
     * медленный, чтобы его переступить.
     */
    private static boolean asJump(LocalPlayer p, boolean run, Vec3 dir, double distance, int ticks, float legs) {
        return run && inForward > 0 && Limbs.dashReach(distance, ticks, dir.y * UPWARD, cruiseMax(), PLAIN_AIR, ClientState.speed) < leapReach(p, legs)
                || distance / ticks < LEDGE_DASH && ledgeAhead(p) > 0;
    }

    /** Складывает печати, и Ctrl+прыжок сейчас унесёт к противнику (back — за спину): в бою запрет прыжков его не держит. */
    static boolean sealDash(LocalPlayer p, boolean back) {
        var o = Minecraft.getInstance().options;
        float legs = part();
        return SealWheel.active() && o.keySprint.isDown() && !o.keyShift.isDown() && legs >= Limbs.BOOST_MIN && !KunaiStance.guards(p)
                && !TargetDash.active() && !TargetDash.latched() && !Rhythm.blocksJump() && TargetDash.find(p, dashReach(p, legs), back);
    }

    /** Дальность рывка с такой чакрой в ногах. */
    /** Сколько чакры в Змее (для прыжка к прицелу): доля заряда × вместимость (половина ног). */
    static float snakeLegs() {
        return ClientState.pointFill[net.chakrajutsu.jutsu.HandSeal.SNAKE.ordinal()] * Limbs.legCapacity(ClientState.control) / 2f;
    }

    static double dashReach(LocalPlayer p, float legs) {
        return dashDistance(Limbs.dashLegs(legs, p.getArmorValue())) * (p.isSprinting() ? 1.3 : 1.0);
    }

    /** Скорость, с которой персонаж должен был пролететь следующий тик: удар о край её обнуляет. */
    private static Vec3 planned = Vec3.ZERO;
    private static boolean edgeHeld;
    /** Сход ниже этого — край, а не ступенька; на сколько ниже верха блока ещё можно подтянуться. */
    private static final double EDGE_DROP = 1.05, EDGE_PULL = 1.25;

    /** Сколько тиков уже держится на этом краю; дольше, чем даёт ловкость (Access.edgeTicks), не удержится. */
    private static int edgeTicks;

    /** Приземлился в темпе на край блока — ловкость ещё держит его. */
    private static boolean sureFooted() {
        return chakraChain && edgeTicks < net.chakrajutsu.chakra.Access.edgeTicks(ClientState.agility);
    }

    /** Сошёл с края в темпе: столько тиков ещё ловится отскок. */
    static int coyote() {
        return chakraChain ? net.chakrajutsu.chakra.Access.coyoteTicks(ClientState.agility) : 0;
    }

    static boolean edgeHeld() {
        return edgeHeld;
    }

    /**
     * Край блока в темпе: приземлился и проскочил его — встаёт на самом краю и не сходит, пока открыто окно отскока;
     * чуть не долетел и ударился о ребро — подтягивается наверх. Скорость отскока хранит Rhythm, она не меняется.
     * Возвращает true, если персонаж сейчас подтянулся (стоит на блоке).
     */
    private static boolean gripEdge(LocalPlayer p) {
        boolean stuck = edgeHeld;
        edgeHeld = false;
        if (stuck) edgeTicks++;
        else if (!p.onGround()) edgeTicks = 0;
        Vec3 v = p.getDeltaMovement();
        if (!Rhythm.tempo() && !AimJump.resting() || !sureFooted() || AimJump.active() || TargetDash.active() || Rhythm.focusing() || dashLeft > 0 || water || p.isInWater()
                || wallSide >= 0 || grabSide >= 0 || reachTarget != null || v.y > 0) return false;
        if (p.onGround()) {
            // Разогнался сильнее — край не держит, несёт дальше (Momentum).
            if (Momentum.active() || !AimJump.resting() && Math.max(planned.length(), Rhythm.speed()) >= Momentum.FROM) return false;
            if (stuck && supported(p, Vec3.ZERO)) {
                // Уже держится за край — стоит, пока окно открыто.
                p.setDeltaMovement(0, v.y, 0);
                edgeHeld = true;
                return false;
            }
            if (!supported(p, Vec3.ZERO)) {
                // Коснулся блока и за тот же тик пролетел дальше: назад по пройденному пути.
                Vec3 back = new Vec3(p.xo - p.getX(), 0, p.zo - p.getZ());
                for (double f = 0.1; f <= 1.001; f += 0.1) {
                    Vec3 at = back.scale(f);
                    if (!supported(p, at) || !p.level().noCollision(p, p.getBoundingBox().move(at.x, 0.01, at.z))) continue;
                    p.setPos(p.getX() + at.x, p.getY(), p.getZ() + at.z);
                    break;
                }
                if (!supported(p, Vec3.ZERO)) return false;
            }
            // Запас на шаг от зажатых клавиш, который добавится в следующем тике.
            Vec3 flat = new Vec3(v.x, 0, v.z);
            Vec3 step = flat.lengthSqr() < 1.0E-4 ? flat : flat.add(flat.normalize().scale(0.15));
            if (supported(p, step)) return false;
            double f = 0.75;
            while (f > 0.05 && !supported(p, flat.scale(f))) f /= 2;
            p.setDeltaMovement(f > 0.05 ? flat.scale(f).add(0, v.y, 0) : new Vec3(0, v.y, 0));
            edgeHeld = true;
            return false;
        }
        if (!p.horizontalCollision || planned.horizontalDistance() < 0.1) return false;
        Vec3 way = new Vec3(planned.x, 0, planned.z).normalize();
        double pull = EDGE_PULL * net.chakrajutsu.chakra.Access.edgePull(ClientState.agility);
        for (Vec3 dir : new Vec3[]{way, new Vec3(Math.signum(way.x), 0, 0), new Vec3(0, 0, Math.signum(way.z))}) {
            if (dir.lengthSqr() < 0.5) continue;
            Vec3 in = dir.scale(0.35);
            for (double r = 0.0625; r <= pull; r += 0.0625) {
                var up = p.getBoundingBox().move(0, r, 0);
                if (!p.level().noCollision(p, up) || !clear(p, up, in)) continue;
                var on = up.move(in);
                if (p.level().noCollision(p, on.move(0, -0.07, 0))) break; // наверху не на что встать
                p.setPos(p.getX() + in.x, p.getY() + r, p.getZ() + in.z);
                p.setDeltaMovement(0, -0.08, 0);
                p.setOnGround(true);
                p.resetFallDistance();
                edgeHeld = true;
                return true;
            }
        }
        return false;
    }

    /** Под ступнями, сдвинутыми на move, есть опора не ниже ступеньки. */
    private static boolean supported(LocalPlayer p, Vec3 move) {
        var b = p.getBoundingBox().move(move.x, 0, move.z);
        return !p.level().noCollision(p, new net.minecraft.world.phys.AABB(b.minX, b.minY - EDGE_DROP, b.minZ, b.maxX, b.minY - 0.001, b.maxZ));
    }

    /** Плывёт перед отскоком: своя скорость (null — не плывёт). */
    private static Vec3 drift;
    /** От противника чуть отплывает (блоков в тик). */
    private static final double RECOIL = 0.1;

    /** Перед отскоком от стены или противника не зависает, а плывёт по инерции и понемногу оседает: игрок выбирает направление. */
    static void hover(LocalPlayer p) {
        AimJump.stop();
        dashLeft = 0;
        glide = magnet = false;
        drift = null;
        floats(p);
        if (drift != null && Rhythm.normal() != null && Rhythm.normal().y > 0) { // противник
            Vec3 out = Rhythm.normal();
            drift = drift.add(out.x * RECOIL, 0, out.z * RECOIL);
            p.setDeltaMovement(drift);
        }
    }

    private static void floats(LocalPlayer p) {
        dashLeft = 0;
        glide = false;
        p.resetFallDistance();
        if (p.onGround() || water) { // на земле скользит сам
            drift = null;
            return;
        }
        Vec3 v = p.getDeltaMovement();
        if (drift == null) drift = net.chakrajutsu.chakra.TempoFlight.start(v, Rhythm.normal());
        else drift = net.chakrajutsu.chakra.TempoFlight.drift(new Vec3(v.x == 0 ? 0 : drift.x, drift.y, v.z == 0 ? 0 : drift.z));
        p.setDeltaMovement(drift);
    }

    /** Темп пойман в воздухе: прежний рывок кончается, к опоре несёт Rhythm. Сервер не ранит за это касание земли. */
    static void catches(LocalPlayer p) {
        AimJump.stop();
        dashLeft = 0;
        glide = magnet = false;
        cruise = 0;
        p.resetFallDistance();
        PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.TOUCH, 0f));
    }

    /** Чего коснулся, летя в сторону to: нормаль стены или потолка, null — ничего. */
    static Vec3 bumped(LocalPlayer p, Vec3 to) {
        if (p.verticalCollision && !p.verticalCollisionBelow && to.y > 0) return new Vec3(0, -1, 0);
        return p.horizontalCollision ? wallHit(p, to.lengthSqr() < 1.0E-6 ? p.getLookAngle() : to.normalize()) : null;
    }

    /** Удар убил того, к кому летел: несёт дальше с остатком скорости v по пологой дуге, как после рывка. */
    static void flyOn(LocalPlayer p, Vec3 v) {
        double h = v.horizontalDistance(), k = h < 1.0E-4 ? 0 : Math.min(cruiseMax(), h) / h;
        dashLeft = 0;
        cruise = h * k;
        glide = jumped = true;
        glideTicks = 0;
        p.setDeltaMovement(v.x * k, Math.max(p.onGround() ? 0.2 : -1.2, Math.min(0.32, v.y * 0.45)), v.z * k);
    }

    /** Летит рывком, в темпе или бежит на чакре: блок высотой в один не помеха. */
    private static boolean fast(LocalPlayer p) {
        return wallSide < 0 && grabSide < 0 && reachTarget == null && (Rhythm.tempo() || Momentum.active() || dashLeft > 0 || glide || chakraRunning(p));
    }

    /** Медленнее этого (блоков в тик) рывок на уступ не переносит. */
    private static final double LEDGE_DASH = 0.5;

    /** Высота уступа в блок вплотную, куда ведут клавиши (не зажаты — взгляд); 0 — нет. */
    private static double ledgeAhead(LocalPlayer p) {
        Vec3 want = want(p);
        return net.chakrajutsu.chakra.Ledge.ahead(p, p.getBoundingBox(), want.lengthSqr() < 1.0E-4 ? p.getLookAngle() : want);
    }
    /** Сколько блоков за полёт можно подняться над препятствиями (Ledge.lift). */
    private static final double LIFT_BUDGET = 5;
    private static double liftLeft;

    /** Чтобы не упираться на скорости: заранее приподнять траекторию, а ступеньку вплотную — переступить. */
    private static void clearPath(LocalPlayer p) {
        riseOver(p);
        stepAhead(p);
    }

    /**
     * Полёт просчитывается на несколько тиков вперёд. Впереди невысокое препятствие, а приземлиться до него не успеть —
     * траектория плавно поднимается заранее, чтобы пройти над ним. Стена выше Ledge.LIFT_HEIGHT остаётся стеной; рывок вниз
     * и Shift (зацеп) не исправляются.
     */
    private static void riseOver(LocalPlayer p) {
        Vec3 v = p.getDeltaMovement();
        double len = v.horizontalDistance();
        if (liftLeft <= 0 || !fast(p) || inShift || len < net.chakrajutsu.chakra.Ledge.LIFT_FROM || p.isInWater() || p.isFallFlying() || p.onGround() && v.y <= 0
                || dashLeft > 0 && dashVelocity.y < -0.4) return;
        double need = net.chakrajutsu.chakra.Ledge.lift(p, p.getBoundingBox(), v, dashLeft, p.getGravity());
        if (need <= 0 || need <= v.y) return; // 0 — поднимать незачем: падение не трогает
        liftLeft -= need - Math.max(0, v.y);
        p.setDeltaMovement(v.x, need, v.z);
    }

    /**
     * Переступить блок в полёте: ваниль поднимает на ступеньку только с земли, а рывок о неё останавливался бы.
     * Путь следующего тика проверяется кусками меньше блока; на каждом можно подняться не больше чем на блок
     * (склон лесенкой тоже годится), стена в два блока остаётся стеной.
     */
    private static void stepAhead(LocalPlayer p) {
        Vec3 v = p.getDeltaMovement();
        if (!fast(p) || inShift || p.isInWater() || p.isFallFlying() || p.onGround() && v.y <= 0 && v.horizontalDistance() < 0.8) return;
        if (v.horizontalDistance() < net.chakrajutsu.chakra.Ledge.STEP_FROM) return;
        double lift = net.chakrajutsu.chakra.Ledge.step(p, p.getBoundingBox(), v, net.chakrajutsu.chakra.Ledge.STEP_UP, net.chakrajutsu.chakra.Ledge.STEP_MOST);
        if (lift <= 0) return;
        p.setPos(p.getX(), p.getY() + lift, p.getZ());
        if (v.y < 0) p.setDeltaMovement(v.x, 0, v.z);
    }
    /** Свободен ли путь: ящик box проходит сдвиг целиком. */
    private static boolean clear(LocalPlayer p, net.minecraft.world.phys.AABB box, Vec3 move) {
        return net.chakrajutsu.chakra.Ledge.clear(p, box, move);
    }

    /** Выключатель правки «прыжок в стену как в потолок» (0.9.1.7): false — рывок о стену боком обрывается, как в 0.9.1.6. */
    static boolean SLIDE_WALLS = true;
    /** В этом тике рывок скользнул вдоль стены: касание не считается ударом (темп не цепляется за неё и не бьёт о неё). */
    private static boolean slid;

    private static void tickDash(LocalPlayer p) {
        slid = false;
        if (dashLeft <= 0) skim = false;
        if (wallSide >= 0 || grabSide >= 0 || reachTarget != null || water || p.isInWater() || p.isInLava() || ClientState.horror) {
            dashLeft = 0;
            glide = false;
            return;
        }
        if (dashLeft > 0) {
            p.resetFallDistance();
            if (dashFresh) {
                // Только что оттолкнулся от стены: касание её в этом тике рывок не прерывает.
                dashFresh = false;
                p.setDeltaMovement(dashVelocity);
                return;
            }
            boolean blocked = p.horizontalCollision || p.verticalCollision && Math.abs(dashVelocity.y) > 0.3;
            if (blocked && skims(p)) blocked = false;
            // Боком о стену на подъёме — не потолок: скорость в стену долой, вверх и вдоль летит дальше (0.9.1.7), и в темпе тоже: отскок от стены,
            // вдоль которой летишь, даёт окно пролёта (Rhythm.passBy), без остановки. Потолок и зацеп на Shift — как было.
            if (blocked && SLIDE_WALLS && p.horizontalCollision && !(p.verticalCollision && !p.verticalCollisionBelow) && !inShift) {
                Vec3 along = net.chakrajutsu.chakra.Ledge.slide(p, p.getBoundingBox(), dashVelocity);
                if (along != null) {
                    dashVelocity = along;
                    blocked = false;
                    slid = true;
                }
            }
            if (!blocked) dashVelocity = dashVelocity.scale(grow());
            if (--dashLeft > 0 && !blocked) {
                p.setDeltaMovement(dashVelocity);
                return;
            }
            dashLeft = 0;
            if (diving && !blocked) {
                // Рывок вниз кончился раньше, чем земля: летит дальше с той же скоростью.
                p.setDeltaMovement(dashVelocity);
                return;
            }
            if (blocked || inForward == 0 && inStrafe == 0) {
                // Клавиши отпущены — встал как вкопанный (вниз всё же падает дальше).
                p.setDeltaMovement(dashVelocity.x * 0.06, Math.min(0, dashVelocity.y * 0.5), dashVelocity.z * 0.06);
                // Рывок упёрся в уступ высотой в блок: не стоит под ним, а запрыгивает обычным прыжком.
                if (blocked && p.horizontalCollision && !inShift && !Rhythm.tempo() && (inForward != 0 || inStrafe != 0) && ledgeAhead(p) > 0) {
                    p.setDeltaMovement(0, Limbs.VANILLA_JUMP, 0);
                }
                // О стену и потолок в темпе не разбивается — от них отскакивают; на земле решает Rhythm.
                if (!p.onGround() && !(blocked && Rhythm.tempo()) && (p.horizontalCollision || inForward == 0 && inStrafe == 0)) Rhythm.stop();
            } else {
                // Зажаты — несёт дальше по пологой дуге, скорость не падает (tickCruise).
                double h = dashVelocity.horizontalDistance();
                double k = h < 1.0E-4 ? 0 : Math.min(cruiseMax(), h) / h;
                cruise = h * k;
                p.setDeltaMovement(dashVelocity.x * k, Math.max(-1.2, Math.min(0.32, dashVelocity.y * 0.45)), dashVelocity.z * k);
                glide = true;
                glideTicks = 0;
            }
            return;
        }
        if (!glide) return;
        if (p.onGround() || p.horizontalCollision || p.isFallFlying() || inForward == 0 && inStrafe == 0 || ++glideTicks > 40) {
            glide = false;
            return;
        }
        // Пологая дуга: гравитация почти вдвое слабее, воздух почти не тормозит.
        Vec3 v = p.getDeltaMovement();
        double keep = v.horizontalDistance() < 0.8 ? 0.97 / 0.91 : 1.0;
        p.setDeltaMovement(v.x * keep, v.y + p.getGravity() * 0.45 * Limbs.DRAG, v.z * keep);
    }

    /**
     * Ступни соскользнули (Академия): отваливается от стены, сервер засчитывает попытку по высоте. Несколько тиков ЛКМ с кунаем по стене
     * оставляет зарубку — следующая попытка учит сильнее (WallTraining).
     */
    private static void slip(LocalPlayer p, Vec3 out) {
        double climbed = Math.max(0, p.getY() - wallStartY);
        detach(p, out.scale(0.08).add(0, -0.1, 0));
        wallCooldown = SLIP_COOLDOWN;
        slipTicks = SLIP_MARK;
        slipPress = Minecraft.getInstance().options.keyAttack.isDown();
        p.playSound(SoundEvents.BREEZE_SLIDE, 0.5f, 0.9f);
        PacketDistributor.sendToServer(new net.chakrajutsu.network.WallSlipPayload((float) climbed));
        if (p.tickCount - lastHintTick >= 100) {
            lastHintTick = p.tickCount;
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.wall_slips"), true);
        }
    }

    /** Только что соскользнул: свежий ЛКМ с кунаем по блоку — зарубка. */
    private static void tickSlipMark(LocalPlayer p) {
        if (slipTicks <= 0) return;
        slipTicks--;
        Minecraft mc = Minecraft.getInstance();
        boolean press = mc.options.keyAttack.isDown();
        if (press && !slipPress && p.getMainHandItem().getItem() instanceof net.chakrajutsu.item.KunaiItem
                && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            PacketDistributor.sendToServer(new net.chakrajutsu.network.WallMarkPayload(hit.getBlockPos()));
            slipTicks = 0;
        }
        slipPress = press;
    }

    private static boolean ServerConfig_legacy() {
        return net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys();
    }

    private static void detach(LocalPlayer p, Vec3 v) {
        int side = wallSide;
        edge = crest = false;
        wallSide = -1;
        wallDash = 0;
        wall = false;
        jumped = true;
        if (WallState.CLIENT.remove(p.getId()) != null && side >= 0) shiftTo(p, WallState.transition(p, p.position(), side, -1));
        p.setDeltaMovement(v);
        BodyPose.settle(p);
    }

    /**
     * Зацеп: стена в пределах блока по взгляду (угол с её нормалью меньше 60°), на уровне рук — твёрдый блок.
     * Чакра не нужна, ориентация не меняется: персонаж подтягивается к стене и висит вертикально.
     */
    private static boolean startGrab(LocalPlayer p) {
        Direction d = grabSideOf(p);
        return d != null && grabToward(p, d);
    }

    /** Сторона, в которую смотрит (угол с нормалью стены меньше 60°), или null — смотрит вверх, вниз или вкось. */
    private static Direction grabSideOf(LocalPlayer p) {
        Vec3 look = p.getLookAngle();
        double hl = Math.sqrt(look.x * look.x + look.z * look.z);
        if (hl < 0.2) return null;
        Direction d = Direction.getNearest(look.x, 0, look.z);
        return (look.x * d.getStepX() + look.z * d.getStepZ()) / hl < 0.5 ? null : d;
    }

    /** За что держатся руки: настоящая грань блока (не всегда край клетки: забор, ствол, плита), где встать вдоль неё, низ и верх. */
    private record Hold(BlockPos at, double face, double along, double low, double high) {}

    /** Блок на высоте y в стороне d не дальше far от тела, или null. Сначала прямо перед грудью, потом у плеч. */
    private static Hold hold(LocalPlayer p, Direction d, double y, double far) {
        boolean xAxis = d.getAxis() == Direction.Axis.X;
        int step = xAxis ? d.getStepX() : d.getStepZ();
        for (double off : new double[]{0, -0.25, 0.25}) {
            Vec3 from = new Vec3(p.getX() + (xAxis ? 0 : off), y, p.getZ() + (xAxis ? off : 0));
            var hit = p.level().clip(new net.minecraft.world.level.ClipContext(from, from.add(d.getStepX() * (0.3 + far), 0, d.getStepZ() * (0.3 + far)),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || hit.isInside() || hit.getDirection() != d.getOpposite()) continue;
            double face = xAxis ? hit.getLocation().x : hit.getLocation().z;
            if ((face - (xAxis ? p.getX() : p.getZ())) * step < 0.28) continue;
            BlockPos at = hit.getBlockPos();
            AABB box = p.level().getBlockState(at).getCollisionShape(p.level(), at).bounds().move(at);
            double own = xAxis ? p.getZ() : p.getX();
            return new Hold(at, face, off == 0 ? own : xAxis ? beside(own, box.minZ, box.maxZ) : beside(own, box.minX, box.maxX), box.minY, box.maxY);
        }
        return null;
    }

    /** Зацепиться за стену в стороне d, если она в пределах блока: тело вплотную к настоящей грани. */
    private static boolean grabToward(LocalPlayer p, Direction d) {
        Grip g = grip(p, d);
        if (g == null) return false;
        ledge = g.ledge;
        ledgeTop = g.top;
        grabbed(p, d.get2DDataValue(), g.delta, g.at);
        return true;
    }

    /** Куда сдвинется, зацепившись; уступ ли это и где его верх; за какой блок. */
    private record Grip(Vec3 delta, boolean ledge, double top, BlockPos at) {}

    private static Grip grip(LocalPlayer p, Direction d) {
        boolean xAxis = d.getAxis() == Direction.Axis.X;
        int step = xAxis ? d.getStepX() : d.getStepZ();
        for (double far : new double[]{0.1, 1.0}) {
            for (double h : HANDS) {
                // Ниже груди — только падая: прыгая на блок, за его край не хватаются.
                if (h < 1 && p.getDeltaMovement().y > 0) continue;
                Hold k = hold(p, d, p.getY() + h, far);
                if (k == null) continue;
                // Уступ: над блоком свободно на два блока — сверху можно встать. Висим чуть ниже края.
                Vec3 top = xAxis ? new Vec3(k.face + step * 0.1, k.high, k.along) : new Vec3(k.along, k.high, k.face + step * 0.1);
                boolean isLedge = empty(p, top.add(0, 0.5, 0)) && empty(p, top.add(0, 1.5, 0));
                double y = isLedge ? k.high - 1.55 : alignHands(p.getY(), k.low, k.high), out = k.face - step * 0.3001;
                Vec3 delta = (xAxis ? new Vec3(out, y, k.along) : new Vec3(k.along, y, out)).subtract(p.position());
                if (!p.level().noCollision(p, p.getBoundingBox().move(delta).deflate(0.01))) continue;
                return new Grip(delta, isLedge, k.high, k.at);
            }
        }
        return null;
    }

    private static boolean empty(LocalPlayer p, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty();
    }

    /** На какой высоте над ступнями руки находят блок: сначала перед грудью, потом выше и ниже. */
    private static final double[] HANDS = {1.1, 1.5, 0.7, 1.9, 0.3, 2.2};

    /** Высота ступней, при которой руки приходятся на блок с низом by. */
    private static double alignHands(double y, int by) {
        return alignHands(y, by, by + 1);
    }

    private static double alignHands(double y, double low, double high) {
        return high - low < 0.1 ? (low + high) / 2 - 1.1 : Mth.clamp(y, low + 0.05 - 1.1, high - 0.05 - 1.1);
    }

    private static void grabbed(LocalPlayer p, int side, Vec3 delta, BlockPos at) {
        p.setPos(p.position().add(delta));
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        grabSide = side;
        grabTicks = 0;
        grabCtrl = Minecraft.getInstance().options.keySprint.isDown();
        grabJump = Minecraft.getInstance().options.keyJump.isDown();
        PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.WALL_GRAB, 0f));
        BlockState state = p.level().getBlockState(at);
        p.playSound(state.getSoundType(p.level(), at, p).getHitSound(), 0.8f, 0.8f);
        p.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.5f, 1.4f);
        Direction d = WallState.into(side);
        for (int i = 0; i < 12; i++) {
            net.chakrajutsu.effect.Fx.add(p.level(), new BlockParticleOption(ParticleTypes.BLOCK, state), p.getX() + d.getStepX() * 0.3,
                    p.getY() + 1.6 + d.getStepY() * 0.3 + (p.getRandom().nextDouble() - 0.5) * 0.3, p.getZ() + d.getStepZ() * 0.3, 0, -0.05, 0);
        }
    }

    /** Ctrl был зажат ещё до зацепа — в ходьбу по стене переводит только новое нажатие. */
    private static boolean grabCtrl, grabJump;
    /**
     * Притягивание: Shift зажат, взгляд на стену дальше блока (угол с нормалью меньше 60°). С чакрой в ногах (≥6) —
     * рывок к стене до 6…8 блоков (чакра из ног пропорционально расстоянию), без неё — тянется до 3 блоков (мягко,
     * гравитация слабее). Долетел — зацеп; отпустил Shift — обычное падение.
     */
    private static boolean startReach(LocalPlayer p) {
        var hit = sight(p, reachRange(), p.getLookAngle());
        Vec3 target = hit == null ? null : reachPoint(p, p.getLookAngle(), hit, false);
        if (target == null) return false;
        pullTo(p, target, reachDir);
        return true;
    }

    /** Shift нажат уже в воздухе: столько тиков он значит «к блоку, на который смотрю», а не просто «держусь». */
    private static final int AIR_PRESS = 6;
    private static int airPress;
    private static boolean airShift;
    /** Падает, а не в верхней точке прыжка: только тогда рвётся вниз на верх блока. */
    private static final double FALLING = -0.3;
    /** Вместо стороны зацепа: летит на верх блока и встаёт на него. */
    private static final int STAND = 6;

    /** Нажал Shift в падении, глядя на бок или низ блока дальше шага, — рывок к нему под любым углом. Вплотную — обычный зацеп. */
    private static boolean startDashTo(LocalPlayer p, double range) {
        for (Vec3 look : aims(p)) {
            var hit = sight(p, range, look);
            if (hit == null) continue;
            if (hit.getDirection() == Direction.UP) return false; // смотрит на верх — см. startStand
            Vec3 target = reachPoint(p, look, hit, true);
            if (target == null) continue;
            if (target.subtract(p.position()).horizontalDistance() <= 1.0) return false;
            pullTo(p, target, reachDir);
            return true;
        }
        return false;
    }

    /** Взгляд и немного вокруг него: на лету в блок трудно попасть прицелом точно. */
    private static java.util.List<Vec3> aims(LocalPlayer p) {
        java.util.List<Vec3> out = new java.util.ArrayList<>();
        out.add(p.getLookAngle());
        for (double off : new double[]{3, 6}) {
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                out.add(Vec3.directionFromRotation(Mth.clamp((float) (p.getXRot() + off * Math.sin(a)), -90f, 90f), (float) (p.getYRot() + off * Math.cos(a))));
            }
        }
        return out;
    }

    /** Хвататься не за что, а смотрит на верх блока — рывок прямо на него. */
    private static boolean startStand(LocalPlayer p, double range) {
        Vec3 target = standPoint(p, range);
        if (target != null) pullTo(p, target, STAND);
        return target != null;
    }

    /** Докуда достанет рывок к блоку, если отпустить R с зажатым Shift: не ближе притягивания и не дальше самого рывка. */
    private static double releaseRange(LocalPlayer p) {
        float legs = part();
        return legs < Limbs.WALL_MIN ? 0 : Math.max(reachRange(), dashDistance(Limbs.dashLegs(legs, p.getArmorValue())));
    }

    /** Пока копит чакру, смотрит на блок, к которому унесёт отпущенная R: за то, что сбоку, не хватается. */
    private static boolean aimsAtBlock(LocalPlayer p) {
        return sight(p, releaseRange(p), p.getLookAngle()) != null;
    }

    /** Точка на верхе блока под прицелом, где можно встать, или null. */
    private static Vec3 standPoint(LocalPlayer p, double range) {
        for (Vec3 look : aims(p)) {
            var hit = sight(p, range, look);
            if (hit == null) continue;
            if (hit.getDirection() != Direction.UP) return null;
            Vec3 at = hit.getLocation();
            BlockPos on = hit.getBlockPos();
            for (Vec3 feet : new Vec3[]{at, new Vec3(on.getX() + 0.5, at.y, on.getZ() + 0.5)}) {
                if (free(p, feet)) return feet.add(0, 0.02, 0);
            }
        }
        return null;
    }

    private static net.minecraft.world.phys.BlockHitResult sight(LocalPlayer p, double range, Vec3 look) {
        Vec3 eye = p.getEyePosition();
        var hit = p.level().clip(new net.minecraft.world.level.ClipContext(eye, eye.add(look.scale(range)),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? hit : null;
    }

    private static boolean free(LocalPlayer p, Vec3 feet) {
        return p.level().noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(feet).deflate(0.01));
    }

    /** Откуда притягивает: 8 блоков, пока в ногах есть порция на движение, на остатке до 6; 3 без чакры. */
    private static double reachRange() {
        float legs = part();
        if (legs < Limbs.WALL_MIN) return REACH_PLAIN;
        double fill = Math.min(1.0, (legs - Limbs.WALL_MIN) / Math.max(1.0, Limbs.capacity(ClientState.control) - Limbs.WALL_MIN));
        return Math.max(REACH_PLAIN, (REACH_CHAKRA + (REACH_FULL - REACH_CHAKRA) * fill) * swift());
    }

    /**
     * Shift зажат, и персонаж пролетает мимо блока: смотреть на него не нужно. Цепляется за ближайший, когда поравнялся
     * с ним (дальше он только удаляется) или оказался вплотную. Стены позади и прыжок на месте не считаются.
     */
    private static void startPassing(LocalPlayer p) {
        Beside b = nearest(p);
        if (b == null) return;
        // Прямо над головой низ блока, а сбоку ближе ничего нет — повисает на нём.
        if ((b.feet == null || b.dist > 1.0) && startHang(p)) return;
        if (b.feet != null && !(b.dist <= 1.0 && grabToward(p, b.side))) pullTo(p, b.feet, b.side.get2DDataValue());
    }

    /** Ближайшая стена, мимо которой пролетает: где окажутся ступни (null — нет такой), с какой она стороны и как далеко. */
    private record Beside(Vec3 feet, Direction side, double dist) {}

    private static Beside nearest(LocalPlayer p) {
        Vec3 v = new Vec3(p.getDeltaMovement().x, 0, p.getDeltaMovement().z);
        if (v.length() < PASS_SPEED) return null;
        Vec3 dir = v.normalize(), hands = p.position().add(0, 1.1, 0);
        double range = reachRange(), best = range;
        Vec3 target = null;
        Direction side = null;
        int r = (int) Math.ceil(range) + 1;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = Mth.floor(p.getY() + (p.getDeltaMovement().y > 0 ? 1.1 : 0.3)); y <= Mth.floor(p.getY() + 2.2); y++)
        for (int x = Mth.floor(p.getX()) - r; x <= Mth.floor(p.getX()) + r; x++) {
            for (int z = Mth.floor(p.getZ()) - r; z <= Mth.floor(p.getZ()) + r; z++) {
                var shape = p.level().getBlockState(at.set(x, y, z)).getCollisionShape(p.level(), at);
                if (shape.isEmpty()) continue;
                var box = shape.bounds().move(x, y, z);
                for (Direction out : Direction.Plane.HORIZONTAL) {
                    boolean xAxis = out.getAxis() == Direction.Axis.X;
                    double face = out == Direction.EAST ? box.maxX : out == Direction.WEST ? box.minX : out == Direction.SOUTH ? box.maxZ : box.minZ;
                    if (((xAxis ? p.getX() : p.getZ()) - face) * (xAxis ? out.getStepX() : out.getStepZ()) < 0.29) continue;
                    Vec3 feet = xAxis ? new Vec3(face + out.getStepX() * 0.3001, alignHands(p.getY(), y), beside(p.getZ(), box.minZ, box.maxZ))
                            : new Vec3(beside(p.getX(), box.minX, box.maxX), alignHands(p.getY(), y), face + out.getStepZ() * 0.3001);
                    // Только та сторона, мимо которой пролетает, а не торец за углом.
                    if (Math.abs(xAxis ? feet.z - p.getZ() : feet.x - p.getX()) > Math.max(0.6, v.length() * 0.6)) continue;
                    Vec3 to = feet.subtract(p.position());
                    double dist = to.length();
                    if (dist >= best) continue;
                    double ahead = dist < 1.0E-3 ? 0 : to.dot(dir) / dist;
                    if (ahead < -0.4 || ahead > 0.3 && dist > 1.0) continue;
                    if (!p.level().noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(feet).deflate(0.01))) continue;
                    if (p.level().clip(new net.minecraft.world.level.ClipContext(hands, feet.add(0, 1.1, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                            net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
                    best = dist;
                    target = feet;
                    side = out.getOpposite();
                }
            }
        }
        return new Beside(target, side, best);
    }

    /** Подсказка у прицела: Shift сейчас притянет к этой стене (Direction 2D или потолок), −1 — не к чему (ShiftHint). */
    private static int grabHint = -1;

    static int grabHint() {
        return grabHint;
    }

    /**
     * Стоит на стене (не на потолке) и смотрит на блок, на грани которого стоит, или на соседний в той же плоскости в пределах руки:
     * Shift + ПКМ — зацеп за него, как обычный зацеп Shift (хозяин 25.12). null — не выйдет.
     */
    static BlockPos wallGrabTarget(LocalPlayer p) {
        // Не held(): он правда и тогда, когда стоишь на стене, — из-за этого в 0.9.0.17 зацеп со стены не срабатывал никогда.
        if (wallSide < 0 || !inShift || grabSide >= 0 || reachTarget != null || SealWheel.active() || TargetDash.active() || AimJump.active()) return null;
        if (!(Minecraft.getInstance().hitResult instanceof net.minecraft.world.phys.BlockHitResult hit) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        Direction in = wallSide == WallState.CEILING ? Direction.UP : WallState.into(wallSide);
        if (hit.getDirection() != in.getOpposite()) return null; // грань этой стены (потолка), наружу
        BlockPos at = hit.getBlockPos(), under = BlockPos.containing(p.position().add(in.getStepX() * 0.5, in.getStepY() * 0.5, in.getStepZ() * 0.5));
        boolean samePlane = in.getAxis() == Direction.Axis.X ? at.getX() == under.getX() : in.getAxis() == Direction.Axis.Z ? at.getZ() == under.getZ() : at.getY() == under.getY();
        return samePlane && Vec3.atCenterOf(at).distanceTo(p.position()) <= WALL_GRAB_REACH ? at : null;
    }

    private static final double WALL_GRAB_REACH = 2.6;

    /** Shift + ПКМ на стене: сойти со стены и зацепиться за неё; true — зацепился (ПКМ больше ничего не делает). */
    static boolean wallGrab(LocalPlayer p) {
        if (wallGrabTarget(p) == null) return false;
        if (wallSide == WallState.CEILING) return ceilingGrab(p);
        Direction in = WallState.into(wallSide);
        // Сначала примерить: встав со стены (то же место, что даст detach), найдут ли руки грань. Не нашли — стоит на стене, как стоял.
        Vec3 was = p.position(), off = WallState.transition(p, was, wallSide, -1);
        AABB box = p.getBoundingBox();
        p.setPos(off.x, off.y, off.z);
        Grip g;
        try {
            g = grip(p, in);
        } finally {
            p.setPos(was.x, was.y, was.z);
            p.setBoundingBox(box);
        }
        if (g == null) return false;
        detach(p, Vec3.ZERO);
        return grabToward(p, in);
    }

    /** Shift + ПКМ на потолке: повиснуть на руках под ним, как обычный вис (startHang). */
    private static boolean ceilingGrab(LocalPlayer p) {
        Vec3 was = p.position(), off = WallState.transition(p, was, WallState.CEILING, -1);
        AABB box = p.getBoundingBox();
        p.setPos(off.x, off.y, off.z);
        Grip g;
        try {
            g = hangOn(p);
        } finally {
            p.setPos(was.x, was.y, was.z);
            p.setBoundingBox(box);
        }
        if (g == null) return false;
        detach(p, Vec3.ZERO);
        return startHang(p);
    }

    /** Столько тиков в воздухе — уже полёт, а не шаг со ступеньки. */
    private static final int ALOFT = 3;
    private static int aloft;

    /** В воздухе и ни за что не держится: нажатый сейчас Shift сработал бы (те же условия, что в tickWall). */
    private static boolean hints(LocalPlayer p) {
        aloft = p.onGround() || water ? 0 : aloft + 1;
        return aloft >= ALOFT && !inShift && !held() && wallCooldown == 0 && !p.isInWater() && !p.isInLava() && !p.isFallFlying()
                && !AimJump.active() && !TargetDash.active() && !ClientState.horror && !SealWheel.active();
    }

    /** К чему притянет Shift, нажатый сейчас: те же попытки и в том же порядке, что в tickWall, но без самого зацепа. */
    private static int grabSideHint(LocalPlayer p) {
        boolean fresh = part() >= Limbs.WALL_MIN && !ClientEvents.charging();
        if (fresh) {
            for (Vec3 look : aims(p)) {
                var hit = sight(p, reachRange(), look);
                if (hit == null) continue;
                if (hit.getDirection() == Direction.UP) break;
                Vec3 target = reachPoint(p, look, hit, true);
                if (target == null) continue;
                if (target.subtract(p.position()).horizontalDistance() > 1.0) return reachDir;
                break;
            }
        }
        if (p.getXRot() < -35f && hangOn(p) != null) return WallState.CEILING;
        Direction ahead = grabSideOf(p);
        if (ahead != null && grip(p, ahead) != null) return ahead.get2DDataValue();
        var hit = sight(p, reachRange(), p.getLookAngle());
        if (hit != null && reachPoint(p, p.getLookAngle(), hit, false) != null) return reachDir;
        Beside b = nearest(p);
        if (b != null) {
            if ((b.feet == null || b.dist > 1.0) && hangOn(p) != null) return WallState.CEILING;
            if (b.feet != null) return b.side.get2DDataValue();
        }
        return fresh && p.getDeltaMovement().y <= FALLING && standPoint(p, reachRange()) != null ? STAND : -1;
    }

    /** Напротив блока, не за его углом. */
    private static double beside(double v, double min, double max) {
        return max - min < 0.6 ? (min + max) / 2 : Mth.clamp(v, min + 0.3, max - 0.3);
    }

    private static void pullTo(LocalPlayer p, Vec3 target, int side) {
        float legs = part();
        boolean chakra = legs >= Limbs.WALL_MIN;
        reachSide = side;
        reachTarget = target;
        reachTicks = 0;
        reachLeft = Double.MAX_VALUE;
        reachFast = chakra;
        MoveAnim.play(MoveAnim.DASH);
        if (chakra) {
            // Как рывок: на полную его длину уходит вся порция.
            float used = (float) Math.max(Limbs.BOOST_MIN, legs * Math.min(1, target.distanceTo(p.position()) / releaseRange(p)));
            boost(p, MoveBoostPayload.DASH, used);
        }
    }

    private static int reachDir;

    /** Точка зацепа (ступни) на стене или под блоком, куда попал луч взгляда, или null. any — под любым углом и у любого края блока. */
    private static Vec3 reachPoint(LocalPlayer p, Vec3 look, net.minecraft.world.phys.BlockHitResult hit, boolean any) {
        BlockPos on = hit.getBlockPos();
        Direction face = hit.getDirection();
        if (face == Direction.DOWN) {
            Vec3 under = hit.getLocation().add(0, -HANG, 0);
            if (!p.level().noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(under).deflate(0.01))) return null;
            reachDir = WallState.CEILING;
            return under;
        }
        if (face == Direction.UP) return null;
        if (!any && -(look.x * face.getStepX() + look.z * face.getStepZ()) < 0.5) return null;
        Vec3 at = hit.getLocation();
        if (any) {
            // Руки ложатся на блок на той высоте и в том месте, где телу хватает места.
            boolean xAxis = face.getAxis() == Direction.Axis.X;
            for (double side : new double[]{xAxis ? at.z : at.x, (xAxis ? on.getZ() : on.getX()) + 0.5}) {
                for (double h : HANDS) {
                    Vec3 feet = xAxis ? new Vec3(at.x + face.getStepX() * 0.3001, at.y - h, side) : new Vec3(side, at.y - h, at.z + face.getStepZ() * 0.3001);
                    if (!free(p, feet)) continue;
                    reachDir = face.getOpposite().get2DDataValue();
                    return feet;
                }
            }
            return null;
        }
        Vec3 feet = new Vec3(at.x + face.getStepX() * 0.3001, at.y - 1.1, at.z + face.getStepZ() * 0.3001);
        if (!p.level().noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(feet).deflate(0.01))) return null;
        reachDir = face.getOpposite().get2DDataValue();
        return feet;
    }

    private static double reachLeft;
    private static final double STAND_ABOVE = 1.7;

    private static void tickReach(LocalPlayer p) {
        reachTicks++;
        boolean stand = reachSide == STAND;
        Direction d = stand ? Direction.DOWN : WallState.into(reachSide);
        Vec3 to = reachTarget.subtract(p.position());
        double dist = to.length();
        // Задел что-то по пути, но приближается — летит дальше.
        boolean stuck = p.horizontalCollision && reachTicks > 1 && dist > reachLeft - 0.05;
        reachLeft = dist;
        // Индикатор без цифр: свечение на точке зацепа (синее — с чакрой, белое — без).
        if (p.tickCount % 2 == 0) {
            Vec3 at = reachTarget.add(d.getStepX() * 0.3, d == Direction.UP ? HANG : stand ? 0.1 : 1.1, d.getStepZ() * 0.3);
            net.chakrajutsu.effect.Fx.add(p.level(), reachFast ? net.chakrajutsu.effect.ModParticles.CHAKRA.get() : ParticleTypes.END_ROD, at.x, at.y, at.z, 0, 0, 0);
        }
        if (stand && (dist < 0.1 || p.onGround())) {
            // Встал на блок: рывок гаснет на нём. Последний шаг — обычным движением, чтобы сервер не возвращал назад.
            p.setDeltaMovement(0, -0.08, 0);
            p.resetFallDistance();
            reachTarget = null;
            return;
        }
        if (dist < 0.4 || stuck) {
            // Последний шаг — ровно в точку зацепа: руки напротив блока, а не рядом с ним.
            if (dist < 0.4 && p.level().noCollision(p, p.getBoundingBox().move(to).deflate(0.01))) p.setPos(reachTarget);
            reachTarget = null;
            p.setDeltaMovement(p.getDeltaMovement().multiply(1, p.getDeltaMovement().y > 0 ? 0 : 1, 1));
            if (inShift && !(d == Direction.DOWN) && !(d == Direction.UP ? startHang(p) : grabToward(p, d))) {
                p.setDeltaMovement(p.getDeltaMovement().scale(0.3));
                wallCooldown = 8; // ухватиться не за что — не тянет снова и снова
            }
            return;
        }
        if (!inShift || p.onGround() || p.isInWater() || reachTicks > 40) {
            reachTarget = null; // отпустил Shift или не долетел — обычное падение
            return;
        }
        if (stand && to.horizontalDistance() > 0.01 && to.y < -STAND_ABOVE) {
            // Сперва над местом посадки, потом прямо вниз: у самой земли присевшего (Shift) сервер вбок не пускает.
            to = to.add(0, STAND_ABOVE, 0);
            dist = to.length();
        }
        double speed = reachFast ? Math.min(2.0 * swift(), dist) : Math.min(0.35, dist);
        Vec3 v = to.scale(speed / dist);
        if (!reachFast) v = v.add(0, -0.03 * Math.min(1, reachTicks / 10.0), 0); // тянется: гравитация действует, но слабее
        p.setDeltaMovement(v);
        p.resetFallDistance();
    }

    /** Висит у стены от ~2,5 с у новичка до ~7,5 с (Access.hangTicks: ловкость и телесная сила), можно вертеть камерой и копить чакру. Пробел — рывок, отпустил Shift — падает. */
    private static void tickGrab(LocalPlayer p) {
        Direction d = WallState.into(grabSide);
        Vec3 out = WallState.out(grabSide);
        boolean under = grabSide == WallState.CEILING;
        if (climbTicks >= 0) {
            // Взбирается на уступ: сначала подтягивается вверх вдоль стены, потом переносит себя на край.
            climbTicks++;
            float t = Math.min(1f, climbTicks / (float) CLIMB_TIME);
            double up = Math.min(1.0, t / 0.6), fwd = Math.max(0.0, (t - 0.6) / 0.4);
            Vec3 pos = new Vec3(Mth.lerp(fwd, climbFrom.x, climbTo.x), Mth.lerp(up, climbFrom.y, climbTo.y + 0.05), Mth.lerp(fwd, climbFrom.z, climbTo.z));
            p.setPos(pos);
            p.setDeltaMovement(Vec3.ZERO);
            p.resetFallDistance();
            if (t >= 1f) {
                climbTicks = -1;
                p.setPos(climbTo);
                endGrab(p, Vec3.ZERO);
                p.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.5f, 1.1f);
            }
            return;
        }
        grabTicks++;
        boolean xAxis = d.getAxis() == Direction.Axis.X;
        int step = xAxis ? d.getStepX() : d.getStepZ();
        int column = Mth.floor((xAxis ? p.getX() : p.getZ()) + step * 0.31);
        boolean holds = under ? solidAbove(p, p.position().add(0, HANG, 0)) : solid(p, xAxis, column, ledge ? ledgeTop - 0.05 : p.getY() + 1.1);
        if (p.onGround() || water || p.isInWater() || !holds) {
            endGrab(p, p.getDeltaMovement());
            return;
        }
        // Обезьяна с зарядом держит, пока в ней есть чакра (сервер её тратит); без неё — быстро соскальзывает.
        if (grabTicks > (StanceMove.monkey() ? Integer.MAX_VALUE : GRAB_SLIP)) {
            // Руки устали — соскальзывает (и сразу снова не цепляется).
            endGrab(p, new Vec3(0, -0.15, 0));
            wallCooldown = 30;
            p.playSound(SoundEvents.GRAVEL_STEP, 0.4f, 1.3f);
            return;
        }
        boolean ctrl = Minecraft.getInstance().options.keySprint.isDown();
        if (ctrl && !grabCtrl && walkFromGrab(p, d)) return;
        grabCtrl = ctrl;
        // Пробел нажат заново (а не держится ещё с прыжка) — рывок, даже если Shift отпущен в этот же миг.
        boolean jump = Minecraft.getInstance().options.keyJump.isDown();
        if (jump && !grabJump) {
            letGo(p, out, under);
            return;
        }
        grabJump = jump;
        if (!inShift && ledge && lookingAtLedge(p, d)) {
            // Взгляд на уступ — взбирается наверх (чакра не тратится).
            boolean xAxisL = d.getAxis() == Direction.Axis.X;
            int stepL = xAxisL ? d.getStepX() : d.getStepZ();
            double face = (xAxisL ? p.getX() : p.getZ()) + stepL * 0.3001;
            double onTop = face + stepL * 0.32;
            Vec3 to = xAxisL ? new Vec3(onTop, ledgeTop, p.getZ()) : new Vec3(p.getX(), ledgeTop, onTop);
            if (p.level().noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(to).deflate(0.01))) {
                climbFrom = p.position();
                climbTo = to;
                climbTicks = 0;
                p.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.5f, 0.8f);
                p.playSound(SoundEvents.STONE_STEP, 0.4f, 1.0f);
                return;
            }
        }
        if (!inShift) { // просто отцепился
            endGrab(p, new Vec3(0, -0.1, 0));
            return;
        }
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
    }

    /**
     * Пробел на зацепе — рывок, без чакры слабый, с чакрой как Ctrl-рывок. Смотришь вверх — вертикально вверх вдоль стены;
     * в стену — отталкивается вверх и в обратную сторону; вниз — только если смотришь вниз; иначе — по взгляду.
     */
    private static void letGo(LocalPlayer p, Vec3 out, boolean under) {
        Vec3 look = p.getLookAngle();
        float pitch = p.getXRot(), legs = part();
        boolean down = pitch >= 45f;
        Vec3 dir;
        if (under) {
            // Вверх блок не пускает: вдоль него, куда смотришь.
            dir = look.y > -0.1 ? new Vec3(look.x, -0.1, look.z) : look;
            if (!down && look.horizontalDistance() < 0.25) {
                endGrab(p, new Vec3(0, -0.1, 0));
                return;
            }
        } else if (down) {
            dir = new Vec3(look.x, 0, look.z);
            dir = dir.add(out.scale(0.15 - Math.min(0, dir.dot(out)))).add(0, look.y, 0);
        } else if (pitch <= -50f) {
            clearCorner(p);
            dir = headroom(p, 1) < 0.6 ? out : new Vec3(0, 1, 0); // над головой блок: вверх некуда, отталкивается назад
        } else {
            double away = look.dot(out), hl = Math.max(1.0E-4, look.horizontalDistance());
            if (away / hl < -0.35) {
                Vec3 back = new Vec3(look.x, 0, look.z).add(out.scale(-2 * away)).scale(1 / hl);
                dir = back.add(0, 1.2, 0);
            } else {
                dir = away < 0.3 ? look.add(out.scale(0.3 - away)) : look;
            }
        }
        dir = dir.normalize();
        if (legs < Limbs.BOOST_MIN) {
            endGrab(p, underRoof(p, dir, 2, 4).scale(0.5));
            MoveAnim.play(MoveAnim.KICK);
            p.playSound(SoundEvents.BREEZE_JUMP, 0.3f, 1.5f);
            return;
        }
        endGrab(p, Vec3.ZERO);
        float used = legs;
        if (down) startDive(p, dir, legs, true, 1);
        else used = startDash(p, dir, legs, 1.0, true);
        boost(p, down ? MoveBoostPayload.DASH_DOWN : MoveBoostPayload.WALL_JUMP, used);
    }

    /** Ctrl на зацепе: с чакрой в ногах встаёт на стену или потолок и идёт по ним. */
    private static boolean walkFromGrab(LocalPlayer p, Direction d) {
        if (surfaceLegs() < Limbs.WALL_MIN) return false;
        if (!wallControl()) { // висеть можно и без контроля, а встать и пойти — нет
            hintWall(p);
            return false;
        }
        int side = grabSide;
        if (side == WallState.CEILING) {
            Vec3 to = WallState.transition(p, p.position(), -1, side);
            if (!solidAbove(p, to) || !p.level().noCollision(p, WallState.box(to, side).deflate(0.01))) return false;
        } else {
            Vec3 feet = WallState.onWall(p.position(), side);
            boolean stone = false;
            for (double dy : new double[]{-0.25, 0.25}) {
                BlockPos at = BlockPos.containing(feet.x + d.getStepX() * 0.5, feet.y + dy, feet.z + d.getStepZ() * 0.5);
                stone |= !p.level().getBlockState(at).getCollisionShape(p.level(), at).isEmpty();
            }
            if (!stone || !roomOnWall(p, d)) return false;
        }
        endGrab(p, Vec3.ZERO);
        wallCooldown = 0;
        attach(p, side);
        hintConcentration(p);
        p.playSound(SoundEvents.STONE_STEP, 0.5f, 1.1f);
        return true;
    }

    /** Взгляд на уступ: горизонтально к стене ±50°, вверх не круче 30°, вниз до 60°. */
    private static boolean lookingAtLedge(LocalPlayer p, Direction d) {
        Vec3 look = p.getLookAngle();
        double hl = Math.sqrt(look.x * look.x + look.z * look.z);
        float pitch = p.getXRot();
        return hl > 0.05 && (look.x * d.getStepX() + look.z * d.getStepZ()) / hl >= Math.cos(Math.toRadians(50)) && pitch >= -30f && pitch <= 60f;
    }

    /** Бежит на чакре в ногах: спринт, ввод вперёд, в ногах есть чакра. */
    private static boolean chakraRunning(LocalPlayer p) {
        return p.isSprinting() && inForward > 0 && legs() > 1f;
    }

    /**
     * Бег с чакрой в ногах: заходит на блоки до 1 высотой без прыжка; сошёл с края (не прыгал) — тянет к земле
     * (гравитация ×2,5 до приземления, приземление мягче), рывок в воздухе в это время не срабатывает.
     * Перестал бежать — магнит выключается.
     */
    private static void tickRun(LocalPlayer p) {
        if (p.onGround() || water || wallSide >= 0 || grabSide >= 0 || p.isInWater()) {
            jumped = false;
            magnet = false;
            springFrom = -1;
            AirDash.restore();
            if (dashLeft <= 0 && !glide) chakraAir = false;
        }
        if (!Rhythm.running()) chakraChain = false;
        boolean running = chakraRunning(p) && wallSide < 0 && grabSide < 0;
        var step = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
        if (step != null) {
            if (running || fast(p)) {
                step.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(STEP_ID, 0.45,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
            } else if (step.hasModifier(STEP_ID)) {
                step.removeModifier(STEP_ID);
            }
        }
        if (p.onGround() || water || wallSide >= 0 || grabSide >= 0 || reachTarget != null || p.isInWater() || p.isFallFlying()
                || p.getAbilities().flying) return;
        // Тянет к земле, только если она близко (не глубже Reach.MAGNET_DEPTH) и это не лава, огонь или магма: глубже — обычное падение, вниз — рывком.
        boolean safe = net.chakrajutsu.chakra.Reach.magnetSafe(p.level(), p.position(), net.chakrajutsu.chakra.Reach.MAGNET_DEPTH);
        if (!magnet && running && !jumped && p.getDeltaMovement().y < 0 && !Rhythm.holding() && safe) {
            magnet = true;
            PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.MAGNET, 0f));
        }
        if (magnet && (!running || !safe)) magnet = false;
        if (magnet) {
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, Math.max(-3.0, v.y - p.getGravity() * 1.5 * Limbs.DRAG), v.z);
        }
    }

    /** Через сколько тиков (не больше most) ступни коснутся пола, если лететь как сейчас; −1 — не коснутся или это стена. */
    static int landsIn(LocalPlayer p, int most) {
        Vec3 pos = p.position(), v = p.getDeltaMovement();
        for (int i = 1; i <= most; i++) {
            Vec3 next = pos.add(v);
            var hit = p.level().clip(new net.minecraft.world.level.ClipContext(pos, next.add(0, -0.05, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, p));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) return hit.getDirection() == Direction.UP ? i : -1;
            pos = next;
            v = new Vec3(v.x, (v.y - p.getGravity()) * Limbs.DRAG, v.z);
        }
        return -1;
    }

    /** Перекат: Shift у самой земли; на касании — кувырок вперёд, скорость сохраняется. */
    private static void tickRoll(LocalPlayer p) {
        if (rollLeft > 0) rollLeft--;
        boolean air = !p.onGround() && !water && !p.isInWater() && !p.isInLava() && !p.isFallFlying() && !held() && !p.onClimbable();
        if (!air) {
            if (rollPending && p.onGround() && inShift && !water && !p.isInWater()) startRoll(p);
            else if (inShift && water && wasAir && !p.isInWater() && (lastFall >= ROLL_FALL || planned.horizontalDistance() >= ROLL_SPEED)) waterSlide(p);
            rollPending = false;
            wasAir = false;
            return;
        }
        wasAir = true;
        lastFall = p.fallDistance;
        if (rollPending || !inShift || AimJump.active() || TargetDash.active() || AirCam.active(p) || ClientState.faint) return;
        Vec3 v = p.getDeltaMovement();
        if (p.fallDistance < ROLL_FALL && v.horizontalDistance() < ROLL_SPEED) return;
        if (landsIn(p, ROLL_LEAD) < 0) return;
        rollPending = true;
        p.resetFallDistance();
        PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.ROLL, 0f));
    }

    /** Приземлился на воду с Shift: вместо кувырка — слайд по поверхности, за спиной волны клином, из-под ног брызги веером (их рассылает сервер). */
    private static boolean wasAir;
    private static float lastFall;

    private static void waterSlide(LocalPlayer p) {
        Vec3 flat = new Vec3(planned.x, 0, planned.z);
        double speed = Math.max(flat.length(), ROLL_SPEED);
        slideDir = flat.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, p.getYRot()) : flat.normalize();
        slideSpeed = Math.min(net.chakrajutsu.chakra.ServerConfig.waterSlideMost(), speed * net.chakrajutsu.chakra.ServerConfig.waterSlideBoost()); // по воде — очень быстро (0.9.0.10)
        slideLeft = SLIDE_TIME;
        p.resetFallDistance();
        Momentum.stop();
        MoveAnim.play(MoveAnim.SLIDE);
        p.setForcedPose(net.minecraft.world.entity.Pose.SLIDING);
        PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.SLIDE, 1f));
        p.playSound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.6f, 1.1f);
    }

    private static void startRoll(LocalPlayer p) {
        Vec3 flat = new Vec3(planned.x, 0, planned.z);
        double speed = flat.length();
        if (speed < ROLL_STILL) { // прыгнул ровно вверх: кувырка нет — мягко садится на корточки (Shift и так зажат), падение уже погашено
            p.playSound(SoundEvents.PLAYER_SMALL_FALL, 0.5f, 0.9f);
            return;
        }
        flat = flat.normalize();
        rollLeft = ROLL_TIME;
        Momentum.roll(flat, speed);
        MoveAnim.play(MoveAnim.ROLL);
        p.playSound(SoundEvents.PLAYER_SMALL_FALL, 0.7f, 0.8f);
        BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
        var ground = p.level().getBlockState(under);
        if (!ground.isAir()) for (int i = 0; i < 8; i++)
            net.chakrajutsu.effect.Fx.add(p.level(), new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground), p.getX() + (p.getRandom().nextDouble() - 0.5) * 0.6,
                    p.getY() + 0.1, p.getZ() + (p.getRandom().nextDouble() - 0.5) * 0.6, flat.x * 0.15, 0.05, flat.z * 0.15);
    }

    /** Подкат: Shift на бегу; лежит SLIDE_TIME тиков, под низким потолком — пока не выйдет или не встанет скорость. */
    private static void tickSlide(LocalPlayer p, boolean press) {
        if (slideJumpLeft > 0) slideJumpLeft--;
        if (slideLeft > 0) slideJumpLeft = net.chakrajutsu.chakra.ServerConfig.slideJumpTicks() + 1;
        if (slideLeft > 0) {
            boolean roof = !p.level().noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(p.position()).deflate(0.01));
            slideLeft--;
            slideSpeed *= roof ? SLIDE_ROOF_KEEP : water ? net.chakrajutsu.chakra.ServerConfig.waterSlideKeep() : SLIDE_KEEP;
            if (roof && slideLeft == 0) slideLeft = 1;
            if (p.horizontalCollision || !p.onGround() && !water && !roof || slideSpeed < SLIDE_END || p.isInWater() || held() || ClientState.faint) slideLeft = 0;
            if (slideLeft > 0) {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(slideDir.x * slideSpeed, v.y, slideDir.z * slideSpeed);
                if (p.tickCount % 2 == 0) slideDust(p);
            } else endSlide(p);
            return;
        }
        if (!press || !p.onGround() && !water || p.isInWater() || held() || !p.isSprinting() || strode < SLIDE_MIN || Duel.active() || ClientEvents.charging()
                || AimJump.active() || TargetDash.active() || ClientState.faint || ClientState.horror) return;
        Vec3 flat = new Vec3(p.getX() - p.xo, 0, p.getZ() - p.zo);
        slideDir = flat.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, p.getYRot()) : flat.normalize();
        double base = Math.max(strode, Momentum.active() ? planned.horizontalDistance() : 0);
        slideSpeed = water ? Math.min(net.chakrajutsu.chakra.ServerConfig.waterSlideMost(), base * net.chakrajutsu.chakra.ServerConfig.waterSlideBoost())
                : Math.min(SLIDE_MOST, base * SLIDE_BOOST);
        slideLeft = SLIDE_TIME;
        Momentum.stop();
        MoveAnim.play(MoveAnim.SLIDE);
        p.setForcedPose(net.minecraft.world.entity.Pose.SLIDING);
        PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.SLIDE, 1f));
        p.playSound(SoundEvents.BREEZE_SLIDE, 0.6f, 0.9f);
    }

    private static void endSlide(LocalPlayer p) {
        slideLeft = 0;
        PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.SLIDE, 0f));
        if (inForward > 0) p.setSprinting(true);
    }

    private static void slideDust(LocalPlayer p) {
        var ground = p.level().getBlockState(BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ()));
        if (ground.isAir() || !ground.getFluidState().isEmpty()) return;
        for (int i = 0; i < 3; i++)
            net.chakrajutsu.effect.Fx.add(p.level(), new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground), p.getX() + (p.getRandom().nextDouble() - 0.5) * 0.5,
                    p.getY() + 0.05, p.getZ() + (p.getRandom().nextDouble() - 0.5) * 0.5, -slideDir.x * 0.1, 0.06, -slideDir.z * 0.1);
    }

    /**
     * Старый отскок от стены (eb4724b … 05b793f, до темпа и зацепа на Shift), возвращён в 0.9.1.7 по просьбе автора: прыжок в воздухе,
     * касаясь стены боком, — летишь туда, куда смотришь (0,8 скорости прыжка по взгляду и 0,4 вверх). Скорость — как была тогда:
     * прибавка высоты 1,5 блока при BOOST_MIN и 3 при полных ногах (без нынешних JUMP_LEAST и ловкости); расход — порция ног, как у прыжка.
     * Сколько раз подряд — не ограничено, как раньше. Темп (Rhythm.ready) и отскок от противника идут первыми.
     * Автор 26.12 (карточка): «Без стойки» — работает у всех и всегда, даже без чакры в ногах. Без чакры (меньше BOOST_MIN) — бесплатно и слабо,
     * как ванильный прыжок: по взгляду FREE_KICK · 0,8, вверх не меньше FREE_KICK; от одной стены один раз, пока не коснулся земли или другой стены.
     */
    static boolean WALL_KICK = true;
    /** Без чакры: скорость по взгляду (× 0,8) и вверх (автор 27.12: был 0,42 — выходило выше обычного прыжка и выше Тигра). */
    static final double FREE_KICK = 0.42, FREE_KICK_UP = 0.30;
    /** С чакрой вверх не меньше обычного прыжка (на самой малой порции) и растёт с порцией; взгляд в стену или вниз подъём не гасит. */
    static final double KICK_UP_LEAST = 0.42;
    /**
     * Сколько тиков после прыжка с земли отскока нет (автор 27.12, «прыгаешь идя в стену — не даёт подпрыгнуть»): в тик прыжка у стены
     * уже не на земле, упёрся в стену, и пробел нажат заново, — отскок срабатывал сразу и подменял прыжок. Только новое нажатие уже в полёте.
     */
    static final int KICK_AFTER_JUMP = 4;
    private static int kickDelay;
    /** Стена последнего бесплатного отскока (нормаль и плоскость), null — можно от любой. */
    private static String freeWall;

    /** Единственное место условия стойки для старого отскока от стены: без стойки (выключатель WALL_KICK). */
    static boolean wallKickStance() {
        return WALL_KICK;
    }

    /** Какой стены касается боком: нормаль и плоскость одной строкой; null — ни одной. */
    static String wallKey(LocalPlayer p) {
        var box = p.getBoundingBox();
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            if (p.level().noCollision(p, box.move(d.getStepX() * 0.06, 0, d.getStepZ() * 0.06))) continue;
            double plane = d.getAxis() == net.minecraft.core.Direction.Axis.X ? (d.getStepX() > 0 ? box.maxX : box.minX) : (d.getStepZ() > 0 ? box.maxZ : box.minZ);
            return d.getName() + Math.round(plane * 16);
        }
        return null;
    }

    /** Каждый тик: земля или другая стена снова разрешают бесплатный отскок. */
    private static void wallTouch(LocalPlayer p) {
        if (freeWall == null) return;
        if (p.onGround()) {
            freeWall = null;
            return;
        }
        if (p.horizontalCollision) {
            String now = wallKey(p);
            if (now != null && !now.equals(freeWall)) freeWall = null;
        }
    }

    static double wallKickSpeed(float legs) {
        // Формула c66bdae: нынешний jumpExtra ниже LOW_KNEE идёт по другой кривой, здесь — прежняя прямая от BOOST_MIN до BASE_CAP.
        double f = Math.max(0, (legs - Limbs.BOOST_MIN) / (Limbs.BASE_CAP - Limbs.BOOST_MIN));
        return Limbs.velocityFor(Limbs.apex(Limbs.VANILLA_JUMP) + Limbs.JUMP_EXTRA_MIN + (Limbs.JUMP_EXTRA_FULL - Limbs.JUMP_EXTRA_MIN) * f);
    }

    private static boolean wallKick(LocalPlayer p) {
        if (!wallKickStance() || kickDelay > 0 || p.onGround() || !p.horizontalCollision || wallSide >= 0 || grabSide >= 0 || water || p.isInWater() || p.isInLava()
                || p.isFallFlying() || p.onClimbable() || held() || ClientState.faint || ClientState.horror) return false;
        float legs = part();
        if (legs < Limbs.BOOST_MIN) { // без чакры: слабо, бесплатно, от этой стены один раз
            String wall = wallKey(p);
            if (wall == null || wall.equals(freeWall)) return false;
            freeWall = wall;
            Vec3 v = p.getLookAngle().scale(FREE_KICK * 0.8);
            p.setDeltaMovement(v.x, Math.max(FREE_KICK_UP, v.y), v.z);
            p.resetFallDistance();
            dashLeft = 0;
            glide = false;
            jumped = true;
            PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.TOUCH, 0f)); // сервер: падение с нуля, как у касания стены
            return true;
        }
        double speed = wallKickSpeed(legs);
        Vec3 look = p.getLookAngle();
        double up = Math.max(KICK_UP_LEAST * speed / wallKickSpeed(Limbs.BOOST_MIN), speed * 0.4 + Math.max(0, look.y) * speed * 0.8);
        p.setDeltaMovement(look.x * speed * 0.8, up, look.z * speed * 0.8);
        p.resetFallDistance();
        dashLeft = 0;
        glide = false;
        boost(p, MoveBoostPayload.WALL_JUMP, legs);
        return true;
    }
    /** Прыжок в воздухе рядом с противником: оттолкнулся от него, как от стены. true — оттолкнулся. */
    private static boolean spring(LocalPlayer p) {
        if (p.onGround() || water || held() || p.isInWater() || p.isInLava() || p.isFallFlying() || p.onClimbable() || AimJump.active() || TargetDash.active()
                || Rhythm.committed() || AirCam.active(p) || ClientState.faint || ClientState.horror || dashLeft > 0) return false;
        var box = p.getBoundingBox();
        net.minecraft.world.entity.LivingEntity from = null;
        double best = Double.MAX_VALUE;
        for (var e : p.level().getEntities(p, box.inflate(SPRING_REACH), e -> net.chakrajutsu.jutsu.Targeting.valid(p, e) && e.getId() != springFrom)) {
            double d = e.getBoundingBox().getCenter().distanceToSqr(box.getCenter());
            if (d < best) {
                best = d;
                from = (net.minecraft.world.entity.LivingEntity) e;
            }
        }
        if (from == null) return false;
        springFrom = from.getId();
        Vec3 away = p.position().subtract(from.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 1.0E-4 ? Vec3.ZERO : away.normalize();
        Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot()).scale(inForward > 0 ? SPRING_AHEAD : 0), h = ahead.add(away.scale(SPRING_AWAY));
        p.setDeltaMovement(h.x, SPRING_UP, h.z);
        p.resetFallDistance();
        jumped = true;
        magnet = false;
        dashLeft = 0;
        glide = false;
        airDashDelay = AFTER_JUMP;
        Momentum.stop();
        MoveAnim.play(MoveAnim.KICK);
        PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.SPRING, from.getId()));
        p.playSound(SoundEvents.PLAYER_ATTACK_WEAK, 0.6f, 1.4f);
        return true;
    }

    private static void endGrab(LocalPlayer p, Vec3 v) {
        jumped = true;
        climbTicks = -1;
        ledge = false;
        grabSide = -1;
        grabTicks = 0;
        wallCooldown = 8;
        p.setDeltaMovement(v);
    }

    private static boolean solid(LocalPlayer p, boolean xAxis, int b, double y) {
        BlockPos pos = xAxis ? BlockPos.containing(b + 0.5, y, p.getZ()) : BlockPos.containing(p.getX(), y, b + 0.5);
        return !p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty();
    }

    /**
     * Ловкость в полёте (только в обычном воздухе): у верхней точки прыжка (|vY| &lt; 0,15) гравитация слабее
     * на 50% × ловкость — дольше зависаешь; при падении — на 20% × ловкость и предельная скорость ниже до 20%.
     * При ловкости 0 и без чакры (обычный бег, прыжок, сход с края) физика ванильная. Урон от падения сервер считает от фактического движения.
     */
    private static void agilityAir(LocalPlayer p) {
        float a = agile(p) ? ClientState.agility : 0f;
        if (a <= 0f || magnet || dashLeft > 0 || glide || wallSide >= 0 || grabSide >= 0 || reachTarget != null || water || p.onGround() || p.isInWater() || p.isInLava() || p.isFallFlying()
                || p.onClimbable() || p.isNoGravity() || p.getAbilities().flying
                || p.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION) || p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING)) return;
        Vec3 v = p.getDeltaMovement();
        double vy = v.y;
        double relief = Math.abs(vy) < 0.15 ? 0.5 * a : vy < 0 ? 0.2 * a : 0.0;
        vy += p.getGravity() * relief * Limbs.DRAG;
        vy = Math.max(vy, -3.92 * (1.0 - 0.2 * a));
        p.setDeltaMovement(v.x, vy, v.z);
    }

    /** Стена в полный рост (у ног и у головы): на ступеньку или блок в один высотой не встаём. */
    private static boolean tallWallAt(LocalPlayer p, Direction d) {
        for (double dy : new double[]{0.2, 1.2}) {
            BlockPos pos = BlockPos.containing(p.getX() + d.getStepX() * 0.5, p.getY() + dy, p.getZ() + d.getStepZ() * 0.5);
            if (p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty()) return false;
        }
        return true;
    }

    /** Есть ли место для повёрнутого тела на стене (иначе не встаём — чтобы не уйти в землю или блок). */
    private static boolean roomOnWall(LocalPlayer p, Direction d) {
        int side = d.get2DDataValue();
        // Тело ляжет на уровне прежних глаз: нужно место для него и запас до земли и потолка.
        return p.level().noCollision(p, WallState.clearance(WallState.onWall(p.position(), side), side));
    }

    /** Есть ли твёрдая стена с этой стороны (стоя — у ног или головы, на стене — под ступнями). */
    private static boolean wallAt(LocalPlayer p, Direction d) {
        return wallAt(p, d, 0);
    }

    private static boolean wallAt(LocalPlayer p, Direction d, double up) {
        return WallStep.wallAt(p, d, new Vec3(0, up, 0), wallSide >= 0);
    }

    /** Частицы блока стены и чакры у ступней, шаги по стене. */
    private static void wallFeedback(LocalPlayer p, Direction facing, boolean moving) {
        // Ступни стоят на поверхности стены: блок под ними — по направлению к стене.
        BlockPos wallPos = BlockPos.containing(p.getX() + facing.getStepX() * 0.5, p.getY() + facing.getStepY() * 0.5, p.getZ() + facing.getStepZ() * 0.5);
        BlockState state = p.level().getBlockState(wallPos);
        double ox = -facing.getStepX() * 0.1, oz = -facing.getStepZ() * 0.1;
        if (p.tickCount % 3 == 0 && !state.isAir() && moving) {
            net.chakrajutsu.effect.Fx.add(p.level(), new BlockParticleOption(ParticleTypes.BLOCK, state), p.getX() + ox, p.getY(), p.getZ() + oz, 0, 0, 0);
        }
        // От первого лица на стене ступни у самой камеры: искр меньше, иначе они висят облаком посреди экрана.
        boolean own = Minecraft.getInstance().options.getCameraType().isFirstPerson() && p == Minecraft.getInstance().player;
        if (p.getRandom().nextDouble() < (own ? 0.12 : 0.6)) {
            double a = p.getRandom().nextDouble() * Math.PI * 2;
            net.chakrajutsu.effect.Fx.add(p.level(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX() + ox + Math.cos(a) * 0.3 * (1 - Math.abs(facing.getStepX())),
                    p.getY() + (facing == Direction.UP ? -0.08 : Math.sin(a) * 0.3), p.getZ() + oz + (facing == Direction.UP ? Math.sin(a) : Math.cos(a)) * 0.3 * (1 - Math.abs(facing.getStepZ())), 0, 0, 0);
        }
        if (p.tickCount % 8 == 0 && moving) {
            p.playSound(state.getSoundType(p.level(), wallPos, p).getStepSound(), 0.25f, 1.1f);
        }
    }
    /** Синие искры у ступней — видно, что держит чакра. */
    private static void chakraFeet(Player p, double chance) {
        if (p.getRandom().nextDouble() > chance * 2) return;
        double a = p.getRandom().nextDouble() * Math.PI * 2;
        net.chakrajutsu.effect.Fx.add(p.level(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX() + Math.cos(a) * 0.35, p.getY() + 0.05,
                p.getZ() + Math.sin(a) * 0.35, 0, 0.01, 0);
    }

    /**
     * Прыжки на чакре в ногах: Shift + прыжок — усиленный прыжок (Limbs.jumpRise), всегда выше и дальше обычного прыжка на бегу;
     * Ctrl + прыжок — рывок туда, куда смотришь; если при этом бежал — в 1,3 раза длиннее
     * и с подбросом вверх (дуга, как прыжки с ветки на ветку), а если такой рывок короче прыжка на чакре — вместо него прыжок.
     * Без Shift и Ctrl — обычный прыжок, чакра не тратится.
     */
    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer p) || p != Minecraft.getInstance().player || wallSide >= 0) return;
        jumped = true;
        crest = false;
        if (slideJumpLeft > 0 || slideLeft > 0) { // прыжок из подката: выше и дальше; прыжки на чакре ниже задают скорость сами
            slideJumpLeft = 0;
            p.setDeltaMovement(net.chakrajutsu.chakra.SlideJump.boost(p.getDeltaMovement(), SLIDE_MOST));
            MoveAnim.play(MoveAnim.JUMP);
        }
        airDashDelay = AFTER_JUMP;
        grabDelay = GRAB_AFTER_JUMP;
        kickDelay = KICK_AFTER_JUMP;
        var options = Minecraft.getInstance().options;
        boolean up = options.keyShift.isDown(), dash = options.keySprint.isDown();
        float legs = part();
        // Shift + прыжок к прицелу — от Змеи, платит она (хозяин 23.12); даль — как у рывка Ctrl, Птица растягивает её до полной.
        if (up && !ClientState.legacyKeys && StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.SNAKE)) {
            float snake = snakeLegs();
            double reach = dashReach(p, Limbs.capacity(ClientState.control));
            float aimed = snake >= Limbs.BOOST_MIN ? AimJump.start(p, AimJump.Kind.JUMP, snake, reach, reach / Limbs.dashTicks(Limbs.dashLegs(snake, p.getArmorValue()))) : -1f;
            if (aimed >= 0) {
                MoveAnim.play(MoveAnim.JUMP);
                clearCorner(p);
                water = false;
                boost(p, MoveBoostPayload.SNAKE_JUMP, aimed);
                return;
            }
        }
        if (StanceMove.horseOnly()) {
            horseJump(p, up, dash);
            return;
        }
        if (!up && !dash || legs < Limbs.BOOST_MIN || !up && KunaiStance.guards(p)) { // в стойке с кунаем Ctrl+прыжок — обычный прыжок
            Rhythm.stop();
            double k = SoloSkills.takeTigerBoost(); // после рывка Тигра обычный прыжок сильнее
            if (k > 1.0) p.setDeltaMovement(p.getDeltaMovement().scale(k));
            return;
        }
        if (up) {
            MoveAnim.play(MoveAnim.JUMP);
            clearCorner(p);
            double pace = Rhythm.chain();
            leap(p, legs, pace);
        } else {
            boolean run = p.isSprinting();
            float enemy = dashToEnemy(p, legs, run ? 1.3 : 1.0);
            if (enemy >= 0) {
                water = false;
                boost(p, MoveBoostPayload.DASH, enemy);
                return;
            }
            if (TargetDash.refusedByBird()) { // к врагу нельзя (Птица пуста): обычный рывок по взгляду унёс бы прямо в него — рывка нет, чакра цела
                Rhythm.stop();
                return;
            }
            // На бегу — длиннее и с подбросом вверх: дуга, как прыжки ниндзя с ветки на ветку. С земли — не в землю.
            float eff = Limbs.dashLegs(legs, p.getArmorValue());
            // Рывки подряд после приземления разгоняют: каждый следующий быстрее.
            double distance = Rhythm.ramp(dashDistance(eff) * (run ? 1.3 : 1.0));
            int ticks = Rhythm.rampTicks(distance, Limbs.dashTicks(eff));
            float aimed = AimJump.start(p, AimJump.Kind.DASH, legs, distance, distance / ticks);
            if (aimed >= 0) {
                // Скорость разгона не теряется: следующий рывок или отскок считается от полной длины.
                Rhythm.startAimed(distance, ticks);
                MoveAnim.play(MoveAnim.DASH);
                water = false;
                airDashDelay = AFTER_DASH;
                boost(p, MoveBoostPayload.DASH, aimed);
                return;
            }
            Vec3 dir = groundDash(p, run, Rhythm.chained());
            if (asJump(p, run, dir, distance, ticks, legs)) {
                Rhythm.start(distance, ticks); // отскоки после него считаются, как после рывка
                MoveAnim.play(MoveAnim.JUMP);
                clearCorner(p);
                leap(p, legs, Rhythm.pace());
                water = false;
                boost(p, MoveBoostPayload.JUMP, legs);
                return;
            }
            launch(p, dir, distance, ticks, false);
        }
        water = false;
        boost(p, up ? MoveBoostPayload.JUMP : MoveBoostPayload.DASH, legs);
    }

    /**
     * Прыжок одной Лошади (хозяин 23.12, 0.9.0.2), Shift или Ctrl + прыжок: первый — ровно обычный, каждый следующий подряд ближе к прыжку
     * Тигра на прибавку от порции (HorsePace), с 120% — темп. Платит точка Лошади (сердце). Рывков к врагу и на блок у неё нет.
     */
    private static void horseJump(LocalPlayer p, boolean up, boolean dash) {
        if (!up && !dash || !StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.HORSE) || !up && KunaiStance.guards(p)) {
            Rhythm.stop();
            return;
        }
        boolean first = !Rhythm.running();
        float along = net.chakrajutsu.chakra.Access.portionAlong(Portion.set());
        double pace = Rhythm.chain(), k = net.chakrajutsu.chakra.HorsePace.share(pace);
        // Предел — прыжок Тигра на той же порции.
        float tigerLegs = Limbs.legPart(Limbs.capacity(ClientState.control), ClientState.control, Portion.share());
        Vec3 v = p.getDeltaMovement();
        Leap top = leapOf(p, v, Math.max(Limbs.BOOST_MIN, tigerLegs), net.chakrajutsu.chakra.HorsePace.max());
        Vec3 now = net.chakrajutsu.chakra.HorsePace.jump(v, top.v(), k); // вперёд, а не вверх (0.9.0.8)
        double h = v.horizontalDistance();
        cruise = k > 0 && top.cruise() > 0 ? h + (top.cruise() - h) * k : 0;
        cruiseLeast = top.least() * k;
        MoveAnim.play(MoveAnim.JUMP);
        clearCorner(p);
        p.setDeltaMovement(now);
        double speed = now.horizontalDistance();
        if (k > 0 && speed > 0.05) { // отскоки темпа летят с этой скоростью
            double d = Math.max(speed * 5, 4.8 * swift());
            Rhythm.start(d, Math.max(3, (int) Math.ceil(d / speed)));
        }
        water = false;
        boost(p, MoveBoostPayload.HORSE_JUMP, net.chakrajutsu.chakra.HorsePace.cost(first, along, Portion.share()));
    }

    /**
     * Прыжок на чакре: вверх — по чакре, вперёд — с той скоростью, с которой оттолкнулся (с прошлого прыжка подряд она не теряется), но
     * не медленнее, чем нужно, чтобы улететь дальше обычного прыжка на бегу (Limbs.JUMP_TAKEOFF, JUMP_AIR).
     */
    private static void leap(LocalPlayer p, float legs, double pace) {
        Leap l = leapOf(p, p.getDeltaMovement(), legs, pace);
        cruise = l.cruise;
        cruiseLeast = l.least;
        p.setDeltaMovement(l.v);
    }

    /** Начальная скорость прыжка, скорость полёта вперёд (0 — не держится) и ниже какой она не падает. */
    private record Leap(Vec3 v, double cruise, double least) {}

    private static Leap leapOf(LocalPlayer p, Vec3 v, float legs, double pace) {
        Vec3 want = want(p);
        double cruise;
        double h = v.horizontalDistance();
        boolean ahead = inForward > 0, keys = ahead || inForward < 0 || inStrafe != 0;
        if (ahead && h < 0.05) { // с места: куда ведут клавиши
            v = want.normalize();
            h = 1;
            cruise = takeoff(p);
        } else cruise = !keys || h < 0.05 ? 0 : Math.min(cruiseMax(), Math.max(Math.max(h, strode), ahead ? takeoff(p) : 0));
        double k = cruise > 0 ? cruise / h : 1;
        return new Leap(new Vec3(v.x * k, Limbs.boostedJumpVelocity(legs, swift()) * pace, v.z * k), cruise, ahead ? Limbs.JUMP_AIR * net.chakrajutsu.item.LegWeights.pace(p) : 0);
    }

    private static double takeoff(LocalPlayer p) {
        return Limbs.JUMP_TAKEOFF * net.chakrajutsu.item.LegWeights.pace(p);
    }

    /** Как далеко по ровному месту унесёт такой прыжок с бега. */
    private static double leapReach(LocalPlayer p, float legs) {
        return Limbs.jumpReach(Limbs.boostedJumpVelocity(legs, swift()), takeoff(p), Limbs.JUMP_AIR * net.chakrajutsu.item.LegWeights.pace(p), cruiseMax(), ClientState.speed);
    }

    /** Отпустил клавишу чакры движения (R) в воздухе — рывок туда, куда смотришь. */
    static void onChargeRelease(LocalPlayer p) {
        // Копил чакру с зажатым Shift — рывок к блоку, на который смотрит; не достать — обычный.
        if (reachTarget != null || TargetDash.active() || KunaiStance.guards(p) || AirCam.active(p)) return;
        if (inShift && grabDelay == 0 && wallSide < 0 && grabSide < 0 && !p.onGround() && !water && !p.isInWater() && !AimJump.active()
                && !Rhythm.committed() && !ClientEvents.claimed() && legs() >= Limbs.WALL_MIN) {
            double range = releaseRange(p);
            if (startDashTo(p, range) || startStand(p, range)) {
                dashLeft = 0;
                glide = diving = false;
                return;
            }
        }
        // На бегу, сойдя с края без прыжка, рывка нет (магнит к земле): только после прыжка или если уже не бежит.
        // Сразу после взлёта R можно спокойно отпустить: рывок сработает только после отката. Окно темпа рывку не мешает, только уже пойманный отскок.
        // Смотришь вниз и летишь слишком быстро — рывок в землю, чтобы остановиться: его не держит счёт рывков.
        // Сбежал с края и падает — к кунаю под прицелом всё равно можно.
        if ((magnet || !jumped && chakraRunning(p)) && airToKunai(p)) return;
        boolean down = p.getXRot() > 45f, halt = down && !Rhythm.committed() && (chakraAir || chakraChain)
                && Math.max(planned.length(), Rhythm.tempo() ? Rhythm.speed() : 0) >= Momentum.FROM;
        if (airDashDelay > 0 || AimJump.active() && !AimJump.interruptible() || Rhythm.committed() || ClientEvents.claimed() || p.onGround() || water || wall || grabSide >= 0 || magnet || (!jumped && chakraRunning(p))) return;
        float legs = part();
        if (AimJump.interruptible() && (legs < Limbs.BOOST_MIN || !StanceMove.tiger() || AirDash.left() <= 0)) return; // рывка не будет — прыжок к прицелу не трогаем
        AimJump.yieldToDash();
        if (legs < Limbs.BOOST_MIN || !StanceMove.tiger()) { // рывки R в воздухе — от Тигра; без него только падение вниз без чакры
            if (halt) dryDive(p);
            return;
        }
        boolean spare = AirDash.left() > 0; // рывков в воздухе столько, сколько даёт ловкость
        if (!spare && !halt) return;
        if (spare) AirDash.spend();
        Vec3 look = p.getLookAngle();
        AirDash.puff(p, look);
        // Смотришь вниз круче 45° — рывок вниз, чтобы быстрее приземлиться (приземление смягчается сильнее). Но внизу противник или воткнутый кунай — к нему.
        float target = down && spare ? dashToTarget(p, legs, 1.0) : -1f;
        // Ниже горизонта — ещё быстрее, если в ногах хватает на двойную цену.
        boolean push = spare && !halt && p.getXRot() > PUSH_PITCH && legs() >= legs * PUSH_COST;
        if (target >= 0) boost(p, MoveBoostPayload.DASH_DOWN, target);
        else if (down) {
            startDive(p, look, legs, false, push ? PUSH : 1);
            boost(p, MoveBoostPayload.DASH_DOWN, push ? legs * PUSH_COST : legs);
        } else if (push) boost(p, MoveBoostPayload.AIR_DASH, pushDash(p, look, legs));
        else boost(p, MoveBoostPayload.AIR_DASH, startDash(p, look, legs, 1.0, false));
        MoveAnim.instead(MoveAnim.PUSH + AirDash.number() - 1);
    }

    /** Вся чакра точки ушла разом: вспышка из пикселей чакры вокруг тела и звук сильнее обычного. */
    private static void allOut(Player p) {
        net.chakrajutsu.client.PixelFx.spawn(new net.chakrajutsu.network.FxPayload((byte) net.chakrajutsu.effect.Fx.FLASH, 0xBFE6FF, p.getX(), p.getY() + 0.6, p.getZ(), (short) 3, 0.3f, 0.4f, 0.3f, 0f));
        net.chakrajutsu.client.PixelFx.spawn(new net.chakrajutsu.network.FxPayload((byte) net.chakrajutsu.effect.Fx.BURST, 0, p.getX(), p.getY() + 0.5, p.getZ(), (short) 8, 1.5f, 10f, 0f, 0f));
        p.playSound(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.7f, 0.9f);
    }

    private static void boost(Player p, int kind, float used) {
        jumped = true;
        if (used > 0) chakraAir = chakraChain = true;
        if (kind != MoveBoostPayload.HORSE_JUMP && kind != MoveBoostPayload.HOP) spend(used); // Лошадь платит своей точкой, отскок темпа бесплатен
        if (kind != MoveBoostPayload.HORSE_JUMP && used > 1f && net.chakrajutsu.chakra.Access.allAtOnce(Portion.set(), ClientState.control)) allOut(p); // всё разом — заметно
        PacketDistributor.sendToServer(new MoveBoostPayload(kind, used));
        p.playSound(SoundEvents.BREEZE_JUMP, 0.5f, 1.2f);
        for (int i = 0; i < 8; i++) {
            net.chakrajutsu.effect.Fx.add(p.level(), ParticleTypes.CLOUD, p.getX(), p.getY() + 0.1, p.getZ(),
                    (p.getRandom().nextDouble() - 0.5) * 0.2, 0.02, (p.getRandom().nextDouble() - 0.5) * 0.2);
        }
    }

    private static void splash(Player p, int n) {
        for (int i = 0; i < n; i++) {
            net.chakrajutsu.effect.Fx.add(p.level(), lava ? i % 3 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME : ParticleTypes.SPLASH, p.getX() + (p.getRandom().nextDouble() - 0.5) * 0.8, p.getY(),
                    p.getZ() + (p.getRandom().nextDouble() - 0.5) * 0.8, 0, lava ? 0.03 : 0.1, 0);
        }
    }

    private static void sendState() {
        WallState.clientOnWater = water;
        int flags = (ClientState.concentration ? MovementStatePayload.CONCENTRATION : 0)
                | (water ? MovementStatePayload.WATER : 0) | (water && lava ? MovementStatePayload.LAVA : 0) | (wall ? MovementStatePayload.WALL : 0)
                | (wall && wallSide >= 0 ? (wallSide + 1) << MovementStatePayload.SIDE_SHIFT : 0)
                | (wall && wallRunning() ? MovementStatePayload.WALL_RUN : 0)
                | (edge ? MovementStatePayload.EDGE | (inner ? MovementStatePayload.INNER : 0) : 0)
                | (Lotus.active() ? MovementStatePayload.LOTUS : 0)
                | (grabSide >= 0 ? (grabSide + 1) << MovementStatePayload.GRAB_SHIFT : 0)
                | MoveAnim.flags() << MovementStatePayload.MOVE_SHIFT
                | Portion.set() + MovementStatePayload.PORTION_ZERO << MovementStatePayload.PORTION_SHIFT;
        if (flags != sentFlags || !sentAny) {
            sentFlags = flags;
            sentAny = true;
            PacketDistributor.sendToServer(new MovementStatePayload(flags));
        }
    }

    static void reset() {
        water = wall = edge = crest = false;
        wallSide = -1;
        grabSide = -1;
        climbTicks = -1;
        jumped = magnet = chakraAir = chakraChain = false;
        cruise = strode = 0;
        rollPending = shiftWas = false;
        rollLeft = slideLeft = 0;
        springFrom = -1;
        Rhythm.reset();
        Momentum.stop();
        dry = 0;
        AimJump.stop();
        TargetDash.reset();
        AirDash.restore();
        reachTarget = null;
        dashLeft = 0;
        glide = false;
        sentAny = false;
        spent = 0;
    }

    /** Ужас: тело не слушается. На стене ввод снимается себе и обнуляется для ванили. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        var in = event.getInput();
        TargetDash.releaseLatches();
        if (Minecraft.getInstance().player != null && Lotus.input(Minecraft.getInstance().player, in)) {
            inShift = false;
            inForward = inStrafe = 0f;
            return;
        }
        inShift = in.shiftKeyDown;
        // На зацепе, в ожидании переката, в перекате и подкате ваниль не приседает: иначе присед тормозит и держит у края.
        if (grabSide >= 0 || rollPending || rollLeft > 0 || slideLeft > 0) in.shiftKeyDown = false;
        if (!ClientState.horror && !ClientState.faint) {
            inForward = in.forwardImpulse;
            inStrafe = in.leftImpulse;
            // В окне ритма зажатый пробел не прыгает и не рвёт рывком; поймал темп — клавиши выбирают направление, а не двигают.
            if (Rhythm.blocksJump() || TargetDash.active() || TargetDash.latched()) in.jumping = false;
            if (in.forwardImpulse < 0 && TargetDash.backLatched()) in.forwardImpulse = 0;
            // Только что приземлился на цель: полсекунды на выбор следующей. Обычный прыжок не задерживается.
            var keys = Minecraft.getInstance().options;
            if (AimJump.resting() && (keys.keyShift.isDown() || keys.keySprint.isDown())) in.jumping = false;
            if (Rhythm.focusing() || Rhythm.queued() || Rhythm.clinging() || AimJump.active() || TargetDash.active() || edgeHeld) in.forwardImpulse = in.leftImpulse = 0;
            if (wallSide >= 0 || grabSide >= 0) {
                if (grabSide >= 0) in.jumping = false; // на зацепе W ничего не делает, а пробел — рывок (tickGrab)
                in.forwardImpulse = 0;
                in.leftImpulse = 0;
            }
            return;
        }
        inForward = inStrafe = 0f;
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    private ClientMovement() {}
}
