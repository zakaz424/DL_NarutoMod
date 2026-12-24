package net.chakrajutsu.jutsu;

import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.chakra.Stance;
import net.chakrajutsu.chakra.ServerConfig;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Что даёт заряд каждой точки стойки (План 0.9.0, этап 2) и стихия в оружии и в заряженном ударе (этап 7). Всё умножается на силу печати
 * (Stance.power: заряд / вместимость × (1 − рана) × пружина). Тигр, Собака, Обезьяна и Птица работают как ноги, туловище, ладонь и глаза
 * раньше — их прежнее действие в Mobility и HandStrike. Числа — «выбрано за тебя» в плане, все здесь, чтобы легко менять.
 * Техники и их стихии не трогаем: стихия здесь — только оружие и заряженный удар.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class StanceEffects {
    /** Дракон: действующий контроль до +0,15 (ранг и места не меняет). */
    static final float DRAGON_CONTROL = 0.15f;
    /** Бык: до 4 золотых сердец (8 здоровья), 2 чакры за единицу; удары не отбрасывают. */
    static final float OX_HEARTS = 8f, OX_COST = 2f;
    /** Змея: 20 секунд с зарядом выше половины — одно уклонение, оно стоит 10 чакры Змеи. */
    static final int SNAKE_READY_TICKS = 400;
    static final float SNAKE_HALF = 0.5f, DODGE_COST = 10f;
    /** Баран: синяя чакра восстанавливается до вдвое быстрее. */
    static final float RAM_REGEN = 1f;
    /** Лошадь: бег тратит её, а не ноги, и утомляет до вдвое меньше. */
    static final float HORSE_TIRE = 0.5f;
    /** Тигр: удар вблизи до +20%, за удар — немного чакры ног. Кабан: до +30%, на скорости ещё до +20%, отбрасывание сильнее. */
    static final float TIGER_HIT = 0.2f, TIGER_HIT_COST = 0.5f, BOAR_HIT = 0.3f, BOAR_SPEED_HIT = 0.2f, BOAR_KNOCK = 0.5f;
    /** Скорость (блоков за тик), при которой бонус Кабана за скорость полный. */
    static final double BOAR_FULL_SPEED = 0.4;
    /** Заяц: радиус чутья до вдвое больше. Крыса: твоя аура чакры до 70% меньше. */
    static final float HARE_SENSE = 1f, RAT_HIDE = 0.7f;
    /** Обезьяна: брошенный кунай до 25% быстрее. */
    static final float MONKEY_THROW = 0.25f;
    /** Шипы Собаки с ранга контроля Санин: доля поглощённого щитом, что возвращается ударившему вблизи. */
    static final float DOG_THORNS = 0.3f;
    static final double THORNS_REACH = 5.0;
    /** Убранная из стойки новая точка теряет заряд за 2 секунды; без доливки течёт как глаза. */
    static final float LOST_TICKS = 40f, POINT_FADE = 0.025f;

    private static final ResourceLocation OX_KNOCK = ChakraJutsuMod.id("ox_knockback");
    /** Место под сердца Быка: без него игра режет поглощение до нуля (предел — атрибут MAX_ABSORPTION, у игрока 0). */
    private static final ResourceLocation OX_ROOM = ChakraJutsuMod.id("ox_hearts");

    static List<HandSeal> stance(ServerPlayer p) {
        return StanceServer.stance(p);
    }

    public static float power(ServerPlayer p, HandSeal s) {
        return Stance.power(p.getData(ModAttachments.CAST), p.getData(ModAttachments.CHAKRA), stance(p), s);
    }

    /** Каждый тик сервера, из Mobility.tick: утечка новых точек, Дракон, Бык, Змея. */
    /** Баран как сборщик: влитое в его точку возвращается в запас вдвое (инь и ян пополам) за RAM_RETURN_TICKS на полный заряд. */
    public static final float RAM_RETURN = 2f;
    static void ramReturn(ChakraData chakra, CastState st, List<HandSeal> stance) {
        if (st.ramOwed <= 0f) return;
        if (!stance.contains(HandSeal.RAM) || Stance.wound(st, HandSeal.RAM) >= 0.99f) { // точку пробили или Барана убрали — невозвращённое пропало
            st.ramOwed = 0f;
            return;
        }
        float full = Stance.capacity(chakra, stance, HandSeal.RAM) * Stance.cost(HandSeal.RAM) * RAM_RETURN;
        float give = Math.min(st.ramOwed, Math.max(0.01f, full / (ServerConfig.ramReturnSeconds() * 20f)));
        st.ramOwed -= give;
        st.sealWork[HandSeal.RAM.ordinal()] += give / (RAM_RETURN * Math.max(1e-3f, Stance.cost(HandSeal.RAM))); // Баран качается возвратом
        chakra.regenSpirit(give * net.chakrajutsu.chakra.YinYang.STANCE); // сверх максимума — теряется
        chakra.regenBody(give * (1f - net.chakrajutsu.chakra.YinYang.STANCE));
    }

    static void tick(ServerPlayer p, ChakraData chakra, CastState st) {
        Stance.springTick(st);
        List<HandSeal> stance = stance(p);
        ramReturn(chakra, st, stance);
        yangRegen(p, chakra, st, stance);
        BodyNature.tick(p, chakra, st, stance);
        // Что точки потратили с прошлого тика (рывки, удары, щит, уклонение, стены, глаза) — работа их печатей.
        for (HandSeal s : stance) {
            float drop = st.lastCharge[s.ordinal()] - Stance.charge(st, s);
            if (drop > 0f) st.sealWork[s.ordinal()] += drop;
        }
        float pour = Stance.pour(st, chakra);
        for (HandSeal s : HandSeal.values()) {
            float cap = Stance.capacity(chakra, stance, s);
            // Порция вливает долю того, что лежит в точке: на максимуме — почти всё за POUR_TICKS, потом снова наполнять на R.
            // Ноги (Тигр, Лошадь) вливаются движением (порция прыжка и рывка), Обезьяна — броском и ударом, Змея — уклонением.
            // Защитные (Бык, Собака, Змея) ждут удара и без него не тратят (хозяин 23.12): тратятся, только когда по тебе попали.
            boolean steady = s != HandSeal.TIGER && s != HandSeal.HORSE && s != HandSeal.MONKEY && s != HandSeal.SNAKE && s != HandSeal.BOAR && !guards(s);
            float upkeep = stance.contains(s) && steady ? Stance.charge(st, s) * pour / Stance.POUR_TICKS : 0f;
            st.sealWork[s.ordinal()] += upkeep; // постоянный эффект работает — печать качается
            if (Stance.legacy(s)) {
                // В покое — слабая утечка (у Бога шиноби нет). Ноги общие у Тигра и Лошади — течёт один раз.
                boolean once = s != HandSeal.HORSE || !stance.contains(HandSeal.TIGER);
                if (s != HandSeal.MONKEY && once && stance.contains(s) && !st.charging && !ServerConfig.legacyChargeKeys())
                    upkeep += Stance.idleLeak(cap, chakra.control());
                if (upkeep > 0f) Stance.add(st, s, -Math.min(upkeep, Stance.charge(st, s)));
                continue;
            }
            float v = st.points[s.ordinal()] - upkeep;
            if (!stance.contains(s)) v -= cap / LOST_TICKS;
            else if (!st.charging) v -= Stance.idleLeak(cap, chakra.control()); // в покое — только слабая утечка
            st.points[s.ordinal()] = Math.max(0f, Math.min(cap, v));
        }
        chakra.controlBonus(DRAGON_CONTROL * Stance.power(st, chakra, stance, HandSeal.DRAGON));

        // Бык: удары не отбрасывают; сердца — только из его заряда и не поверх золотого яблока (его часть считаем отдельно).
        float ox = Stance.power(st, chakra, stance, HandSeal.OX);
        var knock = p.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (knock != null) {
            if (ox > 0.01f) knock.addOrUpdateTransientModifier(new AttributeModifier(OX_KNOCK, ox, AttributeModifier.Operation.ADD_VALUE));
            else if (knock.hasModifier(OX_KNOCK)) knock.removeModifier(OX_KNOCK);
        }
        if (p.level().getGameTime() % 20 == 0) {
            // Сердца Быка ничего не стоят, пока целы: заряд уходит только за сбитые ударом (хозяин 23.12).
            float have = Math.min(st.oxHearts, p.getAbsorptionAmount()), lost = st.oxHearts - have;
            if (lost > 0.01f) st.points[HandSeal.OX.ordinal()] = Math.max(0f, st.points[HandSeal.OX.ordinal()] - lost * OX_COST);
            float want = OX_HEARTS * Stance.power(st, chakra, stance, HandSeal.OX);
            // 0.9.0.15: сердцам нужно место. Без него игра срезала поглощение до нуля, сердец не было, а заряд Быка
            // каждую секунду уходил, будто их сбили. Место — поверх золотого яблока, его часть остаётся его.
            var room = p.getAttribute(Attributes.MAX_ABSORPTION);
            if (room != null) {
                if (want > 0.01f) room.addOrUpdateTransientModifier(new AttributeModifier(OX_ROOM, want, AttributeModifier.Operation.ADD_VALUE));
                else if (room.hasModifier(OX_ROOM)) { room.removeModifier(OX_ROOM); p.setAbsorptionAmount(p.getAbsorptionAmount()); }
            }
            if (have < want) {
                p.setAbsorptionAmount(p.getAbsorptionAmount() + (want - have));
                have = want;
            }
            st.oxHearts = have;
        }

        sealLevels(p, chakra, st, stance);

        // Змея: копит одно уклонение.
        if (Stance.power(st, chakra, stance, HandSeal.SNAKE) >= SNAKE_HALF) {
            if (++st.snakeTicks >= SNAKE_READY_TICKS) st.dodgeReady = true;
        } else if (!st.dodgeReady) st.snakeTicks = 0;
    }

    /** Сколько складываний печати стоит её точка, потраченная целиком: работа точки качает больше, чем пустое складывание. */
    public static final float SEAL_USES_PER_CAP = 4f;

    static void sealLevels(ServerPlayer p, ChakraData chakra, CastState st, List<HandSeal> stance) {
        net.chakrajutsu.chakra.JutsuSkill skill = null;
        for (HandSeal s : HandSeal.values()) {
            int i = s.ordinal();
            float unit = Stance.capacity(chakra, stance, s) / SEAL_USES_PER_CAP;
            if (unit > 0f && st.sealWork[i] >= unit) {
                int n = (int) (st.sealWork[i] / unit);
                st.sealWork[i] -= n * unit;
                if (skill == null) skill = p.getData(ModAttachments.SKILL);
                skill.addSealUses(s, n);
                st.skillDirty = true;
            }
            st.lastCharge[i] = Stance.charge(st, s);
        }
    }

    /** Защитные печати: ждут удара и до него не тратят. */
    static boolean guards(HandSeal s) {
        return s == HandSeal.OX || s == HandSeal.DOG || s == HandSeal.SNAKE || s == HandSeal.BIRD; // Птица: глаза ждут, тратятся на чтение и рывок за спину
    }

    /** Множитель восстановления синей чакры (Баран). */
    static float regen(ServerPlayer p) {
        return 1f + RAM_REGEN * power(p, HandSeal.RAM);
    }

    /** Радиус чутья с Зайцем. */
    static double senseMult(ServerPlayer p) {
        return 1.0 + HARE_SENSE * power(p, HandSeal.HARE);
    }

    /** Насколько заметна чужая чакра (Крыса прячет). */
    static float auraMult(ServerPlayer other) {
        return 1f - RAT_HIDE * power(other, HandSeal.RAT);
    }

    /** Скорость брошенного куная с Обезьяной. */
    public static float throwMult(ServerPlayer p) {
        return 1f + MONKEY_THROW * power(p, HandSeal.MONKEY);
    }

    /**
     * Бросок куная с Обезьяной: ускорение по тому, что влито сейчас, и из ладони уходит порция по ползунку (хозяин 23.12, 0.9.0.6:
     * «чакра в руках должна тратиться от бросков куная»). Пустая ладонь — обычный бросок; «выплеснуть всё» — уходит весь заряд.
     */
    public static float throwBoost(ServerPlayer p) {
        return throwBoost(p, true);
    }

    /** spend = false — кунай уже заряжен из ладони (ПКМ на Обезьяне): второй раз из неё не берём. */
    public static float throwBoost(ServerPlayer p, boolean spend) {
        float mult = throwMult(p);
        if (spend && mult > 1f) Stance.spend(p.getData(ModAttachments.CAST), p.getData(ModAttachments.CHAKRA), HandSeal.MONKEY);
        return mult;
    }

    /** Тигр без Лошади: прыжки и рывки сразу на наибольшей скорости, но во столько раз дороже. */
    public static final float TIGER_COST = 1.3f;

    static float tigerCost(ServerPlayer p) {
        return Stance.tigerAlone(stance(p)) ? TIGER_COST : 1f;
    }

    /** Какая печать ускоряет восстановление ян (телесной чакры). Сменить печать — поменять здесь (хозяин 23.12: пока Лошадь, сердце). */
    public static final HandSeal YANG_SEAL = HandSeal.HORSE;
    /** На бегу ян восстанавливается быстрее слабее: такая доля от покоя и ходьбы. */
    static final float YANG_RUNNING = 0.4f;

    /** Ускоренное восстановление ян, пока точка YANG_SEAL заряжена; тратит её понемногу. Возвращает, сколько ян добавлено. */
    static float yangRegen(ServerPlayer p, ChakraData chakra, CastState st, List<HandSeal> stance) {
        if (!stance.contains(YANG_SEAL) || Stance.charge(st, YANG_SEAL) < 0.5f || chakra.body() >= chakra.bodyCap()) return 0f;
        float cost = ServerConfig.yangRegenSealCost();
        Stance.add(st, YANG_SEAL, -Math.min(cost, Stance.charge(st, YANG_SEAL)));
        float k = p.isSprinting() ? YANG_RUNNING : 1f;
        float give = ServerConfig.yangRegenSeal() * chakra.yangBoost() * k;
        chakra.regenBody(give);
        return give;
    }

    /** Бег: сколько стоит тик разгона (платит Лошадь, без неё — ноги; Mobility). */
    static float run(ServerPlayer p, CastState st, float cost) {
        return cost;
    }

    static float runTire(ServerPlayer p) {
        return 1f - HORSE_TIRE * power(p, HandSeal.HORSE);
    }

    /** Вода и стены: тратят Змею, а не ноги, пока в ней есть чакра. Возвращает остаток для ног. */
    static float surface(CastState st, float cost) {
        float snake = Math.min(cost, st.points[HandSeal.SNAKE.ordinal()]);
        st.points[HandSeal.SNAKE.ordinal()] -= snake;
        return cost - snake;
    }

    /** Шипы Собаки: с ранга контроля Санин часть поглощённого щитом урона уходит ударившему вблизи. */
    static void thorns(ServerPlayer p, DamageSource src, float absorbed) {
        // Шипы открывает уровень самой Собаки (владение печатью), а не общий контроль (хозяин 23.12).
        if (absorbed <= 0f || Rank.forSeal(p.getData(ModAttachments.SKILL).sealUses(HandSeal.DOG)).ordinal() < Rank.SANNIN.ordinal()) return;
        if (!(src.getEntity() instanceof LivingEntity attacker) || attacker == p || src.getDirectEntity() != attacker
                || attacker.distanceToSqr(p) > THORNS_REACH * THORNS_REACH) return;
        float dog = power(p, HandSeal.DOG);
        if (dog <= 0.01f) return;
        attacker.hurt(p.damageSources().thorns(p), absorbed * DOG_THORNS * dog);
        Stance.spend(p.getData(ModAttachments.CAST), p.getData(ModAttachments.CHAKRA), HandSeal.DOG);
    }

    /** Змея: готовое уклонение — первый удар мимо, без урона и раны. От огня, падения, голода и прочего не спасает. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CastState st = p.getData(ModAttachments.CAST);
        DamageSource src = event.getSource();
        if (!st.dodgeReady || !(src.getEntity() instanceof LivingEntity) || src.is(DamageTypeTags.IS_FIRE) || src.is(DamageTypeTags.IS_FALL)
                || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypes.STARVE) || src.is(DamageTypeTags.IS_EXPLOSION)) return;
        event.setCanceled(true);
        dodged(p, st);
    }

    /** Удар в поединке (Taijutsu.hit) до раны: готовое уклонение Змеи — мимо, без урона и раны. */
    public static boolean dodge(LivingEntity d) {
        if (!(d instanceof ServerPlayer p)) return false;
        CastState st = p.getData(ModAttachments.CAST);
        if (!st.dodgeReady) return false;
        dodged(p, st);
        return true;
    }

    private static void dodged(ServerPlayer p, CastState st) {
        st.dodgeReady = false;
        st.snakeTicks = 0;
        st.points[HandSeal.SNAKE.ordinal()] = Math.max(0f, st.points[HandSeal.SNAKE.ordinal()] - DODGE_COST);
        net.chakrajutsu.effect.Fx.send(p.serverLevel(), net.chakrajutsu.effect.ModParticles.CHAKRA.get(), p.getX(), p.getY() + 0.9, p.getZ(), 10, 0.3, 0.5, 0.3, 0.05);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.6f, 1.6f);
    }

    /** Ян качается от ударов и от полученного урона (хозяин 23.12). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void yang(LivingIncomingDamageEvent event) {
        if (event.isCanceled()) return;
        DamageSource src = event.getSource();
        if (event.getEntity() instanceof ServerPlayer hurt && event.getAmount() > 0f && src.getEntity() != hurt)
            hurt.getData(ModAttachments.CHAKRA).growBodyMax(ServerConfig.yangHurt() * Math.min(event.getAmount(), hurt.getMaxHealth()));
        if (src.getDirectEntity() instanceof ServerPlayer p && src.getEntity() == p && src.is(DamageTypes.PLAYER_ATTACK) && event.getEntity() != p)
            p.getData(ModAttachments.CHAKRA).growBodyMax(ServerConfig.yangHit());
    }

    /** Удар вблизи: Тигр и Кабан прибавляют урон, Кабан — ещё и отбрасывание. */
    @SubscribeEvent
    public static void onMelee(LivingIncomingDamageEvent event) {
        DamageSource src = event.getSource();
        if (!(src.getDirectEntity() instanceof ServerPlayer p) || src.getEntity() != p || !src.is(DamageTypes.PLAYER_ATTACK)
                || src.is(DamageTypeTags.IS_PROJECTILE)) return;
        CastState st = p.getData(ModAttachments.CAST);
        List<HandSeal> stance = stance(p);
        if (stance.size() == 1 && stance.get(0) == HandSeal.TIGER && !hasNewPoints(st)) return; // стойка по умолчанию: как раньше
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        float tiger = stance.contains(HandSeal.TIGER) ? Stance.power(st, chakra, stance, HandSeal.TIGER) : 0f;
        // Кабан — только в ударе насквозь (0.9.0.8): прежний «таран» на каждый удар вблизи заменён им.
        float boar = piercing(st, p.level().getGameTime()) ? Stance.power(st, chakra, stance, HandSeal.BOAR) : 0f;
        double speed = p.getKnownMovement().horizontalDistance();
        float more = TIGER_HIT * tiger + BOAR_HIT * boar + BOAR_SPEED_HIT * boar * (float) Math.min(1.0, speed / BOAR_FULL_SPEED);
        if (more <= 0.001f) return;
        event.setAmount(event.getAmount() * (1f + more));
        if (tiger > 0f) st.legs = Math.max(0f, st.legs - TIGER_HIT_COST);
        LivingEntity target = event.getEntity();
        if (boar > 0.01f) {
            target.knockback(BOAR_KNOCK * boar, p.getX() - target.getX(), p.getZ() - target.getZ());
            Stance.spend(st, chakra, HandSeal.BOAR); // удар вливает порцию из плеч
        }
    }

    /** Идёт ли сейчас удар насквозь с Кабаном (заявка пришла только что). */
    public static boolean piercing(CastState st, long now) {
        return now - st.pierceAt <= 2;
    }

    /** Сила Кабана в стойке (0 — его нет или он пуст). */
    public static float boarPower(ServerPlayer p) {
        return Stance.power(p.getData(ModAttachments.CAST), p.getData(ModAttachments.CHAKRA), stance(p), HandSeal.BOAR);
    }

    private static boolean hasNewPoints(CastState st) {
        for (HandSeal s : HandSeal.values()) if (!Stance.legacy(s) && st.points[s.ordinal()] > 0.5f) return true;
        return false;
    }

    // ---- Стихия в оружии и заряженном ударе (этап 7). Стойку стихия не красит, технику здесь не трогаем.

    /** Огонь поджигает; вода тушит и замедляет; земля сильнее отбрасывает и ломает щит; молния пробивает броню и коротко сводит; ветер режет сильнее. */
    static final int FIRE_SECONDS = 3, WATER_SLOW_TICKS = 40, SHIELD_BREAK_TICKS = 100, LIGHTNING_STUN_TICKS = 12;
    static final float EARTH_KNOCK = 0.6f, LIGHTNING_PIERCE = 0.3f, WIND_CUT = 0.15f, WIND_THROW = 0.15f;

    /** Выбранная стихия игрока. */
    static Nature nature(ServerPlayer p) {
        return StanceServer.nature(p);
    }

    /** Стихия удара рукой: по точкам — та, что в Обезьяне (огонь в руке поджигает); по старым ключам — выбранная сейчас. */
    static Nature handNature(ServerPlayer p) {
        return ServerConfig.legacyChargeKeys() ? nature(p) : BodyNature.of(p.getData(ModAttachments.CAST), HandSeal.MONKEY);
    }

    /** Брошенный заряженный снаряд летит быстрее с ветром. */
    static float throwNature(ServerPlayer p) {
        return nature(p) == Nature.WIND ? 1f + WIND_THROW : 1f;
    }

    /** Заряженный удар (рукой, оружием или снарядом) попал: стихия действует на цель. bonus — сколько урона дала сама чакра. */
    static void hit(Nature n, LivingEntity attacker, LivingEntity target, LivingIncomingDamageEvent event, float bonus) {
        switch (n) {
            case FIRE -> target.igniteForSeconds(FIRE_SECONDS);
            case WATER -> {
                target.clearFire();
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, WATER_SLOW_TICKS, 1), attacker);
            }
            case EARTH -> {
                target.knockback(EARTH_KNOCK, attacker.getX() - target.getX(), attacker.getZ() - target.getZ());
                if (target instanceof Player tp && tp.isBlocking()) {
                    tp.getCooldowns().addCooldown(tp.getUseItem().getItem(), SHIELD_BREAK_TICKS);
                    tp.stopUsingItem();
                    tp.level().playSound(null, tp.getX(), tp.getY(), tp.getZ(), SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 0.8f, 0.9f);
                }
            }
            case LIGHTNING -> {
                // Пробивание: часть урона чакры идёт мимо брони — прибавкой, пропорциональной броне цели.
                event.setAmount(event.getAmount() + bonus * LIGHTNING_PIERCE * Math.min(1f, target.getArmorValue() / 20f) + bonus * LIGHTNING_PIERCE * 0.5f);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LIGHTNING_STUN_TICKS, 4), attacker);
                if (target.level() instanceof net.minecraft.server.level.ServerLevel level)
                    net.chakrajutsu.effect.Fx.send(level, ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 10, 0.3, 0.3, 0.3, 0.1);
            }
            case WIND -> event.setAmount(event.getAmount() * (1f + WIND_CUT));
            default -> {}
        }
    }

    private StanceEffects() {}
}
