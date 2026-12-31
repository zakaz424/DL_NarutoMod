package net.chakrajutsu.jutsu;

import java.util.UUID;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.entity.CloneEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.chakrajutsu.network.BodyStatePayload;
import net.chakrajutsu.network.HandPosePayload;

/**
 * Чакра в конечностях (серверная часть): накопление кнопкой вливания без сложенной техники,
 * усиленный бег, щит, утечка при движении на низком контроле, расход при ходьбе по воде и стенам,
 * распознавание силы (напряжение и ужас), рассеивание техник.
 * Сами движения (прыжок, рывок, вода, стены) клиент применяет у себя — сервер ведёт чакру.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class Mobility {
    /** Высота глаз в подкате (поза SLIDING, PlayerSlideMixin); до неё же опускается камера от первого лица в перекате (CameraRollEyeMixin). */
    public static final float SLIDE_EYE = 0.4f;
    private static final ResourceLocation SPRINT_ID = net.chakrajutsu.chakra.WallState.RUN_ID;
    /** Радиус, в котором чувствуется чужая чакра; полные чакры глаза прибавляют к нему столько же раз. */
    public static final double SENSE_RADIUS = 32, EYES_RADIUS = 1;
    /** Чакра в конечностях выдаёт издалека: ноги, туловище и рука — каждая прибавляет к радиусу такую долю. */
    private static final double LIMB_RADIUS = 0.25;
    /** С таким зарядом глаза уже видят, с какой стороны давит чужая чакра. */
    public static final float EYES_MIN = 1f;
    /** Бросок с ударом или за спину: заметить такой миг может только глаз с чакрой, и столько её на это уходит (у новичка полный заряд — 30). */
    public static final float EYES_ATTACK = 6f;
    /** Пока летит, глаза чуть тускнеют, и клиент знает их заряд с задержкой: сервер прощает столько. */
    private static final float EYES_SLACK = 1f;

    /** Темп: за сколько тиков после нажатия персонаж успевает коснуться земли и на сколько блоков это касание мягче. */
    private static final float TOUCH_SOFTEN = 24f;
    private static final int TOUCH_TICKS = 20;
    /** Перекат: на сколько блоков мягче падение у новичка и с полной ловкостью; сколько тиков после нажатия ждёт касания. */
    private static final float ROLL_SOFTEN = 12f, ROLL_SOFTEN_AGILE = 28f;
    private static final int ROLL_TICKS = 14;
    /** Подкат лежит не дольше стольких тиков без вести от клиента. Отскок от противника: толчок ему вниз, не чаще раза в SPRING_GAP тиков. */
    private static final int SLIDE_MOST = 60, SPRING_GAP = 5;
    private static final double SPRING_PUSH = 0.5;
    public static final float AGILITY_ROLL = 0.000375f; // 0.9.1.8: вчетверо медленнее (было 0.0015)

    /** Сервер: хватает ли чакры в глазах на бросок с ударом или за спину; хватает — она уходит. */
    static boolean spendEyes(CastState st) {
        if (st.eyes < EYES_ATTACK - EYES_SLACK) return false;
        st.eyes = Math.max(0f, st.eyes - EYES_ATTACK);
        return true;
    }
    /** Во сколько раз противник должен быть «мощнее», чтобы наблюдатель впал в ужас. */
    public static final float HORROR_RATIO = 3f;
    public static final int HORROR_TICKS = 60;

    /** Расход чакры ног в тик на воде и на стене с печатью концентрации (× 1,2 − контроль с ней); без печати — ещё × Access.surfaceDrain. */
    private static final float WATER_DRAIN = 0.12f, WALL_DRAIN = 0.2f;
    /** На лаве чакра уходит во столько раз быстрее, чем на воде; сколько секунд ещё горит, сойдя с неё. */
    private static final float LAVA_DRAIN = 2f, LAVA_BURN = 3f;

    /** Ловкость: на трассе (CourseRuns) прыжки и рывки учат чуть быстрее. */
    private static void train(ServerPlayer p, ChakraData chakra, float amount) {
        chakra.trainAgility(net.chakrajutsu.course.CourseRuns.running(p) ? amount * net.chakrajutsu.course.CourseRuns.TRAIN : amount);
    }

    /** Стоит на рыхлом снегу, который держит его чакрой. */
    private static boolean onSnow(ServerPlayer p) {
        return p.onGround() && net.chakrajutsu.chakra.WallState.holdsSnow(p)
                && p.level().getBlockState(net.minecraft.core.BlockPos.containing(p.getX(), p.getY() - 0.05, p.getZ())).is(net.minecraft.world.level.block.Blocks.POWDER_SNOW);
    }

    public static void tick(ServerPlayer p, ChakraData chakra, CastState st, boolean moving) {
        float eff = Limbs.effectiveControl(chakra.controlNow(), st.concentration);
        float cap = Limbs.hold(chakra.control()), legCap = Limbs.legCapacity(chakra.control());

        chakra.setWeighted(net.chakrajutsu.item.LegWeights.worn(p));
        StanceEffects.tick(p, chakra, st);
        Overload.tick(st); // отпустил R при полной стойке — перегруз спадает
        if (st.slideUntil != 0 && p.level().getGameTime() > st.slideUntil) slide(p, st, false);
        if (st.wallSide != 0 || st.grabSide != 0) p.resetFallDistance(); // на стене, потолке и в зацепе падения нет — рывок с них считает его заново
        if (p.level().getGameTime() % 10 == 0) BodyStrength.apply(p);
        tickQuickCharge(p, chakra, st);
        // Вода и стены: при слабом контроле чакра утекает из ступней быстрее — и пока её доливаешь, тоже.
        boolean snow = onSnow(p);
        float surface = (st.waterWalking || snow ? WATER_DRAIN * (st.lavaWalking ? LAVA_DRAIN : 1f) : 0f) + (st.wallWalking ? WALL_DRAIN : 0f);
        if (st.lotus) surface = 0f; // в медитации на воде ступни спокойны: чакра из них не уходит
        // Лава держит, но жжёт: персонаж горит, пока идёт по ней, и ещё немного после. Огнестойкость спасает, как обычно.
        if (st.lavaWalking && !p.fireImmune()) p.igniteForSeconds(LAVA_BURN);
        if (surface > 0f && ControlDrill.active(p)) surface = 0f; // упражнение: Змея держит без своего расхода, платит поток
        if (surface > 0f) {
            float more = net.chakrajutsu.chakra.Access.surfaceDrain(chakra.controlNow(), st.concentration) - (st.charging ? 1f : 0f);
            float rest = StanceEffects.surface(st, surface * (1.2f - Limbs.effectiveControl(chakra.controlNow(), true)) * more); // платит Змея
            if (net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) st.legs = Math.max(0f, st.legs - rest); // старые клавиши: остаток — из ног
        }
        // Один Тигр наполняется, как любая стойка (0.9.0.15, хозяин 24.12: «соло Тигр не заряжает ноги на максимум»): прежняя ветка
        // лила только до базовой вместимости ног, а у Тигра на всех местах она больше в slotCap раз. Старая ветка — только для старых клавиш.
        if (st.focusPoint >= 0 && !st.faint) {
            // ПКМ по печати стойки (0.9.1.5): чакра идёт только в эту точку, R не нужна.
            fillStance(p, chakra, st, HandSeal.values()[st.focusPoint]);
        } else
        if (st.charging && !fillsTorso(p, st) && !(defaultStance(p) && net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys())) {
            fillStance(p, chakra, st);
        } else if (st.charging) {
            boolean torso = fillsTorso(p, st);
            float room = torso ? cap - st.torso : legCap - st.legs, rate = torso ? Limbs.fillRate(chakra.controlNow()) * (1f - net.chakrajutsu.chakra.Stance.wound(st, HandSeal.DOG)) : legFill(p, chakra, st);
            // Ноги стоят дешевле: движение не должно съедать запас за несколько прыжков.
            float cost = torso ? 1f : Limbs.LEG_COST;
            float got = chakra.drainChakra(Math.max(0f, Math.min(rate, room)) * cost, net.chakrajutsu.chakra.YinYang.MOVEMENT) / cost;
            if (torso) st.torso += got; else st.legs += got;
        } else {
            // Контроль и объём от воды, снега и стен — только в движении (0.9.1.8: стоя ничего не растёт); шаг в 10 раз меньше прежнего.
            // Идёт упражнение на контроль (0.9.1.9): контроль растёт от него, вода и стены к нему не прибавляют; ловкость — как была.
            // Объём от воды и стен напрямую больше не растёт: они тратят чакру, объём идёт от траты (JutsuServer). Стоя — доля surfaceStandShare.
            boolean drill = ControlDrill.active(p);
            float stand = net.chakrajutsu.chakra.ServerConfig.surfaceStandShare();
            if (st.waterWalking || snow) {
                if (!drill) chakra.trainControl(SURFACE_CONTROL * (moving ? 1f : stand));
                if (moving) chakra.trainAgility(AGILITY_SURFACE);
            }
            if (st.wallWalking) {
                if (!drill) chakra.trainControl(WALL_CONTROL * WallTraining.boost(st) * (moving ? 1f : stand));
                if (moving) chakra.trainAgility(AGILITY_SURFACE);
            }
            // При низком контроле движения сбивают накопленную чакру (печать концентрации не даёт её терять).
            boolean legacy = net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys();
            if (moving && !st.concentration) {
                float leak = (1f - eff) * 0.04f;
                if (surface <= 0f) st.legs -= leak; // на воде и стене утечка уже в их расходе
                if (legacy) st.torso -= leak;
            }
            if (legacy && (!st.lotus || !st.waterWalking)) st.legs -= 0.01f; // новые точки: слабая утечка в StanceEffects.tick
            // Щит Собаки ждёт удара и без него не тает (хозяин 23.12); старые клавиши — как было.
            if (legacy) st.torso -= 0.01f;
        }

        if (st.waterWalking && p.getPose() == net.minecraft.world.entity.Pose.SLIDING) {
            WaterSlide.tick(p); // слайд по воде: волны и брызги видят все
            WaterWall.sliding(p);
        } else WaterWall.notSliding(p); // слайд по воде кончился — встаёт стена воды
        // Места стойки увеличивают и старые точки (ноги, туловище, ладонь, глаза): держим заряд до их вместимости, а не до базовой.
        java.util.List<HandSeal> held = StanceServer.stance(p);
        tickHand(p, chakra, st, vessel(chakra, held, HandSeal.MONKEY, cap));
        // Покров на руке — от заполнения точки руки, как его видно на схеме тела (та же вместимость), и от ранга контроля.
        if (net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) st.handShroud = st.hand >= 1f;
        else {
            float handCap = net.chakrajutsu.chakra.Stance.capacity(chakra, held, HandSeal.MONKEY);
            st.handShroud = net.chakrajutsu.chakra.Access.handShroud(handCap > 0f ? st.hand / handCap : 0f, st.handShroud,
                    net.chakrajutsu.chakra.Access.handShroudOpen(chakra.control(), held));
        }
        chakra.setDojutsu(Dojutsu.of(p));
        tickEyes(chakra, st, vessel(chakra, held, HandSeal.BIRD, Limbs.eyeCapacity(chakra)));
        // В творческом режиме события падения нет (урона нет) — волну ловим по приземлению сами.
        if (p.getAbilities().mayfly && !net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) {
            if (!p.onGround()) st.airFall = p.fallDistance;
            else if (st.airFall > 0f) { quake(p, st, st.airFall); st.airFall = 0f; }
        }
        // На стене и на зацепе не падают: высота спуска по стене не копится в урон.
        if (st.wallWalking || st.grabSide > 0) p.resetFallDistance();

        // Усиленный бег.
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            // По стене и потолку бежит так же, как по земле (ванильного спринта там нет), и тратит столько же.
            // Разгон — Лошадь (своя точка у сердца); без Лошади в стойке, как раньше, — ноги (Тигр).
            boolean horse = !net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys() && held.contains(HandSeal.HORSE);
            float fuel = horse ? st.points[HandSeal.HORSE.ordinal()] : st.legs;
            if ((p.isSprinting() || st.wallRun) && fuel > 1f && !Exhaustion.tooTired(chakra)) {
                float share = net.chakrajutsu.chakra.Access.runShare(st.portion, chakra.control(), held.contains(HandSeal.TIGER));
                double amount = Limbs.runBoost(fuel, Limbs.runSwift(chakra.speed()), share);
                if (horse && held.contains(HandSeal.TIGER)) // связка Лошадь + Тигр — сильно быстрее, до вдвое на выкрученном ползунке (0.9.0.10)
                    amount = Limbs.comboRun(amount, net.chakrajutsu.chakra.Access.runSlider(st.portion, chakra.control(), true),
                            net.chakrajutsu.chakra.ServerConfig.horseTigerRunLeast(), net.chakrajutsu.chakra.ServerConfig.horseTigerRunMost());
                if (moving) {
                    chakra.trainSpeed(SPEED_RUN);
                    chakra.trainStrength(net.chakrajutsu.chakra.ServerConfig.bodyRun() / 20f); // телесная сила (ян) растёт от бега на чакре
                }
                speed.addOrUpdateTransientModifier(new AttributeModifier(SPRINT_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                if (p.level().getGameTime() > st.hopUntil) { // в темпе (отскоки идут) бег чакру не тратит (хозяин 23.12)
                    float pay = StanceEffects.run(p, st, 0.25f * share);
                    if (horse) st.points[HandSeal.HORSE.ordinal()] = Math.max(0f, st.points[HandSeal.HORSE.ordinal()] - pay);
                    else st.legs -= pay;
                    Exhaustion.tire(chakra, Exhaustion.RUN_TIRE * StanceEffects.runTire(p));
                }
            } else if (speed.hasModifier(SPRINT_ID)) {
                speed.removeModifier(SPRINT_ID);
            }
        }

        // Одна Лошадь ноги не наполняет (хозяин 23.12, 0.9.0.2): её прыжки платят из её точки (HORSE_JUMP), рывков у неё нет.
        float legVessel = held.contains(HandSeal.TIGER) ? vessel(chakra, held, HandSeal.TIGER, legCap) : vessel(chakra, held, HandSeal.HORSE, legCap);
        st.legs = Math.max(0f, Math.min(legVessel, st.legs));
        st.torso = Math.max(0f, Math.min(vessel(chakra, held, HandSeal.DOG, cap), st.torso));
        broadcastPose(p, st);
        broadcastBody(p, st);
    }

    /** Чем платит бег на чакре: с Лошадью в стойке — её точкой, без неё — ногами (как и разгон выше; поза бега — от того же, 0.9.0.14). */
    static float runFuel(ServerPlayer p, CastState st) {
        boolean horse = !net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys() && StanceServer.stance(p).contains(HandSeal.HORSE);
        return horse ? st.points[HandSeal.HORSE.ordinal()] : st.legs;
    }

    /** Стойка по умолчанию (один Тигр): R наполняет ноги, Shift + R — туловище, всё как до 0.9. */
    static boolean defaultStance(ServerPlayer p) {
        java.util.List<HandSeal> s = StanceServer.stance(p);
        return s.size() == 1 && s.get(0) == HandSeal.TIGER;
    }

    /**
     * R наполняет стойку (План 0.9.0, этап 1): поток делится по печатям, повтор даёт большую долю, полная или раненая насквозь точка отдаёт
     * свою долю остальным. Тигр течёт со скоростью ног (в воздухе медленнее), остальные — как туловище. В воздухе — только Тигр, Лошадь и Змея.
     */
    private static void fillStance(ServerPlayer p, ChakraData chakra, CastState st) {
        fillStance(p, chakra, st, null);
    }

    /** only — наполнять только эту точку (ПКМ по печати в колесе), null — всю стойку. */
    private static void fillStance(ServerPlayer p, ChakraData chakra, CastState st, HandSeal only) {
        java.util.List<HandSeal> stance = StanceServer.stance(p);
        boolean stands = p.onGround() || st.waterWalking || st.wallWalking || st.grabSide > 0 || p.isInWater() || p.onClimbable() || p.isPassenger();
        int total = 0;
        for (HandSeal s : HandSeal.values()) if ((only == null || s == only) && fills(p, chakra, st, stance, s, stands)) total += net.chakrajutsu.chakra.Stance.weight(stance, s);
        // Все точки (почти) полны, а R держат — перегруз (Overload). Пока есть незаполненная, поток идёт в неё, полные не тратят.
        if (only == null && Overload.full(chakra, st, stance)) Overload.push(p, chakra, st, stance);
        if (total == 0) return;
        // Ползунок порции задаёт и скорость вливания в точки (хозяин 23.12, 0.9.0.6): выше обычной — быстрее, ниже — медленнее, ×1 — как было.
        float rate = Limbs.fillRate(chakra.controlNow()) * net.chakrajutsu.chakra.Access.fillPace(st.portion, chakra.controlNow(), stance.contains(HandSeal.TIGER));
        boolean any = false;
        for (HandSeal s : HandSeal.values()) {
            if (only != null && s != only || !fills(p, chakra, st, stance, s, stands)) continue;
            float share = net.chakrajutsu.chakra.Stance.weight(stance, s) / (float) total;
            float r = (s == HandSeal.TIGER || s == HandSeal.HORSE ? legFill(p, chakra, st) : rate * (1f - net.chakrajutsu.chakra.Stance.wound(st, s))) * share;
            // R на Обезьяне наполняет только ладонь, даже с оружием в руке (хозяин 23.12): оружие — только ПКМ на Обезьяне в колесе.
            net.minecraft.world.item.ItemStack weapon = net.minecraft.world.item.ItemStack.EMPTY;
            float room = net.chakrajutsu.chakra.Stance.capacity(chakra, stance, s) - (weapon.isEmpty() ? net.chakrajutsu.chakra.Stance.charge(st, s) : st.weapon);
            // Покровы дороже (Costs.shroud): Бык и ладонь Обезьяны (из неё перчатка).
            float cost = net.chakrajutsu.chakra.Stance.cost(s) * (s == HandSeal.OX || s == HandSeal.MONKEY ? net.chakrajutsu.chakra.Costs.shroud(chakra) : 1f);
            float got = chakra.drainChakra(Math.max(0f, Math.min(r * (s == HandSeal.MONKEY ? Taijutsu.armFill(st) : 1f), room)) * cost, net.chakrajutsu.chakra.YinYang.STANCE) / cost;
            if (weapon.isEmpty()) net.chakrajutsu.chakra.Stance.add(st, s, got);
            if (got > 0f) BodyNature.poured(p, st, s); // точка берёт стихию, выбранную на Alt
            else st.weapon += got;
            if (s == HandSeal.MONKEY) chakra.addHandFocus(got);
            if (s == HandSeal.RAM) st.ramOwed += got * cost * StanceEffects.RAM_RETURN; // влил в Барана — вернётся вдвое
            if (s == HandSeal.BIRD) chakra.trainArt(net.chakrajutsu.chakra.Art.SENSING, got * SENSING_FILL);
            any |= got > 0f;
        }
        // Без старых голубых частиц у тела (хозяин 23.12): наполнение видно на схеме точек и в свечении.
    }

    /** Течёт ли сейчас чакра в эту печать: она в стойке, не полна, не ранена насквозь, а в воздухе — только Тигр, Лошадь и Змея. */
    private static boolean fills(ServerPlayer p, ChakraData chakra, CastState st, java.util.List<HandSeal> stance, HandSeal s, boolean stands) {
        return stance.contains(s) && (stands || net.chakrajutsu.chakra.Stance.air(s)) && net.chakrajutsu.chakra.Stance.wound(st, s) < 1f
                && net.chakrajutsu.chakra.Stance.charge(st, s)
                < net.chakrajutsu.chakra.Stance.capacity(chakra, stance, s) - 0.01f;
    }

    /** Мерцание ещё не стало частью тела: двойное нажатие лишь быстро гонит чакру в ноги — на рывок. */
    static void quickCharge(ServerPlayer p, CastState st, float flicker) {
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        float to = net.chakrajutsu.chakra.Access.quickLegs(flicker, chakra.control());
        if (st.legs >= to || chakra.drainable(net.chakrajutsu.chakra.YinYang.MOVEMENT) <= 0f) return;
        st.quickLegs = to;
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BREEZE_INHALE, SoundSource.PLAYERS, 0.3f, 1.6f);
    }

    /** Быстрый заряд: с обычной скоростью и по обычной цене чакры ног, но держать ничего не надо. */
    private static void tickQuickCharge(ServerPlayer p, ChakraData chakra, CastState st) {
        if (st.quickLegs <= 0f) return;
        if (st.faint || st.lotus || st.infusing) {
            st.quickLegs = 0f;
            return;
        }
        float want = Math.max(0f, Math.min(legFill(p, chakra, st), st.quickLegs - st.legs));
        float got = chakra.drainChakra(want * Limbs.LEG_COST, net.chakrajutsu.chakra.YinYang.MOVEMENT) / Limbs.LEG_COST;
        st.legs += got;
        if (got > 0f) CloneEcho.particles(p, net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX(), p.getY() + 0.15, p.getZ(), 4, 0.25, 0.1, 0.25, 0.01);
        if (st.legs >= st.quickLegs - 0.01f || got < want - 0.01f) st.quickLegs = 0f;
    }

    /** Как быстро чакра сейчас идёт в ноги: на земле, воде, стене, зацепе и лестнице — в полную силу, в воздухе — втрое медленнее. */
    private static float legFill(ServerPlayer p, ChakraData chakra, CastState st) {
        boolean stands = p.onGround() || st.waterWalking || st.wallWalking || st.grabSide > 0 || p.isInWater() || p.onClimbable() || p.isPassenger();
        return Limbs.legFillRate(chakra.controlNow()) * (stands ? 1f : Limbs.LEG_AIR_FILL) * Taijutsu.legFill(st);
    }

    /** Куда копится чакра: стоит с зажатым Shift — в туловище (защита), иначе — в ноги. На стене, в воздухе и на воде Shift занят. */
    static boolean fillsTorso(ServerPlayer p, CastState st) {
        return p.isShiftKeyDown() && p.onGround() && !st.waterWalking && !st.wallWalking && st.grabSide == 0
                && net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys(); // без старых клавиш туловище — только Собака в стойке
    }

    /** Скорость печати руки: у новичка ×1 и на каждой метке её опыта до ×2,5, между ними плавно (поверх ускорения от контроля). */
    private static final float[] HAND_RATE = {1f, 1.25f, 1.5f, 2f, 2.5f};
    /** Рост ловкости: усиленный прыжок/рывок, зацеп за стену, отскок от стены, шаг по воде/стене (в тик). */
    /** Контроль (и тот же шаг объёма) за тик движения по воде/снегу и по стене. 0.9.1.8: было 0.0001 и 0.00005, стоя тоже. */
    public static final float SURFACE_CONTROL = 0.00001f, WALL_CONTROL = 0.000005f;
    // 0.9.1.8 (хозяин 27.12: ловкость докачивалась слишком быстро): вчетверо медленнее — было 0.002 / 0.003 / 0.004 / 0.00003.
    public static final float AGILITY_JUMP = 0.0005f, AGILITY_GRAB = 0.00075f, AGILITY_WALL_JUMP = 0.001f, AGILITY_SURFACE = 0.0000075f;
    /**
     * Рост скорости: бег шиноби (в тик); отскок в темпе — × номер в серии в степени STREAK_POWER, так что одна длинная серия
     * даёт куда больше, чем столько же отскоков порознь; мерцание печатями и двойным нажатием.
     */
    public static final float SPEED_RUN = 0.00001f, SPEED_HOP = 0.000025f /* 0.9.1.8: было 0.0001 */, SPEED_FLICKER = 0.003f, SPEED_QUICK_FLICKER = 0.001f;
    private static final double STREAK_POWER = 1.5;
    /** Длиннее серия уже не прибавляет больше; перерыв дольше STREAK_GAP тиков начинает новую. */
    private static final int STREAK_MAX = 12, STREAK_GAP = 60;

    private static void trainHop(ChakraData chakra, CastState st, long now) {
        st.hopStreak = now - st.hopLast > STREAK_GAP ? 1 : Math.min(STREAK_MAX, st.hopStreak + 1);
        st.hopLast = now;
        chakra.trainSpeed(SPEED_HOP * (float) Math.pow(st.hopStreak, STREAK_POWER));
    }

    /**
     * Печать концентрации чакры в руке: пока сложена (ЛКМ в колесе, зажата), чакра из синей половины течёт
     * в ведущую руку — быстрее с контролем и опытом печати, не больше вместимости руки. Отпустил — чакра остаётся
     * в руке (медленно рассеивается), следующий удар её тратит (HandStrike). Рука светится. С оружием в руке чакра идёт в него:
     * это отдельный запас, и пропадает он, как только оружие убрали из рук.
     */
    private static void tickHand(ServerPlayer p, ChakraData chakra, CastState st, float cap) {
        HandStrike.checkWeapon(p, st);
        net.minecraft.world.item.ItemStack weapon = HandStrike.weapon(p);
        // Без старых клавиш ладонь и оружие наполняет только Обезьяна в стойке (fillStance), печать руки на ЛКМ не льёт.
        // ПКМ на Обезьяне в колесе с оружием в руке (этап 4) льёт в оружие и без старых клавиш; в голую ладонь — только старые клавиши.
        boolean legacy = net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys();
        // ПКМ на Обезьяне льёт в оружие, только если Обезьяна в стойке (без старых клавиш); иначе клиент показывает «нет Обезьяны в стойке».
        boolean pours = st.handCharging && !st.infusing && !st.charging && (legacy || !weapon.isEmpty() && monkeyStance(p) || weapon.isEmpty() && PalmJutsu.palm(p)), arms = pours && !weapon.isEmpty();
        // Железо и ванильное оружие чакру не принимают (0.9.1.4): не льём и коротко говорим почему.
        if (arms && !net.chakrajutsu.item.ChakraSteel.takes(weapon)) {
            pours = arms = false;
            refuseWeapon(p, weapon);
        }
        // Обезьяна в стойке держит заряд оружия, пока оно в руке: кунай не гаснет сразу, а утекает, как ладонь.
        boolean monkey = !weapon.isEmpty() && st.weaponStack == weapon && !defaultStance(p) && StanceServer.stance(p).contains(HandSeal.MONKEY);
        // Обезьяна держит на Shift за стену и потолок, пока в ладони есть чакра: полной хватает на два обычных зацепа (ловкость и сила продлевают).
        if (st.grabSide > 0 && StanceServer.stance(p).contains(HandSeal.MONKEY))
            st.hand -= cap * net.chakrajutsu.chakra.ServerConfig.monkeyHangCost() / (2f * net.chakrajutsu.chakra.Access.hangTicks(chakra.agility(), chakra.strength()));
        if (arms && st.weaponStack != weapon) { // взял заряжать другое, пока прежнее в другой руке
            st.weapon = 0f;
            st.weaponStack = weapon;
        }
        if (arms) st.weaponNature = StanceServer.nature(p); // оружие берёт стихию, выбранную сейчас на Alt
        if (pours) {
            float rate = Limbs.fillRate(chakra.controlNow()) * net.chakrajutsu.chakra.Rank.along(net.chakrajutsu.chakra.Rank.meditationScale(chakra.handFocus()), HAND_RATE)
                    * Taijutsu.armFill(st);
            // Заряжаешь кунай (оружие) — чакра сперва перетекает в него из ладони, ладонь пустеет (хозяин 23.12, 0.9.0.7); пуста — льётся из тела, как было.
            float fromPalm = arms ? palmToWeapon(st, rate, cap) : 0f;
            // Из тела в оружие дороже (Costs.weapon), в голую ладонь со старыми клавишами — как покров (Costs.shroud).
            float price = arms ? net.chakrajutsu.chakra.Costs.weapon(chakra) : net.chakrajutsu.chakra.Costs.shroud(chakra);
            float got = chakra.drainChakra(Math.max(0f, Math.min(rate - fromPalm, cap - (arms ? st.weapon : st.hand))) * price, net.chakrajutsu.chakra.YinYang.HAND) / price;
            if (arms) st.weapon += got;
            else st.hand += got;
            chakra.addHandFocus(got);
        }
        if (!pours || arms) st.hand -= 0.005f;
        // Кунай держит чакру, только пока её льют (или уже бросают): отпустил печать — гаснет.
        // Заряженный кунай больше не гаснет за полсекунды (этап 4): держит чакру, как другое оружие. Со старыми клавишами — как раньше.
        if (!arms) st.weapon -= legacy && st.weaponStack.getItem() instanceof net.chakrajutsu.item.KunaiItem && !monkey ? st.throwCharged ? 0f : cap / KUNAI_FADE : 0.005f;
        st.hand = Math.max(0f, Math.min(cap, st.hand));
        st.weapon = Math.max(0f, Math.min(cap, st.weapon));
        WindBlade.tick(p, chakra, st, weapon, arms, cap); // полный кунай с ветром и ПКМ держат дальше — растёт клинок
        float held = Math.max(st.hand, st.weapon);
        long now = p.level().getGameTime();
        boolean kunai = st.weaponStack.getItem() instanceof net.chakrajutsu.item.KunaiItem || st.weaponStack.getItem() instanceof net.chakrajutsu.item.KatanaItem;
        // Свечение заряженного куная рисуется на самой модели (client.KunaiGlow): сюда — только его заряд, наблюдателям и себе.
        int glow = kunai && st.weapon > 0.5f ? net.chakrajutsu.chakra.KunaiGlowPack.pack(st.weaponNature.ordinal(), st.weapon / Math.max(1f, cap), st.windBlade) : 0;
        if (glow != st.sentGlow && (glow == 0 || st.sentGlow == 0 || now % 2 == 0)) {
            st.sentGlow = glow;
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new net.chakrajutsu.network.WeaponGlowPayload(p.getId(), glow));
        }
        if (held > 0.5f && now % (st.handCharging ? 2 : 5) == 0) {
            Vec3 at = hand(p, st.handCharging && !arms);
            int n = 1 + (int) (held / 15f);
            // Заряжено оружие — светится оно, а не только ладонь.
            double along = st.weapon < st.hand ? 0.06 : 0.16;
            if (st.weapon >= st.hand && st.weapon > 0.5f && kunai) NatureAura.sparks(p.serverLevel(), st.weaponNature, at); // кунай светится сам, частицы — мелкая добавка
            else if (st.weapon >= st.hand && st.weapon > 0.5f) // заряженное оружие: у каждой стихии своя форма и цвет
                NatureAura.hand(p, st.weaponNature, at, st.weapon / Math.max(1f, cap), st.windBlade);
            // чакра в ладони — без частиц: кисть светится сама (client.HandGlow, хозяин 23.12)
        }
    }

    private static final java.util.Map<java.util.UUID, Long> REFUSED = new java.util.HashMap<>();

    /** «Железо не держит чакру» — не чаще раза в 2 с. */
    static void refuseWeapon(ServerPlayer p, net.minecraft.world.item.ItemStack weapon) {
        long now = p.level().getGameTime();
        Long was = REFUSED.get(p.getUUID());
        if (was != null && now - was < 40) return;
        REFUSED.put(p.getUUID(), now);
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable(net.chakrajutsu.item.ChakraSteel.iron(weapon)
                ? "msg.chakrajutsu.weapon_iron" : "msg.chakrajutsu.weapon_vanilla"), true);
    }

    /** Вместимость старой точки: со стойкой — по её местам (Stance.capacity), не меньше базовой. */
    static float vessel(ChakraData c, java.util.List<HandSeal> stance, HandSeal s, float base) {
        return !net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys() && stance.contains(s) ? Math.max(base, net.chakrajutsu.chakra.Stance.capacity(c, stance, s)) : base;
    }

    /** Из ладони в оружие за тик: не больше rate и места в оружии. Сколько перетекло. */
    public static float palmToWeapon(CastState st, float rate, float cap) {
        float moved = Math.max(0f, Math.min(Math.min(rate, st.hand), cap - st.weapon));
        st.hand -= moved;
        st.weapon += moved;
        return moved;
    }

    /** Рывок к кунаю по пути из ticks тиков начался сейчас: до прилёта и ещё 2 с после него падение не ранит. */
    public static void kunaiFlight(CastState st, long now, float ticks) {
        st.safeFallUntil = now + Math.max(0, Math.min(200, (int) ticks)) + 40;
    }

    /** Не ранит ли сейчас падение (рывок к кунаю). */
    public static boolean safeFall(CastState st, long now) {
        return now <= st.safeFallUntil;
    }

    static boolean monkeyStance(ServerPlayer p) {
        return StanceServer.stance(p).contains(HandSeal.MONKEY);
    }

    /** Цвет стихии (как шестиугольник в колесе стихий): оружие и брошенный кунай светятся им. */
    public static int natureColor(net.chakrajutsu.chakra.Nature n) {
        return switch (n) {
            case FIRE -> 0xFF6A2A;
            case WIND -> 0x7FE08A;
            case LIGHTNING -> 0x9AD8FF;
            case EARTH -> 0xC8913A;
            case WATER -> 0x3E7BFF;
            default -> 0x5AB4FF;
        };
    }

    public static net.minecraft.core.particles.DustParticleOptions natureDust(net.chakrajutsu.chakra.Nature n) {
        return new net.minecraft.core.particles.DustParticleOptions(Vec3.fromRGB24(natureColor(n)).toVector3f(), 1.1f);
    }

    /** За столько тиков гаснет полный заряд куная, когда печать отпустили. */
    private static final float KUNAI_FADE = 10f;

    /** Сколько чакры уходит из глаз за тик, когда её не доливают: полного заряда хватает примерно на минуту. */
    private static final float EYES_FADE = 0.025f;

    /** Сенсорика растёт, пока чакра течёт в глаза (за единицу) и пока они чувствуют, как рядом копит чакру другой (за проверку, раз в 4 тика). */
    private static final float SENSING_FILL = 0.0001f, SENSING_FEEL = 0.0002f;

    /** Чакра в глазах (левый Alt + клавиша чакры): пока держишь, течёт; отпустил — понемногу рассеивается. Нужна чутью (sense). */
    private static void tickEyes(ChakraData chakra, CastState st, float cap) {
        if (st.eyesCharging && !st.faint && !st.lotus && !st.infusing && net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) { // иначе глаза — Птица
            float got = chakra.drainChakra(Math.max(0f, Math.min(Limbs.fillRate(chakra.controlNow()), cap - st.eyes)), net.chakrajutsu.chakra.YinYang.EYES);
            st.eyes += got;
            chakra.trainArt(net.chakrajutsu.chakra.Art.SENSING, got * SENSING_FILL);
        } else if (net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) {
            st.eyes -= EYES_FADE; // новые точки: глаза — Птица, её слабая утечка в StanceEffects.tick
        } else if (Limbs.eyeBoost(chakra.dojutsu()) > 1f && st.eyes >= EYES_MIN) {
            st.eyes -= eyesBurn(chakra, cap); // горящие Шаринган и Бьякуган жгут Птицу (0.9.0.17)
        }
        st.eyes = Math.max(0f, Math.min(cap, st.eyes));
    }

    /** Доли пути «на сколько минут хватает полной Птицы с горящими глазами» от новичка к Богу: 3, 5, 8, 12, 18, 30 при настройках по умолчанию. */
    private static final float[] EYES_STEPS = {0f, 2f / 27, 5f / 27, 9f / 27, 15f / 27, 1f};

    /** Минуты, на которые хватает полной точки Птицы с горящими глазами, на месте scale шкалы контроля. */
    public static double eyesMinutes(float scale) {
        double least = net.chakrajutsu.chakra.ServerConfig.eyesMinutesLeast(), most = net.chakrajutsu.chakra.ServerConfig.eyesMinutesMost();
        return least + (most - least) * net.chakrajutsu.chakra.Rank.along(scale, EYES_STEPS);
    }

    /** Сколько Птицы в тик жгут горящие глаза: полная точка (cap — с глазами и местами стойки) за eyesMinutes, сколько бы печатей ни было. */
    public static float eyesBurn(ChakraData chakra, float cap) {
        return (float) (cap / (eyesMinutes(net.chakrajutsu.chakra.Rank.controlScale(chakra.control())) * 1200.0));
    }

    /** Где ведущая (правая) рука: поднята перед грудью при печати, иначе опущена сбоку. */
    public static Vec3 handPos(ServerPlayer p, boolean raised) {
        return net.chakrajutsu.chakra.WallState.turn(hand(p, raised).subtract(p.position()), net.chakrajutsu.chakra.WallState.side(p)).add(p.position());
    }

    /** То же, будто он стоит на полу: на стену это место поворачивает CloneEcho. */
    static Vec3 hand(ServerPlayer p, boolean raised) {
        double yaw = Math.toRadians(net.chakrajutsu.chakra.WallState.bodyYaw(p));
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        return raised ? p.position().add(fwd.scale(0.42)).add(right.scale(0.1)).add(0, 1.3, 0)
                : p.position().add(right.scale(0.38)).add(fwd.scale(0.05)).add(0, 0.75, 0);
    }

    private static int bodyFlags(ServerPlayer p, CastState st) {
        return (st.wallSide & BodyStatePayload.SIDE_MASK) | ((p.isSprinting() || st.wallRun) && runFuel(p, st) > 1f ? BodyStatePayload.RUN : 0)
                | ((st.grabSide & 7) << BodyStatePayload.GRAB_SHIFT) | (st.lotus ? BodyStatePayload.LOTUS : 0)
                | st.move << BodyStatePayload.MOVE_SHIFT | shield(st) << BodyStatePayload.SHIELD_SHIFT
                | (st.charging || st.infusing || st.handCharging || st.eyesCharging || st.quickLegs > 0f ? BodyStatePayload.FILLING : 0)
                | (st.hand >= 1f ? BodyStatePayload.HAND : 0) | (st.legs >= Limbs.WALL_MIN ? BodyStatePayload.LEGS : 0)
                | (st.eyes >= EYES_MIN ? BodyStatePayload.HEAD : 0)
                | (st.handShroud ? BodyStatePayload.SHROUD | Math.round(3f * net.chakrajutsu.chakra.Access.shroudMastery(p.getData(ModAttachments.CHAKRA).control())) << BodyStatePayload.SHROUD_LEVEL_SHIFT : 0)
                | (int) Math.min(BodyStatePayload.AURA_MASK, Math.round(auraOf(p))) << BodyStatePayload.AURA_SHIFT
                | (SoloSeals.on(p, HandSeal.RAT) ? BodyStatePayload.HIDDEN : 0);
    }

    /** Две ауры (План 0.9.0, этап 6): чувствуешь, если расстояние меньше суммы своего чутья и чужой ауры чакры. */
    public static final double SENSE_BASE = 16, SENSE_MOST = 64, AURA_LEAST = 8, AURA_MOST = 48, AURA_POINT = 2;
    /** Сила (ChakraData.might), с которой аура наибольшая: у новичка около 1. */
    private static final float AURA_MIGHT = 5f;

    /** Чутьё: база растёт с искусством сенсорики (senseBase), Заяц в стойке раздвигает до 64 — наполовину сам, остальное с искусством. */
    public static double senseOf(ServerPlayer p) {
        float hare = Math.min(1f, StanceEffects.power(p, HandSeal.HARE));
        float scale = net.chakrajutsu.chakra.Rank.controlScale(p.getData(ModAttachments.CHAKRA).art(net.chakrajutsu.chakra.Art.SENSING));
        float art = Math.min(scale, net.chakrajutsu.chakra.Rank.SANNIN.ordinal()) / net.chakrajutsu.chakra.Rank.SANNIN.ordinal();
        double base = senseBase(scale, net.chakrajutsu.chakra.ServerConfig.senseBaseLeast(), net.chakrajutsu.chakra.ServerConfig.senseBaseMost());
        return base + (SENSE_MOST - base) * hare * (0.5f + 0.5f * art);
    }

    /**
     * Зрение чакры (0.9.1.6, автор: «дальность нужно сделать больше»): чакра в Птице плавно раздвигает чутьё. Прибавка при полной Птице —
     * 8 у новичка … 64 у Бога (вместе с базой ~24 … ~96 блоков), при пустой — как прежде; Заяц уже в sense и ложится сверху. За стеной —
     * SIGHT_WALL этой дальности. Тускнеть начинает только с SIGHT_FADE_FROM. Общее с клиентом (MobSense, ShieldAura) и с угрозой на сервере.
     */
    public static final double SIGHT_LEAST = 8, SIGHT_MOST = 64, SIGHT_WALL = 0.7, SIGHT_FADE_FROM = 0.75;
    /** Доли прибавки на метках рангов контроля: 8, 14, 21, 32, 46, 64. */
    private static final float[] SIGHT_STEPS = {0f, 6f / 56, 13f / 56, 24f / 56, 38f / 56, 1f};

    public static double sight(double sense, float eyes, float control) {
        float fill = Math.max(0f, Math.min(1f, eyes / Limbs.hold(control)));
        double add = SIGHT_LEAST + (SIGHT_MOST - SIGHT_LEAST) * net.chakrajutsu.chakra.Rank.along(net.chakrajutsu.chakra.Rank.controlScale(control), SIGHT_STEPS);
        return sense + add * fill;
    }

    /** Насколько видно на расстоянии dist при дальности radius: ровно до SIGHT_FADE_FROM, дальше тускнеет до least, за краем — 0. */
    public static float sightFade(double dist, double radius, float least) {
        if (dist > radius || radius <= 0) return 0f;
        double k = Math.max(0.0, Math.min(1.0, (dist / radius - SIGHT_FADE_FROM) / (1.0 - SIGHT_FADE_FROM)));
        return 1f - (1f - least) * (float) k;
    }

    /** Доли пути базы чутья от новичка к Богу на метках рангов (0.9.0.17): 16, 18, 21, 24, 28, 32 при настройках по умолчанию. */
    private static final float[] SENSE_STEPS = {0f, 0.125f, 0.3125f, 0.5f, 0.75f, 1f};

    /** База чутья без Зайца на месте scale шкалы сенсорики: от least у новичка до most у Бога, между метками плавно. */
    public static double senseBase(float scale, double least, double most) {
        return least + (most - least) * net.chakrajutsu.chakra.Rank.along(scale, SENSE_STEPS);
    }

    /** Аура чакры: 8–48 блоков по силе, каждая проведённая точка стойки прибавляет AURA_POINT, Крыса прячет. */
    public static double auraOf(ServerPlayer p) {
        float might = p.getData(ModAttachments.CHAKRA).might();
        double base = AURA_LEAST + (AURA_MOST - AURA_LEAST) * net.minecraft.util.Mth.clamp((might - 1f) / (AURA_MIGHT - 1f), 0f, 1f);
        return (base + AURA_POINT * JutsuServer.conducted(p).size()) * StanceEffects.auraMult(p);
    }

    /** Щит виден и другим: сколько чакры в туловище, грубыми ступенями, чтобы не слать пакет на каждую каплю. */
    private static int shield(CastState st) {
        return st.torso < 1f ? 0 : Math.max(1, Math.min(BodyStatePayload.SHIELD_MAX, Math.round(st.torso / Limbs.capacity(1f) / 2f * BodyStatePayload.SHIELD_MAX)));
    }

    /** Стена и бег ниндзя — наблюдателям. */
    private static void broadcastBody(ServerPlayer p, CastState st) {
        int flags = bodyFlags(p, st);
        if (flags == st.sentBodyState) return;
        st.sentBodyState = flags;
        PacketDistributor.sendToPlayersTrackingEntity(p, new BodyStatePayload(p.getId(), flags));
    }

    /** Клиент сообщил позу рук (складывает печати / концентрация). */
    public static void onHandPose(ServerPlayer p, int mode, int seal) {
        CastState st = p.getData(ModAttachments.CAST);
        if (st.faint && mode != HandPosePayload.CONCENTRATION) mode = HandPosePayload.NONE; // из обморока — только в лотос
        if (mode == HandPosePayload.SEALING && st.handMode == HandPosePayload.NONE) dropBlock(p);
        st.handMode = mode;
        st.handSeal = seal;
        boolean was = st.handCharging;
        st.handCharging = mode == HandPosePayload.HAND_FOCUS;
        // ПКМ на Обезьяне с пустой рукой: Расенган, Чидори или заряд ладони (PalmJutsu, 0.9.1). Со старыми клавишами — как раньше.
        if (st.handCharging && !was && p.getMainHandItem().isEmpty() && !net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) PalmJutsu.begin(p);
        // Зарядка куная чакрой — та же стойка для броска: с её начала открывается окно отбивания, как от нажатия ПКМ.
        if (st.handCharging && !was && HandStrike.weapon(p).getItem() instanceof net.chakrajutsu.item.KunaiItem kunai && !p.getCooldowns().isOnCooldown(kunai)) {
            st.parryFrom = p.level().getGameTime();
            st.parryUntil = st.parryFrom + net.chakrajutsu.chakra.Access.parryTicks(p.getData(ModAttachments.CHAKRA).shuriken());
        }
    }

    /** Держит кунай в стойке: ПКМ или зарядка куная чакрой (она тоже ставит в стойку для броска). */
    public static boolean kunaiStance(ServerPlayer p) {
        if (p.isUsingItem() && p.getUseItem().getItem() instanceof net.chakrajutsu.item.KunaiItem) return true;
        return p.getData(ModAttachments.CAST).handCharging && HandStrike.weapon(p).getItem() instanceof net.chakrajutsu.item.KunaiItem;
    }

    /** Блок в зубы не возьмёшь: начиная складывать печати, персонаж бросает его перед собой (можно подобрать). */
    private static void dropBlock(ServerPlayer p) {
        net.minecraft.world.item.ItemStack stack = p.getMainHandItem();
        if (p.isCreative() || p.isSpectator() || !(stack.getItem() instanceof net.minecraft.world.item.BlockItem block)) return;
        // Факел, семена, цветок — не блок, их можно зажать в зубах.
        if (!block.getBlock().defaultBlockState().blocksMotion()) return;
        net.minecraft.world.item.ItemStack thrown = stack.copy();
        p.getInventory().setItem(p.getInventory().selected, net.minecraft.world.item.ItemStack.EMPTY);
        p.drop(thrown, false, true);
    }

    private static int poseMode(CastState st) {
        return st.infusing ? HandPosePayload.INFUSING : charging(st) >= 0 ? HandPosePayload.POINT_CHARGE : st.handMode;
    }

    /** Какую печать игрок сейчас держит сложенной, заряжая её точку (ПКМ по печати стойки), или −1. Сервер берёт это из своей стойки. */
    public static int charging(CastState st) {
        return st.focusPoint >= 0 && !st.faint ? st.focusPoint : -1;
    }

    private static int poseSeal(CastState st) {
        if (!st.infusing && charging(st) >= 0) return charging(st);
        if (st.infusing && st.prepared == Jutsu.SHADOW_CLONE) return HandPosePayload.CROSS; // печать Креста
        if (st.infusing && !st.preparedSeals.isEmpty()) return st.preparedSeals.get(st.preparedSeals.size() - 1).ordinal();
        return st.handSeal;
    }

    /** Рассылает позу рук игрокам, которые его видят (самому — не нужно, он рисует свою позу сам). */
    private static void broadcastPose(ServerPlayer p, CastState st) {
        int mode = poseMode(st), seal = poseSeal(st);
        int packed = (mode << 8) | (seal + 1);
        if (packed == st.sentPose) return;
        st.sentPose = packed;
        PacketDistributor.sendToPlayersTrackingEntity(p, new HandPosePayload(p.getId(), mode, seal));
    }

    /** Новый наблюдатель сразу видит, что игрок складывает печати. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer viewer) {
            CastState st = target.getData(ModAttachments.CAST);
            int mode = poseMode(st);
            if (mode != 0) PacketDistributor.sendToPlayer(viewer, new HandPosePayload(target.getId(), mode, poseSeal(st)));
            int body = bodyFlags(target, st);
            if (body != 0) PacketDistributor.sendToPlayer(viewer, new BodyStatePayload(target.getId(), body));
            if (st.sentShroud != 0 || st.sentCharges != 0) PacketDistributor.sendToPlayer(viewer, new net.chakrajutsu.network.ShroudPayload(target.getId(), st.sentShroud, st.sentCharges));
            if (st.sentGlow != 0) PacketDistributor.sendToPlayer(viewer, new net.chakrajutsu.network.WeaponGlowPayload(target.getId(), st.sentGlow));
        }
    }

    /**
     * Стоит на воде на чакре, на стене или держится за край: для сервера он в воздухе, и без этого весь свой тик проваливался бы всё быстрее — под водой
     * или ниже по стене оказывались бы его глаза, прицел, частицы и всё, что он выпускает. Вверх (отпрыгнул, подбросило) — не трогает.
     */
    @SubscribeEvent
    public static void onTickPre(net.neoforged.neoforge.event.tick.PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (!st.waterWalking && st.wallSide == 0 && st.grabSide == 0) return;
        Vec3 v = p.getDeltaMovement();
        if (v.y < 0) p.setDeltaMovement(v.x, 0, v.z);
    }

    /** После усиленного прыжка/рывка приземление мягче на ту высоту, что дала чакра. */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (safeFall(st, p.level().getGameTime())) { // рывок к кунаю
            event.setDistance(0f);
            return;
        }
        // Ударная волна Змеи и Быка — от всей высоты падения (с вершины прыжка), до того как отскок и гашение её срежут:
        // раньше отскок на чакре обнулял «падение» до высоты, откуда прыгнул, и волна не срабатывала почти никогда (хозяин 23.12).
        if (!net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) quake(p, st, event.getDistance());
        if (st.waterWalking) {
            // Встал на воду с высоты: вода гасит удар, как и без чакры.
            event.setDistance(0f);
            return;
        }
        if (p.level().getGameTime() <= st.boostUntil) {
            float fall = event.getDistance();
            // Отскок вверх: высота, набранная им самим, не ранит — считается только падение ниже места отскока.
            if (!Double.isNaN(st.hopY)) fall = (float) Math.min(fall, Math.max(0, st.hopY - p.getY()));
            event.setDistance(Math.max(0f, fall - st.boostSoften));
        }
        absorbFall(p, st, event);
    }

    /** Чакра ног на каждый блок падения сверх безопасной высоты: при нулевом контроле и при полном. */
    public static final float FALL_COST = 2.4f, FALL_COST_MASTER = 1.2f;

    /**
     * Чакра в ногах гасит удар о землю: чем выше падал, тем больше её уходит. Сначала тратится та, что уже в ногах,
     * недостающее ноги тянут из синего запаса (по той же цене, что и любое движение). Не хватило — остаток бьёт как обычно.
     * Пустые ноги (меньше BOOST_MIN) не спасают: чакру надо успеть влить до приземления.
     */
    private static void absorbFall(ServerPlayer p, CastState st, LivingFallEvent event) {
        if (!net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) {
            snakeFall(p, st, event);
            return;
        }
        float safe = (float) p.getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
        float over = event.getDistance() - safe;
        if (over <= 0f || st.legs < Limbs.BOOST_MIN || st.faint || p.getAbilities().mayfly) return;
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        float eff = Limbs.effectiveControl(chakra.controlNow(), st.concentration);
        float perBlock = Math.max(0.1f, FALL_COST + (FALL_COST_MASTER - FALL_COST) * eff);
        float need = over * perBlock;
        float got = Math.min(st.legs, need);
        st.legs -= got;
        if (got < need) got += chakra.drainChakra((need - got) * Limbs.LEG_COST, net.chakrajutsu.chakra.YinYang.MOVEMENT) / Limbs.LEG_COST;
        event.setDistance(safe + Math.max(0f, over - got / perBlock));
        if (got >= need - 0.01f) event.setDistance(0f);
        train(p, chakra, AGILITY_JUMP);

        ServerLevel level = p.serverLevel();
        int n = 10 + (int) Math.min(40f, got);
        net.chakrajutsu.effect.Fx.send(level, net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX(), p.getY() + 0.1, p.getZ(), n, 0.5, 0.05, 0.5, 0.06);
        net.minecraft.world.level.block.state.BlockState ground = level.getBlockState(p.getOnPos());
        if (!ground.isAir()) {
            net.chakrajutsu.effect.Fx.send(level, new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground), p.getX(), p.getY() + 0.1, p.getZ(),
                    n, 0.6, 0.05, 0.6, 0.1);
        }
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BREEZE_LAND, SoundSource.PLAYERS, 0.5f + Math.min(0.6f, over / 30f), 0.8f);
    }

    /**
     * Гашение падения стойкой (хозяин 23.12), вместо ног: Змея одна гасит часть удара (fallSnakeShare), тратя свой заряд за блок
     * сверх безопасной высоты; со Змеёй Бык гасит почти всё (fallOxShare), но дорого, и приземление тяжёлое — пыль и ударная волна;
     * со Змеёй Собака — дёшево (fallDogCost), а остаток принимает её щит (как любой урон телу). Бык и Собака без Змеи, Тигр и Лошадь
     * падение не гасят. Перекат на Shift — бесплатный, как был.
     */
    /** Волна: в стойке Змея и Бык с зарядом, упал с высоты не ниже порога (quakeMinFall сверх безопасной). Возвращает, скольких задело. */
    static int quake(ServerPlayer p, CastState st, float fall) {
        java.util.List<HandSeal> stance = StanceServer.stance(p);
        int ox = HandSeal.OX.ordinal();
        if (st.faint || p.isInWater() || !stance.contains(HandSeal.SNAKE) || !stance.contains(HandSeal.OX) || st.points[ox] <= 0.5f) return 0;
        float over = fall - (float) p.getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        float oxFill = Math.min(1f, st.points[ox] / Math.max(1f, Limbs.capacity(chakra.control())));
        return OxQuake.land(p, fall, over, oxFill);
    }

    static void snakeFall(ServerPlayer p, CastState st, LivingFallEvent event) {
        float safe = (float) p.getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
        float over = event.getDistance() - safe;
        int sn = HandSeal.SNAKE.ordinal();
        java.util.List<HandSeal> stance = StanceServer.stance(p);
        if (over <= 0f || !stance.contains(HandSeal.SNAKE) || st.points[sn] < 0.5f || st.faint || p.getAbilities().mayfly) return;
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        boolean ox = stance.contains(HandSeal.OX) && st.points[HandSeal.OX.ordinal()] > 0.5f, dog = !ox && stance.contains(HandSeal.DOG) && st.torso > 0.5f;
        float share = ox ? net.chakrajutsu.chakra.ServerConfig.fallOxShare() : net.chakrajutsu.chakra.ServerConfig.fallSnakeShare();
        float eff = Limbs.effectiveControl(chakra.controlNow(), st.concentration);
        float perBlock = Math.max(0.05f, FALL_COST + (FALL_COST_MASTER - FALL_COST) * eff)
                * (ox ? net.chakrajutsu.chakra.ServerConfig.fallOxCost() : dog ? net.chakrajutsu.chakra.ServerConfig.fallDogCost() : 1f);
        float fall = event.getDistance(), oxFill = ox ? Math.min(1f, st.points[HandSeal.OX.ordinal()] / Math.max(1f, Limbs.capacity(chakra.control()))) : 0f;
        float want = over * share, need = want * perBlock, got = Math.min(st.points[sn], need);
        st.points[sn] -= got;
        float saved = got / perBlock;
        event.setDistance(safe + Math.max(0f, over - saved));
        train(p, chakra, AGILITY_JUMP);
        ServerLevel level = p.serverLevel();
        int n = 8 + (int) Math.min(40f, saved * 2);
        // Другим — облако чакры у ступней; себе — несколько искр, иначе от первого лица оно закрывает прицел.
        for (ServerPlayer other : level.players()) net.chakrajutsu.effect.Fx.send(level, other, net.chakrajutsu.effect.ModParticles.CHAKRA.get(), false,
                p.getX(), p.getY() + 0.1, p.getZ(), other == p ? 3 : n, 0.5, 0.05, 0.5, 0.05);
        net.minecraft.world.level.block.state.BlockState ground = level.getBlockState(p.getOnPos());
        if (ox && saved > 2f) { // тяжёлое приземление: пыль кольцом и ударная волна
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                if (!ground.isAir()) net.chakrajutsu.effect.Fx.send(level, new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground),
                        p.getX() + Math.cos(a) * 0.8, p.getY() + 0.1, p.getZ() + Math.sin(a) * 0.8, 3, 0.1, 0.05, 0.1, 0.15);
                net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CLOUD, p.getX() + Math.cos(a) * 1.2, p.getY() + 0.1, p.getZ() + Math.sin(a) * 1.2, 0, Math.cos(a), 0.02, Math.sin(a), 0.25);
            }
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 0.6f + Math.min(0.6f, over / 30f), 0.8f);
        }
        if (!(ox && saved > 2f)) level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BREEZE_LAND, SoundSource.PLAYERS, 0.5f, 0.9f);
    }

    /** Отпустил кнопку вливания без сложенной техники. Переборщил с чакрой на воде — отпрыгивает. */
    public static void onChargeRelease(ServerPlayer p, CastState st) {
        st.charging = false;
        float control = p.getData(ModAttachments.CHAKRA).control();
        // Перебор — от настоящей вместимости ног: с местами стойки Тигр держит больше базовой (0.9.0.15).
        float legCap = vessel(p.getData(ModAttachments.CHAKRA), StanceServer.stance(p), HandSeal.TIGER, Limbs.legCapacity(control));
        if (st.waterWalking && st.legs > legCap * Limbs.WATER_OVERFILL) {
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, 0.9, v.z);
            p.hurtMarked = true;
            st.legs -= Limbs.legPart(st.legs, control, 1f); // как любой прыжок
            net.chakrajutsu.effect.Fx.send(p.serverLevel(), ParticleTypes.SPLASH, p.getX(), p.getY(), p.getZ(), 30, 0.4, 0.1, 0.4, 0.2);
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, 0.6f, 1.4f);
        }
    }

    /** Удар на скорости (блоков в тик): урон за каждую единицу сверх CRASH_FROM, но не меньше CRASH_LEAST; быстрее CRASH_MAX не летают. */
    private static final float CRASH_DAMAGE = 2.5f, CRASH_FROM = 1.2f, CRASH_LEAST = 1f, CRASH_MAX = 4.2f;

    /** Врезался в стену или встал рывком в землю без чакры: чем быстрее нёсся, тем больнее. */
    private static void crash(ServerPlayer p, boolean wall, float speed) {
        if (!(speed > 0f)) return;
        float damage = Math.max(CRASH_LEAST, CRASH_DAMAGE * (Math.min(CRASH_MAX, speed) - CRASH_FROM));
        p.hurt(wall ? p.damageSources().flyIntoWall() : p.damageSources().fall(), damage);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), damage > 4f ? SoundEvents.PLAYER_BIG_FALL : SoundEvents.PLAYER_SMALL_FALL,
                SoundSource.PLAYERS, 0.8f, 0.9f);
    }

    /** Тяжело приземлился: пыль и звук — и всем, кто его видит (у самого игрока они уже были). */
    public static void onLanding(ServerPlayer p, float fall) {
        CastState st = p.getData(ModAttachments.CAST);
        long now = p.level().getGameTime();
        if (!(net.chakrajutsu.chakra.Access.landing(fall) >= 0f) || p.isSpectator() || now - st.landedAt < 4 && now >= st.landedAt) return;
        st.landedAt = now;
        PacketDistributor.sendToPlayersTrackingEntity(p, new net.chakrajutsu.network.LandingPayload(p.getId(), Math.min(fall, 5f)));
    }

    /** Подкат: лёг (поза SLIDING, хитбокс 0,6 — PlayerSlideMixin) или встал. В обмороке поза своя. */
    static void slide(ServerPlayer p, CastState st, boolean on) {
        st.slideUntil = on ? p.level().getGameTime() + SLIDE_MOST : 0;
        if (st.faint) return;
        p.setForcedPose(on ? net.minecraft.world.entity.Pose.SLIDING : null);
    }

    /** Оттолкнулся в воздухе от противника, как от стены: того чуть толкает вниз и от игрока. */
    private static boolean spring(ServerPlayer p, CastState st, int id) {
        long now = p.level().getGameTime();
        if (now - st.springAt < SPRING_GAP || !(p.level().getEntity(id) instanceof net.minecraft.world.entity.LivingEntity t) || t == p || !t.isAlive()
                || t.distanceToSqr(p) > 16) return false;
        st.springAt = now;
        p.resetFallDistance();
        Vec3 away = t.position().subtract(p.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 1.0E-4 ? Vec3.ZERO : away.normalize().scale(0.15);
        Vec3 v = t.getDeltaMovement();
        t.setDeltaMovement(v.x + away.x, Math.min(v.y, -SPRING_PUSH), v.z + away.z);
        t.hurtMarked = true;
        Vec3 at = p.position().add(t.position()).scale(0.5).add(0, 0.8, 0);
        net.chakrajutsu.effect.Fx.send(p.serverLevel(), net.minecraft.core.particles.ParticleTypes.CLOUD, at.x, at.y, at.z, 6, 0.2, 0.1, 0.2, 0.02);
        p.level().playSound(null, at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_WEAK, net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 1.4f);
        return true;
    }

    /** Клиент сделал усиленный прыжок/рывок: списываем чакру из ног. */
    public static void onBoost(ServerPlayer p, int kind, float used) {
        CastState st = p.getData(ModAttachments.CAST);
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        if (kind == net.chakrajutsu.network.MoveBoostPayload.BOAR_PIERCE) {
            st.pierceAt = p.level().getGameTime();
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.BRAKE_WAVE) {
            ChakraFlashes.brakeWave(p, used);
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.BOAR_RUSH) {
            ChakraFlashes.wedge(p, used);
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.KUNAI_FLIGHT) {
            // Рывок к кунаю (хозяин 23.12, 0.9.0.7): урона от падения не бывает — ни с земли, ни со стены, ни при прилёте ниже.
            p.resetFallDistance();
            kunaiFlight(st, p.level().getGameTime(), used);
            return;
        }
        if (st.faint) return;
        if (kind == net.chakrajutsu.network.MoveBoostPayload.MAGNET) {
            // Сошёл с края на бегу: тянет к земле, приземление мягче на несколько блоков.
            st.boostSoften = Math.max(st.boostSoften, 4f);
            st.boostUntil = Math.max(st.boostUntil, p.level().getGameTime() + 60);
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.WALL_GRAB) {
            // Зацепился за стену в воздухе: падение прервано.
            p.resetFallDistance();
            train(p, chakra, AGILITY_GRAB);
            chakra.trainStrength(BodyStrength.GRAB);
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.ROLL) {
            // Перекат: Shift нажат у самой земли — падение гасится (с ловкостью — с любой высоты, какую она держит), скорость остаётся.
            p.resetFallDistance();
            st.boostSoften = Math.max(st.boostSoften, ROLL_SOFTEN + ROLL_SOFTEN_AGILE * chakra.agility());
            st.boostUntil = p.level().getGameTime() + ROLL_TICKS;
            train(p, chakra, AGILITY_ROLL);
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.SNAKE_JUMP) { // прыжок к прицелу: платит Змея, ноги не трогает
            int sn = HandSeal.SNAKE.ordinal();
            float taken = Math.max(0f, Math.min(used, st.points[sn]));
            st.points[sn] -= taken;
            Exhaustion.tire(chakra, taken * Exhaustion.BOOST_TIRE);
            p.resetFallDistance();
            st.boostSoften = (float) Limbs.jumpExtra(taken) + 1.5f;
            st.boostUntil = p.level().getGameTime() + 100;
            train(p, chakra, AGILITY_JUMP);
            ChakraFlashes.push(p, taken, chakra.controlNow());
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.HORSE_JUMP) { // прыжок одной Лошади: платит её точка (сердце), ноги и Тигр не тратятся
            int hs = HandSeal.HORSE.ordinal();
            float most = (float) (net.chakrajutsu.chakra.ServerConfig.horseHopCost() * net.chakrajutsu.chakra.ServerConfig.horseStepMost() / net.chakrajutsu.chakra.ServerConfig.horseStep());
            float taken = Math.max(0f, Math.min(Math.min(used, most), st.points[hs]));
            st.points[hs] -= taken;
            Exhaustion.tire(chakra, taken * Exhaustion.BOOST_TIRE);
            p.resetFallDistance();
            st.boostSoften = (float) Limbs.dashDistance(Limbs.BOOST_MIN) + 3f;
            st.boostUntil = p.level().getGameTime() + 100;
            train(p, chakra, AGILITY_JUMP);
            ChakraFlashes.push(p, taken, chakra.controlNow());
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.SLIDE) {
            slide(p, st, used > 0);
            if (used > 0) train(p, chakra, AGILITY_ROLL);
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.SPRING) {
            if (spring(p, st, (int) used)) train(p, chakra, AGILITY_JUMP);
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.TOUCH) {
            p.resetFallDistance();
            st.boostSoften = Math.max(st.boostSoften, TOUCH_SOFTEN);
            st.boostUntil = p.level().getGameTime() + TOUCH_TICKS;
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.BEHIND) {
            spendEyes(st);
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.TARGET) { // рывок к подсвеченной цели: только с чакрой в Птице на его цену, она и платит (0.9.0.17, хозяин 25.12)
            spendEyes(st); // не хватило — не списывает (клиент такой рывок не начинает)
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.SLAM || kind == net.chakrajutsu.network.MoveBoostPayload.STOMP) {
            crash(p, kind == net.chakrajutsu.network.MoveBoostPayload.SLAM, used);
            return;
        }
        if (kind == net.chakrajutsu.network.MoveBoostPayload.BRAKE) {
            st.legs -= Math.max(0f, Math.min(used, st.legs));
            net.chakrajutsu.effect.Fx.send(p.serverLevel(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX(), p.getY() + 0.1, p.getZ(), 6, 0.25, 0.05, 0.25, 0.01);
            return;
        }
        train(p, chakra, kind == net.chakrajutsu.network.MoveBoostPayload.WALL_JUMP ? AGILITY_WALL_JUMP : AGILITY_JUMP);
        if (kind == net.chakrajutsu.network.MoveBoostPayload.HOP) trainHop(chakra, st, p.level().getGameTime());
        // Отскок в ритме бесплатный: пока летит, и бег чакру не тратит.
        st.hopUntil = kind == net.chakrajutsu.network.MoveBoostPayload.HOP ? p.level().getGameTime() + 45 : 0;
        st.hopY = kind == net.chakrajutsu.network.MoveBoostPayload.HOP ? p.getY() : Double.NaN;
        // Отскок темпа чакру не тратит (хозяин 23.12: «темп не должен тратить чакру»); прыжки и рывки — Тигр (ноги).
        float taken = kind == net.chakrajutsu.network.MoveBoostPayload.HOP ? 0f
                : Math.max(0f, Math.min(used * StanceEffects.tigerCost(p), st.legs)); // Тигр без Лошади: сразу наибольшая скорость, но дороже
        st.legs -= taken;
        Exhaustion.tire(chakra, taken * Exhaustion.BOOST_TIRE);
        p.resetFallDistance();
        // Смягчить приземление на ту высоту, что прибавила чакра (+ запас), в течение 5 секунд.
        st.boostSoften = switch (kind) {
            case net.chakrajutsu.network.MoveBoostPayload.JUMP -> (float) Limbs.jumpExtra(taken) + 1.5f;
            case net.chakrajutsu.network.MoveBoostPayload.DASH_DOWN -> (float) Limbs.dashDistance(taken) + 3f;
            default -> (float) Limbs.dashDistance(taken) * 0.7f + 2f; // рывок может унести вверх
        };
        st.boostUntil = p.level().getGameTime() + 100;
        if (kind == net.chakrajutsu.network.MoveBoostPayload.AIR_DASH || kind == net.chakrajutsu.network.MoveBoostPayload.DASH_DOWN && st.grabSide == 0) puff(p);
        else if (kind == net.chakrajutsu.network.MoveBoostPayload.JUMP) ChakraFlashes.push(p, taken, chakra.controlNow());
        else net.chakrajutsu.effect.Fx.send(p.serverLevel(), ParticleTypes.CLOUD, p.getX(), p.getY() + 0.1, p.getZ(), 6, 0.2, 0.05, 0.2, 0.03);
    }

    /** Облачко, от которого оттолкнулся в воздухе, — для остальных: свой клиент уже нарисовал его сам (AirDash.puff). */
    private static void puff(ServerPlayer p) {
        Vec3 at = p.position().add(0, 0.35, 0).subtract(p.getLookAngle().scale(0.6));
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other == p) continue;
            net.chakrajutsu.effect.Fx.send(p.serverLevel(), other, ParticleTypes.POOF, false, at.x, at.y, at.z, 10, 0.15, 0.12, 0.15, 0.05);
            net.chakrajutsu.effect.Fx.send(p.serverLevel(), other, ParticleTypes.CLOUD, false, at.x, at.y, at.z, 5, 0.12, 0.1, 0.12, 0.04);
        }
    }

    /** Защита: какую долю урона гасит заряженное туловище и сколько чакры уходит на единицу урона. */
    public static final float GUARD_SHARE = 0.8f, GUARD_COST = 2f;

    /**
     * Чакра в туловище гасит урон, держать ничего не надо. Считается урон, который и правда дойдёт до тела: после брони и
     * вне неуязвимости от прошлого удара. От голода, удушья и пустоты не защищает.
     */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CastState st = p.getData(ModAttachments.CAST);
        var src = event.getSource();
        if (st.torso <= 0f || event.getNewDamage() <= 0f || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypeTags.NO_IMPACT)
                || src.is(DamageTypes.STARVE) || src.is(DamageTypes.IN_WALL)) return;
        // Стихия атаки сильнее стихии щита Собаки — часть урона идёт мимо щита (ElementPierce).
        float share = GUARD_SHARE * ElementPierce.keep(ElementPierce.attack(src, p), BodyNature.of(st, HandSeal.DOG));
        // Земля в щите (0.9.1.8): тот же урон держит дешевле по чакре (natureEarthShield).
        float cost = GUARD_COST * (BodyNature.of(st, HandSeal.DOG) == net.chakrajutsu.chakra.Nature.EARTH && !net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys() ? 1f - net.chakrajutsu.chakra.ServerConfig.natureEarthShield() : 1f);
        float absorb = Math.min(event.getNewDamage() * share, st.torso / cost);
        event.setNewDamage(event.getNewDamage() - absorb);
        st.torso = Math.max(0f, st.torso - absorb * cost);
        StanceEffects.thorns(p, src, absorb); BodyNature.fireShield(p, st, src, absorb);
        ChakraFlashes.shield(p, src, st.torso, vessel(p.getData(ModAttachments.CHAKRA), StanceServer.stance(p), HandSeal.DOG, Limbs.hold(p.getData(ModAttachments.CHAKRA).controlNow())));
        net.chakrajutsu.effect.Fx.send(p.serverLevel(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX(), p.getY() + 1.0, p.getZ(), 8 + (int) Math.min(20f, absorb * 2f), 0.4, 0.5, 0.4, 0.02);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.5f, 1.5f);
    }

    /** Чакра туловища, уходящая за тик под водой. */
    private static final float BREATH_COST = 0.03f;

    /** Чакра в груди: воздух под водой уходит медленнее, а она сама понемногу тратится. */
    @SubscribeEvent
    public static void onBreathe(LivingBreatheEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.canBreathe() || event.getConsumeAirAmount() <= 0) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (st.torso < 1f) return;
        st.torso -= BREATH_COST;
        st.breath += event.getConsumeAirAmount() / net.chakrajutsu.chakra.Access.breath(p.getData(ModAttachments.CHAKRA).controlNow());
        int whole = (int) st.breath;
        st.breath -= whole;
        event.setConsumeAirAmount(whole);
    }

    /** Чем больше чакры в глазах, тем ярче видна чужая: глаза, полные без сенсорики, — 1, с ней — до 1,6. */
    public static float eyesBright(float eyes, float control) {
        return 0.6f + 0.4f * Math.min(4f, eyes / Limbs.hold(control));
    }

    /**
     * С какого расстояния чует того, у кого заряжены эти конечности: полные глаза удваивают радиус, а больше чакры, чем в них помещается без
     * сенсорики, — раздвигает его дальше в той же мере. Общее с клиентом (ShieldAura).
     */
    public static double senseRadius(float eyes, float control, boolean legs, boolean torso, boolean hand) {
        int limbs = (legs ? 1 : 0) + (torso ? 1 : 0) + (hand ? 1 : 0);
        return SENSE_RADIUS * (1 + EYES_RADIUS * Math.min(4f, eyes / Limbs.hold(control))) * (1 + LIMB_RADIUS * limbs);
    }

    /**
     * Напряжение от чужой чакры поблизости и ужас перед намного более сильным. Раз в 4 тика. Свои по клану не давят и не пугают:
     * их чакра идёт отдельно (ally). Чакра в глазах (сенсорика) расширяет радиус и показывает, с какой стороны давит.
     */
    public static void sense(ServerPlayer observer, ChakraData own, CastState st) {
        float tension = 0f, ally = 0f;
        boolean horror = false, feels = false;
        java.util.List<ServerPlayer> scarers = new java.util.ArrayList<>();
        long now = observer.level().getGameTime();
        double fromX = 0, fromZ = 0;
        float ownMight = Math.max(0.1f, own.might());
        double feel = sight(senseOf(observer), st.eyes, own.control()); // 0.9.1.6: Птица раздвигает и чутьё угрозы
        for (ServerPlayer s : observer.serverLevel().players()) {
            if (s == observer || s.isSpectator()) continue;
            double dist = s.distanceTo(observer);
            CastState ss = s.getData(ModAttachments.CAST);
            double radius = feel + auraOf(s); // своё чутьё + его аура (Крыса прячет — в auraOf)
            if (dist > radius) continue;
            float amount = (ss.infusing ? ss.infused : 0f) + (ss.charging ? ss.legs / Limbs.LEG_MOVES + ss.torso : 0f)
                    + (ss.handCharging ? Math.max(ss.hand, ss.weapon) : 0f);
            if (amount <= 0f) continue;
            feels = true;
            // Чем больше объём и контроль противника относительно своих, тем сильнее давит его чакра.
            float ratio = s.getData(ModAttachments.CHAKRA).might() / ownMight;
            float press = amount / 60f * ratio * (float) (1.0 - dist / radius);
            if (Clans.same(observer, s)) {
                ally += press;
                continue;
            }
            tension += press;
            fromX += (s.getX() - observer.getX()) / Math.max(0.1, dist) * press;
            fromZ += (s.getZ() - observer.getZ()) / Math.max(0.1, dist) * press;
            // Пугает один и тот же не чаще раза в 10 минут; давить сильнее он может и тогда, но без нового испуга.
            if (ratio >= HORROR_RATIO && amount >= 40f && own.canScare(s.getUUID(), now)) {
                horror = true;
                scarers.add(s);
            }
        }
        if (feels && st.eyes >= EYES_MIN) own.trainArt(net.chakrajutsu.chakra.Art.SENSING, SENSING_FEEL);
        st.tension = Math.min(1f, tension);
        st.ally = Math.min(1f, ally);
        st.from = st.eyes < EYES_MIN || tension <= 0f ? Float.NaN : (float) Math.toDegrees(Math.atan2(-fromX, fromZ));
        if (horror && now >= st.horrorUntil) {
            st.horrorUntil = now + HORROR_TICKS;
            for (ServerPlayer s : scarers) own.scaredBy(s.getUUID(), now);
            // Темнота, как от вардена: пульсирует, затем тает. Сердце стучит у клиента (SpeedVignette).
            observer.addEffect(new MobEffectInstance(MobEffects.DARKNESS, HORROR_TICKS + 20, 0, false, false));
            observer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, HORROR_TICKS, 6, false, false));
            observer.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, HORROR_TICKS, 2, false, false));
            observer.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, HORROR_TICKS, 2, false, false));
            observer.displayClientMessage(Component.translatable("msg.chakrajutsu.horror"), true);
        }
    }

    /**
     * Рассеивание тренирует контроль (+0,001 × рассеянная/20, от 5 чакры). Рассеянная чакра уже была потрачена
     * из запаса, так что для истощения она обычная трата. Единственная защита от фарма — удар по телесной чакре:
     * восьмая часть рассеянного; не хватает телесной — недостаток бьёт по здоровью, как при излишке.
     */
    public static final float DISPEL_MIN = 5f, DISPEL_CONTROL = 0.001f, DISPEL_BODY_COST = 0.12f;

    private static void trainFromDispel(ServerPlayer p, CastState st, float amount) {
        if (amount < DISPEL_MIN) return;
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        chakra.trainControl(DISPEL_CONTROL * (amount / 20f));
        float cost = amount * DISPEL_BODY_COST;
        float deficit = cost - chakra.spendBody(cost);
        if (deficit > 0f) {
            float health = p.getHealth() - deficit * p.getMaxHealth() / Math.max(1f, chakra.bodyMax());
            if (health <= 0f) {
                Exhaustion.die(p);
            } else {
                p.setHealth(health);
            }
        }
    }

    /** Клавиша «рассеять клонов»: свои двойники, где бы в этом мире ни были, исчезают в дыму. Чакра в теле и печати остаются. */
    public static void dispelClones(ServerPlayer p) {
        Transform.end(p);
        for (CloneEntity clone : CloneEntity.of(p)) clone.dispel(); // сам рассеял — остаток чакры возвращается (удар у теневого только списал бы ян)
    }

    /** Кнопка рассеивания: свои клоны исчезают, туман рассеивается, своя земляная стена рядом осыпается, печати распадаются. */
    public static void dispel(ServerPlayer p) {
        Transform.end(p); // клавиша рассеивания снимает и Превращение
        ServerLevel level = p.serverLevel();
        UUID id = p.getUUID();
        dispelClones(p);
        PalmJutsu.cancel(p);
        WorldEffects.removeMists(level, id);
        WorldEffects.dispelWalls(p);
        FireBreath.stop(p);
        CastState st = p.getData(ModAttachments.CAST);
        // Чакра в теле (ноги, туловище, ладонь) и уже влитая в технику рассеивается и в запас не возвращается.
        // Остальные точки стойки (Крыса, Бык, Заяц, Дракон, Баран, Кабан…) — тоже: раньше G их не трогала (баг 0.9).
        float points = 0f;
        for (HandSeal s : HandSeal.values()) if (s.ordinal() < st.points.length) points += st.points[s.ordinal()];
        boolean hadLimbs = st.legs > 0.5f || st.torso > 0.5f || st.hand > 0.5f || st.weapon > 0.5f || st.eyes > 0.5f || points > 0.5f;
        trainFromDispel(p, st, st.legs * Limbs.LEG_COST + st.torso + st.hand + st.weapon + st.eyes + st.infused + points);
        if (points > 0.5f) net.chakrajutsu.effect.ModParticles.scatter(level, p.getX(), p.getY() + 1.0, p.getZ(), 10 + (int) points / 2, 0.4);
        boolean hadInfused = st.infused > 0.5f;
        // Видно, как рассеянная чакра улетает: из ног — снизу, из туловища и техники — от груди.
        if (st.legs > 0.5f) net.chakrajutsu.effect.ModParticles.scatter(level, p.getX(), p.getY() + 0.25, p.getZ(), 10 + (int) (st.legs / Limbs.LEG_MOVES / 2), 0.25);
        if (st.torso > 0.5f || hadInfused) net.chakrajutsu.effect.ModParticles.scatter(level, p.getX(), p.getY() + 1.1, p.getZ(), 10 + (int) (st.torso + st.infused) / 2, 0.35);
        if (st.hand > 0.5f || st.weapon > 0.5f) {
            Vec3 at = handPos(p, false);
            net.chakrajutsu.effect.ModParticles.scatter(level, at.x, at.y, at.z, 8 + (int) (st.hand + st.weapon) / 2, 0.1);
        }
        st.legs = st.torso = st.hand = st.weapon = st.eyes = st.quickLegs = 0f;
        java.util.Arrays.fill(st.points, 0f);
        st.weaponNature = net.chakrajutsu.chakra.Nature.NONE;
        BodyNature.clear(st);
        st.overload = 0f;
        st.ramOwed = 0f; // невозвращённое Бараном пропадает
        WindBlade.drop(p, st);
        java.util.Arrays.fill(st.lastCharge, 0f); // рассеянное — не работа печатей
        st.charging = false;
        if (st.prepared != null) {
            st.reset();
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.seals_faded"), true);
        }
        if (hadLimbs || hadInfused) {
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.3f, 1.6f);
        }
    }

    private Mobility() {}
}
