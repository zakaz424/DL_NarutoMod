package net.chakrajutsu.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Access;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.jutsu.HandStrike;
import net.chakrajutsu.network.KunaiThrowPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Бросок куная: после короткого замаха он вылетает из разгибающейся руки туда, куда игрок смотрит уже в этот миг. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class KunaiThrow {
    /** Сколько сюрикендзюцу даёт сам бросок; попадание — больше (ThrownKunai). */
    private static final float LEARN = 0.0005f;

    /** ЛКМ в стойке или ПКМ, пока кунай заряжают печатью руки: замах, его видят и другие. С чакрой летит только второй. */
    /** Знак в стиле броска (сервер → клиенты): кунай ушёл за спину, вторая рука бросает из-за спины. */
    public static final int BEHIND = 8;

    /** Нажатый раньше времени бросок ждёт не дольше стольких тиков. */
    private static final int NEXT_TICKS = 12;

    /**
     * Веер кунаев по Shift (0.9.1.3, хозяин 25.12: «если ты только нажал шифт… должно срабатывать. Если держишь долго то сведение»).
     * Shift нажат меньше ServerConfig.kunaiFanTicks назад, когда начался замах, — веер, даже если смотришь на врага; держишь дольше — сведение.
     */
    private static final java.util.Map<java.util.UUID, Long> SHIFT_SINCE = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, Boolean> FAN = new java.util.HashMap<>();
    /** Поток сюрикенов: когда ушёл прошлый и который он по счёту подряд. */
    private static final java.util.Map<java.util.UUID, long[]> STREAM = new java.util.HashMap<>();

    /** Который это сюрикен подряд (0 — первый): пауза дольше ShurikenItem.STREAM_RESET тиков начинает поток заново. */
    public static int streak(ServerPlayer p) {
        long now = p.serverLevel().getGameTime();
        long[] s = STREAM.computeIfAbsent(p.getUUID(), u -> new long[]{Long.MIN_VALUE / 2, -1});
        s[1] = now - s[0] <= ShurikenItem.STREAM_RESET ? s[1] + 1 : 0;
        s[0] = now;
        return (int) s[1];
    }

    /** Только что нажатый Shift: веер этого броска. */
    public static boolean fanNow(ServerPlayer p, long now) {
        Long since = SHIFT_SINCE.get(p.getUUID());
        return p.isShiftKeyDown() && since != null && now - since < net.chakrajutsu.chakra.ServerConfig.kunaiFanTicks();
    }

    /** Сколько кунаев в веере по сюрикендзюцу: как у сюрикенов — 1 у академии и по одному за ранг, до 5. */
    public static int fanCount(float shuriken) {
        return ShurikenItem.fan(shuriken);
    }

    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (!p.isShiftKeyDown()) SHIFT_SINCE.remove(p.getUUID());
        else SHIFT_SINCE.putIfAbsent(p.getUUID(), p.level().getGameTime());
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        SHIFT_SINCE.remove(event.getEntity().getUUID());
        FAN.remove(event.getEntity().getUUID());
    }

    /** Кунай в руках: первым идёт тот, что во второй руке. */
    private static ItemStack inHands(ServerPlayer p) {
        return p.getOffhandItem().getItem() instanceof KunaiItem ? p.getOffhandItem() : p.getMainHandItem();
    }

    public static void start(ServerPlayer p, int style) {
        CastState st = p.getData(ModAttachments.CAST);
        long now = p.level().getGameTime();
        if (st.faint) return;
        if (st.throwAt != 0) { // ещё замахивается прошлым
            st.throwNext = style;
            st.throwNextUntil = now + NEXT_TICKS;
            return;
        }
        boolean charged = st.handCharging && HandStrike.weapon(p).getItem() instanceof KunaiItem;
        // В стойке ли, знает клиент: ПКМ у него зажата и после броска, а сервер стойку снимает, как только кунай ушёл из руки. Спрашивать её
        // здесь нельзя — следующий бросок игрок увидел бы, а кунай не вылетел бы.
        ItemStack stack = charged ? HandStrike.weapon(p) : inHands(p);
        if (!(stack.getItem() instanceof KunaiItem kunai)) return;
        if (p.getCooldowns().isOnCooldown(kunai)) {
            st.throwNext = style;
            st.throwNextUntil = now + NEXT_TICKS;
            return;
        }
        st.throwNext = -1;
        st.throwAt = now + kunai.windup();
        FAN.put(p.getUUID(), fanNow(p, now));

        st.throwHand = stack == p.getMainHandItem() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        st.throwCharged = charged;
        st.throwAir = !net.chakrajutsu.chakra.WallState.stands(p);
        p.getCooldowns().addCooldown(kunai, kunai.throwRest());
        PacketDistributor.sendToPlayersTrackingEntity(p, new KunaiThrowPayload(p.getId(),
                Math.min(Math.max(0, style), styleMost(p.getData(ModAttachments.CHAKRA).shuriken()))));
    }

    /**
     * После тика мира, а не игрока: в своём тике сервер двигает игрока сам (в воздухе и на воде тот всё время «падает») и только потом возвращает
     * туда, где его видит клиент. Кунай, вылетевший посреди тика, начинал полёт из-под воды.
     */
    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        for (ServerPlayer p : java.util.List.copyOf(level.players())) tick(p);
    }

    private static void tick(ServerPlayer p) {
        CastState st = p.getData(ModAttachments.CAST);
        if (st.throwAt != 0 && p.level().getGameTime() >= st.throwAt) loose(p, st);
        // Следующий, нажатый раньше времени, — сразу же, в тот же тик.
        if (st.throwAt != 0 || st.throwNext < 0) return;
        if (p.level().getGameTime() > st.throwNextUntil) st.throwNext = -1;
        else if (!(inHands(p).getItem() instanceof KunaiItem k) || !p.getCooldowns().isOnCooldown(k)) {
            int style = st.throwNext;
            st.throwNext = -1;
            start(p, style);
        }
    }

    /** Замах кончился — кунай вылетает. */
    private static void loose(ServerPlayer p, CastState st) {
        st.throwAt = 0;
        boolean charged = st.throwCharged;
        st.throwCharged = false;
        if (!charged) st.weapon = st.weaponStack.getItem() instanceof KunaiItem ? 0f : st.weapon; // печать отпущена раньше броска
        ItemStack stack = p.getItemInHand(st.throwHand);
        if (!(stack.getItem() instanceof KunaiItem) || !p.isAlive() || p.isSpectator() || st.faint) return; // убрал из руки — не бросил
        boolean stance = p.isUsingItem() && p.getUseItem().getItem() instanceof KunaiItem;
        KunaiVolley.warnThrow(p);
        var chakra = p.getData(ModAttachments.CHAKRA);
        float speed = ((KunaiItem) stack.getItem()).throwSpeed() * Access.throwSpeed(chakra.shuriken()) * net.chakrajutsu.jutsu.StanceEffects.throwBoost(p, !charged), spread = KunaiItem.THROW_SPREAD * Access.throwSpread(chakra.shuriken());
        var used = stack.getItem();
        boolean fan = Boolean.TRUE.equals(FAN.remove(p.getUUID())) && !(used instanceof ShurikenItem)
                && !(styleMost(chakra.shuriken()) >= 2 && (st.throwAir || !net.chakrajutsu.chakra.WallState.stands(p))); // веер Санина в прыжке — свой
        if (fan && KunaiVolley.fan(p, stack, fanCount(chakra.shuriken()), speed, spread) > 1) { // веер кунаев по только что нажатому Shift
            st.locks.clear();
            p.awardStat(Stats.ITEM_USED.get(used));
            chakra.trainShuriken(LEARN * 2);
            p.level().playSound(null, p, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8f, 1.5f);
            draw(p, st.throwHand);
            if (stance) keepStance(p);
            return;
        }
        if (KunaiVolley.release(p, stack, speed, spread)) {
            p.awardStat(Stats.ITEM_USED.get(used));
            chakra.trainShuriken(LEARN * 2);
            p.level().playSound(null, p, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
            draw(p, st.throwHand);
            if (stance) keepStance(p);
            return;
        }
        // Веера сюрикенов больше нет (0.9.1.6, автор: «их ты просто можешь быстро кидать на лкм (веер им не нужен)»): один клик — один сюрикен.
        if (used instanceof ShurikenItem) spread += ShurikenItem.streamSpread(streak(p));
        ThrownKunai kunai = new ThrownKunai(p.level(), p, stack.copyWithCount(1));
        // Не shootFromRotation: тот добавляет кунаю вертикальную скорость бросающего, если он не на земле. Стоящий на воде на чакре
        // для сервера «не на земле» и всё время падает, и кунай уходил вниз под воду. Скорость бросающего — только по горизонтали.
        Vec3 look = Vec3.directionFromRotation(p.getXRot(), p.getYRot());
        kunai.shoot(look.x, look.y, look.z, speed, spread);
        Vec3 run = p.getKnownMovement();
        kunai.setDeltaMovement(kunai.getDeltaMovement().add(run.x, 0, run.z));
        kunai.syncLaunch();
        chakra.trainShuriken(LEARN);
        p.level().addFreshEntity(kunai);
        p.level().playSound(null, kunai, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.7f, 1.6f);
        p.awardStat(Stats.ITEM_USED.get(stack.getItem()));
        stack.consume(1, p);
        draw(p, st.throwHand);
        if (stance) keepStance(p);
    }

    /** Стоял в стойке и бросил — стоит дальше, уже со следующим кунаем, пока не отпустит ПКМ. */
    private static void keepStance(ServerPlayer p) {
        if (p.getUseItem().getItem() instanceof KunaiItem || !(inHands(p).getItem() instanceof KunaiItem)) return;
        p.stopUsingItem();
        p.startUsingItem(inHands(p) == p.getOffhandItem() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        KunaiItem.parry(p);
    }

    /** Бросил последний кунай из рук — в ту же руку ложится следующий: из хотбара, а если там нет — из зубов. */
    private static void draw(ServerPlayer p, InteractionHand hand) {
        if (!p.getItemInHand(hand).isEmpty() || inHands(p).getItem() instanceof KunaiItem) return;
        var bag = p.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack s = bag.getItem(i);
            if (!(s.getItem() instanceof KunaiItem)) continue;
            bag.setItem(i, ItemStack.EMPTY);
            p.setItemInHand(hand, s);
            return;
        }
        ItemStack bitten = Teeth.get(p);
        if (!(bitten.getItem() instanceof KunaiItem)) return;
        Teeth.set(p, ItemStack.EMPTY);
        p.setItemInHand(hand, bitten);
    }

    /** Движение броска по сюрикендзюцу: с Джонина, с Санина и с Бога шиноби. */
    public static final float STYLE_OVERHEAD = 3f, STYLE_CROSSED = 4f, STYLE_DOWN = 5f;

    /** Самое мастерское движение, какое уже по силам (2 и 3 — у Санина и выше). */
    public static int styleMost(float shuriken) {
        float s = net.chakrajutsu.chakra.Rank.controlScale(shuriken);
        return s >= STYLE_CROSSED ? 3 : s >= STYLE_OVERHEAD ? 1 : 0;
    }

    /**
     * Каким движением бросить, куда бы ни целился, — у каждого своё: до Джонина — хлёст тыльной стороной (0); Джонин — из-за головы, как
     * Асума (1); Санин — руки скрещены перед лицом, разводит их в стороны, как Итачи (3); Бог шиноби — с размаха сверху вниз (2).
     */
    public static int style(float shuriken) {
        float s = net.chakrajutsu.chakra.Rank.controlScale(shuriken);
        return s >= STYLE_DOWN ? 2 : styleMost(shuriken);
    }

    private KunaiThrow() {}
}