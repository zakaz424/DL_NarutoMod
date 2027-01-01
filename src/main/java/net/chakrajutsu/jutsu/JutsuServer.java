package net.chakrajutsu.jutsu;

import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Access;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.JutsuSkill;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.network.ChakraInfusePayload;
import net.chakrajutsu.network.ChakraSyncPayload;
import net.chakrajutsu.network.LimbSyncPayload;
import net.chakrajutsu.network.MovementStatePayload;
import net.chakrajutsu.network.SkillSyncPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Серверная логика: проверка печатей, вливание чакры, применение техники, восстановление энергий. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class JutsuServer {
    /** Синяя чакра в тик при вливании при нулевом контроле (20 тиков = 1 сек); контроль ускоряет — Limbs.fillRate. */
    public static final float INFUSE_RATE = net.chakrajutsu.chakra.Limbs.FILL_RATE;
    /** Восстановление синей чакры в тик: обычное, в медитации (присел и не двигаешься), во сне. */
    public static final float SPIRIT_REGEN = 0.025f, SPIRIT_REGEN_MEDITATION = 0.15f, SPIRIT_REGEN_SLEEP = 0.35f;
    /** Печать концентрации умножает восстановление: у новичка и на каждой метке опыта концентрации, между ними плавно. */
    public static final float[] CONCENTRATION_REGEN_MULT = {2f, 5f, 15f, 40f, 40f};
    /** К метке Санина восстановление доходит до этого: базовые 100 чакры примерно за секунду. */
    public static final float SANNIN_REGEN = 5f;
    /** Поза лотоса: синяя чакра возвращается во столько раз быстрее, чем под одной печатью; телесная — столько в тик. */
    public static final float LOTUS_MULT = 2f, LOTUS_BODY = 0.12f;

    /**
     * Здоровье под печатью концентрации: единиц за раз (раз в HEAL_PERIOD тиков) по опыту концентрации, плавно; сердце — 2 единицы.
     * Новичок лечит сердце за 8 с, мастер — за 2 с; в лотосе вдвое быстрее.
     */
    public static final float[] CONCENTRATION_HEAL = {0.25f, 0.4f, 0.6f, 0.8f, 1f};
    public static final int HEAL_PERIOD = 20;
    public static final float LOTUS_HEAL_MULT = 2f;

    /** Во сколько раз лучше идёт медитация в горах и редких биомах (тег strong_meditation). */
    public static final float PLACE_MULT = 1.2f;
    private static final net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> STRONG_PLACES =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BIOME, ChakraJutsuMod.id("strong_meditation"));

    private static float place(ServerPlayer p) {
        return p.level().getBiome(p.blockPosition()).is(STRONG_PLACES) ? PLACE_MULT : 1f;
    }

    /** Солнечное сплетение, куда стекается чакра: стоя и в лотосе. */
    private static final net.minecraft.world.phys.Vec3 CORE = new net.minecraft.world.phys.Vec3(0, 1.12, 0), CORE_LOTUS = new net.minecraft.world.phys.Vec3(0, 0.55, 0);

    /** Клочья чакры стягиваются к телу (хозяин 24.12, «Вперемешку»): крупные изредка, мелкие чаще; с опытом гуще. */
    private static void stream(ServerPlayer player, boolean lotus, long now, int small, int big) {
        if (now % small == 0) CloneEcho.gather(player, lotus ? CORE_LOTUS : CORE, 1, 1.5, 6.5, 1.8);
        if (now % big == 0) CloneEcho.gather(player, lotus ? CORE_LOTUS : CORE, 1, 1.8, 15, 2.3);
    }

    private static void concentrationAura(ServerPlayer player, boolean lotus, float skill, long now) {
        stream(player, lotus, now, 8 - Math.min(3, (int) (skill / 1.5f)), 20);
    }

    /** Лотос: тело тоже восстанавливается, чакра стекается гуще. */
    private static void lotusAura(ServerPlayer player, ChakraData chakra, long now, float place) {
        // Ян в лотосе — вровень с инь (meditationYang), отдельной добавки нет.
        if (chakra.spirit() >= chakra.spiritMax() && chakra.body() >= chakra.bodyCap()) return;
        boolean strong = place > 1f; // сильное место видно: клочьев больше
        stream(player, true, now, strong ? 4 : 6, strong ? 9 : 14);
    }

    /** Сколько тиков неподвижности в приседе нужно, чтобы началась медитация. */
    public static final int MEDITATION_DELAY = 30;
    /** Восстановление красной чакры в тик: сытый / не голодный. */
    public static final float BODY_REGEN_FULL = 0.05f, BODY_REGEN_FED = 0.015f;
    /** Сколько тиков сложенные печати «держатся» без вливания чакры. */
    public static final int PREPARED_TIMEOUT = 200;

    public static void onScrollUse(ServerPlayer player, Jutsu jutsu) {
        JutsuSkill skill = player.getData(ModAttachments.SKILL);
        skill.unlock(jutsu);
        if (skill.training() == jutsu) {
            skill.setTraining(null);
            player.displayClientMessage(Component.translatable("msg.chakrajutsu.training_stop"), true);
        } else {
            skill.setTraining(jutsu);
            player.displayClientMessage(Component.translatable("msg.chakrajutsu.training_start", jutsu.displayName()), true);
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.0f);
        player.getData(ModAttachments.CAST).skillDirty = true;
    }

    /**
     * Развёрнутый свиток лежит под рукой: в хотбаре (или во второй руке; пока его перекладывают мышью — тоже считается).
     * Выкинул, убрал в рюкзак или сундук — свиток сворачивается, обучение прерывается.
     */
    private static void tickTraining(ServerPlayer player, CastState st) {
        JutsuSkill skill = player.getData(ModAttachments.SKILL);
        Jutsu jutsu = skill.training();
        if (jutsu == null) return;
        net.minecraft.world.item.Item scroll = net.chakrajutsu.item.ModItems.SCROLLS.get(jutsu).get();
        if (player.getOffhandItem().is(scroll) || player.containerMenu.getCarried().is(scroll)) return;
        for (int i = 0; i < net.minecraft.world.entity.player.Inventory.getSelectionSize(); i++) {
            if (player.getInventory().getItem(i).is(scroll)) return;
        }
        skill.setTraining(null);
        st.skillDirty = true;
        player.displayClientMessage(Component.translatable("msg.chakrajutsu.training_lost"), true);
        player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.8f);
    }

    /** Печати, проведённые в стойке: в ней и заряжены хотя бы на SealSkip.CONDUCTED вместимости. */
    /** Печати стойки — их можно пропускать (31.12, хозяин: «точка просто была включена в стойку»); заряд не нужен. Сервер берёт свою стойку. */
    static java.util.Set<HandSeal> inStance(ServerPlayer p) {
        java.util.Set<HandSeal> out = java.util.EnumSet.noneOf(HandSeal.class);
        out.addAll(StanceServer.stance(p));
        return out;
    }

    static java.util.Set<HandSeal> conducted(ServerPlayer p) {
        java.util.Set<HandSeal> out = java.util.EnumSet.noneOf(HandSeal.class);
        ChakraData c = p.getData(ModAttachments.CHAKRA);
        CastState st = p.getData(ModAttachments.CAST);
        java.util.List<HandSeal> stance = StanceServer.stance(p);
        for (HandSeal s : stance) {
            float cap = net.chakrajutsu.chakra.Stance.capacity(c, stance, s);
            if (cap > 0f && net.chakrajutsu.chakra.Stance.charge(st, s) >= SealSkip.CONDUCTED * cap) out.add(s);
        }
        return out;
    }

    /** Общая клавиша чакры нажата не раньше, чем за столько тиков (0,4 с) до закрытия колеса, — её нажатие относится к сложенной технике. */
    public static final int EARLY = 8;

    public static void onSeals(ServerPlayer player, List<HandSeal> seals) {
        onSeals(player, seals, false);
    }

    /** cross — после печатей сложен крест клонирования: Баран → Змея → Тигр + крест = теневой клон (0.9.1). */
    public static void onSeals(ServerPlayer player, List<HandSeal> seals, boolean cross) {
        CastState st = player.getData(ModAttachments.CAST);
        st.reset();
        if (st.faint) return;
        if (seals.isEmpty()) {
            // Печать Креста (0.9.1.3, хозяин 25.12: «в оригинале там своя печать»): одна — теневой клон. Обеими руками: в висе не сложить.
            if (!cross) return;
            if (st.grabSide > 0) {
                player.displayClientMessage(Component.translatable("msg.chakrajutsu.cross_two_hands"), true);
                return;
            }
            if (!player.getData(ModAttachments.SKILL).isUnlocked(Jutsu.SHADOW_CLONE)) {
                player.displayClientMessage(Component.translatable("msg.chakrajutsu.cross_unknown"), true);
                return;
            }
            st.prepared = Jutsu.SHADOW_CLONE;
            st.preparedSeals = List.of();
            st.preparedAt = player.level().getGameTime();
            if (st.techniqueKey) st.infusing = true;
            st.anyAt = -1000;
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.6f, 1.4f);
            return;
        }

        // Складывание печатей чакру не тратит: печати только формируют технику. Проведённые в стойке печати можно пропустить (SealSkip).
        JutsuSkill known = player.getData(ModAttachments.SKILL);
        Jutsu jutsu = SealSkip.choose(seals, inStance(player), SealSkip.skips(player.getData(ModAttachments.CHAKRA).control()), known::isUnlocked, known::count);
        if (jutsu == null) jutsu = Jutsu.match(seals); // полная цепочка неизвестной — «нужен свиток»
        ServerLevel level = player.serverLevel();
        if (jutsu == null) {
            player.displayClientMessage(Component.translatable("msg.chakrajutsu.seals_wrong"), true);
            CloneEcho.particles(player, ParticleTypes.SMOKE, player.getX(), player.getY() + player.getEyeHeight() - 0.4, player.getZ(), 6, 0.2, 0.1, 0.2, 0.01);
            return;
        }
        if (!player.getData(ModAttachments.SKILL).isUnlocked(jutsu)) {
            // Без свитка невыученная техника не складывается.
            player.displayClientMessage(Component.translatable("msg.chakrajutsu.seals_unknown"), true);
            CloneEcho.particles(player, ParticleTypes.SMOKE, player.getX(), player.getY() + player.getEyeHeight() - 0.4, player.getZ(), 8, 0.25, 0.1, 0.25, 0.01);
            return;
        }
        if (player.getData(ModAttachments.CHAKRA).controlNow() + 1e-6f < jutsu.controlNeed() && SoloSeals.tigerLifts(player, jutsu)) {
            // D: одиночный Тигр перед техникой — Генин складывает одну технику ранга C, дальше всё как обычно.
        } else if (!controlEnough(player, jutsu, jutsu.controlNeed())) {
            // 0.9.1.9: порог контроля жёсткий — ниже техника не получается; печати сложились, но чакра не тратится.
            CloneEcho.particles(player, ParticleTypes.SMOKE, player.getX(), player.getY() + player.getEyeHeight() - 0.4, player.getZ(), 8, 0.25, 0.1, 0.25, 0.01);
            return;
        }
        st.prepared = jutsu;
        st.preparedSeals = List.copyOf(seals);
        st.preparedAt = level.getGameTime();
        if (st.techniqueKey) st.infusing = true; // клавишу техники зажали ещё до последней печати
        else if (st.charging && level.getGameTime() - st.anyAt <= EARLY) {
            // Общую клавишу нажали на миг раньше, чем закрылось колесо: дальше чакра идёт в технику, а что успело стечь в тело — там и остаётся.
            st.charging = false;
            st.infusing = true;
        }
        st.anyAt = -1000;
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.6f, 1.4f);
    }

    /**
     * Клавиша чакры. Движения — чакра копится в теле (ноги, с шифтом туловище), техники — идёт в сложенную технику.
     * Одна клавиша на всё: есть сложенная техника — чакра идёт в неё, нет — в тело.
     */
    public static void onInfuse(ServerPlayer player, int kind, boolean pressed, float forward, float strafe) {
        CastState st = player.getData(ModAttachments.CAST);
        if (kind == ChakraInfusePayload.EYES) {
            st.eyesCharging = pressed;
            return;
        }
        if (ControlDrill.active(player) && kind != ChakraInfusePayload.TECHNIQUE) {
            // Листик на лбу (0.9.1.9): R ведёт только поток упражнения, стойку не заряжает.
            ControlDrill.push(player, pressed);
            st.charging = false;
            return;
        }
        st.castForward = forward;
        st.castStrafe = strafe;
        boolean any = kind == ChakraInfusePayload.ANY, technique = any || kind == ChakraInfusePayload.TECHNIQUE;
        if (!any && technique) st.techniqueKey = pressed;
        if (any) st.anyAt = pressed ? player.level().getGameTime() : -1000;
        if (st.faint) return;
        if (pressed) {
            if (technique && st.prepared != null) st.infusing = true;
            else if (kind != ChakraInfusePayload.TECHNIQUE) st.charging = true;
        } else if (technique && st.infusing) {
            release(player, st);
        } else if (kind != ChakraInfusePayload.TECHNIQUE && st.charging) {
            Mobility.onChargeRelease(player, st);
        }
    }

    public static void onMovementState(ServerPlayer player, int flags) {
        CastState st = player.getData(ModAttachments.CAST);
        st.concentration = (flags & MovementStatePayload.CONCENTRATION) != 0;
        st.waterWalking = (flags & MovementStatePayload.WATER) != 0;
        st.lavaWalking = st.waterWalking && (flags & MovementStatePayload.LAVA) != 0;
        // Стены и потолок — только при достаточном контроле (до Генина с печатью концентрации), как считает клиент (ClientMovement.wallControl).
        st.wallWalking = (flags & MovementStatePayload.WALL) != 0 && (net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()
                || net.chakrajutsu.chakra.Access.walksWalls(player.getData(ModAttachments.CHAKRA).control(), st.concentration));
        int side = st.wallWalking ? (flags >> MovementStatePayload.SIDE_SHIFT) & 7 : 0;
        if (side > net.chakrajutsu.chakra.WallState.CEILING + 1) side = 0;
        if (side != st.wallSide) {
            // Тот же перенос ступней, что сделал клиент: на стену, на потолок и обратно (хитбокс поворачивается).
            net.minecraft.world.phys.Vec3 to = (flags & MovementStatePayload.EDGE) == 0 ? null
                    : net.chakrajutsu.chakra.WallState.overAhead(player, player.position(), st.wallSide - 1, side - 1, (flags & MovementStatePayload.INNER) != 0);
            if (to == null) to = net.chakrajutsu.chakra.WallState.transition(player, player.position(), st.wallSide - 1, side - 1);
            st.wallSide = side;
            player.setPos(to);
            // Шаг клиента считается уже от новой точки, иначе сервер прибавит перенос дважды и отдёрнет назад.
            player.connection.resetPosition();
            if (side > 0) player.setPose(net.minecraft.world.entity.Pose.STANDING);
        }
        st.wallRun = st.wallWalking && (flags & MovementStatePayload.WALL_RUN) != 0;
        st.grabSide = (flags >> MovementStatePayload.GRAB_SHIFT) & 7;
        int portion = (flags >> MovementStatePayload.PORTION_SHIFT) & MovementStatePayload.PORTION_MASK;
        st.portion = portion == 0 ? 0f : net.chakrajutsu.chakra.Access.portionAlong(portion - MovementStatePayload.PORTION_ZERO);
        st.move = (flags >> MovementStatePayload.MOVE_SHIFT) & MovementStatePayload.MOVE_MASK;
        boolean lotus = (flags & MovementStatePayload.LOTUS) != 0 && (player.onGround() || st.waterWalking && !st.lavaWalking) && !st.infusing;
        if (lotus && !st.lotus) st.charging = st.handCharging = false;
        st.lotus = lotus;
    }

    /**
     * Порог контроля техники (0.9.1.9): контроль сейчас (с усталостью и Драконом, без печати концентрации) не ниже need. Ниже — короткая
     * подсказка «нужен Чунин» и false.
     */
    /** Насколько близко к порогу контроля — «почти получилось» (0.9.1.10, без рангов и чисел). */
    static final float NEAR_CONTROL = 0.04f;

    public static boolean controlEnough(ServerPlayer player, Jutsu jutsu, float need) {
        if (player.getData(ModAttachments.CHAKRA).controlNow() + 1e-6f >= need) return true;
        // Порог ниже Генина (мерцание, 0,05) — середина Академии, не ранг: без ложного «нужен Генин».
        if (need < Rank.controlMark(Rank.GENIN)) player.displayClientMessage(Component.translatable("msg.chakrajutsu.need_control_train", jutsu.displayName()), true);
        else if (jutsu.rank() == SoloSeals.TIGER_LIFT_RANK && player.getData(ModAttachments.CHAKRA).controlNow() + 1e-6f >= Rank.controlMark(Rank.GENIN))
            player.displayClientMessage(Component.translatable("msg.chakrajutsu.need_control_tiger"), true); // Генину подсказать, что Тигр перед техникой пускает
        else player.displayClientMessage(Component.translatable(need - player.getData(ModAttachments.CHAKRA).controlNow() < NEAR_CONTROL ? "msg.chakrajutsu.need_control_close" : "msg.chakrajutsu.need_control"), true); // без рангов (автор 01.01): «почти» или просто «не хватает»
        return false;
    }

    private static void release(ServerPlayer player, CastState st) {
        Jutsu jutsu = st.prepared;
        List<HandSeal> seals = st.preparedSeals;
        float infused = st.infused;
        st.reset();
        if (jutsu == null) return;
        if (infused >= jutsu.minChakra) {
            JutsuSkill skill = player.getData(ModAttachments.SKILL);
            ChakraData chakra = player.getData(ModAttachments.CHAKRA);
            if (net.chakrajutsu.chakra.ServerConfig.elementMustMatch() && !jutsu.natureFits(StanceServer.nature(player))) {
                // Стихия не та (или обычная чакра): форма не складывается — пшик, половина влитой чакры рассеивается.
                chakra.refund(infused * jutsu.costFactor(player) * 0.5f);
                player.displayClientMessage(Component.translatable("msg.chakrajutsu.wrong_nature", jutsu.nature().displayName()), true);
                CloneEcho.particles(player, ParticleTypes.SMOKE, player.getX(), player.getY() + player.getEyeHeight() - 0.4, player.getZ(), 14, 0.3, 0.2, 0.3, 0.03);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 0.9f);
                return;
            }
            if (player.getRandom().nextFloat() < skill.misfireChance(jutsu)) {
                // Осечка: половина влитой чакры рассеивается, остальное возвращается.
                chakra.refund(infused * jutsu.costFactor(player) * 0.5f);
                player.displayClientMessage(Component.translatable("msg.chakrajutsu.misfire"), true);
                CloneEcho.particles(player, ParticleTypes.SMOKE, player.getX(), player.getY() + player.getEyeHeight() - 0.4, player.getZ(), 14, 0.3, 0.2, 0.3, 0.03);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 0.9f);
                return;
            }
            jutsu.cast(player, infused);
            succeed(player, st, jutsu, seals);
        } else {
            // Чакры не хватило: она рассеивается, техника не выходит.
            player.displayClientMessage(Component.translatable("msg.chakrajutsu.not_enough_chakra"), true);
            CloneEcho.particles(player, ParticleTypes.SMOKE, player.getX(), player.getY() + player.getEyeHeight() - 0.4, player.getZ(), 10, 0.3, 0.2, 0.3, 0.02);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.2f);
        }
    }

    /**
     * Двойное нажатие клавиши движения или прыжка (вверх). Мерцание без печатей на чакре, уже собранной в ногах: сперва на пару
     * блоков, с владением дальше (Access.flickerReach); чакры уходит по дальности, меньше в ногах — ближе перенос.
     * Срабатывает, только если ноги полны хотя бы наполовину (Limbs.flickerReady); мерцания печатями это не касается.
     * Переносить ещё рано или нечем: ноги быстро набирают чакру для рывка (Access.quickLegs) — пока мерцание не вошло в тело совсем.
     */
    public static void onQuickFlicker(ServerPlayer player, int forward, int strafe, boolean up) {
        CastState st = player.getData(ModAttachments.CAST);
        JutsuSkill skill = player.getData(ModAttachments.SKILL);
        Jutsu jutsu = Jutsu.BODY_FLICKER;
        if (st.faint || st.infusing || st.lotus || st.wallWalking || st.grabSide > 0 || player.level().getGameTime() < st.horrorUntil || Taijutsu.stunned(player)
                || player.isSpectator() || player.isPassenger() || !player.isAlive() || up && player.getAbilities().mayfly) return;
        if (!skill.isUnlocked(jutsu)) return;
        float mastery = Rank.jutsuScale(skill.count(jutsu), jutsu.requiredUses()), reach = Access.flickerReach(mastery);
        // 0.9.1.9: порог мерцания одно правило и для двойного нажатия; ниже — как без мерцания (обычные рывки движения идут своим путём) и подсказка.
        if (!controlEnough(player, jutsu, jutsu.controlNeed())) return;
        float control = player.getData(ModAttachments.CHAKRA).control(), price = jutsu.legPrice(control);
        if (reach <= 0f || !Limbs.flickerReady(st.legs, control)) {
            Mobility.quickCharge(player, st, mastery);
            return;
        }
        float k = jutsu.costFactor(player) * price, max = Math.min(jutsu.maxFor(skill), JutsuEffects.flickerChakra(reach)), amount = k > 0f ? Math.min(max, st.legs / k) : max;
        if (amount < jutsu.minChakra) return;
        st.legs = Math.max(0f, st.legs - amount * k);
        st.castForward = Integer.signum(forward);
        st.castStrafe = Integer.signum(strafe);
        st.castUp = up;
        st.castReach = reach;
        jutsu.cast(player, amount);
        st.castUp = false;
        st.castReach = 0f;
        if (forward < 0 && strafe == 0 && !up) Taijutsu.cancelSweep(player); // двойное S: только что начатая подсечка отменяется
        succeed(player, st, jutsu, List.of());
    }

    /** Техника удалась со сложенными печатями seals (для проверок и техник, что складывают их не через onSeals). */
    public static void succeededWith(ServerPlayer player, Jutsu jutsu, List<HandSeal> seals) {
        succeed(player, player.getData(ModAttachments.CAST), jutsu, seals);
    }

    /** Техника без печатей удалась (Расенган, Чидори): то же, что после печатей. */
    public static void succeeded(ServerPlayer player, Jutsu jutsu) {
        succeed(player, player.getData(ModAttachments.CAST), jutsu, List.of());
    }

    /** Техника удалась: растут контроль, объём и владение ею. */
    private static void succeed(ServerPlayer player, CastState st, Jutsu jutsu, List<HandSeal> seals) {
        Dojutsu.flash(player);
        JutsuSkill skill = player.getData(ModAttachments.SKILL);
        ChakraData chakra = player.getData(ModAttachments.CHAKRA);
        // 0.9.1.9: контроль — от сложенных печатей (пропущенные не считаются) и ранга; объём растёт от потраченной чакры (ChakraData.tickSpend).
        // Без цепочки (теневой клон — Крест, Расенган) засчитывается jutsuSealsCounted; мерцание без печатей — 0.
        int folded = seals.isEmpty() ? net.chakrajutsu.chakra.ServerConfig.jutsuSealsCounted(jutsu) : seals.size();
        chakra.trainControl(net.chakrajutsu.chakra.ServerConfig.controlPerSeal() * jutsu.rank() * folded);
        if (jutsu == Jutsu.BODY_FLICKER) chakra.trainSpeed(seals.isEmpty() ? Mobility.SPEED_QUICK_FLICKER : Mobility.SPEED_FLICKER);
        skill.recordSuccess(jutsu, seals, masteryGain(player, skill, jutsu));
        rollScroll(player, skill, jutsu);
        st.skillDirty = true;
    }

    /**
     * Сколько владения даёт удачная техника (0.9.1.9): до scrollRollShare × N со свитком — 1, без — noScrollMastery; дальше без свитка — 1,
     * а развёрнутый снова свиток не растит ничего. Геном «Интеллект» — × intellectMastery.
     */
    static float masteryGain(ServerPlayer player, JutsuSkill skill, Jutsu jutsu) {
        boolean scroll = skill.training() == jutsu;
        boolean early = skill.progress(jutsu) < net.chakrajutsu.chakra.ServerConfig.scrollRollShare() * jutsu.requiredUses();
        float gain = early ? scroll ? 1f : net.chakrajutsu.chakra.ServerConfig.noScrollMastery() : scroll ? 0f : 1f;
        if (player.getData(ModAttachments.GENOME).active(net.chakrajutsu.chakra.Genome.Kind.INTELLECT)) gain *= net.chakrajutsu.chakra.ServerConfig.intellectMastery();
        return gain;
    }

    /** Дошёл до scrollRollShare × N со свитком — свиток сам сворачивается. */
    static void rollScroll(ServerPlayer player, JutsuSkill skill, Jutsu jutsu) {
        if (skill.training() != jutsu || skill.progress(jutsu) < net.chakrajutsu.chakra.ServerConfig.scrollRollShare() * jutsu.requiredUses()) return;
        skill.setTraining(null);
        player.displayClientMessage(Component.translatable("msg.chakrajutsu.scroll_rolled", jutsu.displayName()), true);
        player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.2f);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ChakraData chakra = player.getData(ModAttachments.CHAKRA);
        CastState st = player.getData(ModAttachments.CAST);
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();

        if (player.isAlive()) chakra.setHealthShare(player.getHealth() / player.getMaxHealth());
        tickBody(player, chakra, st);
        Exhaustion.tick(player, chakra, st);
        boolean moving = trackMovement(player, st);

        if (st.infusing && st.prepared != null) {
            infuse(player, chakra, st, level);
        } else {
            if (st.prepared != null && now - st.preparedAt > PREPARED_TIMEOUT) {
                st.reset();
                player.displayClientMessage(Component.translatable("msg.chakrajutsu.seals_faded"), true);
            }
            if (!st.charging && st.duelWith < 0) { // в тайдзюцу чакра не восполняется
                // Восстановление растёт вместе с запасом (Rank.volumeBoost), иначе большой запас копился бы вдесятеро дольше.
                float regen = spiritRegen(player, st) * StanceEffects.regen(player) * Rank.volumeBoost(chakra.spiritMax()); // Баран
                if (st.concentration) {
                    float skill = Rank.meditationScale(chakra.meditation());
                    regen *= Rank.along(skill, CONCENTRATION_REGEN_MULT);
                    regen += Math.max(0f, SANNIN_REGEN - regen) * Math.max(0f, Math.min(1f, skill - Rank.JONIN.ordinal()));
                    if (st.lotus) regen *= LOTUS_MULT;
                    float place = place(player);
                    regen *= place;
                    // Опыт концентрации — только реально восстановленная чакра (полный запас ничего не даёт).
                    chakra.addMeditation(chakra.regenSpirit(regen) / Rank.volumeBoost(chakra.spiritMax()));
                    meditationYang(chakra, regen);
                    concentrationAura(player, st.lotus, skill, now);
                    if (now % HEAL_PERIOD == 0 && player.isAlive() && player.getHealth() < player.getMaxHealth()) {
                        player.heal(Rank.along(skill, CONCENTRATION_HEAL) * (st.lotus ? LOTUS_HEAL_MULT : 1f) * place);
                    }
                    if (st.lotus) lotusAura(player, chakra, now, place);
                } else {
                    chakra.regenSpirit(regen);
                    if (meditating(player, st)) meditationYang(chakra, regen);
                }
                if (player.isSleeping()) sleepRegen(chakra, regen);
            }
        }
        if (!player.isAlive()) return;
        // 0.9.1.9: объём растёт от потраченной чакры (цикл «истощение → восстановление» больше не растит объём).
        if (now % 20 == 0) chakra.tickSpend(now);

        Mobility.tick(player, chakra, st, moving);
        ControlDrill.tick(player, chakra); // 0.9.1.9: упражнения на контроль (пока без управления)
        DevChakra.tick(player, now);
        ModCommands.tickSense(player, now);
        markMax(player, chakra, st, level, now);
        if (now % 10 == 0) tickTraining(player, st);
        if (now % 20 == 0) Interruption.tick(player, chakra, st);
        if (now % 4 == 0) Mobility.sense(player, chakra, st);
        sync(player, chakra, st, now % 40 == 0);
    }

    private static void infuse(ServerPlayer player, ChakraData chakra, CastState st, ServerLevel level) {
        float room = Math.max(0f, Overfill.limit(st.prepared, player) - st.infused); // сверх max — перелив по умению (Overfill)
        float wasInfused = st.infused;
        // costFactor < 1 — техника дешевле (молния в грозу): из запаса уходит меньше, в технику идёт столько же.
        float k = st.prepared.costFactor(player);
        // Ползунок порции — и в технику (0.9.1.3, хозяин 25.12): тем же множителем, что в точки; больше — быстрее, меньше — точнее. Предел и урон те же.
        float pace = net.chakrajutsu.chakra.Access.fillPace(st.portion, chakra.controlNow(), StanceServer.stance(player).contains(HandSeal.TIGER));
        if (st.prepared == Jutsu.SHADOW_CLONE && wasInfused <= 0f) ShadowClones.lock(player, st); // порция клона — на весь впуск
        float flow = Math.min(net.chakrajutsu.chakra.Limbs.fillRate(chakra.controlNow()) * st.prepared.fillMult() * pace, room);
        float need = flow * k;
        float got = chakra.drainChakra(need, net.chakrajutsu.chakra.YinYang.jutsu(st.prepared)); // чакра — инь и ян (YinYang)
        if (got < need && need > 0) {
            got += overflow(player, chakra, st, need - got);
        }
        st.infused += k > 0f ? got / k : flow; // сервер сделал техники бесплатными — вливается само
        if (st.prepared == Jutsu.SHADOW_CLONE) ShadowClones.onInfuse(player, wasInfused, st.infused);
        boolean forming = !st.formed && st.infused >= st.prepared.minChakra * 0.5f;
        if (forming) st.formed = true;
        if (forming && !SoloSeals.tigerLifted(player, st.prepared) && !controlEnough(player, st.prepared, st.prepared.controlNeed())) {
            // Контроль упал ниже порога (усталость), пока шло вливание: чакра не удерживает форму, техника срывается, влитое теряется.
            boolean training = player.getData(ModAttachments.SKILL).training() == st.prepared;
            st.reset();
            player.displayClientMessage(Component.translatable(training ? "msg.chakrajutsu.unstable_training" : "msg.chakrajutsu.unstable"), true);
            CloneEcho.burst(player, player.getEyeHeight() - 0.5, 12, 2.1, 15);
            CloneEcho.particles(player, ParticleTypes.SMOKE, player.getX(), player.getY() + player.getEyeHeight() - 0.5, player.getZ(), 12, 0.3, 0.2, 0.3, 0.05);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.8f, 0.7f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 0.8f);
            return;
        }
        if (Overfill.grows(st.prepared) && wasInfused < st.prepared.maxChakra && st.infused >= st.prepared.maxChakra) {
            // Пошло сверх обычного предела техники: глухой отклик (слышен и рядом); дальше каждая капля даёт меньше.
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.9f, 0.7f);
        }
        if (!st.thresholdMarked && st.infused >= st.prepared.minChakra) {
            // Порог пройден — техника сработает: звонкий отклик (слышен и рядом), у себя — лёгкая виньетка.
            st.thresholdMarked = true;
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.6f, 1.3f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.45f, 1.9f);
            PacketDistributor.sendToPlayer(player, new net.chakrajutsu.network.InfuseMarkPayload(net.chakrajutsu.network.InfuseMarkPayload.THRESHOLD));
        }
        // Вместо шкалы — ощущение: клочья чакры втягиваются в сложенные руки, чем больше влито, тем гуще.
        if (level.getGameTime() % 4 == 0) {
            net.minecraft.world.phys.Vec3 hands = net.minecraft.world.phys.Vec3.directionFromRotation(0f, player.yBodyRot).scale(0.35).add(0, player.getEyeHeight() - 0.4, 0);
            CloneEcho.gather(player, hands, 1 + (int) Math.min(2f, st.infused / 40f), 0.95, 8, 1.1);
        }
    }

    /**
     * Излишек: духовная чакра кончилась, техника тянет телесную энергию. Телесная энергия — это здоровье:
     * каждая единица отнимает maxHealth / bodyMax здоровья, всё потратишь — умрёшь.
     */
    private static float overflow(ServerPlayer player, ChakraData chakra, CastState st, float amount) {
        if (!st.overflowWarned) {
            st.overflowWarned = true;
            player.displayClientMessage(Component.translatable("msg.chakrajutsu.overflow"), true);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        float taken = chakra.spendBody(amount);
        float damage = taken * player.getMaxHealth() / Math.max(1f, chakra.bodyMax());
        float health = player.getHealth() - damage;
        if (chakra.body() <= 0f || health <= 0f) {
            Exhaustion.die(player);
        } else {
            player.setHealth(health);
        }
        if (player.level().getGameTime() % 4 == 0) {
            player.serverLevel().sendParticles(ParticleTypes.DAMAGE_INDICATOR, player.getX(), player.getEyeY() - 0.5, player.getZ(), 1, 0.2, 0.2, 0.2, 0.0);
        }
        return taken;
    }

    /**
     * Упёрся в максимум по контролю (техника, ноги/руки или ладонь при печати руки, кнопка ещё зажата):
     * гул переполнения и синяя аура вокруг (видно и слышно рядом), у себя — чакра «вытекает» из индикатора.
     */
    private static void markMax(ServerPlayer player, ChakraData chakra, CastState st, ServerLevel level, long now) {
        float cap = net.chakrajutsu.chakra.Limbs.hold(chakra.control());
        // Ноги полны — по настоящей вместимости Тигра с местами стойки, а не по базовой (0.9.0.15).
        float legCap = Mobility.vessel(chakra, StanceServer.stance(player), HandSeal.TIGER, net.chakrajutsu.chakra.Limbs.legCapacity(chakra.control()));
        boolean full = false;
        if (st.infusing && st.prepared != null) {
            full = st.infused >= Overfill.limit(st.prepared, player) - 0.01f;
        } else if (st.charging) {
            full = Mobility.fillsTorso(player, st) ? st.torso >= cap - 0.01f : st.legs >= legCap - 0.01f;
        } else if (st.handCharging) {
            full = (HandStrike.weapon(player).isEmpty() ? st.hand : st.weapon) >= cap - 0.01f;
        }
        if (full != st.atMax) {
            st.atMax = full;
            PacketDistributor.sendToPlayer(player, new net.chakrajutsu.network.InfuseMarkPayload(
                    full ? net.chakrajutsu.network.InfuseMarkPayload.MAX_ON : net.chakrajutsu.network.InfuseMarkPayload.MAX_OFF));
            if (full) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CONDUIT_ACTIVATE, SoundSource.PLAYERS, 0.7f, 1.3f);
                st.maxSince = now;
            }
        }
        if (!full) return;
        if ((now - st.maxSince) % 40 == 20) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.9f, 0.7f);
        }
        if (st.infusing && now % 6 == 0) CloneEcho.burst(player, 1.0, 2, 0.95, 8); // техника полна: лишняя чакра рвётся наружу. Полную печать со стороны не видно
    }

    /** Какая доля недавней скорости помнится через тик; дальше TELEPORT блоков за тик — перенос, а не полёт. */
    private static final float SPEED_MEMORY = 0.93f;
    private static final double TELEPORT = 8;

    /** Запоминает позицию; true — если игрок за тик сдвинулся. */
    private static boolean trackMovement(ServerPlayer player, CastState st) {
        double dx = Double.isNaN(st.lastX) ? 0 : player.getX() - st.lastX;
        double dz = Double.isNaN(st.lastZ) ? 0 : player.getZ() - st.lastZ;
        double dy = Double.isNaN(st.lastX) ? 0 : player.getY() - st.lastY, speed = Math.sqrt(dx * dx + dy * dy + dz * dz);
        st.recentSpeed = Math.max(st.recentSpeed * SPEED_MEMORY, speed > TELEPORT ? 0f : (float) speed);
        st.lastX = player.getX();
        st.lastY = player.getY();
        st.lastZ = player.getZ();
        boolean still = dx * dx + dz * dz < 1.0e-4;
        st.stillTicks = still && player.isShiftKeyDown() && player.onGround() ? st.stillTicks + 1 : 0;
        return !still;
    }

    /**
     * Сон восстанавливает обе энергии (0.9.1.8, хозяин 27.12: «сон и еда должны восстанавливать телесную и духовную»): каждая — sleepRegen
     * своего максимума за тик при любой сытости; инь — не медленнее прежнего (already — что уже дало обычное восстановление). Ян — до bodyCap.
     */
    static void sleepRegen(ChakraData chakra, float already) {
        float share = net.chakrajutsu.chakra.ServerConfig.sleepRegen();
        chakra.regenSpirit(Math.max(0f, chakra.spiritMax() * share - already));
        chakra.regenBody(chakra.bodyMax() * share);
    }

    /** Проспал ночь (ночь пропущена): обе энергии до полного. Перерыв цикла истощения по gameTime этим не проматывается. */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onNightSkipped(net.neoforged.neoforge.event.level.SleepFinishedTimeEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        for (ServerPlayer p : level.players()) {
            if (!p.isSleeping()) continue;
            ChakraData c = p.getData(ModAttachments.CHAKRA);
            c.setSpirit(c.spiritMax());
            c.setBody(c.bodyCap());
        }
    }

    /** Доел: ян + foodYang × питательность (доля максимума), инь + foodYin × питательность. По самой еде, а не по тому, что влезло в шкалу. */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onAte(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        net.minecraft.world.food.FoodProperties food = event.getItem().getFoodProperties(p);
        if (food == null || food.nutrition() <= 0) return;
        ate(p.getData(ModAttachments.CHAKRA), food.nutrition());
    }

    /** Кусок торта, поставленного блоком (0.9.1.9, CakeEatMixin): как еда с той же сытостью, что даёт кусок (ванильные 2). */
    public static final int CAKE_SLICE = 2;

    public static void ateCake(ServerPlayer p) {
        ate(p.getData(ModAttachments.CHAKRA), CAKE_SLICE);
    }

    static void ate(ChakraData c, int nutrition) {
        c.regenBody(c.bodyMax() * net.chakrajutsu.chakra.ServerConfig.foodYang() * nutrition);
        c.regenSpirit(c.spiritMax() * net.chakrajutsu.chakra.ServerConfig.foodYin() * nutrition);
    }

    private static float spiritRegen(ServerPlayer player, CastState st) {
        if (player.isSleeping()) return SPIRIT_REGEN_SLEEP;
        return st.stillTicks >= MEDITATION_DELAY ? SPIRIT_REGEN_MEDITATION : SPIRIT_REGEN;
    }

    /** Красная (телесная) энергия копится от сытости. Тратится на излишек при технике. */
    private static void tickBody(ServerPlayer player, ChakraData chakra, CastState st) {
        int food = player.getFoodData().getFoodLevel();
        float mult = (meditating(player, st) ? MEDITATION_BODY_MULT : 1f) * chakra.yangBoost(); // ян восстанавливается по своему объёму
        // В медитации ян восполняется вровень с инь (meditationYang, хозяин 23.12) — от сытости не зависит.
        if (!meditating(player, st)) {
            if (food >= 18) chakra.regenBody(BODY_REGEN_FULL * mult);
            else if (food >= 7) chakra.regenBody(BODY_REGEN_FED * mult);
        }
        // Просто сидит в медитации (без печати концентрации — та лечит сама): понемногу возвращается и здоровье, если сыт.
        if (meditating(player, st) && !st.concentration && food >= 7 && player.level().getGameTime() % HEAL_PERIOD == 0
                && player.isAlive() && player.getHealth() < player.getMaxHealth()) player.heal(MEDITATION_HEAL);
    }

    /** Медитация: неподвижно в приседе дольше MEDITATION_DELAY, поза лотоса или печать концентрации; не в бою. */
    /**
     * Медитация (хозяин 23.12: «пока что одинаково, как инь»): ян восполняется с той же долей за тик, что и инь — полный запас ян набирается
     * за то же время, что и инь, при любой сытости. Раньше ян брал только ×3 от сытости, а инь в концентрации — свой большой множитель.
     */
    static void meditationYang(ChakraData chakra, float yinPerTick) {
        chakra.regenBody(yinPerTick / Math.max(1f, chakra.spiritMax()) * chakra.bodyMax());
    }

    public static boolean meditating(ServerPlayer player, CastState st) {
        return st.duelWith < 0 && (st.lotus || st.concentration || st.stillTicks >= MEDITATION_DELAY);
    }

    /** В медитации красная (телесная) чакра копится во столько раз быстрее; здоровье — столько за раз (раз в HEAL_PERIOD тиков). */
    public static final float MEDITATION_BODY_MULT = 3f, MEDITATION_HEAL = 0.25f;

    /** Умение 0…1 заметно изменилось или дошло до самого предела (там метка Бога шиноби). */
    private static boolean grew(float now, float sent) {
        return Math.abs(now - sent) >= 0.002f || (now >= 1f) != (sent >= 1f);
    }

    /** Отправляет клиенту запас энергий, если он заметно изменился (или force). */
    public static void sync(ServerPlayer player, ChakraData c, CastState st, boolean force) {
        int prepared = st.prepared == null ? -1 : st.prepared.ordinal();
        boolean changed = force || Float.isNaN(st.sentSpirit)
                || Math.abs(c.spirit() - st.sentSpirit) >= 0.5f || Math.abs(c.body() - st.sentBody) >= 0.5f
                || c.spiritMax() != st.sentSpiritMax || c.bodyMax() != st.sentBodyMax
                || prepared != st.sentPrepared || st.infusing != st.sentInfusing || grew(c.shuriken(), st.sentShuriken);
        if (st.skillDirty) {
            st.skillDirty = false;
            PacketDistributor.sendToPlayer(player, SkillSyncPayload.of(player.getData(ModAttachments.SKILL)));
        }
        if (changed) {
            st.sentSpirit = c.spirit();
            st.sentSpiritMax = c.spiritMax();
            st.sentShuriken = c.shuriken();
            st.sentBody = c.body();
            st.sentBodyMax = c.bodyMax();
            st.sentPrepared = prepared;
            st.sentInfusing = st.infusing;
            PacketDistributor.sendToPlayer(player,
                    new ChakraSyncPayload(c.spirit(), c.spiritMax(), c.body(), c.bodyMax(), prepared, st.infusing, c.meditation(), c.handFocus(), c.shuriken(), c.artValues()));
        }

        boolean horror = player.level().getGameTime() < st.horrorUntil;
        boolean limbs = force || Float.isNaN(st.sentLegs)
                || Math.abs(st.legs - st.sentLegs) >= 0.25f || Math.abs(st.torso - st.sentTorso) >= 0.25f
                || (st.legs == 0f) != (st.sentLegs == 0f) || (st.torso == 0f) != (st.sentTorso == 0f)
                || grew(c.control(), st.sentControl) || grew(c.agility(), st.sentAgility)
                || grew(c.speed(), st.sentSpeed) || grew(c.strength(), st.sentStrength)
                || Math.abs(st.hand - st.sentHand) >= 0.25f || (st.hand == 0f) != (st.sentHand == 0f)
                || Math.abs(st.weapon - st.sentWeapon) >= 0.25f || (st.weapon == 0f) != (st.sentWeapon == 0f)
                || Math.abs(st.eyes - st.sentEyes) >= 0.25f || (st.eyes == 0f) != (st.sentEyes == 0f) || Math.abs(st.ally - st.sentAlly) >= 0.02f
                || Float.isNaN(st.from) != Float.isNaN(st.sentFrom) || Math.abs(net.minecraft.util.Mth.wrapDegrees(st.from - st.sentFrom)) >= 4f
                || Math.abs(st.tension - st.sentTension) >= 0.02f || horror != st.sentHorror
                || FireBreath.isActive(player) != st.sentSustaining || Exhaustion.flags(player, st) != st.sentCondition;
        if (limbs) {
            st.sentLegs = st.legs;
            st.sentTorso = st.torso;
            st.sentControl = c.control();
            st.sentAgility = c.agility();
            st.sentSpeed = c.speed();
            st.sentStrength = c.strength();
            st.sentHand = st.hand;
            st.sentWeapon = st.weapon;
            st.sentTension = st.tension;
            st.sentHorror = horror;
            st.sentEyes = st.eyes;
            st.sentAlly = st.ally;
            st.sentFrom = st.from;
            st.sentSustaining = FireBreath.isActive(player);
            st.sentCondition = Exhaustion.flags(player, st);
            PacketDistributor.sendToPlayer(player, new LimbSyncPayload(st.legs, st.torso, st.hand, st.weapon, c.control(), c.agility(), c.speed(), c.strength(), st.tension, horror, st.sentSustaining, st.sentCondition,
                    st.eyes, st.ally, st.from));
        }
        syncPoints(player, c, st, force);
    }

    /** 12 точек стойки игроку (схема тела, /dev): заряд, рана, сила, флаги — когда что-то заметно изменилось. */
    static void syncPoints(ServerPlayer player, ChakraData c, CastState st, boolean force) {
        java.util.List<HandSeal> stance = StanceServer.stance(player);
        byte[] fill = new byte[12], wounds = new byte[12], power = new byte[12];
        for (HandSeal s : HandSeal.values()) {
            int i = s.ordinal();
            float cap = net.chakrajutsu.chakra.Stance.capacity(c, stance, s);
            fill[i] = net.chakrajutsu.network.PointsPayload.pack(cap > 0f ? net.chakrajutsu.chakra.Stance.charge(st, s) / cap : 0f);
            wounds[i] = net.chakrajutsu.network.PointsPayload.pack(st.pointWounds[i]);
            power[i] = net.chakrajutsu.network.PointsPayload.pack(stance.contains(s) ? net.chakrajutsu.chakra.Stance.power(st, c, stance, s) : 0f);
        }
        int flags = (net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys() ? net.chakrajutsu.network.PointsPayload.LEGACY : 0)
                | (st.dodgeReady ? net.chakrajutsu.network.PointsPayload.DODGE : 0)
                | (int) Math.round(Mobility.senseOf(player)) << net.chakrajutsu.network.PointsPayload.SENSE_SHIFT;
        byte[] all = new byte[37];
        System.arraycopy(fill, 0, all, 0, 12);
        System.arraycopy(wounds, 0, all, 12, 12);
        System.arraycopy(power, 0, all, 24, 12);
        all[36] = (byte) flags;
        if (!force && st.sentPoints != null && near(all, st.sentPoints)) return;
        st.sentPoints = all;
        PacketDistributor.sendToPlayer(player, new net.chakrajutsu.network.PointsPayload(fill, wounds, power, flags));
    }

    /** Ни один байт не сдвинулся на 3 и больше (около 1%), пустое осталось пустым, флаги те же. */
    private static boolean near(byte[] a, byte[] b) {
        if (a[36] != b[36]) return false;
        for (int i = 0; i < 36; i++) {
            int x = a[i] & 0xFF, y = b[i] & 0xFF;
            if (Math.abs(x - y) >= 3 || (x == 0) != (y == 0)) return false;
        }
        return true;
    }

    /** 0.9.1.8: при первом входе после обновления — срез контроля (по счётчикам техник) и строка в логе со старыми числами, чтобы можно было вернуть. */
    static void recount(ServerPlayer p, JutsuSkill skill) {
        ChakraData c = p.getData(ModAttachments.CHAKRA);
        float[] from = c.recountFrom();
        if (from == null) return;
        double t = 0;
        for (Jutsu j : Jutsu.values()) t += skill.count(j) * 0.004 * j.difficulty; // 0.9.1.8: прежняя сложность из таблицы, не ранг
        t *= p.getData(ModAttachments.GENOME).rate(net.chakrajutsu.chakra.Genome.CONTROL_CH);
        c.recountControl(t);
        org.slf4j.LoggerFactory.getLogger("chakrajutsu").info(String.format(java.util.Locale.ROOT,
                "[recount 0.9.1.8] %s (%s): agility %.4f -> %.4f, control %.4f -> %.4f, strength %.4f -> %.4f, yang max %.1f -> %.1f (techniques %.4f)",
                p.getGameProfile().getName(), p.getStringUUID(), from[0], c.agility(), from[1], c.control(), from[2], c.strength(), from[3], c.bodyMax(), t));
        p.setData(ModAttachments.CHAKRA, c);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            // При первом входе в мир — дневник шиноби.
            JutsuSkill skill = p.getData(ModAttachments.SKILL);
            recount(p, skill);
            if (!skill.journalGiven()) {
                skill.setJournalGiven();
                net.minecraft.world.item.ItemStack book = new net.minecraft.world.item.ItemStack(net.chakrajutsu.item.ModItems.JOURNAL.get());
                if (!p.getInventory().add(book)) p.drop(book, false);
            }
            resync(p);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            CastState st = p.getData(ModAttachments.CAST);
            st.reset();
            st.legs = st.torso = st.hand = st.weapon = st.eyes = st.quickLegs = 0f;
            st.charging = st.handCharging = st.eyesCharging = false;
            st.weak = false;
            Exhaustion.wake(p, st);
            // После смерти обе энергии полные. Из Края возвращаются живыми — там всё остаётся как было.
            ChakraData c = p.getData(ModAttachments.CHAKRA);
            if (!event.isEndConquered()) {
                c.resetHealthShare();
                c.setSpirit(c.spiritMax());
                c.setBody(c.bodyMax());
                c.clearExhausted();
            }
            resync(p);
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) resync(p);
    }

    public static void resync(ServerPlayer p) {
        CastState st = p.getData(ModAttachments.CAST);
        st.skillDirty = true;
        WorldEffects.sendMists(p);
        net.chakrajutsu.item.Teeth.sync(p);
        Dojutsu.sync(p);
        StanceServer.sync(p);
        GenomeServer.sync(p);
        sync(p, p.getData(ModAttachments.CHAKRA), st, true);
    }

    private JutsuServer() {}
}
